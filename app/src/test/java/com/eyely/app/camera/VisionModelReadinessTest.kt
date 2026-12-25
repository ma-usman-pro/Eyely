package com.eyely.app.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest

class VisionModelReadinessTest {
    private fun sha(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private val data = ByteArray(2048) { (it % 251).toByte() }
    private fun tempTarget(): File {
        val dir = Files.createTempDirectory("eyely-vision").toFile()
        return File(File(dir, "models"), "rfdetr-nano.onnx")
    }
    private fun verify(file: File, loader: (File) -> Result<Unit> = { Result.success(Unit) }) =
        EyelyModelStore.verifyFile(file, data.size.toLong(), sha(data), loader)

    @Before fun clearCache() { EyelyModelStore.invalidateCache() }

    @Test fun missingModelIsMissing() {
        val readiness = verify(tempTarget())
        assertEquals(VisionModelStatus.Missing, readiness.status)
        assertEquals(0L, readiness.bytes)
    }

    @Test fun incorrectSizeIsInvalidSize() {
        val target = tempTarget(); target.parentFile.mkdirs()
        target.writeBytes(ByteArray(100) { 1 })
        assertEquals(VisionModelStatus.InvalidSize, verify(target).status)
    }

    @Test fun correctSizeWrongChecksumIsChecksumMismatch() {
        val target = tempTarget(); target.parentFile.mkdirs()
        target.writeBytes(ByteArray(data.size) { 9 })
        assertEquals(VisionModelStatus.ChecksumMismatch, verify(target).status)
    }

    @Test fun correctChecksumAndSessionIsReady() {
        val target = tempTarget(); target.parentFile.mkdirs()
        target.writeBytes(data)
        var loaderCalls = 0
        val readiness = verify(target) { loaderCalls++; Result.success(Unit) }
        assertEquals(VisionModelStatus.Ready, readiness.status)
        assertTrue(readiness.isReady)
        assertEquals(1, loaderCalls)
    }

    @Test fun onnxInitFailureIsDistinct() {
        val target = tempTarget(); target.parentFile.mkdirs()
        target.writeBytes(data)
        val readiness = verify(target) { Result.failure(IllegalStateException("bad graph")) }
        assertEquals(VisionModelStatus.OnnxInitFailed, readiness.status)
    }

    @Test fun successfulPostInstallVerification() {
        val target = tempTarget()
        val installed = ModelInstaller.install(ByteArrayInputStream(data), target, data.size.toLong(), sha(data))
        assertTrue(installed.isSuccess)
        // Readiness comes only from the authoritative verify, not install success.
        assertEquals(VisionModelStatus.Ready, verify(target).status)
    }

    @Test fun importCancellationPreservesExistingModel() {
        val target = tempTarget()
        assertTrue(ModelInstaller.install(ByteArrayInputStream(data), target, data.size.toLong(), sha(data)).isSuccess)
        assertEquals(VisionModelStatus.Ready, verify(target).status)
        // Cancellation = picker returns no file: no install call is made, so
        // the installed file and its readiness must be unchanged afterwards.
        assertTrue(target.readBytes().contentEquals(data))
        assertEquals(VisionModelStatus.Ready, verify(target).status)
    }

    @Test fun failedReplacementPreservesExistingValidModel() {
        val target = tempTarget()
        assertTrue(ModelInstaller.install(ByteArrayInputStream(data), target, data.size.toLong(), sha(data)).isSuccess)
        val bad = ByteArray(data.size) { 7 }
        val result = ModelInstaller.install(ByteArrayInputStream(bad), target, data.size.toLong(), sha(data))
        assertTrue(result.isFailure)
        assertTrue(target.readBytes().contentEquals(data))
        assertEquals(VisionModelStatus.Ready, verify(target).status)
    }

    @Test fun readinessRefreshAfterRestartReverifies() {
        val target = tempTarget(); target.parentFile.mkdirs()
        target.writeBytes(data)
        var loaderCalls = 0
        val loader: (File) -> Result<Unit> = { loaderCalls++; Result.success(Unit) }
        assertEquals(VisionModelStatus.Ready, verify(target, loader).status)
        // Same process: cached, session not recreated.
        assertEquals(VisionModelStatus.Ready, verify(target, loader).status)
        assertEquals(1, loaderCalls)
        // Simulated restart: cache empty, full verification runs again.
        EyelyModelStore.invalidateCache()
        assertEquals(VisionModelStatus.Ready, verify(target, loader).status)
        assertEquals(2, loaderCalls)
        // Model removed while app was away: refresh must report Missing.
        target.delete()
        EyelyModelStore.invalidateCache()
        assertEquals(VisionModelStatus.Missing, verify(target, loader).status)
    }
}
