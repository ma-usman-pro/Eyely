package com.eyely.app.wake
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import com.eyely.app.MainActivity
import android.util.Log
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

// Microphone foreground service for the Eyely wake word.
// Detector loading (model hashing and ONNX session creation) runs on the
// worker thread, never the main thread. Each start gets a generation id;
// a worker only touches shared state while its generation is current, and
// always closes only its own detector and recorder. Audio is processed in
// memory in frames into a rolling 1.5 s window scored every 0.5 s, never
// recorded, stored or uploaded.
class WakeWordService : Service() {
    private val lock = Any()
    private val generation = AtomicInteger(0)
    @Volatile private var activeGeneration = 0
    @Volatile private var starting = false
    @Volatile private var running = false
    private var worker: Thread? = null
    @Volatile private var activeRecorder: AudioRecord? = null
    private val handoff = MicHandoff()
    @Volatile private var currentStartId: Int = -1

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopListening()
            stopSelf()
            return START_NOT_STICKY
        }
        val myGeneration: Int
        synchronized(lock) {
            if (starting || running) {
                // Duplicate start: the current worker already owns the
                // microphone. Do not leak a second detector or recorder.
                currentStartId = startId
                return START_NOT_STICKY
            }
            myGeneration = generation.incrementAndGet()
            activeGeneration = myGeneration
            starting = true
            currentStartId = startId
            isStarting = true
        }
        startForegroundWithNotification("Starting wake listening")
        worker = thread(name = "eyely-wakeword-$myGeneration", isDaemon = true) {
            runWorker(myGeneration, startId)
        }
        return START_NOT_STICKY
    }

    private fun isCurrent(gen: Int): Boolean = gen == activeGeneration

    private fun runWorker(gen: Int, startId: Int) {
        // Hashing and ONNX session creation happen here, off the main thread.
        val wakeDetector = FewShotWakeDetector(applicationContext)
        try {
            if (!isCurrent(gen)) return // cancelled during initialisation
            when (val status = wakeDetector.status) {
                WakeModelStatus.NotInstalled, WakeModelStatus.ModelMissing -> {
                    failStart(gen, startId, "Wake word model not installed",
                        WakeSetupState.ModelMissing.spokenMessage())
                    return
                }
                WakeModelStatus.ReferenceMissing -> {
                    failStart(gen, startId, "Voice enrolment needed",
                        WakeSetupState.ReferenceMissing.spokenMessage())
                    return
                }
                is WakeModelStatus.Invalid -> {
                    failStart(gen, startId, "Wake word setup problem",
                        WakeSetupState.Failed(status.reason).spokenMessage() +
                            " I cannot listen for my name yet. Tap the eye to talk.")
                    return
                }
                WakeModelStatus.Ready -> { }
            }
            if (!isCurrent(gen)) return
            if (!handoff.wakeStarted()) {
                failStart(gen, startId, "Wake listening unavailable",
                    "I could not take the microphone for wake listening. Tap the eye to talk.")
                return
            }
            synchronized(lock) {
                if (!isCurrent(gen)) {
                    if (handoff.owner == MicOwner.Wake) handoff.stopped()
                    return
                }
                starting = false
                isStarting = false
                running = true
                isRunning = true
            }
            Log.i("EyelyVoice", "mic owner: wake gen=$gen")
            updateNotification("Listening for Eyely")
            audioLoop(gen, wakeDetector)
        } finally {
            // This worker closes only its own detector.
            try { wakeDetector.close() } catch (e: Exception) { }
            finishWorker(gen, startId)
        }
    }

    private fun failStart(gen: Int, startId: Int, notification: String, spoken: String) {
        if (!isCurrent(gen)) return
        updateNotification(notification)
        WakeEvents.onStatus(spoken)
        // finishWorker in the finally block clears state and stops the
        // service, so a failed start never leaves a zombie foreground
        // service and a clean restart stays possible.
    }

    private fun finishWorker(gen: Int, startId: Int) {
        // A legitimate handoff must complete even if stop was requested
        // while releasing: the recorder is now released, so conversation
        // may start. A newer worker cannot own the handoff in this state.
        if (handoff.owner == MicOwner.Releasing && handoff.confirmReleased()) {
            Log.i("EyelyVoice", "mic released, owner: conversation gen=$gen")
            WakeEvents.onMicReleased(true)
        }
        synchronized(lock) {
            if (!isCurrent(gen)) return // a newer worker owns shared state
            starting = false
            isStarting = false
            running = false
            isRunning = false
            worker = null
            activeRecorder = null
        }
        if (handoff.owner != MicOwner.Conversation) {
            handoff.stopped()
        }
        // Stop only this start request; a newer start keeps the service.
        stopSelf(startId)
    }

    private fun audioLoop(gen: Int, wakeDetector: WakeWordDetector) {
        val sampleRate = 16000
        val frameSamples = 1280
        val minBuffer = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION, sampleRate,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuffer, frameSamples * 2 * 4)
            )
        } catch (e: SecurityException) {
            if (isCurrent(gen)) WakeEvents.onStatus("I need microphone permission to listen for my name.")
            return
        }
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            if (isCurrent(gen)) WakeEvents.onStatus("I could not start the microphone for wake listening.")
            return
        }
        val prefs = getSharedPreferences("eyely_settings", MODE_PRIVATE)
        val config = WakeGateConfig(
            prefs.getFloat("wakeFewShotThreshold", FewShotWakeDetector.DEFAULT_THRESHOLD),
            prefs.getInt("wakeFewShotConsecutive", 1),
            prefs.getLong("wakeCooldownMs", FewShotWakeDetector.DEFAULT_COOLDOWN_MS)).sanitized()
        val gate = WakeWordGate(config.threshold, config.cooldownMs, config.requiredConsecutive)
        val rearmGuard = WakeRearmGuard()
        val pcm = ShortArray(frameSamples)
        val floats = FloatArray(frameSamples)
        if (isCurrent(gen)) activeRecorder = recorder
        var consecutiveReadErrors = 0
        try {
            recorder.startRecording()
            rearmGuard.onListeningStarted(System.currentTimeMillis())
            while (running && isCurrent(gen)) {
                var filled = 0
                while (running && isCurrent(gen) && filled < frameSamples) {
                    val read = recorder.read(pcm, filled, frameSamples - filled)
                    if (read <= 0) break
                    filled += read
                }
                if (!running || !isCurrent(gen)) break
                if (filled < frameSamples) {
                    // Recoverable read error: back off, never tight-loop,
                    // and stop after persistent fatal errors.
                    consecutiveReadErrors++
                    if (consecutiveReadErrors >= MAX_CONSECUTIVE_READ_ERRORS) {
                        Log.w("EyelyVoice", "wake recorder persistent read errors, stopping gen=$gen")
                        WakeEvents.onStatus("Wake listening stopped because of a microphone problem. Tap the eye to talk.")
                        break
                    }
                    Thread.sleep(minOf(50L * consecutiveReadErrors, 500L))
                    continue
                }
                consecutiveReadErrors = 0
                for (i in 0 until frameSamples) floats[i] = pcm[i] / 32768f
                val score = wakeDetector.processFrame(floats)
                if (score == null) {
                    if (wakeDetector.status is WakeModelStatus.Invalid) {
                        WakeEvents.onStatus("Wake listening stopped because the wake model failed. Tap the eye to talk.")
                        break
                    }
                    continue
                }
                if (rearmGuard.mayFire(System.currentTimeMillis()) && gate.onScore(score, System.currentTimeMillis())) {
                    if (isCurrent(gen) && handoff.tryAcceptWake()) {
                        Log.i("EyelyVoice", "wake accepted, mic owner: releasing gen=$gen")
                        synchronized(lock) { running = false; isRunning = false }
                        WakeEvents.onWakeWord()
                        try { recorder.stop() } catch (e: Exception) { }
                        break
                    } else {
                        Log.i("EyelyVoice", "duplicate wake event ignored gen=$gen")
                    }
                }
            }
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        } catch (e: Exception) {
            if (isCurrent(gen) && handoff.owner != MicOwner.Releasing) {
                WakeEvents.onStatus("Wake listening stopped because of a microphone problem. Tap the eye to talk.")
            }
        } finally {
            try { recorder.stop() } catch (e: Exception) { }
            recorder.release()
            if (activeRecorder === recorder) activeRecorder = null
        }
    }

    private fun stopListening() {
        val workerToStop: Thread?
        synchronized(lock) {
            // Invalidate the current generation so its worker cannot start
            // recording, touch shared state, or close a newer detector.
            activeGeneration = generation.incrementAndGet()
            starting = false
            isStarting = false
            running = false
            isRunning = false
            workerToStop = worker
            worker = null
        }
        try { activeRecorder?.stop() } catch (e: Exception) { }
        workerToStop?.interrupt()
        if (handoff.owner != MicOwner.Releasing) handoff.stopped()
    }

    override fun onDestroy() {
        stopListening()
        super.onDestroy()
    }

    private fun notification(text: String): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Eyely wake word", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this, 1, Intent(this, WakeWordService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION") Notification.Builder(this)
        }
        return builder
            .setContentTitle("Eyely")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Stop listening", stopIntent).build())
            .build()
    }

    private fun startForegroundWithNotification(text: String) {
        val notification = notification(text)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(text: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, notification(text))
    }

    companion object {
        @Volatile var isRunning: Boolean = false
            private set
        @Volatile var isStarting: Boolean = false
            private set
        // True while a worker is initialising or listening, i.e. while the
        // microphone may be owned by wake listening.
        val isActive: Boolean get() = isStarting || isRunning
        const val ACTION_STOP = "com.eyely.app.wake.STOP"
        private const val CHANNEL_ID = "eyely_wake_word"
        private const val NOTIFICATION_ID = 41
        private const val MAX_CONSECUTIVE_READ_ERRORS = 20

        // Call only while an Eyely activity is visible and RECORD_AUDIO is granted.
        fun start(context: Context) {
            if (isActive) return
            val intent = Intent(context, WakeWordService::class.java)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent)
                else context.startService(intent)
            } catch (e: Exception) {
                Log.w("EyelyVoice", "wake service start failed " + e.javaClass.simpleName)
                WakeEvents.onStatus("I could not start wake listening on this phone right now. Tap the eye to talk.")
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, WakeWordService::class.java))
        }
    }
}

// In-process wake events. If the app process is killed, there is no listener and
// no wake claim is made. Force-stop disables the service until the user opens Eyely.
object WakeEvents {
    @Volatile var onWakeWord: () -> Unit = {}
    // Fired only after AudioRecord release on the worker thread.
    @Volatile var onMicReleased: (Boolean) -> Unit = {}
    @Volatile var onStatus: (String) -> Unit = {}
}
