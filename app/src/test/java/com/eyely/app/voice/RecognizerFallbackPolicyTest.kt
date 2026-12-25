package com.eyely.app.voice
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
class RecognizerFallbackPolicyTest {
    @Test fun languageErrorsFallbackOnce() {
        assertTrue(RecognizerFallbackPolicy.shouldFallback(12, true, false))
        assertTrue(RecognizerFallbackPolicy.shouldFallback(13, true, false))
        assertTrue(RecognizerFallbackPolicy.shouldFallback(5, true, false))
        assertFalse(RecognizerFallbackPolicy.shouldFallback(12, true, true))
        assertFalse(RecognizerFallbackPolicy.shouldFallback(12, false, false))
    }
    @Test fun otherErrorsDoNotFallback() {
        assertFalse(RecognizerFallbackPolicy.shouldFallback(7, true, false))
        assertFalse(RecognizerFallbackPolicy.shouldFallback(9, true, false))
    }
    @Test fun languageMessageIsHonest() {
        assertTrue(RecognitionRetryPolicy.describe(12).contains("language pack"))
        assertTrue(RecognitionRetryPolicy.describe(13).contains("language pack"))
    }
}
