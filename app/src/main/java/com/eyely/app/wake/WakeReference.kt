package com.eyely.app.wake

import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// Pure enrolment and reference logic, matching tools/wakeword/make_reference.py:
// centre a 1.5 s window on the energy centroid, embed with the existing
// log-mel frontend and model, L2-normalise each embedding, average, then
// renormalise. No Android dependencies, unit tested.
object WakeReference {
    const val REQUIRED_SAMPLES = 12
    const val WINDOW_SAMPLES = LogMelFrontend.WINDOW_SAMPLES

    enum class SampleQuality { Accepted, TooQuiet, Clipped, Empty }

    fun quality(samples: FloatArray): SampleQuality {
        if (samples.isEmpty()) return SampleQuality.Empty
        var peak = 0f
        var clipped = 0
        var energy = 0.0
        for (sample in samples) {
            val magnitude = abs(sample)
            if (magnitude > peak) peak = magnitude
            if (magnitude >= 0.999f) clipped++
            energy += sample.toDouble() * sample
        }
        val rms = sqrt(energy / samples.size)
        if (peak < 0.03f || rms < 0.005) return SampleQuality.TooQuiet
        if (clipped > samples.size / 100) return SampleQuality.Clipped
        return SampleQuality.Accepted
    }

    fun qualityMessage(quality: SampleQuality): String = when (quality) {
        SampleQuality.Accepted -> "Sample accepted."
        SampleQuality.TooQuiet -> "That was too quiet. Please say Eyely a little louder."
        SampleQuality.Clipped -> "That was too loud and clipped. Please say Eyely a little softer or further away."
        SampleQuality.Empty -> "I did not hear anything. Please say Eyely again."
    }

    // Deterministic energy-centroid centring, identical to make_reference.py.
    fun centroidWindow(samples: FloatArray): FloatArray {
        val out = FloatArray(WINDOW_SAMPLES)
        if (samples.isEmpty()) return out
        var totalEnergy = 0.0
        var weightedIndex = 0.0
        for (i in samples.indices) {
            val energy = samples[i].toDouble() * samples[i]
            totalEnergy += energy
            weightedIndex += i * energy
        }
        val centroid = if (totalEnergy > 0.0) (weightedIndex / totalEnergy).toInt() else samples.size / 2
        val start = min(max(centroid - WINDOW_SAMPLES / 2, 0), max(samples.size - WINDOW_SAMPLES, 0))
        val count = min(WINDOW_SAMPLES, samples.size - start)
        if (count > 0) samples.copyInto(out, 0, start, start + count)
        return out
    }

    fun norm(values: FloatArray): Double {
        var sum = 0.0
        for (value in values) sum += value.toDouble() * value
        return sqrt(sum)
    }

    // Returns a human-readable problem, or null when the reference is valid.
    fun validationProblem(values: FloatArray): String? {
        if (values.size != FewShotWakeDetector.EMBEDDING_DIM) {
            return "Voice reference has ${values.size} values, expected ${FewShotWakeDetector.EMBEDDING_DIM}."
        }
        if (values.any { it.isNaN() || it.isInfinite() }) {
            return "Voice reference contains non-finite values."
        }
        val length = norm(values)
        if (length == 0.0 || length.isNaN() || length.isInfinite()) {
            return "Voice reference is empty or invalid."
        }
        if (length < 0.99 || length > 1.01) {
            return "Voice reference is not normalised."
        }
        return null
    }

    fun parseAndValidate(text: String): Result<FloatArray> {
        val parsed = FewShotScoring.parseReference(text)
            ?: return Result.failure(IllegalArgumentException("Voice reference file is unreadable."))
        val problem = validationProblem(parsed)
        return if (problem == null) Result.success(parsed)
        else Result.failure(IllegalArgumentException(problem))
    }

    fun buildReference(embeddings: List<FloatArray>): Result<FloatArray> {
        if (embeddings.isEmpty()) {
            return Result.failure(IllegalArgumentException("No enrolment samples were accepted."))
        }
        if (embeddings.any { it.size != FewShotWakeDetector.EMBEDDING_DIM }) {
            return Result.failure(IllegalArgumentException("An enrolment embedding had the wrong size."))
        }
        if (embeddings.any { embedding -> embedding.any { it.isNaN() || it.isInfinite() } }) {
            return Result.failure(IllegalArgumentException("An enrolment embedding was invalid."))
        }
        val mean = DoubleArray(FewShotWakeDetector.EMBEDDING_DIM)
        for (embedding in embeddings) {
            val normalised = FewShotScoring.normalize(embedding)
            if (norm(normalised) == 0.0) {
                return Result.failure(IllegalArgumentException("An enrolment sample produced no voice embedding."))
            }
            for (i in mean.indices) mean[i] += normalised[i].toDouble() / embeddings.size
        }
        val reference = FewShotScoring.normalize(FloatArray(mean.size) { mean[it].toFloat() })
        val problem = validationProblem(reference)
        return if (problem == null) Result.success(reference)
        else Result.failure(IllegalArgumentException(problem ?: "Voice reference is invalid."))
    }

    fun serialize(reference: FloatArray): String =
        reference.joinToString("\n") { String.format(Locale.US, "%.8f", it) } + "\n"

    // Atomic write: the previous reference stays in place until the new,
    // re-parsed and validated reference replaces it.
    fun writeAtomically(target: File, reference: FloatArray): Result<File> {
        val problem = validationProblem(reference)
        if (problem != null) return Result.failure(IllegalArgumentException(problem))
        val dir = target.parentFile
            ?: return Result.failure(IllegalStateException("No reference directory."))
        val temp = File(dir, target.name + ".tmp")
        return try {
            if (!dir.exists() && !dir.mkdirs()) {
                return Result.failure(IllegalStateException("Cannot create wake word directory."))
            }
            FileOutputStream(temp).use { out ->
                out.write(serialize(reference).toByteArray(Charsets.UTF_8))
                out.fd.sync()
            }
            parseAndValidate(temp.readText()).getOrThrow()
            try {
                Files.move(
                    temp.toPath(), target.toPath(),
                    StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING
                )
            } catch (e: AtomicMoveNotSupportedException) {
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            Result.success(target)
        } catch (e: Exception) {
            temp.delete()
            Result.failure(e)
        }
    }
}

// Live embedding contract validation. Only the documented output shapes
// [1,2048] or [2048] are accepted, with finite, non-zero-norm values.
object EmbeddingValidator {
    fun problem(values: FloatArray, shape: LongArray): String? {
        val shapeOk = (shape.size == 1 && shape[0] == FewShotWakeDetector.EMBEDDING_DIM.toLong()) ||
            (shape.size == 2 && shape[0] == 1L && shape[1] == FewShotWakeDetector.EMBEDDING_DIM.toLong())
        if (!shapeOk) return "Wake model output shape ${shape.joinToString("x")} is not supported."
        if (values.size != FewShotWakeDetector.EMBEDDING_DIM) {
            return "Wake embedding has ${values.size} values, expected ${FewShotWakeDetector.EMBEDDING_DIM}."
        }
        if (values.any { it.isNaN() || it.isInfinite() }) return "Wake embedding contains non-finite values."
        val length = WakeReference.norm(values)
        if (length == 0.0 || length.isNaN() || length.isInfinite()) return "Wake embedding is empty or invalid."
        return null
    }
}
