package com.eyely.app.camera

import com.eyely.app.voice.CommandRouter
import com.eyely.app.voice.VoiceCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FreshFramePolicyTest {
    @Test fun freshFrameAcceptedStaleRejected() {
        assertTrue(FreshFramePolicy.isFresh(10_000L, 10_500L))
        assertFalse(FreshFramePolicy.isFresh(10_000L, 12_000L))
        assertFalse(FreshFramePolicy.isFresh(12_000L, 10_000L)) // future timestamp invalid
    }
    @Test fun retryIsBounded() {
        assertTrue(FreshFramePolicy.shouldRetry(1))
        assertFalse(FreshFramePolicy.shouldRetry(2))
        assertFalse(FreshFramePolicy.shouldRetry(99))
    }
    @Test fun naturalVisualQuestions() {
        assertTrue(CommandRouter.route("What is in front of me?") is VoiceCommand.VisualQuestion)
        assertTrue(CommandRouter.route("Can you tell me what you see?") is VoiceCommand.VisualQuestion)
        assertTrue(CommandRouter.route("What colour is the bottle?") is VoiceCommand.ColourQuestion)
        assertTrue(CommandRouter.route("Can you read this for me?") is VoiceCommand.ReadText)
    }
    @Test fun naturalFollowUps() {
        assertTrue(CommandRouter.route("What is that thing?") is VoiceCommand.FollowUp)
        assertTrue(CommandRouter.route("Is there anything next to it?") is VoiceCommand.FollowUp)
        assertTrue(CommandRouter.route("Tell me more about that") is VoiceCommand.FollowUp)
    }
    @Test fun statementsAndRequests() {
        assertTrue(CommandRouter.route("I am looking for my phone") is VoiceCommand.FindObject)
        assertTrue(CommandRouter.route("Can you help me find something?") is VoiceCommand.FindObject)
    }
    @Test fun generalConversationAndKnowledge() {
        assertEquals(VoiceCommand.HowAreYou, CommandRouter.route("How are you?"))
        assertEquals(VoiceCommand.Thanks, CommandRouter.route("Thank you"))
        assertEquals(VoiceCommand.Repeat, CommandRouter.route("What did you just say?"))
        assertEquals(VoiceCommand.Repeat, CommandRouter.route("I didn't understand that"))
        assertTrue(CommandRouter.route("What is artificial intelligence?") is VoiceCommand.UnsupportedGeneral)
    }
    @Test fun naturalExit() {
        assertEquals(VoiceCommand.Sleep, CommandRouter.route("Eyely sleep"))
        assertEquals(VoiceCommand.Sleep, CommandRouter.route("Goodbye"))
    }
    @Test fun unclearSpeechIsClarifyNotInvalidCommand() {
        val c = CommandRouter.route("banana hammock wobble")
        assertTrue(c is VoiceCommand.Clarify || c is VoiceCommand.Unknown)
    }
}
