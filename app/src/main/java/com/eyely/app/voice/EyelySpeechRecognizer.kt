package com.eyely.app.voice
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * Root cause of the StackOverflow crash: the listener method onError(error)
 * shadowed the constructor callback also named onError, so the body
 * onError(error) called itself forever. Callbacks are renamed here and the
 * listener never restarts recognition.
 */
class EyelySpeechRecognizer(
    private val context: Context,
    private val resultCallback: (String) -> Unit,
    private val errorCallback: (Int) -> Unit,
    private val listeningCallback: () -> Unit
) {
    val usingOnDevice: Boolean = Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var session: Int = 0
    // Languages whose on-device model proved unavailable; do not waste every
    // retry re-trying on-device for them.
    private val onDeviceUnavailableFor = mutableSetOf<String>()
    private var readyTimeout: Runnable? = null

    fun start(languageTag: String) = startAttempt(languageTag, fallbackUsed = false)

    private fun startAttempt(languageTag: String, fallbackUsed: Boolean) {
        if (Looper.myLooper() != Looper.getMainLooper()) { main.post { startAttempt(languageTag, fallbackUsed) }; return }
        stop()
        val mySession = ++session
        val useOnDevice = usingOnDevice && !fallbackUsed && languageTag !in onDeviceUnavailableFor
        val available = SpeechRecognizer.isRecognitionAvailable(context)
        if (!available && !useOnDevice) { errorCallback(SpeechRecognizer.ERROR_CLIENT); return }
        val r = if (useOnDevice) SpeechRecognizer.createOnDeviceSpeechRecognizer(context) else SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (mySession != session) return
                readyTimeout?.let { main.removeCallbacks(it) }; readyTimeout = null
                android.util.Log.i("EyelyVoice", "recognizer ready onDevice=" + useOnDevice + " lang=" + languageTag)
                listeningCallback()
            }
            override fun onBeginningOfSpeech() {
                if (mySession == session) android.util.Log.i("EyelyVoice", "recognizer speech began (audio received)")
            }
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) {
                if (mySession != session) return
                destroyCurrent()
                if (RecognizerFallbackPolicy.shouldFallback(error, useOnDevice, fallbackUsed)) {
                    onDeviceUnavailableFor.add(languageTag)
                    // On-device language model likely missing. One fallback
                    // to the standard recognizer, posted, never recursive.
                    android.util.Log.w("EyelyVoice", "on-device recognizer error " + error + ", falling back to standard recognizer")
                    val afterDestroy = session; main.post { if (session == afterDestroy) startAttempt(languageTag, fallbackUsed = true) }
                    return
                }
                // Never restart here. The manager schedules one delayed retry.
                errorCallback(error)
            }
            override fun onResults(results: Bundle?) {
                if (mySession != session) return
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                destroyCurrent()
                if (text.isBlank()) errorCallback(SpeechRecognizer.ERROR_NO_MATCH) else resultCallback(text)
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, useOnDevice)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
            // Give the user natural time to start and finish speaking.
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 8000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
        }
        // If the service never becomes ready, treat as busy so the manager
        // retries silently instead of hanging in a dead listening state.
        val timeout = Runnable {
            if (mySession == session) {
                android.util.Log.w("EyelyVoice", "recognizer not ready within 5s, treating as busy")
                destroyCurrent(); errorCallback(SpeechRecognizer.ERROR_RECOGNIZER_BUSY)
            }
        }
        readyTimeout = timeout
        main.postDelayed(timeout, 5000L)
        runCatching { r.startListening(intent) }.onFailure {
            if (mySession == session) { destroyCurrent(); errorCallback(SpeechRecognizer.ERROR_CLIENT) }
        }
    }

    private fun destroyCurrent() {
        readyTimeout?.let { main.removeCallbacks(it) }; readyTimeout = null
        session++
        recognizer?.let { runCatching { it.cancel() }; runCatching { it.destroy() } }
        recognizer = null
    }

    fun stop() {
        if (Looper.myLooper() != Looper.getMainLooper()) { main.post { stop() }; return }
        recognizer?.let { runCatching { it.stopListening() } }
        destroyCurrent()
    }
}
