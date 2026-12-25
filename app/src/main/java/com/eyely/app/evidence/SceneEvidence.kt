package com.eyely.app.evidence

import java.util.UUID

enum class FreshnessStatus { CURRENT, HISTORICAL, INVALIDATED }

/** One visual observation: identity, timing, session, freshness. */
data class Observation(
    val id: String = UUID.randomUUID().toString(),
    val packet: EvidencePacket,
    val frameTimestampMs: Long,
    val captureTimestampMs: Long,
    val cameraSessionId: String,
    val status: FreshnessStatus = FreshnessStatus.CURRENT,
    val sceneFingerprint: Long? = null
)

/**
 * Separates current-scene evidence from historical conversation memory.
 * Historical evidence can answer "what did you see earlier?" but can NEVER
 * answer a new visual question. Scene change / session change invalidates
 * current-scene confidence immediately — no fixed time window alone.
 */
class SceneEvidenceManager {
    var current: Observation? = null
        private set
    var historical: Observation? = null
        private set
    private var sessionId: String = UUID.randomUUID().toString()
    // Generation token: invalidation/newer requests supersede in-flight work,
    // so a late async result can never overwrite or resurrect evidence.
    private var generation: Long = 0

    /** Token for a new visual request; only the latest generation may record. */
    @Synchronized fun beginRequest(): Long = ++generation

    @Synchronized fun isCurrentGeneration(token: Long): Boolean = token == generation

    fun cameraSessionId(): String = sessionId

    /** New camera session (bind/rebind/switch/resume): old current evidence invalid. */
    fun onCameraSessionChanged() {
        sessionId = UUID.randomUUID().toString()
        invalidateCurrent()
    }

    /** Significant scene change detected: current downgraded to historical. */
    fun onSceneChanged() = invalidateCurrent()

    @Synchronized
    private fun invalidateCurrent() {
        generation++ // any in-flight result is now outdated
        current?.let { historical = it.copy(status = FreshnessStatus.HISTORICAL) }
        current = null
    }

    /**
     * Replace current-scene evidence only after successful fresh analysis.
     * If [token] is supplied and no longer the current generation (newer
     * request, pause/stop/session change, failure invalidation), the result
     * is outdated: it is NOT recorded and null is returned.
     */
    @Synchronized
    fun recordFresh(packet: EvidencePacket, frameTimestampMs: Long, fingerprint: Long? = null, token: Long? = null): Observation? {
        if (token != null && token != generation) return null
        current?.let { historical = it.copy(status = FreshnessStatus.HISTORICAL) }
        val obs = Observation(
            packet = packet, frameTimestampMs = frameTimestampMs,
            captureTimestampMs = packet.capturedAtMs, cameraSessionId = sessionId,
            sceneFingerprint = fingerprint
        )
        current = obs
        return obs
    }

    /** Failed inference/capture: current is cleared, never silently reused. */
    fun onCaptureFailed() = invalidateCurrent()

    fun currentForNewQuestion(): Observation? =
        current?.takeIf { it.status == FreshnessStatus.CURRENT && it.cameraSessionId == sessionId }

    fun historicalForReference(): Observation? = historical ?: current?.copy(status = FreshnessStatus.HISTORICAL)

    enum class FollowUpTrust { TRUSTED_CURRENT, UNCERTAIN, NONE }

    /**
     * Without continuous scene monitoring, a current observation older than
     * [TRUST_WINDOW_MS] may no longer match what the camera sees (phone may
     * have moved). Follow-ups must then disclose uncertainty / offer a fresh
     * look instead of confidently reusing it. No scene change is claimed.
     */
    fun followUpTrust(nowMs: Long): FollowUpTrust {
        val obs = currentForNewQuestion() ?: return FollowUpTrust.NONE
        return if (nowMs - obs.frameTimestampMs <= TRUST_WINDOW_MS) FollowUpTrust.TRUSTED_CURRENT
        else FollowUpTrust.UNCERTAIN
    }

    companion object { const val TRUST_WINDOW_MS = 10_000L }
}

/** Lightweight scene-change detection from frame luminance fingerprints. */
object SceneChangeDetector {
    /** 64-bit average-hash style fingerprint from a small luminance grid. */
    fun fingerprint(luminance: IntArray): Long {
        if (luminance.isEmpty()) return 0L
        val avg = luminance.average()
        var hash = 0L
        for (i in 0 until minOf(64, luminance.size)) {
            if (luminance[i] > avg) hash = hash or (1L shl i)
        }
        return hash
    }

    fun hammingDistance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

    /** >18 of 64 bits different ≈ scene changed (tune from device data). */
    fun isSceneChanged(previous: Long?, current: Long, threshold: Int = 18): Boolean =
        previous != null && hammingDistance(previous, current) > threshold
}
