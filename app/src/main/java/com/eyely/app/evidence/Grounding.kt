package com.eyely.app.evidence

/**
 * Deterministic grounding validation. A future LLM's answer must pass this
 * before it is spoken; on any violation the caller falls back to templates.
 */
object GroundingValidator {
    // COCO-ish labels Eyely can ever claim; anything else in an answer is unsupported.
    val KNOWN_LABELS = setOf(
        "person","bicycle","car","motorcycle","airplane","bus","train","truck","boat",
        "traffic light","fire hydrant","stop sign","parking meter","bench","bird","cat",
        "dog","horse","sheep","cow","elephant","bear","zebra","giraffe","backpack",
        "umbrella","handbag","tie","suitcase","frisbee","skis","snowboard","sports ball",
        "kite","baseball bat","baseball glove","skateboard","surfboard","tennis racket",
        "bottle","wine glass","cup","fork","knife","spoon","bowl","banana","apple",
        "sandwich","orange","broccoli","carrot","hot dog","pizza","donut","cake","chair",
        "couch","potted plant","bed","dining table","toilet","tv","laptop","mouse",
        "remote","keyboard","cell phone","microwave","oven","toaster","sink",
        "refrigerator","book","clock","vase","scissors","teddy bear","hair drier","toothbrush"
    )

    data class Verdict(val ok: Boolean, val violations: List<String>)

    fun validate(answerText: String, packet: EvidencePacket?): Verdict {
        val violations = mutableListOf<String>()
        val lower = answerText.lowercase()
        val present = packet?.objects?.map { it.label.lowercase() }?.toSet() ?: emptySet()
        for (label in KNOWN_LABELS) {
            if (label !in present && Regex("""\b${Regex.escape(label)}s?\b""").containsMatchIn(lower)) {
                // Negations ("I don't see a bottle") are honest, not claims.
                val idx = lower.indexOf(label)
                val before = lower.substring(maxOf(0, idx - 40), idx)
                if (!before.contains("no ") && !before.contains("not ") && !before.contains("n't") &&
                    !before.contains("cannot") && !before.contains("can't")) {
                    violations.add("Unsupported object claim: $label")
                }
            }
        }
        // Quoted text must exist verbatim in OCR evidence.
        val ocrText = packet?.texts?.joinToString(" ") { it.text }?.lowercase() ?: ""
        Regex(""""([^"]{2,})"""").findAll(answerText).forEach { m ->
            if (!ocrText.contains(m.groupValues[1].lowercase())) {
                violations.add("Unsupported quoted text: ${m.groupValues[1]}")
            }
        }
        // Exact distance claims from box size are forbidden.
        if (Regex("""\b\d+(\.\d+)?\s*(metres|meters|feet|ft|cm|centimetres|centimeters)\b""").containsMatchIn(lower)) {
            violations.add("Exact distance claim not supported by evidence")
        }
        return Verdict(violations.isEmpty(), violations)
    }
}

/** Safe default reasoner: evidence-bound templates, abstains when insufficient. */
class TemplateReasoner : Reasoner {
    override fun answer(question: String, packet: EvidencePacket?, context: ConversationContext, nowMs: Long): ReasonedAnswer {
        if (packet == null || packet.isEmpty) {
            return ReasonedAnswer(
                text = "I don't have enough visual evidence to answer that.",
                sufficientEvidence = false, needsFreshCapture = true,
                uncertainty = "No evidence packet available."
            )
        }
        if (!packet.isFresh(nowMs)) {
            return ReasonedAnswer(
                text = "My last view is too old to answer reliably. Let me look again.",
                sufficientEvidence = false, needsFreshCapture = true,
                uncertainty = "Evidence is stale (${packet.ageMs(nowMs)} ms old)."
            )
        }
        val parts = mutableListOf<String>()
        val refs = mutableListOf<String>()
        if (packet.objects.isNotEmpty()) {
            val summary = packet.objects.sortedByDescending { it.confidence }
                .joinToString(", ") { "${it.label} (${it.position})" }
            parts.add("I can see: $summary.")
            refs.addAll(packet.objects.map { "object:${it.label}@${it.confidence}" })
        }
        if (packet.texts.isNotEmpty()) {
            val text = packet.texts.sortedBy { it.readingOrder }.joinToString(". ") { it.text }
            parts.add("The text reads: \"$text\"")
            refs.addAll(packet.texts.map { "ocr:${it.readingOrder}@${it.confidence}" })
        }
        packet.conflicts().forEach { parts.add("Note: $it, so I am less certain.") }
        packet.unavailable.forEach { parts.add("$it is not available.") }
        return ReasonedAnswer(parts.joinToString(" "), refs, sufficientEvidence = true)
    }
}
