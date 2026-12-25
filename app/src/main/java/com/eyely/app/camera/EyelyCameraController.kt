package com.eyely.app.camera

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Voice-driven CameraX controller. Analysis only, no preview panel, so the
 * minimal home stays clean. Active means a use case is actually bound.
 * Switching rebinds. Pause unbinds but remembers intent. Stop unbinds fully.
 */
class EyelyCameraController(
    context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val onActiveChanged: (Boolean) -> Unit
) {
    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val analysisExecutor = Executors.newSingleThreadExecutor()
    private var provider: ProcessCameraProvider? = null
    @Volatile var isActive: Boolean = false
        private set
    @Volatile var isPaused: Boolean = false
        private set
    @Volatile var useFrontCamera: Boolean = false
        private set
    private val capturePending = AtomicBoolean(false)
    // Concurrent visual questions coalesce onto one capture; each waiter gets its own copy.
    private val captureWaiters = mutableListOf<(Bitmap?, Long, String?) -> Unit>()
    @Volatile private var captureGeneration = 0
    @Volatile private var captureAttempt = 0
    @Volatile private var captureRequestedAtMs = 0L

    private val analyzer = EyelyImageAnalyzer(
        shouldCapture = { capturePending.get() },
        onBitmap = { bitmap, capturedAtMs ->
            if (!FreshFramePolicy.isFresh(capturedAtMs, System.currentTimeMillis())) {
                bitmap.recycle() // stale frame: never present as fresh, keep waiting
            } else if (capturePending.compareAndSet(true, false)) {
                val waiters = synchronized(captureWaiters) { captureWaiters.toList().also { captureWaiters.clear() } }
                Log.i("EyelyVoice", "fresh frame captured " + bitmap.width + "x" + bitmap.height + " waiters=" + waiters.size)
                main.post {
                    waiters.forEachIndexed { i, cb ->
                        cb(if (i == 0) bitmap else bitmap.copy(bitmap.config ?: Bitmap.Config.ARGB_8888, false), capturedAtMs, null)
                    }
                }
            } else bitmap.recycle()
        },
        onCaptureFailed = {
            // One bad frame conversion must not kill the request; next frame retries.
            Log.w("EyelyVoice", "frame conversion failed, waiting for next frame")
        }
    )

    fun start(onResult: (Boolean, String) -> Unit) {
        isPaused = false
        if (isActive) { onResult(true, "Camera is already on."); return }
        val future = ProcessCameraProvider.getInstance(appContext)
        future.addListener({
            try {
                val p = future.get()
                provider = p
                bind(p)
                Log.i("EyelyVoice", "camera bound front=" + useFrontCamera)
                isActive = true
                onActiveChanged(true)
                onResult(true, if (useFrontCamera) "Front camera on." else "Rear camera on.")
            } catch (e: Exception) {
                Log.w("EyelyVoice", "camera start failed " + e.javaClass.simpleName)
                isActive = false
                onActiveChanged(false)
                onResult(false, "I could not start the camera. It may be in use by another app.")
            }
        }, ContextCompat.getMainExecutor(appContext))
    }

    private fun bind(p: ProcessCameraProvider) {
        val analysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
            .also { it.setAnalyzer(analysisExecutor, analyzer) }
        val selector = if (useFrontCamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        p.unbindAll()
        p.bindToLifecycle(lifecycleOwner, selector, analysis)
    }

    fun pause(onResult: (String) -> Unit) {
        isPaused = true
        unbind()
        onResult("Camera paused.")
    }

    fun stop(onResult: (String) -> Unit) {
        isPaused = false
        unbind()
        onResult("Camera off.")
    }

    fun switchCamera(onResult: (Boolean, String) -> Unit) {
        useFrontCamera = !useFrontCamera
        val name = if (useFrontCamera) "front" else "rear"
        if (!isActive) {
            onResult(true, "Switched to the $name camera. It will be used when the camera starts.")
            return
        }
        val p = provider
        if (p == null) { start(onResult); return }
        try {
            bind(p)
            onActiveChanged(true)
            onResult(true, "Switched to the $name camera.")
        } catch (e: Exception) {
            isActive = false
            onActiveChanged(false)
            onResult(false, "I could not switch to the $name camera on this phone.")
        }
    }

    /** Activates or resumes the camera if needed, then returns one fresh frame.
     *  Concurrent requests coalesce; one bounded rebind retry; never stale. */
    fun captureFreshFrame(onResult: (Bitmap?, Long, String?) -> Unit) {
        synchronized(captureWaiters) { captureWaiters.add(onResult) }
        if (capturePending.get()) {
            Log.i("EyelyVoice", "frame capture coalesced with pending request")
            return
        }
        capturePending.set(true)
        captureAttempt = 1
        captureRequestedAtMs = System.currentTimeMillis()
        val generation = ++captureGeneration
        Log.i("EyelyVoice", "frame capture requested active=" + isActive + " paused=" + isPaused)
        fun armTimeout() {
            main.postDelayed({
                if (generation != captureGeneration || !capturePending.get()) return@postDelayed
                if (FreshFramePolicy.shouldRetry(captureAttempt)) {
                    captureAttempt++
                    Log.w("EyelyVoice", "fresh frame attempt timed out, rebinding camera (attempt " + captureAttempt + ")")
                    val p = provider
                    if (p != null) {
                        try { bind(p) } catch (e: Exception) {
                            Log.w("EyelyVoice", "camera rebind failed " + e.javaClass.simpleName)
                        }
                    } else {
                        isActive = false
                        start { ok, _ -> if (!ok) failCapture(generation, "I could not start the camera. It may be in use by another app.") }
                    }
                    armTimeout()
                } else {
                    failCapture(generation, "The camera did not give me a fresh frame in time. Please try again.")
                }
            }, FreshFramePolicy.ATTEMPT_TIMEOUT_MS)
        }
        if (isActive) armTimeout()
        else start { ok, message -> if (ok) armTimeout() else failCapture(generation, message) }
    }

    private fun failCapture(generation: Int, message: String) {
        if (generation != captureGeneration) return
        if (capturePending.compareAndSet(true, false)) {
            val waiters = synchronized(captureWaiters) { captureWaiters.toList().also { captureWaiters.clear() } }
            Log.w("EyelyVoice", "fresh frame failed: " + message)
            main.post { waiters.forEach { it(null, 0L, message) } }
        }
    }

    /** Cancel any pending capture (pause/stop/background): outdated requests never deliver. */
    private fun cancelPendingCapture(reason: String) {
        captureGeneration++
        if (capturePending.compareAndSet(true, false)) {
            val waiters = synchronized(captureWaiters) { captureWaiters.toList().also { captureWaiters.clear() } }
            main.post { waiters.forEach { it(null, 0L, reason) } }
        }
    }

    private fun unbind() {
        cancelPendingCapture("The camera was paused, so I could not get a fresh frame.")
        try { provider?.unbindAll() } catch (e: Exception) { }
        if (isActive) { isActive = false; onActiveChanged(false) }
    }

    fun release() {
        unbind()
        analysisExecutor.shutdown()
    }
}
