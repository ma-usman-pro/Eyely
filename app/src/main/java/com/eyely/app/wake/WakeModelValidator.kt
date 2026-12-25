package com.eyely.app.wake

// Pure compatibility logic, no Android or ONNX types, unit tested.
// Contract from openWakeWord architecture research, Stage 3.1:
// audio 16 kHz mono, 1280 sample chunks, mel input 1760 samples with 480 history,
// mel output frames of 32 bins, embedding input 1x76x32x1 output 96,
// classifier input 1x16x96 output 1x1 score.
data class TensorSpec(val name: String, val shape: LongArray, val type: String) {
    override fun equals(other: Any?): Boolean = other is TensorSpec && name == other.name && shape.contentEquals(other.shape) && type == other.type
    override fun hashCode(): Int = name.hashCode() * 31 + shape.contentHashCode()
}
data class WakeGateConfig(val threshold: Float = 0.5f, val requiredConsecutive: Int = 2, val cooldownMs: Long = 2000L) {
    fun sanitized(): WakeGateConfig = WakeGateConfig(
        threshold.coerceIn(0.05f, 0.99f),
        requiredConsecutive.coerceIn(1, 10),
        cooldownMs.coerceIn(0L, 30000L)
    )
}
object WakeModelValidator {
    val requiredFiles = listOf("melspectrogram.onnx", "embedding_model.onnx", "eyely.onnx")
    fun parseChecksums(text: String): Map<String, String> = text.lines().mapNotNull { line ->
        val p = line.trim().split(Regex("\\s+"))
        if (p.size >= 2 && p[1].length == 64 && p[1].all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) p[0] to p[1].lowercase() else null
    }.toMap()
    fun checksumProblems(expected: Map<String, String>, actual: Map<String, String>): List<String> {
        val out = mutableListOf<String>()
        for (f in requiredFiles) {
            val want = expected[f]; val got = actual[f]
            if (want == null) out.add("Missing checksum for $f")
            else if (got == null) out.add("Missing file $f")
            else if (want != got.lowercase()) out.add("Checksum mismatch for $f")
        }
        return out
    }
    private fun shapeOk(shape: LongArray, vararg allowed: LongArray): Boolean =
        allowed.any { a -> a.size == shape.size && a.indices.all { a[it] == -1L || shape[it] == -1L || a[it] == shape[it] } }
    // Returns list of incompatibilities. Empty means compatible.
    fun validate(melIn: List<TensorSpec>, melOut: List<TensorSpec>, embIn: List<TensorSpec>, embOut: List<TensorSpec>, clsIn: List<TensorSpec>, clsOut: List<TensorSpec>): List<String> {
        val problems = mutableListOf<String>()
        fun check(label: String, specs: List<TensorSpec>, vararg shapes: LongArray) {
            if (specs.size != 1) { problems.add("$label must have exactly one tensor"); return }
            val s = specs[0]
            if (s.name.isBlank()) problems.add("$label tensor name is blank")
            if (!s.type.contains("FLOAT", ignoreCase = true)) problems.add("$label tensor type ${s.type} is not float")
            if (!shapeOk(s.shape, *shapes)) problems.add("$label shape ${s.shape.joinToString("x")} is incompatible")
        }
        check("melspectrogram input", melIn, longArrayOf(1, -1), longArrayOf(-1))
        check("melspectrogram output", melOut, longArrayOf(1, 1, -1, 32), longArrayOf(1, -1, 32))
        check("embedding input", embIn, longArrayOf(1, 76, 32, 1), longArrayOf(-1, 76, 32, 1))
        check("embedding output", embOut, longArrayOf(1, 96), longArrayOf(-1, 96), longArrayOf(96))
        check("classifier input", clsIn, longArrayOf(1, 16, 96), longArrayOf(-1, 16, 96))
        check("classifier output", clsOut, longArrayOf(1, 1), longArrayOf(1), longArrayOf(-1, 1))
        return problems
    }
    // Mel transform required by openWakeWord embedding distribution.
    fun transformMel(value: Float): Float = value / 10f + 2f
    // Audio for mel model is int16 range float, not normalised -1..1.
    fun pcmToMelInput(samples: FloatArray): FloatArray = FloatArray(samples.size) { samples[it] * 32767f }
}
