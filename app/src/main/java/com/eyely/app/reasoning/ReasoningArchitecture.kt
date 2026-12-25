package com.eyely.app.reasoning

import com.eyely.app.evidence.ConversationContext
import com.eyely.app.evidence.EvidencePacket
import com.eyely.app.evidence.GroundingValidator
import com.eyely.app.evidence.ReasonedAnswer
import com.eyely.app.evidence.Reasoner
import com.eyely.app.evidence.TemplateReasoner

/** Capability snapshot — decisions use capabilities, never device names. */
data class DeviceCapability(
    val totalRamMb: Long,
    val availableRamMb: Long,
    val cpuCores: Int,
    val abis: List<String>,
    val freeStorageMb: Long,
    val androidSdk: Int,
    val isLowRamDevice: Boolean = false
) {
    val is64BitArm: Boolean get() = abis.any { it == "arm64-v8a" }
}

enum class DeviceTier { LOW, MID, HIGH }

/**
 * Tier thresholds are provisional engineering estimates from published
 * on-device LLM data (0.6B Q4 ≈0.38 GB weights, ~1–2 GB peak; 1B ≈0.77 GB;
 * 1.7B ≈1.03 GB) and MUST be recalibrated by the Stage 3.0 benchmark plan
 * on real low/mid/high devices before any model ships.
 */
object CapabilityClassifier {
    fun tier(c: DeviceCapability): DeviceTier = when {
        c.isLowRamDevice || !c.is64BitArm || c.totalRamMb < 3_072 || c.availableRamMb < 900 -> DeviceTier.LOW
        c.totalRamMb >= 7_168 && c.availableRamMb >= 2_400 && c.cpuCores >= 8 -> DeviceTier.HIGH
        c.totalRamMb >= 4_096 && c.availableRamMb >= 1_400 -> DeviceTier.MID
        else -> DeviceTier.LOW
    }
}

data class LlmCandidate(
    val id: String,
    val displayName: String,
    val runtime: String,               // "llama.cpp" | "LiteRT-LM"
    val downloadMb: Long,
    val peakRamMb: Long,               // estimate until benchmarked
    val minTier: DeviceTier,
    val licence: String,
    val multilingualNote: String
)

object LlmCatalog {
    // Candidates only — no model is downloaded or installed in Stage 3.0.
    val candidates = listOf(
        LlmCandidate("qwen3-0.6b-q4", "Qwen3 0.6B Q4_K_M", "llama.cpp", 380, 1_600, DeviceTier.MID,
            "Apache-2.0", "Multilingual; Roman Urdu weak"),
        LlmCandidate("gemma3-1b-q4", "Gemma 3 1B Q4", "LiteRT-LM/llama.cpp", 770, 2_200, DeviceTier.MID,
            "Gemma Terms of Use", "Strong English; Urdu limited"),
        LlmCandidate("llama3.2-1b-q4", "Llama 3.2 1B Q4", "llama.cpp", 770, 2_200, DeviceTier.MID,
            "Llama 3.2 Community Licence", "English-first"),
        LlmCandidate("qwen3-1.7b-q4", "Qwen3 1.7B Q4", "llama.cpp", 1_030, 2_800, DeviceTier.HIGH,
            "Apache-2.0", "Better multilingual reasoning")
    )

    /** Smallest compatible candidate for the device, or null → templates only. */
    fun select(c: DeviceCapability): LlmCandidate? {
        val tier = CapabilityClassifier.tier(c)
        if (tier == DeviceTier.LOW) return null
        return candidates
            .filter { it.minTier.ordinal <= tier.ordinal }
            .filter { it.peakRamMb <= c.availableRamMb }
            .filter { it.downloadMb + 200 <= c.freeStorageMb }
            .minByOrNull { it.downloadMb }
    }
}

/** A future LLM provider. Stage 3.0 ships none; tests use fakes. */
interface LlmProvider {
    val id: String
    fun isAvailable(): Boolean
    /** Blocking generation; pipeline enforces timeout. Must answer from evidence only. */
    fun generate(prompt: String): String
}

object EvidencePrompt {
    fun build(question: String, packet: EvidencePacket?, context: ConversationContext): String {
        val objects = packet?.objects?.joinToString("; ") {
            "${it.label} confidence=${"%.2f".format(it.confidence)} position=${it.position}" +
                (it.colour?.let { c -> " colour=$c" } ?: "")
        } ?: "none"
        val texts = packet?.texts?.sortedBy { it.readingOrder }
            ?.joinToString("; ") { "\"${it.text}\" confidence=${"%.2f".format(it.confidence)}" } ?: "none"
        val history = context.turns.joinToString("\n") { "User: ${it.first}\nEyely: ${it.second}" }
        return """
            You are Eyely, a voice assistant for blind users. Answer ONLY from the evidence below.
            If evidence is insufficient, say you cannot tell. Never invent objects, text, colours or distances.
            Keep the answer short and spoken-friendly.
            Evidence objects: $objects
            Evidence text: $texts
            Recent conversation:
            $history
            Question: $question
            Answer:
        """.trimIndent()
    }
}

/**
 * Provider-independent pipeline: evidence → provider (optional) →
 * GroundingValidator → TemplateReasoner fallback on absence, timeout,
 * failure or grounding violation. The LLM can never override evidence.
 */
class ReasoningPipeline(
    private val provider: LlmProvider? = null,
    private val fallback: Reasoner = TemplateReasoner(),
    private val timeoutMs: Long = 6_000,
    private val executor: (Runnable) -> Unit = { r -> Thread(r).apply { isDaemon = true }.start() }
) : Reasoner {
    override fun answer(question: String, packet: EvidencePacket?, context: ConversationContext, nowMs: Long): ReasonedAnswer {
        val template = fallback.answer(question, packet, context, nowMs)
        val p = provider ?: return template
        if (!template.sufficientEvidence) return template // abstention is authoritative
        if (!p.isAvailable()) return template
        val result = arrayOfNulls<String>(1)
        val error = arrayOfNulls<Throwable>(1)
        val latch = java.util.concurrent.CountDownLatch(1)
        executor(Runnable {
            try { result[0] = p.generate(EvidencePrompt.build(question, packet, context)) }
            catch (t: Throwable) { error[0] = t }
            finally { latch.countDown() }
        })
        val finished = latch.await(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS)
        val text = result[0]?.trim()
        if (!finished || error[0] != null || text.isNullOrBlank()) return template
        val verdict = GroundingValidator.validate(text, packet)
        if (!verdict.ok) return template
        return ReasonedAnswer(text, template.evidenceRefs, sufficientEvidence = true)
    }
}
