package com.eyely.app.wake

import android.content.Context
import android.util.Log
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import java.io.File
import java.nio.FloatBuffer
import java.security.MessageDigest

// Few-shot Eyely wake detector, Stage 3.4.
// EfficientWord-Net style embedding model (Apache 2.0 code, trained on the
// MLCommons Multilingual Spoken Words Corpus, CC BY 4.0, attribution in
// docs/wake-word-attribution.md). The model is personalised: it compares live
// audio embeddings against a reference embedding enrolled from the user's own
// "Eyely" recordings. It is not a general speaker independent detector and
// has not been validated on a physical phone yet.
//
// Required files in filesDir/models/wakeword/:
//   resnet_50_arc_qint8.onnx  exact SHA-256 verified below before loading
//   eyely_reference.txt       2048 whitespace separated floats, voice derived,
//                             private, never shipped in backups
// Audio is processed in memory only: rolling 1.5 s window, scored every 0.5 s.
class FewShotWakeDetector(
    context: Context,
    // Enrolment loads the verified model without a reference so it can
    // embed enrolment samples. The wake service never uses this mode, so
    // Ready here never makes wake listening available on its own.
    private val forEnrolment: Boolean = false
) : WakeWordDetector {
    private val dir = File(context.filesDir, "models/wakeword")
    private val modelFile = File(dir, MODEL_NAME)
    private val referenceFile = File(dir, REFERENCE_NAME)

    override var status: WakeModelStatus = WakeModelStatus.NotInstalled
        private set

    private var env: OrtEnvironment? = null
    private var session: OrtSession? = null
    private var reference: FloatArray? = null
    private var failed = false

    private var inferenceCount = 0
    private val ring = SampleRingBuffer(LogMelFrontend.WINDOW_SAMPLES)
    private var samplesSinceScore = 0

    init { status = verifyAndLoad() }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun verifyAndLoad(): WakeModelStatus {
        if (!modelFile.isFile || modelFile.length() == 0L) return WakeModelStatus.ModelMissing
        if (!forEnrolment && (!referenceFile.isFile || referenceFile.length() == 0L)) {
            return WakeModelStatus.ReferenceMissing
        }
        return try {
            if (modelFile.length() != EXPECTED_MODEL_SIZE) {
                return WakeModelStatus.Invalid("Wake model size mismatch")
            }
            if (sha256(modelFile) != MODEL_SHA256) {
                return WakeModelStatus.Invalid("Wake model checksum mismatch")
            }
            if (!forEnrolment) {
                val ref = WakeReference.parseAndValidate(referenceFile.readText()).getOrElse {
                    return WakeModelStatus.Invalid(it.message ?: "Wake reference is invalid")
                }
                reference = FewShotScoring.normalize(ref)
            }
            val environment = OrtEnvironment.getEnvironment()
            env = environment
            val loadStart = System.nanoTime()
            session = environment.createSession(modelFile.absolutePath, OrtSession.SessionOptions())
            // Stage 3.4.1 instrumentation: timings only, no audio or scores logged.
            Log.i(TAG, "model init ms=" + (System.nanoTime() - loadStart) / 1_000_000)
            WakeModelStatus.Ready
        } catch (e: Exception) {
            WakeModelStatus.Invalid("Wake model failed to load: " + (e.message ?: e.javaClass.simpleName))
        }
    }

    // Feed any number of 16 kHz mono samples in -1..1. Returns a confidence
    // score when a full 1.5 s window is available and 0.5 s has passed since
    // the last score, otherwise null.
    override fun processFrame(samples: FloatArray): Float? {
        if (status != WakeModelStatus.Ready || failed) return null
        ring.push(samples)
        samplesSinceScore += samples.size
        if (!ring.isFull || samplesSinceScore < STEP_SAMPLES) return null
        samplesSinceScore = 0
        val ref = reference ?: return null
        val embedding = embedWindow(ring.snapshot()) ?: return null
        return if (embedding.size != EMBEDDING_DIM) null
        else FewShotScoring.confidence(embedding, ref)
    }

    // Embeds one 1.5 s window with the existing log-mel preprocessing.
    // Used by live scoring and by guided enrolment, so both see identical
    // numerics. Returns null on any failure; never fabricates an embedding.
    fun embedWindow(window: FloatArray): FloatArray? {
        if (status != WakeModelStatus.Ready || failed) return null
        if (window.size != LogMelFrontend.WINDOW_SAMPLES) return null
        val environment = env ?: return null
        val sess = session ?: return null
        return try {
            val inferStart = System.nanoTime()
            val features = LogMelFrontend.compute(window)
            val inputName = sess.inputNames.first()
            val tensor = OnnxTensor.createTensor(
                environment, FloatBuffer.wrap(features),
                longArrayOf(1, 1, LogMelFrontend.NUM_FRAMES.toLong(), LogMelFrontend.NUM_FILTERS.toLong())
            )
            val result = tensor.use { sess.run(mapOf(inputName to it)) }
            val shape = (result[0].info as? TensorInfo)?.shape ?: longArrayOf()
            val embedding = extractFloats(result)
            result.close()
            val problem = EmbeddingValidator.problem(embedding, shape)
            if (problem != null) {
                failed = true
                status = WakeModelStatus.Invalid(problem)
                return null
            }
            inferenceCount++
            val inferMs = (System.nanoTime() - inferStart) / 1_000_000
            if (inferenceCount % 20 == 0) {
                Log.i(TAG, "inferences=" + inferenceCount + " lastWindowMs=" + inferMs +
                    " heapUsedKb=" + (Runtime.getRuntime().totalMemory() -
                    Runtime.getRuntime().freeMemory()) / 1024)
            }
            embedding
        } catch (e: Exception) {
            failed = true
            status = WakeModelStatus.Invalid("Wake inference failed: " + (e.message ?: e.javaClass.simpleName))
            null
        }
    }

    private fun extractFloats(result: OrtSession.Result): FloatArray {
        val value = result[0].value
        val out = ArrayList<Float>()
        fun walk(node: Any?) {
            when (node) {
                is FloatArray -> node.forEach { out.add(it) }
                is Array<*> -> node.forEach { walk(it) }
                is Float -> out.add(node)
            }
        }
        walk(value)
        return out.toFloatArray()
    }

    override fun close() {
        try { session?.close() } catch (e: Exception) { }
        session = null
    }

    companion object {
        private const val TAG = "EyelyWakePerf"
        const val MODEL_NAME = "resnet_50_arc_qint8.onnx"
        const val REFERENCE_NAME = "eyely_reference.txt"
        const val EXPECTED_MODEL_SIZE = 22121264L
        const val MODEL_SHA256 = "08189e02003f00d1438c9fa05277ac1a91affeb7c58981d11bc5ac89ddbd0424"
        const val EMBEDDING_DIM = 2048
        const val STEP_SAMPLES = 8000 // 0.5 s at 16 kHz
        const val DEFAULT_THRESHOLD = 0.72f
        const val DEFAULT_COOLDOWN_MS = 2000L
    }
}

object FewShotWakeFiles {
    // Existence only. Never use this to claim wake listening is available.
    fun installed(context: Context): Boolean {
        val dir = File(context.filesDir, "models/wakeword")
        return listOf(FewShotWakeDetector.MODEL_NAME, FewShotWakeDetector.REFERENCE_NAME)
            .all { File(dir, it).let { f -> f.isFile && f.length() > 0 } }
    }

    // Full verification: model hash, reference validation, and a real
    // detector load. Blocking; call from a background thread.
    fun verifiedSetupState(context: Context): WakeSetupState {
        val filesState = WakeModelInstaller.inspectFiles(WakeModelInstaller.wakeDir(context))
        if (filesState !is WakeSetupState.Verifying) return filesState
        val detector = FewShotWakeDetector(context)
        return try {
            when (val status = detector.status) {
                WakeModelStatus.Ready -> WakeSetupState.Ready
                WakeModelStatus.ModelMissing, WakeModelStatus.NotInstalled -> WakeSetupState.ModelMissing
                WakeModelStatus.ReferenceMissing -> WakeSetupState.ReferenceMissing
                is WakeModelStatus.Invalid -> WakeSetupState.Failed(status.reason)
            }
        } finally {
            detector.close()
        }
    }
}
