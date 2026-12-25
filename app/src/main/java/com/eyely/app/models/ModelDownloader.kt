package com.eyely.app.models

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** One downloadable model with its pinned identity. URLs are HTTPS only. */
data class ModelDownloadSpec(
    val id: String,
    val displayName: String,
    val url: String,
    val expectedSize: Long,
    val expectedSha256: String
) {
    init { require(url.startsWith("https://")) { "Model downloads must use HTTPS" } }
}

object EyelyModelCatalog {
    // Verified 2026-12-23: size and SHA-256 match the importer contract exactly.
    val vision = ModelDownloadSpec(
        id = "vision",
        displayName = "vision model",
        url = "https://huggingface.co/onnx-community/rfdetr_nano-ONNX/resolve/main/onnx/model.onnx",
        expectedSize = 108074865L,
        expectedSha256 = "9cbac6b11ce34a03034e4d5a24cfac5f18632fd6761d1311dd640232088d7fee"
    )
    // Verified 2026-12-23 by downloading and hashing: official EfficientWord-Net
    // repository file, byte-identical to the wake importer's contract.
    val wake = ModelDownloadSpec(
        id = "wake",
        displayName = "wake-word model",
        url = "https://raw.githubusercontent.com/Ant-Brain/EfficientWord-Net/main/eff_word_net/models/resnet_50_arc/slim_93%25_accuracy_72.7390%25_qint8.onnx",
        expectedSize = 22121264L,
        expectedSha256 = "08189e02003f00d1438c9fa05277ac1a91affeb7c58981d11bc5ac89ddbd0424"
    )
    // RapidOCR PP-OCR models (Apache-2.0), verified by download + hash 2026-12-23.
    val ocrDet = ModelDownloadSpec(
        id = "ocr-det", displayName = "text detection model",
        url = "https://huggingface.co/SWHL/RapidOCR/resolve/main/PP-OCRv4/ch_PP-OCRv4_det_infer.onnx",
        expectedSize = 4745517L,
        expectedSha256 = "d2a7720d45a54257208b1e13e36a8479894cb74155a5efe29462512d42f49da9"
    )
    val ocrRec = ModelDownloadSpec(
        id = "ocr-rec", displayName = "text recognition model",
        url = "https://huggingface.co/SWHL/RapidOCR/resolve/main/PP-OCRv3/en_PP-OCRv3_rec_infer.onnx",
        expectedSize = 8967018L,
        expectedSha256 = "ef7abd8bd3629ae57ea2c28b425c1bd258a871b93fd2fe7c433946ade9b5d9ea"
    )
    // Qwen3-0.6B dynamic INT4 LiteRT-LM (Apache-2.0), verified by download+hash 2026-12-23.
    val llm = ModelDownloadSpec(
        id = "llm-qwen3-0.6b", displayName = "language model",
        url = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm",
        expectedSize = 343490560L,
        expectedSha256 = "bf1aba9ce8d963124407353c6aa4cbf72eba78db21ae133de983eac672ce83e0"
    )
    val all = listOf(vision, wake, ocrDet, ocrRec, llm)

    /** Atomically move a checksum-verified download into place. */
    fun installVerifiedPart(part: File, target: File): Boolean {
        val dir = target.parentFile ?: return false
        if (!dir.exists() && !dir.mkdirs()) return false
        return try {
            try {
                java.nio.file.Files.move(part.toPath(), target.toPath(),
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            } catch (e: java.nio.file.AtomicMoveNotSupportedException) {
                java.nio.file.Files.move(part.toPath(), target.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            }
            target.isFile && target.length() > 0
        } catch (e: Exception) { false }
    }
}

sealed interface DownloadResult {
    data class Success(val file: File) : DownloadResult
    data class Failure(val reason: String, val retryable: Boolean) : DownloadResult
}

/**
 * HTTPS model downloader with resume, retry/backoff, progress, storage check
 * and SHA-256 verification. Downloads land in a `.part` file; only a fully
 * verified file is handed to the existing atomic installers, so a partial or
 * corrupt download can never replace a working model.
 */
class ModelDownloader(
    private val opener: (String, Long) -> Pair<Int, InputStream?> = { url, resumeFrom -> httpsOpen(url, resumeFrom) },
    private val sleeper: (Long) -> Unit = { Thread.sleep(it) },
    private val maxAttempts: Int = 4
) {
    fun download(
        spec: ModelDownloadSpec,
        partFile: File,
        onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> }
    ): DownloadResult {
        val dir = partFile.parentFile ?: return DownloadResult.Failure("No download directory.", false)
        if (!dir.exists() && !dir.mkdirs()) return DownloadResult.Failure("Cannot create download directory.", false)
        var attempt = 0
        var lastReason = "Download failed."
        while (attempt < maxAttempts) {
            attempt++
            try {
                val existing = if (partFile.exists()) partFile.length() else 0L
                if (existing > spec.expectedSize) partFile.delete()
                val resumeFrom = if (partFile.exists()) partFile.length() else 0L
                val remaining = spec.expectedSize - resumeFrom
                if (remaining > 0 && dir.usableSpace in 1 until remaining) {
                    return DownloadResult.Failure("Insufficient storage for the ${spec.displayName}.", false)
                }
                if (remaining == 0L) {
                    return verifyPart(spec, partFile)
                }
                val (code, stream) = opener(spec.url, resumeFrom)
                if (stream == null) {
                    lastReason = "Server returned HTTP $code."
                    if (code in 400..499 && code != 408 && code != 429) {
                        return DownloadResult.Failure(lastReason, false)
                    }
                } else {
                    // 200 = full body (restart), 206 = resumed range.
                    val append = code == 206 && resumeFrom > 0
                    var total = if (append) resumeFrom else 0L
                    stream.use { input ->
                        FileOutputStream(partFile, append).use { out ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                total += read
                                if (total > spec.expectedSize) {
                                    partFile.delete()
                                    return DownloadResult.Failure("Downloaded file is larger than the verified model.", false)
                                }
                                out.write(buffer, 0, read)
                                onProgress(total, spec.expectedSize)
                            }
                            out.fd.sync()
                        }
                    }
                    if (total == spec.expectedSize) return verifyPart(spec, partFile)
                    lastReason = "Download interrupted at $total of ${spec.expectedSize} bytes."
                    // Keep the .part file so the next attempt resumes.
                }
            } catch (e: java.util.concurrent.CancellationException) {
                return DownloadResult.Failure("Download cancelled.", false)
            } catch (e: Exception) {
                lastReason = "Network problem: " + (e.javaClass.simpleName)
            }
            if (attempt < maxAttempts) sleeper(minOf(1000L shl (attempt - 1), 8000L))
        }
        return DownloadResult.Failure(lastReason, true)
    }

    private fun verifyPart(spec: ModelDownloadSpec, partFile: File): DownloadResult {
        if (partFile.length() != spec.expectedSize) {
            return DownloadResult.Failure("Model size mismatch after download.", true)
        }
        val digest = MessageDigest.getInstance("SHA-256")
        partFile.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        val hash = digest.digest().joinToString("") { "%02x".format(it) }
        if (hash != spec.expectedSha256) {
            partFile.delete()
            return DownloadResult.Failure("Downloaded model failed checksum verification and was discarded.", false)
        }
        return DownloadResult.Success(partFile)
    }

    companion object {
        fun httpsOpen(url: String, resumeFrom: Long): Pair<Int, InputStream?> {
            require(url.startsWith("https://")) { "Model downloads must use HTTPS" }
            var current = url
            repeat(5) {
                val conn = URL(current).openConnection() as HttpURLConnection
                conn.connectTimeout = 15000
                conn.readTimeout = 30000
                conn.instanceFollowRedirects = false
                if (resumeFrom > 0) conn.setRequestProperty("Range", "bytes=$resumeFrom-")
                val code = conn.responseCode
                if (code in 301..308) {
                    val location = conn.getHeaderField("Location")
                    conn.disconnect()
                    if (location == null || !location.startsWith("https://")) return code to null
                    current = location
                } else {
                    return code to if (code == 200 || code == 206) conn.inputStream else null
                }
            }
            return -1 to null
        }
    }
}

/** Pure first-launch plan: which models need downloading. */
object FirstLaunchPlan {
    data class Plan(val downloadVision: Boolean, val downloadWake: Boolean, val downloadOcr: Boolean = false) {
        val needsDownload: Boolean get() = downloadVision || downloadWake || downloadOcr
        val totalBytes: Long get() =
            (if (downloadVision) EyelyModelCatalog.vision.expectedSize else 0L) +
            (if (downloadWake) EyelyModelCatalog.wake.expectedSize else 0L) +
            (if (downloadOcr) EyelyModelCatalog.ocrDet.expectedSize + EyelyModelCatalog.ocrRec.expectedSize else 0L)
    }
    fun plan(visionValid: Boolean, wakeModelValid: Boolean, ocrValid: Boolean = true): Plan =
        Plan(downloadVision = !visionValid, downloadWake = !wakeModelValid, downloadOcr = !ocrValid)
}
