package com.eyely.app.voice

/**
 * Pure decision policy for one conversation listening session.
 *
 * Speech timeout / no-match (6/7) usually means the user had not started
 * speaking yet or spoke during the previous prompt, so those retry silently
 * several times before any spoken feedback. Only after a full silent round
 * plus one spoken prompt round does the session give up. Genuine failures
 * (network, audio, busy, server) retry silently a few times, then surface a
 * specific message. Non-retryable failures surface immediately.
 */
class RecognitionSessionPolicy(
    private val maxSilentNoSpeechRetries: Int = 4,
    private val maxFailureRetries: Int = 3
) {
    sealed interface Decision {
        data class SilentRetry(val delayMs: Long) : Decision
        data object PromptAndListen : Decision
        data class GiveUp(val code: Int) : Decision
    }

    private var noSpeechRetries = 0
    private var failureRetries = 0
    private var prompted = false

    fun reset() { noSpeechRetries = 0; failureRetries = 0; prompted = false }
    fun onResult() = reset()

    fun onError(code: Int): Decision = when (code) {
        // SPEECH_TIMEOUT, NO_MATCH: user may not have spoken yet.
        6, 7 -> {
            noSpeechRetries++
            when {
                noSpeechRetries <= maxSilentNoSpeechRetries -> Decision.SilentRetry(500L)
                !prompted -> { prompted = true; noSpeechRetries = 0; Decision.PromptAndListen }
                else -> Decision.GiveUp(code)
            }
        }
        // NETWORK_TIMEOUT, NETWORK, AUDIO, SERVER, RECOGNIZER_BUSY.
        1, 2, 3, 4, 8 -> {
            failureRetries++
            if (failureRetries <= maxFailureRetries) Decision.SilentRetry(1000L * failureRetries)
            else Decision.GiveUp(code)
        }
        // CLIENT, INSUFFICIENT_PERMISSIONS, language errors, anything else.
        else -> Decision.GiveUp(code)
    }
}
