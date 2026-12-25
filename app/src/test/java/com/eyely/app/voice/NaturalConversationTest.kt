package com.eyely.app.voice

import com.eyely.app.camera.ColourNaming
import com.eyely.app.camera.MobileDetection
import com.eyely.app.camera.VisualAnswer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NaturalConversationTest {
    @Test fun variedVisualPhrasingsRouteToVision() {
        listOf(
            "What am I looking at?",
            "Can you tell me what's in front of me?",
            "Describe my surroundings",
            "What can you see?",
            "Tell me what's around me",
            "Is there anything nearby?"
        ).forEach { assertTrue(it, CommandRouter.route(it) is VoiceCommand.VisualQuestion) }
    }

    @Test fun objectFindingRoutesToVision() {
        listOf(
            "Where is my water bottle?",
            "Can you find my watch?",
            "Have you seen my keys?",
            "Is my bag somewhere nearby?",
            "Is this a bottle or a glass?"
        ).forEach { assertTrue(it, CommandRouter.route(it) is VoiceCommand.VisualQuestion) }
    }

    @Test fun textReadingRoutesToReadText() {
        listOf("Read this for me", "What does that sign say?", "Can you read the writing?", "Tell me what's written here")
            .forEach { assertTrue(it, CommandRouter.route(it) is VoiceCommand.ReadText) }
    }

    @Test fun colourQuestionsRouteToColour() {
        assertTrue(CommandRouter.route("What colour is this?") is VoiceCommand.ColourQuestion)
        assertTrue(CommandRouter.route("What colour is it?") is VoiceCommand.ColourQuestion)
    }

    @Test fun followUpsRouteToFollowUp() {
        listOf("What about the one on the left?", "Is it closer to me?", "Tell me more about it")
            .forEach { assertTrue(it, CommandRouter.route(it) is VoiceCommand.FollowUp) }
        assertEquals(VoiceCommand.Repeat, CommandRouter.route("Can you repeat that?"))
    }

    @Test fun greetingsAndThanksAreConversational() {
        assertEquals(VoiceCommand.Greeting, CommandRouter.route("Hello, Eyely"))
        assertEquals(VoiceCommand.Thanks, CommandRouter.route("Thank you"))
        assertEquals(VoiceCommand.Help, CommandRouter.route("What can you help me with?"))
        assertEquals(VoiceCommand.Sleep, CommandRouter.route("Go to sleep"))
    }

    @Test fun unsupportedGeneralKnowledgeIsHonest() {
        assertTrue(CommandRouter.route("Who wrote Hamlet?") is VoiceCommand.UnsupportedGeneral)
        assertTrue(CommandRouter.route("What is the capital of France?") is VoiceCommand.UnsupportedGeneral)
    }

    @Test fun unclearSpeechAsksClarificationNotCamera() {
        assertTrue(CommandRouter.route("Banana banana") is VoiceCommand.Clarify)
    }

    @Test fun romanUrduStillRoutes() {
        assertTrue(CommandRouter.route("mere samne kya hai") is VoiceCommand.VisualQuestion)
        assertTrue(CommandRouter.route("shukriya") is VoiceCommand.Thanks)
    }

    @Test fun existingVisualRegression() {
        assertTrue(CommandRouter.route("What is in front of me?") is VoiceCommand.VisualQuestion)
        assertTrue(CommandRouter.route("Eyely, what is in front of me?") is VoiceCommand.VisualQuestion)
    }

    private fun det(label: String, score: Float, x0: Float, y0: Float, x1: Float, y1: Float) =
        MobileDetection(label, score, x0, y0, x1, y1, 0L, "test")

    @Test fun followUpAnswersFromContext() {
        val detections = listOf(
            det("bottle", 0.9f, 0.05f, 0.4f, 0.2f, 0.7f),
            det("table", 0.8f, 0.3f, 0.5f, 0.9f, 0.95f)
        )
        assertTrue(VisualAnswer.followUp("What about the one on the left?", detections).contains("bottle"))
        assertTrue(VisualAnswer.followUp("Where is the bottle?", detections).contains("left"))
        assertTrue(VisualAnswer.followUp("Is it closer to me?", detections).contains("table"))
        assertTrue(VisualAnswer.followUp("Tell me more about it", emptyList()).contains("recent view"))
    }

    @Test fun colourNaming() {
        assertEquals("red", ColourNaming.nameFor(230, 30, 30))
        assertEquals("blue", ColourNaming.nameFor(30, 60, 220))
        assertEquals("white", ColourNaming.nameFor(250, 250, 250))
        assertEquals("black", ColourNaming.nameFor(5, 5, 5))
    }
}
