package com.eyely.app.wake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import kotlin.math.abs

class WakeReferenceTest {
    private fun unit(index: Int): FloatArray =
        FloatArray(FewShotWakeDetector.EMBEDDING_DIM) { if (it == index) 1f else 0f }

    @Test fun validationRejectsWrongDimensionZeroAndUnnormalised() {
        assertNotNull(WakeReference.validationProblem(FloatArray(10)))
        assertNotNull(WakeReference.validationProblem(FloatArray(FewShotWakeDetector.EMBEDDING_DIM)))
        assertNotNull(WakeReference.validationProblem(FloatArray(FewShotWakeDetector.EMBEDDING_DIM) { 1f }))
        assertNull(WakeReference.validationProblem(unit(0)))
    }

    @Test fun validationRejectsNonFinite() {
        val values = unit(0); values[1] = Float.NaN
        assertNotNull(WakeReference.validationProblem(values))
        val infinite = unit(0); infinite[1] = Float.POSITIVE_INFINITY
        assertNotNull(WakeReference.validationProblem(infinite))
    }

    @Test fun buildReferenceAveragesAndRenormalises() {
        val reference = WakeReference.buildReference(listOf(unit(0), unit(0), unit(1))).getOrThrow()
        assertEquals(FewShotWakeDetector.EMBEDDING_DIM, reference.size)
        assertTrue(abs(WakeReference.norm(reference) - 1.0) < 0.001)
        assertTrue(reference[0] > reference[1])
        assertNull(WakeReference.validationProblem(reference))
    }

    @Test fun buildReferenceRejectsEmptyAndZeroEmbeddings() {
        assertTrue(WakeReference.buildReference(emptyList()).isFailure)
        assertTrue(
            WakeReference.buildReference(listOf(FloatArray(FewShotWakeDetector.EMBEDDING_DIM))).isFailure
        )
    }

    @Test fun serializeRoundTripsThroughValidation() {
        val reference = WakeReference.buildReference(listOf(unit(0), unit(1))).getOrThrow()
        val parsed = WakeReference.parseAndValidate(WakeReference.serialize(reference)).getOrThrow()
        assertEquals(reference.size, parsed.size)
        for (i in reference.indices) assertEquals(reference[i], parsed[i], 0.000001f)
    }

    @Test fun writeAtomicallyPreservesExistingOnInvalid() {
        val dir = Files.createTempDirectory("eyely-reference").toFile()
        val target = File(dir, FewShotWakeDetector.REFERENCE_NAME)
        assertTrue(WakeReference.writeAtomically(target, unit(0)).isSuccess)
        val before = target.readText()
        assertTrue(WakeReference.writeAtomically(target, FloatArray(10)).isFailure)
        assertEquals(before, target.readText())
        assertTrue(WakeReference.writeAtomically(target, unit(1)).isSuccess)
        assertTrue(target.readText() != before)
    }

    @Test fun qualityRejectsSilenceAndClipping() {
        assertEquals(WakeReference.SampleQuality.Empty, WakeReference.quality(FloatArray(0)))
        assertEquals(WakeReference.SampleQuality.TooQuiet, WakeReference.quality(FloatArray(16000)))
        assertEquals(
            WakeReference.SampleQuality.Clipped,
            WakeReference.quality(FloatArray(16000) { 1f })
        )
        assertEquals(
            WakeReference.SampleQuality.Accepted,
            WakeReference.quality(FloatArray(16000) { if (it % 2 == 0) 0.2f else -0.2f })
        )
    }
}
