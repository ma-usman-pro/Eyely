package com.eyely.app.wake
import org.junit.Assert.*
import org.junit.Test
class WakeModelValidatorTest {
    private fun spec(shape: LongArray, type: String = "FLOAT") = TensorSpec("input", shape, type)
    @Test fun compatibleShapesPass() {
        val p = WakeModelValidator.validate(
            listOf(spec(longArrayOf(1, -1))), listOf(spec(longArrayOf(1, 1, -1, 32))),
            listOf(spec(longArrayOf(1, 76, 32, 1))), listOf(spec(longArrayOf(1, 96))),
            listOf(spec(longArrayOf(1, 16, 96))), listOf(spec(longArrayOf(1, 1))))
        assertTrue(p.isEmpty())
    }
    @Test fun wrongClassifierShapeRejected() {
        val p = WakeModelValidator.validate(
            listOf(spec(longArrayOf(1, -1))), listOf(spec(longArrayOf(1, 1, 8, 32))),
            listOf(spec(longArrayOf(1, 76, 32, 1))), listOf(spec(longArrayOf(1, 96))),
            listOf(spec(longArrayOf(1, 8, 96))), listOf(spec(longArrayOf(1, 1))))
        assertTrue(p.any { it.contains("classifier input") })
    }
    @Test fun nonFloatRejected() {
        val p = WakeModelValidator.validate(
            listOf(spec(longArrayOf(1, -1), "INT64")), listOf(spec(longArrayOf(1, 1, 8, 32))),
            listOf(spec(longArrayOf(1, 76, 32, 1))), listOf(spec(longArrayOf(1, 96))),
            listOf(spec(longArrayOf(1, 16, 96))), listOf(spec(longArrayOf(1, 1))))
        assertTrue(p.isNotEmpty())
    }
    @Test fun checksumMissingAndMismatch() {
        val hex = "a".repeat(64)
        val expected = WakeModelValidator.parseChecksums("melspectrogram.onnx $hex\nbad line\neyely.onnx xyz")
        assertEquals(1, expected.size)
        val problems = WakeModelValidator.checksumProblems(expected, mapOf("melspectrogram.onnx" to "b".repeat(64)))
        assertTrue(problems.any { it.contains("mismatch") })
        assertTrue(problems.any { it.contains("Missing checksum") })
    }
    @Test fun melTransformAndScale() {
        assertEquals(2f, WakeModelValidator.transformMel(0f), 0.001f)
        assertEquals(32767f, WakeModelValidator.pcmToMelInput(floatArrayOf(1f))[0], 0.1f)
    }
    @Test fun gateConfigSanitized() {
        val c = WakeGateConfig(2f, 99, 999999).sanitized()
        assertEquals(0.99f, c.threshold, 0.001f); assertEquals(10, c.requiredConsecutive)
    }
    @Test fun duplicateActivationBlockedByCooldown() {
        val gate = WakeWordGate(0.5f, 2000, 1)
        assertTrue(gate.onScore(0.9f, 0)); assertFalse(gate.onScore(0.9f, 100)); assertFalse(gate.onScore(0.9f, 1000))
    }
}
