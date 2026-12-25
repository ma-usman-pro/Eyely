package com.eyely.app.wake

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

// Wake model and reference installation into app-private storage.
// Mirrors the proven vision ModelInstaller pattern: stream to a temp file,
// verify while copying, fsync, then atomically replace. A failed import
// never touches the existing file.
object WakeModelInstaller {
    const val EXPECTED_MODEL_SIZE = FewShotWakeDetector.EXPECTED_MODEL_SIZE
    const val EXPECTED_MODEL_SHA256 = FewShotWakeDetector.MODEL_SHA256
    private const val MAX_REFERENCE_BYTES = 1024 * 1024L

    @Volatile private var importing = false

    fun wakeDir(context: Context): File = File(context.filesDir, "models/wakeword")
    fun modelFile(context: Context): File = File(wakeDir(context), FewShotWakeDetector.MODEL_NAME)
    fun referenceFile(context: Context): File = File(wakeDir(context), FewShotWakeDetector.REFERENCE_NAME)

    fun installModel(
        input: InputStream,
        target: File,
        expectedSize: Long = EXPECTED_MODEL_SIZE,
        expectedSha: String = EXPECTED_MODEL_SHA256
    ): Result<File> {
        synchronized(this) {
            if (importing) return Result.failure(IllegalStateException("Import already in progress."))
            importing = true
        }
        try {
            return installVerified(input, target, expectedSize, expectedSha)
        } finally {
            synchronized(this) { importing = false }
        }
    }

    private fun installVerified(
        input: InputStream,
        target: File,
        expectedSize: Long,
        expectedSha: String
    ): Result<File> {
        val dir = target.parentFile
            ?: return Result.failure(IllegalStateException("No target directory."))
        val temp = File(dir, target.name + ".tmp")
        return try {
            if (!dir.exists() && !dir.mkdirs()) {
                return Result.failure(IllegalStateException("Cannot create wake word directory."))
            }
            if (dir.usableSpace in 1 until expectedSize) {
                return Result.failure(IllegalStateException("Insufficient storage for the wake word model."))
            }
            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            input.use { stream ->
                FileOutputStream(temp).use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > expectedSize) {
                            temp.delete()
                            return Result.failure(
                                IllegalStateException("Selected file is larger than the verified wake word model.")
                            )
                        }
                        digest.update(buffer, 0, read)
                        out.write(buffer, 0, read)
                    }
                    out.fd.sync()
                }
            }
            if (total != expectedSize) {
                temp.delete()
                return Result.failure(
                    IllegalStateException("Wake word model size mismatch: $total bytes, expected $expectedSize.")
                )
            }
            val hash = digest.digest().joinToString("") { "%02x".format(it) }
            if (hash != expectedSha) {
                temp.delete()
                return Result.failure(
                    IllegalStateException("Wake word model checksum mismatch. The selected file is not the verified model.")
                )
            }
            moveAtomically(temp, target)
            Result.success(target)
        } catch (e: Exception) {
            temp.delete()
            Result.failure(e)
        }
    }

    // Optional migration path for an existing eyely_reference.txt.
    // The reference is validated before it can replace the current one.
    fun installReference(input: InputStream, target: File): Result<File> {
        synchronized(this) {
            if (importing) return Result.failure(IllegalStateException("Import already in progress."))
            importing = true
        }
        try {
            val bytes = input.use { stream ->
                val buffer = ByteArray(64 * 1024)
                val out = java.io.ByteArrayOutputStream()
                var total = 0L
                while (true) {
                    val read = stream.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_REFERENCE_BYTES) {
                        return Result.failure(IllegalStateException("Selected reference file is too large."))
                    }
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            }
            val reference = WakeReference.parseAndValidate(String(bytes, Charsets.UTF_8)).getOrThrow()
            return WakeReference.writeAtomically(target, reference)
        } catch (e: Exception) {
            return Result.failure(e)
        } finally {
            synchronized(this) { importing = false }
        }
    }

    private fun moveAtomically(temp: File, target: File) {
        try {
            Files.move(
                temp.toPath(), target.toPath(),
                StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING
            )
        } catch (e: AtomicMoveNotSupportedException) {
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    fun sha256(file: File): String {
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

    // File-level inspection only. Ready here still requires a successful
    // detector load before wake listening may be reported as available;
    // see FewShotWakeDetector.verifiedSetupState.
    fun inspectFiles(dir: File): WakeSetupState {
        val model = File(dir, FewShotWakeDetector.MODEL_NAME)
        if (!model.isFile || model.length() == 0L) return WakeSetupState.ModelMissing
        if (model.length() != EXPECTED_MODEL_SIZE) {
            return WakeSetupState.ModelInvalid("Wake word model size mismatch.")
        }
        if (sha256(model) != EXPECTED_MODEL_SHA256) {
            return WakeSetupState.ModelInvalid("Wake word model checksum mismatch.")
        }
        val reference = File(dir, FewShotWakeDetector.REFERENCE_NAME)
        if (!reference.isFile || reference.length() == 0L) return WakeSetupState.ReferenceMissing
        val parsed = WakeReference.parseAndValidate(reference.readText())
        if (parsed.isFailure) {
            return WakeSetupState.ReferenceInvalid(
                parsed.exceptionOrNull()?.message ?: "Voice reference is invalid."
            )
        }
        return WakeSetupState.Verifying
    }
}
