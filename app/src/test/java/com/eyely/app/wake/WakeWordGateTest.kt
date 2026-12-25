package com.eyely.app.wake
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeWordGateTest {
    @Test fun firesAfterConsecutiveAboveThreshold() {
        val gate = WakeWordGate(threshold = 0.5f, cooldownMs = 2000, requiredConsecutive = 2)
        assertFalse(gate.onScore(0.9f, 0))
        assertTrue(gate.onScore(0.8f, 80))
    }
    @Test fun belowThresholdResets() {
        val gate = WakeWordGate()
        assertFalse(gate.onScore(0.9f, 0))
        assertFalse(gate.onScore(0.1f, 80))
        assertFalse(gate.onScore(0.9f, 160))
    }
    @Test fun cooldownBlocksRefire() {
        val gate = WakeWordGate()
        gate.onScore(0.9f, 0); assertTrue(gate.onScore(0.9f, 80))
        assertFalse(gate.onScore(0.9f, 500)); assertFalse(gate.onScore(0.9f, 600))
        assertFalse(gate.onScore(0.9f, 2200)); assertTrue(gate.onScore(0.9f, 2280))
    }
}
