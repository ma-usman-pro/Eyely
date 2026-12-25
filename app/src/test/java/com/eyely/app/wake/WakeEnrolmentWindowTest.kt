package com.eyely.app.wake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeEnrolmentWindowTest {
    @Test fun windowIsAlwaysOnePointFiveSeconds() {
        assertEquals(24000, WakeReference.centroidWindow(FloatArray(0)).size)
        assertEquals(24000, WakeReference.centroidWindow(FloatArray(8000) { 0.1f }).size)
        assertEquals(24000, WakeReference.centroidWindow(FloatArray(48000) { 0.1f }).size)
    }

    @Test fun centroidCentresOnEnergy() {
        val samples = FloatArray(48000)
        for (i in 30000 until 34000) samples[i] = 0.5f
        val window = WakeReference.centroidWindow(samples)
        val peakIndex = window.indices.maxByOrNull { kotlin.math.abs(window[it]) } ?: -1
        // Energy centroid is near sample 32000, so the burst should sit
        // near the middle of the 24000-sample window.
        assertTrue(peakIndex in 9000..15000)
    }

    @Test fun shortRecordingIsZeroPadded() {
        val samples = FloatArray(4000) { 0.2f }
        val window = WakeReference.centroidWindow(samples)
        assertEquals(0.2f, window[0], 0.0001f)
        assertEquals(0f, window[23999], 0.0001f)
    }
}
