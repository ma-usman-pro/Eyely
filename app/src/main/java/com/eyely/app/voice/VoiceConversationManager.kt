package com.eyely.app.voice
import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.SpeechRecognizer

enum class ConversationState { Idle, Listening, Recognising, Processing, Speaking, Interrupted, Sleeping, Error }

class VoiceConversationManager(
    context: Context,
    private val speechRate: () -> Float,
    private val languageTag: () -> String,
    private val onState: (ConversationState) -> Unit,
    private val handleCommand: (VoiceCommand, String) -> String,
    private val handleAsyncCommand: (VoiceCommand, String, (String) -> Unit) -> Boolean = { _, _, _ -> false },
    private val onStopCamera: () -> Unit = {},
    private val onCloseRequested: () -> Unit
) {
    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    var state: ConversationState = ConversationState.Idle
        private set
    private var lastAnswer: String = ""
    private val sessionPolicy = RecognitionSessionPolicy()
    private var retryRunnable: Runnable? = null
    private var speaking = false
    private var pendingClose = false
    private var pendingSleep = false
    private var setupAnnouncementDone: (() -> Unit)? = null
    private var disposed = false

    private val tts = EyelyTts(appContext, onDone = { main.post { afterSpeaking() } }, onError = { main.post { recoverFromSpeechError() } })
    private val recognizer = EyelySpeechRecognizer(appContext,
        resultCallback = { text -> main.post { onRecognised(text) } },
        errorCallback = { code -> main.post { onRecognitionError(code) } },
        listeningCallback = { main.post { if (!disposed && !speaking && state == ConversationState.Listening) setState(ConversationState.Listening) } })
    val usingOnDeviceRecognizer: Boolean get() = recognizer.usingOnDevice

    private fun setState(next: ConversationState) { state = next; onState(next) }

    fun startConversation() {
        // Wake events arrive on the service audio thread.
        if (Looper.myLooper() != Looper.getMainLooper()) { main.post { startConversation() }; return }
        if (disposed) return
        pendingClose = false; pendingSleep = false; sessionPolicy.reset(); cancelRetry()
        // Listen immediately: speaking a greeting first made users talk over
        // it, so their command was lost and recognition then timed out.
        android.util.Log.i("EyelyVoice", "conversation started, listening immediately")
        listen()
    }
    fun tapCentralVisual() {
        cancelRetry()
        // A tap during the sleep or close announcement cancels that pending
        // transition, otherwise listen() would refuse and strand the state.
        if (state == ConversationState.Speaking) { pendingSleep = false; pendingClose = false }
        when (state) {
            ConversationState.Speaking -> { speaking = false; setState(ConversationState.Interrupted); tts.stop(); listen() }
            ConversationState.Listening, ConversationState.Recognising -> { recognizer.stop(); setState(ConversationState.Idle) }
            ConversationState.Sleeping, ConversationState.Idle, ConversationState.Error -> startConversation()
            ConversationState.Processing, ConversationState.Interrupted -> { speaking = false; tts.stop(); listen() }
        }
    }
    // Speak an honest error and sleep, without starting recognition.
    fun announceErrorAndSleep(text: String) {
        if (Looper.myLooper() != Looper.getMainLooper()) { main.post { announceErrorAndSleep(text) }; return }
        if (disposed) return
        pendingSleep = true
        speak(text, remember = false)
    }
    // Speak a setup message without starting recognition afterwards.
    // Used for wake model import and guided enrolment prompts, where the
    // microphone must stay free for the enrolment recorder.
    fun announceSetup(text: String, onDone: () -> Unit = {}) {
        if (Looper.myLooper() != Looper.getMainLooper()) { main.post { announceSetup(text, onDone) }; return }
        if (disposed) { onDone(); return }
        pendingClose = false; pendingSleep = false
        setupAnnouncementDone = onDone
        speak(text, remember = false)
    }
    // Stop recognition and speech so setup can own the microphone.
    fun stopForSetup() {
        if (Looper.myLooper() != Looper.getMainLooper()) { main.post { stopForSetup() }; return }
        cancelRetry(); recognizer.stop(); tts.stop()
        speaking = false; pendingClose = false; pendingSleep = false
        setupAnnouncementDone = null
        setState(ConversationState.Idle)
    }
    fun listen() {
        if (disposed || pendingClose || pendingSleep || speaking) return
        cancelRetry()
        setState(ConversationState.Listening)
        recognizer.start(languageTag())
    }
    private fun onRecognised(text: String) {
        // A result posted before sleep, close, tap-stop or dispose must not
        // process or restart anything afterwards.
        if (disposed || speaking || pendingClose || pendingSleep ||
            state == ConversationState.Sleeping || state == ConversationState.Idle) return
        setState(ConversationState.Recognising)
        sessionPolicy.onResult()
        setState(ConversationState.Processing)
        val command = CommandRouter.route(text)
        // Diagnostic only: command type and length, never transcript content.
        android.util.Log.i("EyelyVoice", "recognised chars=" + text.length + " command=" + command.javaClass.simpleName)
        when (command) {
            VoiceCommand.Repeat -> speak(if (lastAnswer.isBlank()) "I have not said anything yet." else lastAnswer, remember = false)
            VoiceCommand.StopSpeaking -> { speaking = false; tts.stop(); setState(ConversationState.Interrupted); listen() }
            VoiceCommand.Sleep -> { onStopCamera(); pendingSleep = true; speak("Going to sleep. Say Eyely if wake listening is on, or tap the eye when you need me.") }
            VoiceCommand.Wake -> speak("I am awake. How can I help?")
            VoiceCommand.Close -> { onStopCamera(); pendingClose = true; speak("Closing Eyely. Goodbye.") }
            VoiceCommand.Louder -> { adjustVolume(true); speak("Volume increased.") }
            VoiceCommand.Quieter -> { adjustVolume(false); speak("Volume reduced.") }
            else -> {
                val handledAsync = handleAsyncCommand(command, text) { answer ->
                    main.post {
                        if (!disposed && state == ConversationState.Processing) {
                            android.util.Log.i("EyelyVoice", "async reply spoken chars=" + answer.length)
                            speak(answer)
                        } else {
                            android.util.Log.w("EyelyVoice", "async reply dropped state=" + state + " disposed=" + disposed)
                        }
                    }
                }
                android.util.Log.i("EyelyVoice", "async handled=" + handledAsync + " command=" + command.javaClass.simpleName)
                if (!handledAsync) speak(handleCommand(command, text))
            }
        }
    }
    fun speak(text: String, remember: Boolean = true) {
        if (disposed) return
        // Never let the recognizer hear Eyely itself, and never let a
        // pending retry fire during speech.
        cancelRetry(); recognizer.stop()
        if (remember) lastAnswer = text
        speaking = true
        setState(ConversationState.Speaking)
        tts.speak(text, speechRate(), languageTag())
    }
    private fun afterSpeaking() {
        // Ignore a stale TTS completion after tap interruption already
        // restarted listening.
        if (!speaking) return
        speaking = false
        if (disposed) return
        val setupDone = setupAnnouncementDone
        setupAnnouncementDone = null
        when {
            setupDone != null -> { setState(ConversationState.Idle); setupDone() }
            pendingClose -> { cancelRetry(); recognizer.stop(); setState(ConversationState.Idle); onCloseRequested() }
            pendingSleep -> { pendingSleep = false; cancelRetry(); recognizer.stop(); setState(ConversationState.Sleeping) }
            else -> listen()
        }
    }
    private fun recoverFromSpeechError() {
        if (!speaking) return
        speaking = false
        val setupDone = setupAnnouncementDone
        setupAnnouncementDone = null
        if (setupDone != null) { setState(ConversationState.Error); setupDone(); return }
        if (disposed || pendingClose || pendingSleep) return
        setState(ConversationState.Error)
        // TTS itself failed, so do not loop speaking. Return to listening once.
        listen()
    }
    private fun onRecognitionError(code: Int) {
        android.util.Log.w("EyelyVoice", "SpeechRecognizer error code " + code)
        if (disposed || speaking || state == ConversationState.Sleeping || state == ConversationState.Idle) return
        when (val decision = sessionPolicy.onError(code)) {
            is RecognitionSessionPolicy.Decision.SilentRetry -> {
                // Still starting/retrying: stay in Listening, say nothing.
                setState(ConversationState.Listening)
                cancelRetry()
                val runnable = Runnable {
                    retryRunnable = null
                    if (!disposed && !speaking && !pendingSleep && !pendingClose) listen()
                }
                retryRunnable = runnable
                main.postDelayed(runnable, decision.delayMs)
            }
            RecognitionSessionPolicy.Decision.PromptAndListen -> {
                speak("I did not hear a command. Please say, for example, what is in front of me?", remember = false)
            }
            is RecognitionSessionPolicy.Decision.GiveUp -> {
                sessionPolicy.reset()
                pendingSleep = true
                speak(RecognitionRetryPolicy.describe(decision.code), remember = false)
            }
        }
    }
    private fun adjustVolume(up: Boolean) {
        val audio = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0)
    }
    fun dispose() { disposed = true; cancelRetry(); recognizer.stop(); tts.shutdown() }
    private fun cancelRetry() { retryRunnable?.let { main.removeCallbacks(it) }; retryRunnable = null }
}
