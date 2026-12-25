package com.eyely.app.camera

data class FrameMetadata(val timestampMs: Long, val width: Int, val height: Int, val rotationDegrees: Int)
data class DetectionEvidence(val label: String, val evidenceId: String, val imageRelativePosition: String)
interface FrameAnalyzer { suspend fun analyze(frame: FrameMetadata): List<DetectionEvidence> }
class LatestFrameGate(private val minIntervalMs: Long = 500) {
 private var lastAcceptedMs: Long = 0
 @Synchronized fun accept(nowMs: Long): Boolean {
  if (nowMs - lastAcceptedMs < minIntervalMs) return false
  lastAcceptedMs = nowMs
  return true
 }
}
class AnnouncementDeduplicator {
 private var lastKey: String? = null
 @Synchronized fun shouldAnnounce(evidence: List<DetectionEvidence>): Boolean {
  val key = evidence.map { it.label + ":" + it.imageRelativePosition }.sorted().joinToString("|")
  if (key == lastKey) return false
  lastKey = key
  return key.isNotEmpty()
 }
}
