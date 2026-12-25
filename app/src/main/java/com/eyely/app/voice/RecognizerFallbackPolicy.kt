package com.eyely.app.voice

// Pure fallback decision for SpeechRecognizer attempts.
// On-device recognition can be reported available while its language model
// is not downloaded, which surfaces as ERROR_CLIENT (5),
// ERROR_LANGUAGE_NOT_SUPPORTED (12) or ERROR_LANGUAGE_UNAVAILABLE (13).
// Those codes fell through to the generic did-not-catch message with no
// retry and no fallback. One fallback to the standard recognizer, without
// the offline preference, is allowed per listening attempt.
object RecognizerFallbackPolicy {
    fun shouldFallback(code: Int, usedOnDevice: Boolean, fallbackAlreadyUsed: Boolean): Boolean =
        usedOnDevice && !fallbackAlreadyUsed && code in setOf(5, 12, 13)
}
