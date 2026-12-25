package com.eyely.app.wake
import android.content.Context
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File
import java.nio.FloatBuffer
import java.security.MessageDigest

sealed class WakeModelStatus {
    object NotInstalled : WakeModelStatus()
    object ModelMissing : WakeModelStatus()
    object ReferenceMissing : WakeModelStatus()
    data class Invalid(val reason: String) : WakeModelStatus()
    object Ready : WakeModelStatus()
}

interface WakeWordDetector {
    val status: WakeModelStatus
    // Feed 1280 samples (80 ms at 16 kHz), values in -1..1. Returns score 0..1 or null if unavailable.
    fun processFrame(samples: FloatArray): Float?
    fun close()
}

// openWakeWord style pipeline: melspectrogram -> speech embedding -> Eyely classifier.
// Model files live in filesDir/models/wakeword/: melspectrogram.onnx, embedding_model.onnx,
// eyely.onnx, plus checksums.txt with lines "filename sha256hex". All three files and
// matching checksums are required. Anything missing or mismatched means NotInstalled or
// Invalid, and no detection is ever faked.
class OnnxWakeWordDetector(context: Context) : WakeWordDetector {
    private val dir = File(context.filesDir, "models/wakeword")
    private val melFile = File(dir, "melspectrogram.onnx")
    private val embeddingFile = File(dir, "embedding_model.onnx")
    private val classifierFile = File(dir, "eyely.onnx")
    private val checksumFile = File(dir, "checksums.txt")

    override var status: WakeModelStatus = WakeModelStatus.NotInstalled
        private set

    private var env: OrtEnvironment? = null
    private var melSession: OrtSession? = null
    private var embeddingSession: OrtSession? = null
    private var classifierSession: OrtSession? = null
    private val melBuffer = ArrayDeque<FloatArray>()
    private val embeddingBuffer = ArrayDeque<FloatArray>()
    private var audioHistory = FloatArray(480)
    private var chunksSeen = 0
    private var failed = false

    init { status = verifyAndLoad() }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) { val read = input.read(buffer); if (read <= 0) break; digest.update(buffer, 0, read) }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun verifyAndLoad(): WakeModelStatus {
        val files = listOf(melFile, embeddingFile, classifierFile)
        if (files.any { !it.isFile || it.length() == 0L } || !checksumFile.isFile) return WakeModelStatus.NotInstalled
        return try {
            val expected = WakeModelValidator.parseChecksums(checksumFile.readText())
            val actual = files.associate { it.name to sha256(it) }
            val problems = WakeModelValidator.checksumProblems(expected, actual)
            if (problems.isNotEmpty()) return WakeModelStatus.Invalid(problems.joinToString("; "))
            val environment = OrtEnvironment.getEnvironment()
            env = environment
            val options = OrtSession.SessionOptions()
            melSession = environment.createSession(melFile.absolutePath, options)
            embeddingSession = environment.createSession(embeddingFile.absolutePath, options)
            classifierSession = environment.createSession(classifierFile.absolutePath, options)
            fun specs(session: OrtSession?, input: Boolean): List<TensorSpec> {
                if (session == null) return emptyList()
                val infos = if (input) session.inputInfo else session.outputInfo
                return infos.map { (name, info) ->
                    val tensor = info as? ai.onnxruntime.TensorInfo
                    TensorSpec(name, tensor?.shape ?: longArrayOf(), tensor?.type?.name ?: "UNKNOWN")
                }
            }
            val incompatibilities = WakeModelValidator.validate(
                specs(melSession, true), specs(melSession, false),
                specs(embeddingSession, true), specs(embeddingSession, false),
                specs(classifierSession, true), specs(classifierSession, false))
            if (incompatibilities.isNotEmpty()) {
                close()
                return WakeModelStatus.Invalid("Incompatible wake model: " + incompatibilities.joinToString("; "))
            }
            WakeModelStatus.Ready
        } catch (e: Exception) {
            WakeModelStatus.Invalid("Wake model failed to load: " + (e.message ?: e.javaClass.simpleName))
        }
    }

    override fun processFrame(samples: FloatArray): Float? {
        if (status != WakeModelStatus.Ready || failed) return null
        val environment = env ?: return null
        val mel = melSession ?: return null
        val embedding = embeddingSession ?: return null
        val classifier = classifierSession ?: return null
        return try {
            // openWakeWord contract: 480 history + 1280 new = 1760 samples,
            // int16 range floats, mel output transformed by x/10 + 2.
            chunksSeen++
            val window = FloatArray(1760)
            audioHistory.copyInto(window, 0)
            samples.copyInto(window, 480, 0, minOf(1280, samples.size))
            audioHistory = window.copyOfRange(1280, 1760)
            val melInput = WakeModelValidator.pcmToMelInput(window)
            val melInputName = mel.inputNames.first()
            val melTensor = OnnxTensor.createTensor(environment, FloatBuffer.wrap(melInput), longArrayOf(1, melInput.size.toLong()))
            val melOut = melTensor.use { mel.run(mapOf(melInputName to it)) }
            val melData = extractFloats(melOut)
            melOut.close()
            if (melData.isEmpty() || melData.size % 32 != 0) return null
            var offset = 0
            while (offset < melData.size) {
                melBuffer.addLast(FloatArray(32) { WakeModelValidator.transformMel(melData[offset + it]) })
                offset += 32
            }
            while (melBuffer.size > 76) melBuffer.removeFirst()
            if (melBuffer.size < 76) return null

            // Speech embedding from the latest 76 mel frames, 96 dimensional output.
            val melFlat = FloatArray(76 * 32)
            melBuffer.forEachIndexed { i, frame -> frame.copyInto(melFlat, i * 32) }
            val embInputName = embedding.inputNames.first()
            val embTensor = OnnxTensor.createTensor(environment, FloatBuffer.wrap(melFlat), longArrayOf(1, 76, 32, 1))
            val embOut = embTensor.use { embedding.run(mapOf(embInputName to it)) }
            val embData = extractFloats(embOut)
            embOut.close()
            if (embData.size < 96) return null
            embeddingBuffer.addLast(embData.copyOf(96))
            while (embeddingBuffer.size > 16) embeddingBuffer.removeFirst()
            if (embeddingBuffer.size < 16) return null

            // Eyely classifier over the latest 16 embeddings.
            val clsFlat = FloatArray(16 * 96)
            embeddingBuffer.forEachIndexed { i, frame -> frame.copyInto(clsFlat, i * 96) }
            val clsInputName = classifier.inputNames.first()
            val clsTensor = OnnxTensor.createTensor(environment, FloatBuffer.wrap(clsFlat), longArrayOf(1, 16, 96))
            val clsOut = clsTensor.use { classifier.run(mapOf(clsInputName to it)) }
            val scores = extractFloats(clsOut)
            clsOut.close()
            if (chunksSeen < 16) null else scores.maxOrNull()?.coerceIn(0f, 1f) // warm-up suppression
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
        try { melSession?.close() } catch (e: Exception) { }
        try { embeddingSession?.close() } catch (e: Exception) { }
        try { classifierSession?.close() } catch (e: Exception) { }
        melSession = null; embeddingSession = null; classifierSession = null
    }
}

object WakeModelFiles {
    // Stage 3.4 few-shot detector files. The old openWakeWord three model
    // pipeline above is retained for reference but no longer used by the service.
    fun installed(context: Context): Boolean = FewShotWakeFiles.installed(context)
}
