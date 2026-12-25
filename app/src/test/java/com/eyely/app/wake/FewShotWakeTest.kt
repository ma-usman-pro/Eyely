package com.eyely.app.wake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class FewShotWakeTest {
    @Test fun logMelShapeIs149By64() {
        val out = LogMelFrontend.compute(FloatArray(LogMelFrontend.WINDOW_SAMPLES))
        assertEquals(149 * 64, out.size)
        assertTrue(out.all { it.isFinite() })
    }

    @Test fun logMelSilenceIsFiniteAndLow() {
        val out = LogMelFrontend.compute(FloatArray(LogMelFrontend.WINDOW_SAMPLES))
        // Epsilon floor matches desktop np.finfo(float).eps: ln(eps) about -36.04.
        assertTrue(out.all { it > -37f && it < -35f })
    }

    @Test fun logMelToneHasMoreEnergyThanSilence() {
        val tone = FloatArray(LogMelFrontend.WINDOW_SAMPLES) {
            (0.5 * sin(2 * PI * 1000 * it / 16000)).toFloat()
        }
        val toneOut = LogMelFrontend.compute(tone)
        val silenceOut = LogMelFrontend.compute(FloatArray(LogMelFrontend.WINDOW_SAMPLES))
        assertTrue(toneOut.max() > silenceOut.max() + 10f)
    }

    @Test fun ringBufferWrapsAndSnapshotsInOrder() {
        val ring = SampleRingBuffer(5)
        assertFalse(ring.isFull)
        ring.push(floatArrayOf(1f, 2f, 3f))
        assertFalse(ring.isFull)
        ring.push(floatArrayOf(4f, 5f, 6f, 7f))
        assertTrue(ring.isFull)
        assertTrue(ring.snapshot().contentEquals(floatArrayOf(3f, 4f, 5f, 6f, 7f)))
    }

    @Test fun confidenceOfIdenticalVectorsIsOne() {
        val v = floatArrayOf(1f, 2f, 3f)
        assertEquals(1f, FewShotScoring.confidence(v, v), 1e-6f)
    }

    @Test fun confidenceOfOppositeVectorsIsZero() {
        assertEquals(0f, FewShotScoring.confidence(floatArrayOf(1f, 0f), floatArrayOf(-1f, 0f)), 1e-6f)
    }

    @Test fun confidenceOfOrthogonalVectorsIsHalf() {
        assertEquals(0.5f, FewShotScoring.confidence(floatArrayOf(1f, 0f), floatArrayOf(0f, 1f)), 1e-6f)
    }

    @Test fun confidenceRejectsMismatchedDimensions() {
        assertEquals(0f, FewShotScoring.confidence(floatArrayOf(1f), floatArrayOf(1f, 2f)), 0f)
    }

    @Test fun parseReferenceAcceptsWhitespaceFloats() {
        val ref = FewShotScoring.parseReference("0.1\n-0.2 0.3\n")
        assertNotNull(ref)
        assertEquals(3, ref!!.size)
    }

    @Test fun parseReferenceRejectsGarbage() {
        assertNull(FewShotScoring.parseReference(""))
        assertNull(FewShotScoring.parseReference("0.1 nope"))
        assertNull(FewShotScoring.parseReference("NaN"))
    }

    @Test fun gateFiresOnceThenCooldownSuppresses() {
        val gate = WakeWordGate(threshold = 0.72f, cooldownMs = 2000L, requiredConsecutive = 1)
        assertTrue(gate.onScore(0.80f, 1000L))
        assertFalse(gate.onScore(0.85f, 1500L)) // inside cooldown
        assertFalse(gate.onScore(0.60f, 3500L)) // below threshold
        assertTrue(gate.onScore(0.75f, 4000L))
    }
}
