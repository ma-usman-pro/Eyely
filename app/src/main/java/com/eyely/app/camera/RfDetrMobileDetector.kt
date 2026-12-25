package com.eyely.app.camera

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.graphics.Bitmap
import java.io.File
import java.nio.FloatBuffer
import java.security.MessageDigest
import java.util.UUID
import kotlin.math.exp

object EyelyModelContract {
    const val MODEL_NAME = "rfdetr-nano.onnx"
    const val MODEL_SHA256 = "9cbac6b11ce34a03034e4d5a24cfac5f18632fd6761d1311dd640232088d7fee"
    const val INPUT_SIZE = 384
}

fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(8192)
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

enum class VisionModelStatus { Missing, InvalidSize, ChecksumMismatch, OnnxInitFailed, Ready }

data class VisionModelReadiness(
    val status: VisionModelStatus,
    val file: File,
    val bytes: Long,
    val detail: String
) {
    val isReady: Boolean get() = status == VisionModelStatus.Ready
}

object EyelyModelStore {
    /** Internal storage only. Preferred: filesDir/models/rfdetr-nano.onnx. Fallback: filesDir/rfdetr-nano.onnx. */
    fun preferredFile(context: android.content.Context): File =
        File(File(context.filesDir, "models"), EyelyModelContract.MODEL_NAME)

    fun fallbackFile(context: android.content.Context): File =
        File(context.filesDir, EyelyModelContract.MODEL_NAME)

    fun modelFile(context: android.content.Context): File {
        val inModels = preferredFile(context)
        if (inModels.exists()) return inModels
        val inRoot = fallbackFile(context)
        return if (inRoot.exists()) inRoot else inModels
    }

    fun isInstalled(context: android.content.Context): Boolean = modelFile(context).exists()

    // Cache of the last full verification, keyed by path + length + mtime so a
    // replaced or removed file is always re-verified. Empty after process
    // restart, which forces a full check on first use.
    @Volatile private var cachedKey: String? = null
    @Volatile private var cachedReadiness: VisionModelReadiness? = null

    fun invalidateCache() { cachedKey = null; cachedReadiness = null }

    private fun cacheKey(file: File): String =
        file.absolutePath + "|" + file.length() + "|" + file.lastModified()

    /**
     * The one authoritative readiness check. Ready requires: file exists,
     * exact size, exact SHA-256, and a real ONNX Runtime session created from
     * the file. Expensive (hash + session): call off the main thread.
     * [sessionLoader] is injectable for tests; the default creates and closes
     * a throwaway detector session.
     */
    fun verify(
        context: android.content.Context,
        sessionLoader: (File) -> Result<Unit> = { file -> defaultSessionCheck(file) }
    ): VisionModelReadiness = verifyFile(modelFile(context), sessionLoader = sessionLoader)

    fun verifyFile(
        file: File,
        expectedSize: Long = ModelInstaller.EXPECTED_SIZE,
        expectedSha: String = EyelyModelContract.MODEL_SHA256,
        sessionLoader: (File) -> Result<Unit> = { f -> defaultSessionCheck(f) }
    ): VisionModelReadiness {
        if (!file.exists()) {
            invalidateCache()
            return VisionModelReadiness(VisionModelStatus.Missing, file, 0L,
                "Vision model file is missing at " + file.absolutePath)
        }
        val key = cacheKey(file)
        val cached = cachedReadiness
        if (cached != null && cachedKey == key && cached.file.absolutePath == file.absolutePath) return cached
        val readiness = when {
            file.length() != expectedSize -> VisionModelReadiness(
                VisionModelStatus.InvalidSize, file, file.length(),
                "Vision model size " + file.length() + " bytes, expected " + expectedSize)
            sha256(file) != expectedSha -> VisionModelReadiness(
                VisionModelStatus.ChecksumMismatch, file, file.length(),
                "Vision model checksum mismatch; the installed file is not the verified RF-DETR model")
            else -> {
                val loaded = sessionLoader(file)
                if (loaded.isSuccess) VisionModelReadiness(
                    VisionModelStatus.Ready, file, file.length(),
                    "Vision model verified and ONNX session initialised")
                else VisionModelReadiness(
                    VisionModelStatus.OnnxInitFailed, file, file.length(),
                    "ONNX Runtime could not initialise the vision model: " +
                        (loaded.exceptionOrNull()?.javaClass?.simpleName ?: "unknown error"))
            }
        }
        cachedKey = key; cachedReadiness = readiness
        return readiness
    }

    private fun defaultSessionCheck(file: File): Result<Unit> {
        val detector = RfDetrMobileDetector(file)
        return try { detector.loadVerifiedSession() } finally { detector.close() }
    }
}

class RfDetrMobileDetector(private val modelFile: File) : AutoCloseable {
    private var session: OrtSession? = null
    val isLoaded: Boolean get() = session != null
    /** Create the ONNX session only; caller has already verified existence, size and SHA-256. */
    fun loadVerifiedSession(): Result<Unit> = runCatching {
        if (session == null) session = OrtEnvironment.getEnvironment().createSession(modelFile.absolutePath)
    }
    fun load(): Result<Unit> = runCatching {
        if (session != null) return@runCatching
        require(modelFile.exists()) { "RF-DETR model file is missing." }
        require(modelFile.length() == 108074865L) { "RF-DETR model size mismatch." }
        require(sha256(modelFile) == EyelyModelContract.MODEL_SHA256) { "RF-DETR model checksum mismatch." }
        session = OrtEnvironment.getEnvironment().createSession(modelFile.absolutePath)
    }
    fun detect(bitmap: Bitmap, frameTimestampMs: Long): Result<List<MobileDetection>> = runCatching {
        val activeSession = session ?: error("RF-DETR model is not loaded.")
        val env = OrtEnvironment.getEnvironment()
        val input = preprocessBitmap(bitmap)
        OnnxTensor.createTensor(env, input, longArrayOf(1, 3, 384, 384)).use { tensor ->
            activeSession.run(mapOf("pixel_values" to tensor)).use { result ->
                val boxesValue = result.get("pred_boxes").orElseThrow { IllegalStateException("RF-DETR pred_boxes output is missing.") }
                val logitsValue = result.get("logits").orElseThrow { IllegalStateException("RF-DETR logits output is missing.") }
                @Suppress("UNCHECKED_CAST") val boxes = (boxesValue.value as Array<Array<FloatArray>>)[0]
                @Suppress("UNCHECKED_CAST") val logits = (logitsValue.value as Array<Array<FloatArray>>)[0]
                decodeRfDetr(boxes, logits, frameTimestampMs)
            }
        }
    }
    override fun close() { session?.close(); session = null }
}

val CocoLabels = mapOf(1 to "person",2 to "bicycle",3 to "car",4 to "motorcycle",5 to "airplane",6 to "bus",7 to "train",8 to "truck",9 to "boat",10 to "traffic light",11 to "fire hydrant",13 to "stop sign",14 to "parking meter",15 to "bench",16 to "bird",17 to "cat",18 to "dog",19 to "horse",20 to "sheep",21 to "cow",22 to "elephant",23 to "bear",24 to "zebra",25 to "giraffe",27 to "backpack",28 to "umbrella",31 to "handbag",32 to "tie",33 to "suitcase",34 to "frisbee",35 to "skis",36 to "snowboard",37 to "sports ball",38 to "kite",39 to "baseball bat",40 to "baseball glove",41 to "skateboard",42 to "surfboard",43 to "tennis racket",44 to "bottle",46 to "wine glass",47 to "cup",48 to "fork",49 to "knife",50 to "spoon",51 to "bowl",52 to "banana",53 to "apple",54 to "sandwich",55 to "orange",56 to "broccoli",57 to "carrot",58 to "hot dog",59 to "pizza",60 to "donut",61 to "cake",62 to "chair",63 to "sofa",64 to "potted plant",65 to "bed",67 to "dining table",70 to "toilet",72 to "tv",73 to "laptop",74 to "mouse",75 to "remote control",76 to "keyboard",77 to "mobile phone",78 to "microwave",79 to "oven",80 to "toaster",81 to "sink",82 to "refrigerator",84 to "book",85 to "clock",86 to "vase",87 to "scissors",88 to "teddy bear",89 to "hair drier",90 to "toothbrush")

fun preprocessBitmap(bitmap: Bitmap): FloatBuffer {
    val resized = Bitmap.createScaledBitmap(bitmap, 384, 384, true)
    val pixels = IntArray(384 * 384)
    resized.getPixels(pixels, 0, 384, 0, 0, 384, 384)
    val buffer = FloatBuffer.allocate(3 * 384 * 384)
    for (channel in 0..2) {
        for (pixel in pixels) {
            val value = when (channel) { 0 -> (pixel shr 16) and 0xff; 1 -> (pixel shr 8) and 0xff; else -> pixel and 0xff }
            buffer.put(value / 255f)
        }
    }
    buffer.rewind()
    return buffer
}

fun decodeRfDetr(boxes: Array<FloatArray>, logits: Array<FloatArray>, frameTimestampMs: Long, threshold: Float = 0.35f): List<MobileDetection> {
    require(boxes.size == 300 && logits.size == 300)
    return boxes.indices.mapNotNull { i ->
        val scores = logits[i].map { 1f / (1f + exp(-it)) }
        val labelId = scores.indices.maxByOrNull { scores[it] } ?: return@mapNotNull null
        val score = scores[labelId]
        val label = CocoLabels[labelId] ?: return@mapNotNull null
        if (score < threshold) return@mapNotNull null
        val (cx, cy, w, h) = boxes[i]
        MobileDetection(label, score, (cx - w / 2).coerceIn(0f, 0.999f), (cy - h / 2).coerceIn(0f, 0.999f), (cx + w / 2).coerceIn(0.001f, 1f), (cy + h / 2).coerceIn(0.001f, 1f), frameTimestampMs, "ev_" + UUID.randomUUID().toString().replace("-", ""))
    }.sortedByDescending { it.rawScore }
}

