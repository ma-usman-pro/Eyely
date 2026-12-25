package com.eyely.app.voice

import com.eyely.app.camera.MobileDetection
import com.eyely.app.camera.PipelineCoordination
import com.eyely.app.camera.VisualAnswer
import org.junit.Assert.*
import org.junit.Test

class NaturalPipelineTest {
    @Test fun whatIsThisIsFreshVisual() {
        assertTrue(CommandRouter.route("What is this?") is VoiceCommand.VisualQuestion)
        assertTrue(CommandRouter.route("What's in front of me?") is VoiceCommand.VisualQuestion)
        assertTrue(CommandRouter.route("ye kya hai") is VoiceCommand.VisualQuestion)
        assertTrue(CommandRouter.route("Tell me what you noticed") is VoiceCommand.VisualQuestion)
    }
    @Test fun followUpsResolve() {
        assertTrue(CommandRouter.route("Can you tell me more?") is VoiceCommand.FollowUp)
        assertTrue(CommandRouter.route("What else can you see?") is VoiceCommand.FollowUp)
        assertTrue(CommandRouter.route("What is beside it?") is VoiceCommand.FollowUp)
        assertTrue(CommandRouter.route("What about the other one?") is VoiceCommand.FollowUp)
        assertTrue(CommandRouter.route("aur batao") is VoiceCommand.FollowUp)
    }
    @Test fun shortAndReadAndNearby() {
        assertTrue(CommandRouter.route("bottle?") is VoiceCommand.VisualQuestion)
        assertTrue(CommandRouter.route("Can you read this?") is VoiceCommand.ReadText)
        assertTrue(CommandRouter.route("Is there a bottle nearby?") is VoiceCommand.VisualQuestion)
        assertTrue(CommandRouter.route("What colour is it?") is VoiceCommand.ColourQuestion)
    }
    @Test fun sameObjectEarlierIsHistorical() {
        assertTrue(CommandRouter.route("Is that the same object I showed you earlier?") is VoiceCommand.HistoricalQuestion)
    }
    @Test fun besideAndOtherAnswersGrounded() {
        val dets = listOf(
            MobileDetection("bottle", 0.9f, 0.5f, 0.3f, 0.7f, 0.8f),
            MobileDetection("cup", 0.8f, 0.1f, 0.3f, 0.3f, 0.8f))
        assertTrue(VisualAnswer.followUp("what is beside it", dets).contains("cup"))
        assertTrue(VisualAnswer.followUp("what about the other one", dets).contains("cup"))
        assertTrue(VisualAnswer.followUp("what is beside it", dets.take(1)).contains("cannot tell"))
        assertTrue(VisualAnswer.followUp("tell me more", emptyList()).contains("do not have"))
    }
    @Test fun naturalWording() {
        val dets = listOf(MobileDetection("bottle", 0.9f, 0.4f, 0.3f, 0.6f, 0.8f))
        assertTrue(VisualAnswer.format("what is in front of me", dets).startsWith("I can see a bottle"))
    }
    @Test fun pipelineModes() {
        assertEquals(PipelineCoordination.Mode.DETECTION_ONLY,
            PipelineCoordination.mode("what is in front of me", 8, 3000, false, true))
        assertEquals(PipelineCoordination.Mode.PARALLEL,
            PipelineCoordination.mode("what does the sign say", 8, 3000, false, true))
        assertEquals(PipelineCoordination.Mode.SEQUENTIAL,
            PipelineCoordination.mode("what does the sign say", 2, 500, true, true))
        assertEquals(PipelineCoordination.Mode.DETECTION_ONLY,
            PipelineCoordination.mode("read the sign", 8, 3000, false, false))
    }
}
