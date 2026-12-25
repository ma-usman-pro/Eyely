package com.eyely.app.camera
import org.junit.Assert.assertTrue
import org.junit.Test
class VisualAnswerTest {
    private fun det(label: String, cx: Float) = MobileDetection(label, 0.9f, cx - 0.1f, 0.4f, cx + 0.1f, 0.6f, 1L, "ev_test")
    @Test fun generalAnswerUsesImageRelativePosition() {
        val answer = VisualAnswer.format("What is in front of me?", listOf(det("chair", 0.2f)))
        assertTrue(answer.contains("chair")); assertTrue(answer.contains("left side of the image"))
    }
    @Test fun targetFoundAndMissing() {
        assertTrue(VisualAnswer.format("Where is my bottle?", listOf(det("bottle", 0.5f))).contains("centre"))
        assertTrue(VisualAnswer.format("Where is my bottle?", emptyList()).contains("did not detect"))
    }
    @Test fun unsupportedTargetAbstains() {
        assertTrue(VisualAnswer.format("Where is my watch?", listOf(det("chair", 0.5f))).contains("cannot reliably recognise"))
    }
    @Test fun emptyAbstains() {
        assertTrue(VisualAnswer.format("What can you see?", emptyList()).contains("did not detect"))
    }
}
