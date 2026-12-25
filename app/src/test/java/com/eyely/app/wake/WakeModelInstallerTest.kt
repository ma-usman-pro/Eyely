package com.eyely.app.wake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest

class WakeModelInstallerTest {
    private fun sha(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test fun successfulInstallVerifiesAndMoves() {
        val dir = Files.createTempDirectory("eyely-wake").toFile()
        val data = ByteArray(4096) { (it % 251).toByte() }
        val target = File(File(dir, "models/wakeword"), FewShotWakeDetector.MODEL_NAME)
        val result = WakeModelInstaller.installModel(ByteArrayInputStream(data), target, data.size.toLong(), sha(data))
        assertTrue(result.isSuccess)
        assertTrue(target.readBytes().contentEquals(data))
        assertFalse(File(target.parentFile, target.name + ".tmp").exists())
    }

    @Test fun wrongChecksumRejectedAndExistingPreserved() {
        val dir = Files.createTempDirectory("eyely-wake").toFile()
        val target = File(File(dir, "models/wakeword"), FewShotWakeDetector.MODEL_NAME)
        target.parentFile.mkdirs()
        val original = ByteArray(512) { 3 }
        target.writeBytes(original)
        val data = ByteArray(1024) { 7 }
        val result = WakeModelInstaller.installModel(
            ByteArrayInputStream(data), target, data.size.toLong(), sha(ByteArray(1024) { 9 })
        )
        assertTrue(result.isFailure)
        assertTrue(target.readBytes().contentEquals(original))
    }

    @Test fun wrongSizeAndOversizedRejected() {
        val dir = Files.createTempDirectory("eyely-wake").toFile()
        val target = File(File(dir, "models/wakeword"), FewShotWakeDetector.MODEL_NAME)
        assertTrue(
            WakeModelInstaller.installModel(ByteArrayInputStream(ByteArray(10)), target, 2048, sha(ByteArray(2048))).isFailure
        )
        assertTrue(
            WakeModelInstaller.installModel(ByteArrayInputStream(ByteArray(4096)), target, 1024, sha(ByteArray(1024))).isFailure
        )
        assertFalse(target.exists())
    }

    @Test fun inspectFilesDistinguishesMissingModelAndReference() {
        val dir = Files.createTempDirectory("eyely-wake").toFile()
        assertEquals(WakeSetupState.ModelMissing, WakeModelInstaller.inspectFiles(dir))
        File(dir, FewShotWakeDetector.MODEL_NAME).writeBytes(ByteArray(10))
        assertTrue(WakeModelInstaller.inspectFiles(dir) is WakeSetupState.ModelInvalid)
    }

    @Test fun referenceImportValidatesBeforeReplacing() {
        val dir = Files.createTempDirectory("eyely-wake").toFile()
        val target = File(File(dir, "models/wakeword"), FewShotWakeDetector.REFERENCE_NAME)
        val reference = FloatArray(FewShotWakeDetector.EMBEDDING_DIM) { if (it == 0) 1f else 0f }
        val good = WakeReference.serialize(reference)
        assertTrue(WakeModelInstaller.installReference(ByteArrayInputStream(good.toByteArray()), target).isSuccess)
        val before = target.readText()
        assertTrue(WakeModelInstaller.installReference(ByteArrayInputStream("1 2 3".toByteArray()), target).isFailure)
        assertEquals(before, target.readText())
    }
}
