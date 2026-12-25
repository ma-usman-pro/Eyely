package com.eyely.app.models

import com.eyely.app.wake.WakeModelInstaller
import com.eyely.app.wake.WakeSetupState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.security.MessageDigest

class ModelDownloaderTest {
    private fun sha(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    private val data = ByteArray(4096) { (it % 253).toByte() }
    private fun spec(bytes: ByteArray = data) = ModelDownloadSpec(
        "test", "test model", "https://example.com/model.onnx", bytes.size.toLong(), sha(bytes))
    private fun partFile(): File =
        File(Files.createTempDirectory("eyely-dl").toFile(), "model.onnx.part")

    @Test fun successfulDownloadVerifies() {
        val downloader = ModelDownloader(opener = { _, _ -> 200 to ByteArrayInputStream(data) }, sleeper = {})
        val result = downloader.download(spec(), partFile())
        assertTrue(result is DownloadResult.Success)
    }

    @Test fun invalidChecksumDiscarded() {
        val bad = ByteArray(data.size) { 7 }
        val part = partFile()
        val downloader = ModelDownloader(opener = { _, _ -> 200 to ByteArrayInputStream(bad) }, sleeper = {})
        val result = downloader.download(spec(), part)
        assertTrue(result is DownloadResult.Failure)
        assertFalse(part.exists())
    }

    @Test fun incorrectSizeNeverReady() {
        val downloader = ModelDownloader(
            opener = { _, _ -> 200 to ByteArrayInputStream(data.copyOf(1000)) }, sleeper = {}, maxAttempts = 2)
        assertTrue(downloader.download(spec(), partFile()) is DownloadResult.Failure)
    }

    @Test fun interruptedDownloadResumes() {
        var calls = 0
        val opener: (String, Long) -> Pair<Int, InputStream?> = { _, resumeFrom ->
            calls++
            if (calls == 1) {
                // Stream that dies halfway.
                val half = data.copyOf(data.size / 2)
                200 to object : InputStream() {
                    private val inner = ByteArrayInputStream(half)
                    override fun read(): Int = inner.read()
                    override fun read(b: ByteArray, off: Int, len: Int): Int {
                        val r = inner.read(b, off, len)
                        if (r == -1) throw IOException("connection lost")
                        return r
                    }
                }
            } else {
                assertTrue(resumeFrom > 0)
                206 to ByteArrayInputStream(data.copyOfRange(resumeFrom.toInt(), data.size))
            }
        }
        val downloader = ModelDownloader(opener = opener, sleeper = {})
        assertTrue(downloader.download(spec(), partFile()) is DownloadResult.Success)
        assertTrue(calls >= 2)
    }

    @Test fun retryAfterNetworkRecovery() {
        var calls = 0
        val downloader = ModelDownloader(opener = { _, _ ->
            calls++
            if (calls < 3) throw IOException("offline")
            200 to ByteArrayInputStream(data)
        }, sleeper = {})
        assertTrue(downloader.download(spec(), partFile()) is DownloadResult.Success)
    }

    @Test fun offlineFirstLaunchFailsRetryable() {
        val downloader = ModelDownloader(
            opener = { _, _ -> throw IOException("no network") }, sleeper = {}, maxAttempts = 2)
        val result = downloader.download(spec(), partFile())
        assertTrue(result is DownloadResult.Failure && result.retryable)
    }

    @Test fun firstLaunchPlanCombinations() {
        assertFalse(FirstLaunchPlan.plan(true, true).needsDownload)
        assertTrue(FirstLaunchPlan.plan(true, false).downloadWake)
        assertFalse(FirstLaunchPlan.plan(true, false).downloadVision)
        assertTrue(FirstLaunchPlan.plan(false, true).downloadVision)
        val both = FirstLaunchPlan.plan(false, false)
        assertTrue(both.downloadVision && both.downloadWake)
        assertEquals(108074865L + 22121264L, both.totalBytes)
    }

    @Test fun wakeModelInstalledButReferenceMissing() {
        val dir = Files.createTempDirectory("eyely-wake").toFile()
        // Correct-size but wrong-content model is invalid, not ready.
        File(dir, "resnet_50_arc_qint8.onnx").writeBytes(ByteArray(22121264) { 1 })
        assertTrue(WakeModelInstaller.inspectFiles(dir) is WakeSetupState.ModelInvalid)
        File(dir, "resnet_50_arc_qint8.onnx").delete()
        assertEquals(WakeSetupState.ModelMissing, WakeModelInstaller.inspectFiles(dir))
    }

    @Test fun catalogPinsExactModels() {
        assertEquals(108074865L, EyelyModelCatalog.vision.expectedSize)
        assertEquals("9cbac6b11ce34a03034e4d5a24cfac5f18632fd6761d1311dd640232088d7fee",
            EyelyModelCatalog.vision.expectedSha256)
        assertEquals(22121264L, EyelyModelCatalog.wake.expectedSize)
        assertEquals("08189e02003f00d1438c9fa05277ac1a91affeb7c58981d11bc5ac89ddbd0424",
            EyelyModelCatalog.wake.expectedSha256)
        assertTrue(EyelyModelCatalog.all.all { it.url.startsWith("https://") })
    }
}
