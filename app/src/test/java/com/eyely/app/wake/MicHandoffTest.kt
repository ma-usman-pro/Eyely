package com.eyely.app.wake
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MicHandoffTest {
    @Test fun recognitionOnlyAfterConfirmedRelease() {
        val h = MicHandoff(); assertTrue(h.wakeStarted())
        assertFalse(h.mayStartRecognition())
        assertTrue(h.tryAcceptWake()); assertFalse(h.mayStartRecognition())
        assertTrue(h.confirmReleased()); assertTrue(h.mayStartRecognition())
    }
    @Test fun duplicateWakeRejected() {
        val h = MicHandoff(); h.wakeStarted()
        assertTrue(h.tryAcceptWake()); assertFalse(h.tryAcceptWake())
        h.confirmReleased(); assertFalse(h.tryAcceptWake())
    }
    @Test fun timeoutBlocksRecognition() {
        val h = MicHandoff(); h.wakeStarted(); h.tryAcceptWake()
        h.releaseFailedOrTimedOut()
        assertEquals(MicOwner.None, h.owner); assertFalse(h.mayStartRecognition())
        assertFalse(h.confirmReleased())
    }
    @Test fun repeatedCyclesAndSleep() {
        val h = MicHandoff()
        repeat(3) {
            assertTrue(h.wakeStarted()); assertTrue(h.tryAcceptWake())
            assertTrue(h.confirmReleased()); h.conversationEndedToSleep()
            assertEquals(MicOwner.None, h.owner)
        }
    }
    @Test fun stopDuringWake() {
        val h = MicHandoff(); h.wakeStarted(); h.stopped()
        assertFalse(h.tryAcceptWake()); assertFalse(h.mayStartRecognition())
    }
}
