package com.eyely.app.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest

class ModelInstallerTest {
    private fun sha(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test fun successfulInstallVerifiesAndMoves() {
        val dir = Files.createTempDirectory("eyely-model").toFile()
        val data = ByteArray(2048) { (it % 251).toByte() }
        val target = File(File(dir, "models"), "rfdetr-nano.onnx")
        val states = mutableListOf<ModelInstallState>()
        val result = ModelInstaller.install(ByteArrayInputStream(data), target, data.size.toLong(), sha(data)) { states.add(it) }
        assertTrue(result.isSuccess)
        assertTrue(target.exists())
        assertEquals(data.size.toLong(), target.length())
        assertFalse(File(target.parentFile, target.name + ".tmp").exists())
        assertEquals(ModelInstallState.Ready, states.last())
    }

    @Test fun wrongSizeRejectedAndTempDeleted() {
        val dir = Files.createTempDirectory("eyely-model").toFile()
        val target = File(File(dir, "models"), "rfdetr-nano.onnx")
        val result = ModelInstaller.install(ByteArrayInputStream(ByteArray(10)), target, 2048, sha(ByteArray(2048)))
        assertTrue(result.isFailure)
        assertFalse(target.exists())
        assertFalse(File(target.parentFile, target.name + ".tmp").exists())
    }

    @Test fun wrongChecksumRejected() {
        val dir = Files.createTempDirectory("eyely-model").toFile()
        val data = ByteArray(1024) { 7 }
        val target = File(File(dir, "models"), "rfdetr-nano.onnx")
        val result = ModelInstaller.install(ByteArrayInputStream(data), target, data.size.toLong(), sha(ByteArray(1024) { 9 }))
        assertTrue(result.isFailure)
        assertFalse(target.exists())
    }

    @Test fun replaceExistingModelAtomically() {
        val dir = Files.createTempDirectory("eyely-model").toFile()
        val target = File(File(dir, "models"), "rfdetr-nano.onnx")
        target.parentFile.mkdirs()
        target.writeBytes(ByteArray(512) { 1 })
        val data = ByteArray(2048) { (it % 251).toByte() }
        val result = ModelInstaller.install(ByteArrayInputStream(data), target, data.size.toLong(), sha(data))
        assertTrue(result.isSuccess)
        assertEquals(data.size.toLong(), target.length())
        assertTrue(target.readBytes().contentEquals(data))
        assertFalse(File(target.parentFile, target.name + ".tmp").exists())
    }

    @Test fun failedImportPreservesExistingModel() {
        val dir = Files.createTempDirectory("eyely-model").toFile()
        val target = File(File(dir, "models"), "rfdetr-nano.onnx")
        target.parentFile.mkdirs()
        val original = ByteArray(512) { 3 }
        target.writeBytes(original)
        val data = ByteArray(1024) { 7 }
        val result = ModelInstaller.install(ByteArrayInputStream(data), target, data.size.toLong(), sha(ByteArray(1024) { 9 }))
        assertTrue(result.isFailure)
        assertTrue(target.readBytes().contentEquals(original))
        assertFalse(File(target.parentFile, target.name + ".tmp").exists())
    }

    @Test fun oversizedRejected() {
        val dir = Files.createTempDirectory("eyely-model").toFile()
        val target = File(File(dir, "models"), "rfdetr-nano.onnx")
        val result = ModelInstaller.install(ByteArrayInputStream(ByteArray(4096)), target, 1024, sha(ByteArray(1024)))
        assertTrue(result.isFailure)
        assertFalse(target.exists())
    }
}
