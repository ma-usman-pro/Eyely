package com.eyely.app.camera

/** Bounded fresh-frame retry policy. Pure logic, unit-tested. */
object FreshFramePolicy {
    const val MAX_ATTEMPTS = 2          // initial + one rebind retry
    const val ATTEMPT_TIMEOUT_MS = 4000L
    const val MAX_FRAME_AGE_MS = 1500L  // older than this is stale, never "fresh"

    fun isFresh(capturedAtMs: Long, nowMs: Long): Boolean =
        nowMs - capturedAtMs in 0..MAX_FRAME_AGE_MS

    /** After attempt [attempt] (1-based) times out: retry with rebind, or give up. */
    fun shouldRetry(attempt: Int): Boolean = attempt < MAX_ATTEMPTS
}
