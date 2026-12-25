package com.eyely.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecognitionSessionPolicyTest {
    @Test fun noSpeechRetriesSilentlyThenPromptsThenGivesUp() {
        val policy = RecognitionSessionPolicy()
        repeat(4) {
            assertTrue(policy.onError(6) is RecognitionSessionPolicy.Decision.SilentRetry)
        }
        assertEquals(RecognitionSessionPolicy.Decision.PromptAndListen, policy.onError(7))
        repeat(4) {
            assertTrue(policy.onError(6) is RecognitionSessionPolicy.Decision.SilentRetry)
        }
        assertEquals(RecognitionSessionPolicy.Decision.GiveUp(6), policy.onError(6))
    }

    @Test fun networkErrorsRetrySilentlyWithBackoffThenGiveUp() {
        val policy = RecognitionSessionPolicy()
        assertEquals(RecognitionSessionPolicy.Decision.SilentRetry(1000L), policy.onError(2))
        assertEquals(RecognitionSessionPolicy.Decision.SilentRetry(2000L), policy.onError(1))
        assertEquals(RecognitionSessionPolicy.Decision.SilentRetry(3000L), policy.onError(8))
        assertEquals(RecognitionSessionPolicy.Decision.GiveUp(2), policy.onError(2))
    }

    @Test fun permissionAndLanguageErrorsGiveUpImmediately() {
        val policy = RecognitionSessionPolicy()
        assertEquals(RecognitionSessionPolicy.Decision.GiveUp(9), policy.onError(9))
        assertEquals(RecognitionSessionPolicy.Decision.GiveUp(13), policy.onError(13))
    }

    @Test fun resultResetsSession() {
        val policy = RecognitionSessionPolicy()
        repeat(4) { policy.onError(6) }
        policy.onResult()
        assertTrue(policy.onError(6) is RecognitionSessionPolicy.Decision.SilentRetry)
    }

    @Test fun wakeWordPrefixIsStrippedForVisualQuestion() {
        assertTrue(CommandRouter.route("Eyely, what is in front of me?") is VoiceCommand.VisualQuestion)
    }

    @Test fun romanUrduVisualQuestionRoutes() {
        assertTrue(CommandRouter.route("mere samne kya hai") is VoiceCommand.VisualQuestion)
        assertTrue(CommandRouter.route("kya nazar aa raha hai") is VoiceCommand.VisualQuestion)
    }

    @Test fun urduScriptVisualQuestionRoutes() {
        assertTrue(CommandRouter.route("میرے سامنے کیا ہے") is VoiceCommand.VisualQuestion)
    }
}
