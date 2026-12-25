package com.eyely.app.ocr

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.graphics.Bitmap
import java.io.File
import java.nio.FloatBuffer

/**
 * On-device RapidOCR (PP-OCR) pipeline: DBNet text detection
 * (ch_PP-OCRv4_det) + English recognition (en_PP-OCRv3_rec), ONNX Runtime.
 * Preprocessing/decoding verified against the reference models:
 * det resize to multiple of 32 (max side 960), /255, ImageNet mean/std;
 * rec height 48, (x/255-0.5)/0.5, CTC greedy decode, 97 classes.
 * English/Latin only; Urdu OCR is not claimed.
 */
class OcrEngine(private val detFile: File, private val recFile: File) : AutoCloseable {
    private var detSession: OrtSession? = null
    private var recSession: OrtSession? = null
    val isLoaded: Boolean get() = detSession != null && recSession != null

    fun load(): Result<Unit> = runCatching {
        if (isLoaded) return@runCatching
        require(detFile.isFile && recFile.isFile) { "OCR model files are missing." }
        val env = OrtEnvironment.getEnvironment()
        detSession = env.createSession(detFile.absolutePath)
        recSession = env.createSession(recFile.absolutePath)
    }

    data class OcrResult(val lines: List<OcrLine>, val sections: List<String>, val processingMs: Long)

    fun recognise(bitmap: Bitmap): Result<OcrResult> = runCatching {
        val started = System.currentTimeMillis()
        load().getOrThrow()
        val env = OrtEnvironment.getEnvironment()
        // --- Detection ---
        val scale = minOf(1f, 960f / maxOf(bitmap.width, bitmap.height))
        val detW = maxOf(32, (bitmap.width * scale / 32).toInt() * 32)
        val detH = maxOf(32, (bitmap.height * scale / 32).toInt() * 32)
        val resized = Bitmap.createScaledBitmap(bitmap, detW, detH, true)
        val pixels = IntArray(detW * detH)
        resized.getPixels(pixels, 0, detW, 0, 0, detW, detH)
        if (resized !== bitmap) resized.recycle()
        val mean = floatArrayOf(0.485f, 0.456f, 0.406f)
        val std = floatArrayOf(0.229f, 0.224f, 0.225f)
        val detInput = FloatBuffer.allocate(3 * detW * detH)
        for (channel in 0..2) {
            val shift = when (channel) { 0 -> 16; 1 -> 8; else -> 0 }
            for (px in pixels) {
                val v = ((px shr shift) and 0xff) / 255f
                detInput.put((v - mean[channel]) / std[channel])
            }
        }
        detInput.rewind()
        val prob: FloatArray
        OnnxTensor.createTensor(env, detInput, longArrayOf(1, 3, detH.toLong(), detW.toLong())).use { tensor ->
            val det = detSession!!
            det.run(mapOf(det.inputNames.first() to tensor)).use { result ->
                @Suppress("UNCHECKED_CAST")
                val out = (result[0].value as Array<Array<Array<FloatArray>>>)[0][0]
                prob = FloatArray(detW * detH)
                for (y in 0 until detH) for (x in 0 until detW) prob[y * detW + x] = out[y][x]
            }
        }
        val boxes = OcrTextProcessing.boxesFromProbMap(prob, detW, detH)
        // --- Recognition per box ---
        val lines = mutableListOf<OcrLine>()
        for (box in boxes) {
            val x0 = (box[0] * bitmap.width).toInt().coerceIn(0, bitmap.width - 1)
            val y0 = (box[1] * bitmap.height).toInt().coerceIn(0, bitmap.height - 1)
            val x1 = (box[2] * bitmap.width).toInt().coerceIn(x0 + 1, bitmap.width)
            val y1 = (box[3] * bitmap.height).toInt().coerceIn(y0 + 1, bitmap.height)
            val crop = Bitmap.createBitmap(bitmap, x0, y0, x1 - x0, y1 - y0)
            try {
                val recW = maxOf(16, (crop.width * 48f / crop.height).toInt()).coerceAtMost(960)
                val recBmp = Bitmap.createScaledBitmap(crop, recW, 48, true)
                val rp = IntArray(recW * 48)
                recBmp.getPixels(rp, 0, recW, 0, 0, recW, 48)
                if (recBmp !== crop) recBmp.recycle()
                val recInput = FloatBuffer.allocate(3 * recW * 48)
                for (channel in 0..2) {
                    val shift = when (channel) { 0 -> 16; 1 -> 8; else -> 0 }
                    for (px in rp) {
                        val v = ((px shr shift) and 0xff) / 255f
                        recInput.put((v - 0.5f) / 0.5f)
                    }
                }
                recInput.rewind()
                OnnxTensor.createTensor(env, recInput, longArrayOf(1, 3, 48, recW.toLong())).use { tensor ->
                    val rec = recSession!!
                    rec.run(mapOf(rec.inputNames.first() to tensor)).use { result ->
                        @Suppress("UNCHECKED_CAST")
                        val out = (result[0].value as Array<Array<FloatArray>>)[0]
                        val indices = IntArray(out.size)
                        val confs = FloatArray(out.size)
                        for (t in out.indices) {
                            var best = 0
                            for (c in out[t].indices) if (out[t][c] > out[t][best]) best = c
                            indices[t] = best; confs[t] = out[t][best]
                        }
                        val (text, conf) = OcrTextProcessing.ctcDecode(indices, confs, EN_DICT)
                        if (text.isNotBlank()) {
                            lines.add(OcrLine(text, conf, box[0], box[1], box[2], box[3]))
                        }
                    }
                }
            } finally {
                crop.recycle()
            }
        }
        val cleaned = OcrTextProcessing.clean(lines)
        OcrResult(cleaned, OcrTextProcessing.sections(cleaned), System.currentTimeMillis() - started)
    }

    override fun close() {
        try { detSession?.close() } catch (e: Exception) { }
        try { recSession?.close() } catch (e: Exception) { }
        detSession = null; recSession = null
    }

    companion object {
        // PaddleOCR en_dict.txt (95 entries); CTC classes = blank + dict + space.
        val EN_DICT: List<String> = listOf("0", "1", "2", "3", "4", "5", "6", "7", "8", "9", ":", ";", "<", "=", ">", "?", "@", "A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L", "M", "N", "O", "P", "Q", "R", "S", "T", "U", "V", "W", "X", "Y", "Z", "[", "\\", "]", "^", "_", "`", "a", "b", "c", "d", "e", "f", "g", "h", "i", "j", "k", "l", "m", "n", "o", "p", "q", "r", "s", "t", "u", "v", "w", "x", "y", "z", "{", "|", "}", "~", "!", "\"", "#", "$", "%", "&", "'", "(", ")", "*", "+", ",", "-", ".", "/", " ")
    }
}

object OcrModelStore {
    fun dir(context: android.content.Context): File = File(context.filesDir, "models/ocr")
    fun detFile(context: android.content.Context): File = File(dir(context), "ch_PP-OCRv4_det_infer.onnx")
    fun recFile(context: android.content.Context): File = File(dir(context), "en_PP-OCRv3_rec_infer.onnx")
    fun isInstalled(context: android.content.Context): Boolean =
        detFile(context).length() == com.eyely.app.models.EyelyModelCatalog.ocrDet.expectedSize &&
        recFile(context).length() == com.eyely.app.models.EyelyModelCatalog.ocrRec.expectedSize
}
