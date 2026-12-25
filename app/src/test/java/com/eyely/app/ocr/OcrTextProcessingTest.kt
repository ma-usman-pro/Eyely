package com.eyely.app.ocr

import com.eyely.app.voice.CommandRouter
import com.eyely.app.voice.VoiceCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrTextProcessingTest {
    private fun line(text: String, conf: Float, x: Float, y: Float) =
        OcrLine(text, conf, x, y, x + 0.3f, y + 0.08f)

    @Test fun readingOrderRowsLeftToRight() {
        val lines = listOf(
            line("second row", 0.9f, 0.1f, 0.5f),
            line("right", 0.9f, 0.6f, 0.1f),
            line("left", 0.9f, 0.1f, 0.1f)
        )
        assertEquals(listOf("left", "right", "second row"),
            OcrTextProcessing.readingOrder(lines).map { it.text })
    }

    @Test fun lowConfidenceAndDuplicatesRemoved() {
        val lines = listOf(
            line("Exit", 0.95f, 0.1f, 0.1f),
            line("exit", 0.9f, 0.1f, 0.2f),
            line("blurry guess", 0.3f, 0.1f, 0.3f),
            line("", 0.99f, 0.1f, 0.4f)
        )
        assertEquals(listOf("Exit"), OcrTextProcessing.clean(lines).map { it.text })
    }

    @Test fun emptyResultsStayEmpty() {
        assertTrue(OcrTextProcessing.clean(emptyList()).isEmpty())
        assertTrue(OcrTextProcessing.sections(emptyList()).isEmpty())
    }

    @Test fun longTextSectioned() {
        val lines = (1..20).map { line("Line number $it with some words", 0.9f, 0.1f, it * 0.04f) }
        val sections = OcrTextProcessing.sections(lines, maxChars = 120)
        assertTrue(sections.size > 1)
        assertTrue(sections.all { it.length <= 160 })
        assertTrue(sections.joinToString(" ").contains("Line number 20"))
    }

    @Test fun ctcDecodeWithBlanksRepeatsAndSpace() {
        val dict = listOf("a", "b", "c")
        // a a blank b space(4) c
        val (text, conf) = OcrTextProcessing.ctcDecode(
            intArrayOf(1, 1, 0, 2, 4, 3), floatArrayOf(0.9f, 0.8f, 0.7f, 0.95f, 0.9f, 0.85f), dict)
        assertEquals("ab c", text)
        assertTrue(conf > 0.8f)
    }

    @Test fun boxesFromProbMapFindsTextRegions() {
        val w = 100; val h = 60
        val prob = FloatArray(w * h)
        for (y in 10..20) for (x in 10..60) prob[y * w + x] = 0.9f
        for (y in 35..45) for (x in 10..40) prob[y * w + x] = 0.9f
        val boxes = OcrTextProcessing.boxesFromProbMap(prob, w, h)
        assertEquals(2, boxes.size)
    }

    @Test fun englishDictMatchesModelClasses() {
        assertEquals(95, OcrEngine.EN_DICT.size)
    }

    @Test fun readingCommandsRoute() {
        assertTrue(CommandRouter.route("Read this for me") is VoiceCommand.ReadText)
        assertTrue(CommandRouter.route("What does this sign say?") is VoiceCommand.ReadText)
        assertTrue(CommandRouter.route("Read everything you can see") is VoiceCommand.ReadText)
        assertEquals(VoiceCommand.ContinueReading, CommandRouter.route("Continue reading"))
        assertEquals(VoiceCommand.ContinueReading, CommandRouter.route("Read the next part"))
        assertEquals(VoiceCommand.Repeat, CommandRouter.route("Read it again"))
        assertEquals(VoiceCommand.StopSpeaking, CommandRouter.route("Stop reading"))
    }
}
