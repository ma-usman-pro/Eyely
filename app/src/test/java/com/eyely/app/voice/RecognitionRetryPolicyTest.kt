package com.eyely.app.voice
import org.junit.Assert.*
import org.junit.Test
class RecognitionRetryPolicyTest {
    @Test fun retryDelaysThenExhausted() { val p=RecognitionRetryPolicy(3); assertEquals(800L,p.onError(7)); assertEquals(1600L,p.onError(7)); assertEquals(2400L,p.onError(6)); assertNull(p.onError(7)) }
    @Test fun nonRetryablePermission() { val p=RecognitionRetryPolicy(3); assertNull(p.onError(9)); assertTrue(RecognitionRetryPolicy.describe(9).contains("permission")) }
    @Test fun successResets() { val p=RecognitionRetryPolicy(3); p.onError(7); p.reset(); assertEquals(0,p.consecutiveErrors); assertEquals(800L,p.onError(7)) }
    @Test fun staleSessionRejected() { val p=RecognitionRetryPolicy(); val a=p.newSession(); val b=p.newSession(); assertFalse(p.isCurrent(a)); assertTrue(p.isCurrent(b)); p.invalidate(); assertFalse(p.isCurrent(b)) }
    @Test fun explicitMessages() { assertTrue(RecognitionRetryPolicy.describe(2).contains("connection")); assertTrue(RecognitionRetryPolicy.describe(3).contains("microphone")) }
}
