package com.eyely.app.wake

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// Pure Kotlin log mel frontend matching the desktop few-shot evaluation
// (tools/wakeword/fewshot_eval.py), which follows upstream EfficientWord-Net
// parameters: 1.5 s window at 16 kHz, frame length 0.025 s (400 samples),
// frame step 0.01 s (160 samples), 64 mel filters, FFT size 512,
// pre-emphasis 0.0, rectangular window, power spectrum scaled by 1/512,
// natural log of filterbank energies with epsilon floor.
// Output is 149 frames by 64 filters, row major. No Android dependencies.
object LogMelFrontend {
    const val SAMPLE_RATE = 16000
    const val WINDOW_SAMPLES = 24000 // 1.5 s
    const val FRAME_LEN = 400
    const val FRAME_STEP = 160
    const val FFT_SIZE = 512
    const val NUM_FILTERS = 64
    const val NUM_FRAMES = 149

    private val filterbank: Array<DoubleArray> = buildFilterbank()

    private fun hzToMel(hz: Double): Double = 2595.0 * log10(1.0 + hz / 700.0)
    private fun melToHz(mel: Double): Double = 700.0 * (10.0.pow(mel / 2595.0) - 1.0)

    // Same construction as desktop: bins = floor(513 * melPoints / 16000),
    // triangular filters over FFT bins 0..256, no area normalisation.
    private fun buildFilterbank(): Array<DoubleArray> {
        val lowMel = hzToMel(0.0)
        val highMel = hzToMel(8000.0)
        val bins = IntArray(NUM_FILTERS + 2) { i ->
            val mel = lowMel + (highMel - lowMel) * i / (NUM_FILTERS + 1)
            kotlin.math.floor(513.0 * melToHz(mel) / SAMPLE_RATE).toInt()
        }
        val fb = Array(NUM_FILTERS) { DoubleArray(FFT_SIZE / 2 + 1) }
        for (j in 0 until NUM_FILTERS) {
            for (i in bins[j] until bins[j + 1]) {
                if (bins[j + 1] != bins[j]) fb[j][i] = (i - bins[j]).toDouble() / (bins[j + 1] - bins[j])
            }
            for (i in bins[j + 1] until bins[j + 2]) {
                if (bins[j + 2] != bins[j + 1]) fb[j][i] = (bins[j + 2] - i).toDouble() / (bins[j + 2] - bins[j + 1])
            }
        }
        return fb
    }

    // Iterative radix-2 FFT, size FFT_SIZE. Returns power spectrum bins 0..256
    // scaled by 1/FFT_SIZE, matching desktop np.fft.rfft behaviour.
    private fun powerSpectrum(frame: DoubleArray): DoubleArray {
        val re = DoubleArray(FFT_SIZE)
        val im = DoubleArray(FFT_SIZE)
        frame.copyInto(re, 0, 0, minOf(frame.size, FFT_SIZE))
        var j = 0
        for (i in 1 until FFT_SIZE) {
            var bit = FFT_SIZE shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= FFT_SIZE) {
            val ang = -2.0 * PI / len
            val wr = cos(ang); val wi = sin(ang)
            var i = 0
            while (i < FFT_SIZE) {
                var cwr = 1.0; var cwi = 0.0
                for (k in 0 until len / 2) {
                    val ur = re[i + k]; val ui = im[i + k]
                    val vr = re[i + k + len / 2] * cwr - im[i + k + len / 2] * cwi
                    val vi = re[i + k + len / 2] * cwi + im[i + k + len / 2] * cwr
                    re[i + k] = ur + vr; im[i + k] = ui + vi
                    re[i + k + len / 2] = ur - vr; im[i + k + len / 2] = ui - vi
                    val nwr = cwr * wr - cwi * wi
                    cwi = cwr * wi + cwi * wr; cwr = nwr
                }
                i += len
            }
            len = len shl 1
        }
        return DoubleArray(FFT_SIZE / 2 + 1) { (re[it] * re[it] + im[it] * im[it]) / FFT_SIZE }
    }

    // samples: exactly WINDOW_SAMPLES values in -1..1 (shorter input zero padded,
    // longer truncated). Returns NUM_FRAMES * NUM_FILTERS log mel values.
    fun compute(samples: FloatArray): FloatArray {
        val sig = DoubleArray(WINDOW_SAMPLES)
        for (i in 0 until minOf(samples.size, WINDOW_SAMPLES)) sig[i] = samples[i].toDouble()
        val numFrames = 1 + ceil((WINDOW_SAMPLES - FRAME_LEN).toDouble() / FRAME_STEP).toInt()
        val out = FloatArray(numFrames * NUM_FILTERS)
        val frame = DoubleArray(FRAME_LEN)
        for (f in 0 until numFrames) {
            val start = f * FRAME_STEP
            for (i in 0 until FRAME_LEN) {
                val idx = start + i
                frame[i] = if (idx < WINDOW_SAMPLES) sig[idx] else 0.0
            }
            val pspec = powerSpectrum(frame)
            for (j in 0 until NUM_FILTERS) {
                var energy = 0.0
                val fb = filterbank[j]
                for (i in pspec.indices) if (fb[i] != 0.0) energy += pspec[i] * fb[i]
                // Desktop floor is np.finfo(float).eps, ln(eps) about -36.04.
                // Stage 3.4.1 parity fix: Double.MIN_VALUE gave ln about -744.
                if (energy == 0.0) energy = 2.220446049250313e-16
                out[f * NUM_FILTERS + j] = ln(energy).toFloat()
            }
        }
        return out
    }
}

// Fixed capacity ring buffer of mono samples. Pure Kotlin, unit tested.
class SampleRingBuffer(val capacity: Int) {
    private val data = FloatArray(capacity)
    private var writePos = 0
    var size: Int = 0
        private set

    fun push(samples: FloatArray) {
        for (s in samples) {
            data[writePos] = s
            writePos = (writePos + 1) % capacity
            if (size < capacity) size++
        }
    }

    val isFull: Boolean get() = size >= capacity

    // Oldest to newest copy. Only meaningful when full; otherwise zero padded at front.
    fun snapshot(): FloatArray {
        val out = FloatArray(capacity)
        val start = (writePos - size + capacity) % capacity
        for (i in 0 until size) out[capacity - size + i] = data[(start + i) % capacity]
        return out
    }
}

// Cosine confidence matching desktop and upstream: (cosine + 1) / 2.
object FewShotScoring {
    fun normalize(v: FloatArray): FloatArray {
        var sum = 0.0
        for (x in v) sum += x.toDouble() * x
        val norm = sqrt(sum)
        if (norm == 0.0 || norm.isNaN()) return FloatArray(v.size)
        return FloatArray(v.size) { (v[it] / norm).toFloat() }
    }

    fun confidence(embedding: FloatArray, reference: FloatArray): Float {
        if (embedding.size != reference.size || embedding.isEmpty()) return 0f
        val a = normalize(embedding)
        val b = normalize(reference)
        var dot = 0.0
        for (i in a.indices) dot += a[i].toDouble() * b[i]
        return ((dot + 1.0) / 2.0).toFloat().coerceIn(0f, 1f)
    }

    // Reference enrollment file format: plain text, one float per line or
    // whitespace separated. Expected dimension is checked by the caller.
    fun parseReference(text: String): FloatArray? {
        val parts = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null
        val out = FloatArray(parts.size)
        for (i in parts.indices) {
            out[i] = parts[i].toFloatOrNull() ?: return null
            if (out[i].isNaN() || out[i].isInfinite()) return null
        }
        return out
    }
}
