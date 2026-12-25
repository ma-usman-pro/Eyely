package com.eyely.app.voice

/** Pure retry policy. Error codes mirror android.speech.SpeechRecognizer constants. */
class RecognitionRetryPolicy(private val maxRetries: Int = 3) {
    var consecutiveErrors: Int = 0
        private set
    private var generation: Int = 0

    fun newSession(): Int = ++generation
    fun isCurrent(session: Int): Boolean = session == generation
    fun invalidate() { generation++ }
    fun reset() { consecutiveErrors = 0 }

    /** Returns retry delay ms, or null when exhausted or not retryable. */
    fun onError(code: Int): Long? {
        if (!isRetryable(code)) { consecutiveErrors++; return null }
        consecutiveErrors++
        if (consecutiveErrors > maxRetries) return null
        return 800L * consecutiveErrors
    }

    companion object {
        // SpeechRecognizer: NETWORK_TIMEOUT=1 NETWORK=2 AUDIO=3 SERVER=4 CLIENT=5
        // SPEECH_TIMEOUT=6 NO_MATCH=7 RECOGNIZER_BUSY=8 INSUFFICIENT_PERMISSIONS=9
        fun isRetryable(code: Int): Boolean = code in setOf(1, 2, 3, 4, 6, 7, 8)
        fun describe(code: Int): String = when (code) {
            1, 2 -> "Speech recognition needs a connection on this phone, or offline recognition is not ready. Please check the connection and tap the eye to try again."
            3 -> "I could not use the microphone. Another app may be using it. Tap the eye to try again."
            9 -> "I need microphone permission to listen. Please allow it in Android settings, then tap the eye."
            5 -> "Speech recognition is not available on this phone right now. Tap the eye to try again."
            12, 13 -> "The speech recognition language pack for this language is not ready on this phone. Please download it in Android settings, or tap the eye to try again."
            else -> "I did not catch that. Tap the eye when you are ready."
        }
    }
}
