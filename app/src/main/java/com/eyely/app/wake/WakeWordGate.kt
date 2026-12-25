package com.eyely.app.wake

// Pure threshold and cooldown logic. No Android dependencies, unit tested.
class WakeWordGate(
    val threshold: Float = 0.5f,
    val cooldownMs: Long = 2000L,
    val requiredConsecutive: Int = 2
) {
    private var consecutive = 0
    private var lastFiredAtMs: Long = Long.MIN_VALUE / 2

    // Returns true exactly once per detection, then enforces cooldown.
    fun onScore(score: Float, nowMs: Long): Boolean {
        if (nowMs - lastFiredAtMs < cooldownMs) { consecutive = 0; return false }
        if (score >= threshold) {
            consecutive++
            if (consecutive >= requiredConsecutive) {
                consecutive = 0
                lastFiredAtMs = nowMs
                return true
            }
        } else {
            consecutive = 0
        }
        return false
    }
    fun reset() { consecutive = 0 }
}
