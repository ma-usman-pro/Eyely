package com.eyely.app.wake
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
class WakeRearmGuardTest {
    @Test fun warmupSuppressesImmediateRefire() {
        val g = WakeRearmGuard(2500); g.onListeningStarted(10000)
        assertFalse(g.mayFire(10000)); assertFalse(g.mayFire(12499))
        assertTrue(g.mayFire(12500)); assertTrue(g.mayFire(20000))
    }
    @Test fun restartRearmsWarmup() {
        val g = WakeRearmGuard(2500); g.onListeningStarted(0)
        assertTrue(g.mayFire(5000))
        g.onListeningStarted(5000); assertFalse(g.mayFire(6000))
    }
}
