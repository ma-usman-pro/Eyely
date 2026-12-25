package com.eyely.app.evidence

/** Where a piece of evidence came from. Preserved, never upgraded. */
enum class EvidenceSource { RF_DETR, OCR, COLOUR_SAMPLING, SESSION_MEMORY }

data class ObjectEvidence(
    val label: String,
    val confidence: Float,
    val xMin: Float, val yMin: Float, val xMax: Float, val yMax: Float,
    val colour: String? = null,
    val source: EvidenceSource = EvidenceSource.RF_DETR
) {
    /** Relative position only; box size is NOT physical distance. */
    val position: String get() {
        val cx = (xMin + xMax) / 2f; val cy = (yMin + yMax) / 2f
        val horiz = when { cx < 0.38f -> "left"; cx > 0.62f -> "right"; else -> "centre" }
        val vert = when { cy < 0.38f -> "upper"; cy > 0.62f -> "lower"; else -> "middle" }
        return "$vert $horiz"
    }
    val areaFraction: Float get() = (xMax - xMin).coerceAtLeast(0f) * (yMax - yMin).coerceAtLeast(0f)
}

data class TextEvidence(
    val text: String,
    val confidence: Float,
    val readingOrder: Int,
    val source: EvidenceSource = EvidenceSource.OCR
)

data class EvidencePacket(
    val objects: List<ObjectEvidence> = emptyList(),
    val texts: List<TextEvidence> = emptyList(),
    val capturedAtMs: Long,
    val source: EvidenceSource,
    val unavailable: List<String> = emptyList()
) {
    fun ageMs(nowMs: Long): Long = (nowMs - capturedAtMs).coerceAtLeast(0)
    fun isFresh(nowMs: Long, maxAgeMs: Long = FRESH_WINDOW_MS): Boolean = ageMs(nowMs) <= maxAgeMs
    val isEmpty: Boolean get() = objects.isEmpty() && texts.isEmpty()

    /** Conflicting = same label with very different positions, or duplicate text with differing content is impossible by construction. */
    fun conflicts(): List<String> {
        val out = mutableListOf<String>()
        objects.groupBy { it.label.lowercase() }.forEach { (label, group) ->
            if (group.size > 1 && group.maxOf { it.confidence } - group.minOf { it.confidence } > 0.5f) {
                out.add("Conflicting confidence for $label")
            }
        }
        return out
    }

    companion object { const val FRESH_WINDOW_MS = 30_000L }
}

/** Bounded conversation context: latest packet, last answer, OCR state, <=3 turns. */
data class ConversationContext(
    val lastPacket: EvidencePacket? = null,
    val lastAnswer: String? = null,
    val ocrSections: List<String> = emptyList(),
    val ocrSectionIndex: Int = 0,
    val turns: List<Pair<String, String>> = emptyList()
) {
    fun withTurn(question: String, answer: String): ConversationContext =
        copy(lastAnswer = answer, turns = (turns + (question to answer)).takeLast(MAX_TURNS))
    companion object { const val MAX_TURNS = 3 }
}

data class ReasonedAnswer(
    val text: String,
    val evidenceRefs: List<String> = emptyList(),
    val sufficientEvidence: Boolean,
    val needsFreshCapture: Boolean = false,
    val uncertainty: String? = null
)

/** Provider-independent reasoner. No LLM is integrated yet; see TemplateReasoner. */
interface Reasoner {
    fun answer(question: String, packet: EvidencePacket?, context: ConversationContext, nowMs: Long): ReasonedAnswer
}
