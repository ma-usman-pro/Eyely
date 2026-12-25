package com.eyely.app.camera

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

enum class ModelInstallState { Missing, Importing, Verifying, Ready, Failed }

object ModelInstaller {
    const val EXPECTED_SIZE = 108074865L
    const val EXPECTED_SHA256 = EyelyModelContract.MODEL_SHA256
    @Volatile private var importing = false

    /**
     * Install into the single authoritative location defined by
     * [EyelyModelStore.preferredFile]. Readiness is NOT decided here; callers
     * must run [EyelyModelStore.verify] after a successful install.
     */
    fun install(context: android.content.Context, input: InputStream, onState: (ModelInstallState) -> Unit = {}): Result<File> =
        install(input, EyelyModelStore.preferredFile(context), onState = onState)

    /** Stream copy to temp, verify size and hash while copying, atomic move on success. */
    fun install(input: InputStream, target: File, expectedSize: Long = EXPECTED_SIZE, expectedSha: String = EXPECTED_SHA256, onState: (ModelInstallState) -> Unit = {}): Result<File> {
        synchronized(this) { if (importing) return Result.failure(IllegalStateException("Import already in progress.")); importing = true }
        val dir = target.parentFile ?: run { synchronized(this) { importing = false }; onState(ModelInstallState.Failed); return Result.failure(IllegalStateException("No target directory.")) }
        val temp = File(dir, target.name + ".tmp")
        try {
            if (!dir.exists() && !dir.mkdirs()) return fail(onState, "Cannot create model directory.")
            if (dir.usableSpace in 1 until expectedSize) return fail(onState, "Insufficient storage for the vision model.")
            onState(ModelInstallState.Importing)
            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            input.use { stream ->
                FileOutputStream(temp).use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > expectedSize) return fail(onState, "Selected file is larger than the verified model.", temp)
                        digest.update(buffer, 0, read)
                        out.write(buffer, 0, read)
                    }
                    out.fd.sync()
                }
            }
            onState(ModelInstallState.Verifying)
            if (total != expectedSize) return fail(onState, "Model size mismatch: $total bytes, expected $expectedSize.", temp)
            val hash = digest.digest().joinToString("") { "%02x".format(it) }
            if (hash != expectedSha) return fail(onState, "Model checksum mismatch. The selected file is not the verified RF-DETR model.", temp)
            // Atomic replace: the previous model stays in place until the verified
            // temp file moves over it, so a failed move cannot lose a working model.
            try {
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (e: AtomicMoveNotSupportedException) {
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            if (!target.exists() || target.length() != expectedSize) {
                return fail(onState, "Installed vision model could not be confirmed on disk after import.")
            }
            EyelyModelStore.invalidateCache()
            onState(ModelInstallState.Ready)
            return Result.success(target)
        } catch (e: Exception) {
            temp.delete()
            onState(ModelInstallState.Failed)
            return Result.failure(e)
        } finally {
            synchronized(this) { importing = false }
        }
    }

    private fun fail(onState: (ModelInstallState) -> Unit, message: String, temp: File? = null): Result<File> {
        // A failed replacement leaves any previous model file untouched; the
        // readiness cache is dropped so the next check re-verifies from disk.
        EyelyModelStore.invalidateCache()
        temp?.delete()
        onState(ModelInstallState.Failed)
        return Result.failure(IllegalStateException(message))
    }
}
