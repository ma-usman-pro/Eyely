package com.eyely.app.wake

// Suppresses wake scores during a short warmup after listening starts.
// Prevents the tail or echo of Eyely own TTS, which ends right before
// Sleeping restarts wake listening, from immediately retriggering wake.
class WakeRearmGuard(private val warmupMs: Long = DEFAULT_WARMUP_MS) {
    private var startedAtMs: Long = Long.MIN_VALUE / 2
    fun onListeningStarted(nowMs: Long) { startedAtMs = nowMs }
    fun mayFire(nowMs: Long): Boolean = nowMs - startedAtMs >= warmupMs
    companion object { const val DEFAULT_WARMUP_MS = 2500L }
}
