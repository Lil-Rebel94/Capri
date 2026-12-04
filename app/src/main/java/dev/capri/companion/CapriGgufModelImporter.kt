package dev.capri.companion

import android.content.ContentResolver
import android.net.Uri
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.security.MessageDigest

/**
 * Imports an owner-selected GGUF file into Capri's private model directory.
 *
 * This helper never downloads models, follows URLs, or replaces an existing model.
 * Call from a worker thread; the Android document picker and explicit owner action
 * belong to the Activity/UI layer.
 */
object CapriGgufModelImporter {
    const val MAX_MODEL_BYTES: Long = 6L * 1024L * 1024L * 1024L
    private const val BUFFER_BYTES = 1024 * 1024
    private val GGUF_MAGIC = byteArrayOf(0x47, 0x47, 0x55, 0x46)

    data class ImportResult(
        val file: File,
        val sizeBytes: Long,
        val sha256: String
    )

    sealed class ImportFailure(message: String) : Exception(message) {
        class InvalidName : ImportFailure("Choose a file with a .gguf extension.")
        class InvalidFormat : ImportFailure("The selected file is not a valid GGUF file.")
        class TooLarge : ImportFailure("The selected model exceeds Capri's 6 GiB import limit.")
        class InsufficientSpace : ImportFailure("There is not enough private storage to import this model.")
        class AlreadyExists : ImportFailure("A model with that filename is already imported.")
        class Cancelled : ImportFailure("Model import was cancelled.")
    }

    @Throws(Exception::class)
    fun import(
        resolver: ContentResolver,
        source: Uri,
        modelsDirectory: File,
        requestedName: String,
        isCancelled: () -> Boolean = { false }
    ): ImportResult {
        val safeName = requestedName.trim().substringAfterLast('/').substringAfterLast('\\')
        if (!safeName.endsWith(".gguf", ignoreCase = true) ||
            safeName.isBlank() || safeName == ".gguf" ||
            safeName.any { it.isISOControl() }
        ) throw ImportFailure.InvalidName()

        if (!modelsDirectory.exists() && !modelsDirectory.mkdirs()) {
            throw ImportFailure.InsufficientSpace()
        }
        val target = File(modelsDirectory, safeName)
        if (target.exists()) throw ImportFailure.AlreadyExists()

        val temporary = File.createTempFile("capri-import-", ".part", modelsDirectory)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            resolver.openInputStream(source)?.use { raw ->
                BufferedInputStream(raw, BUFFER_BYTES).use { input ->
                    val header = ByteArray(4)
                    var headerRead = 0
                    while (headerRead < header.size) {
                        val n = input.read(header, headerRead, header.size - headerRead)
                        if (n < 0) break
                        headerRead += n
                    }
                    if (headerRead != 4 || !header.contentEquals(GGUF_MAGIC)) {
                        throw ImportFailure.InvalidFormat()
                    }

                    FileOutputStream(temporary).use { output ->
                        output.write(header)
                        digest.update(header)
                        total = header.size.toLong()
                        val buffer = ByteArray(BUFFER_BYTES)
                        while (true) {
                            if (isCancelled()) throw ImportFailure.Cancelled()
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            if (total > MAX_MODEL_BYTES) throw ImportFailure.TooLarge()
                            if (modelsDirectory.usableSpace < count.toLong() + 16L * 1024L * 1024L) {
                                throw ImportFailure.InsufficientSpace()
                            }
                            output.write(buffer, 0, count)
                            digest.update(buffer, 0, count)
                        }
                        output.fd.sync()
                    }
                }
            } ?: throw IllegalArgumentException("Android could not open the selected document.")

            if (target.exists()) throw ImportFailure.AlreadyExists()
            // Files.move without REPLACE_EXISTING refuses a filename collision.
            // Keep the temporary file in the same directory so the move stays on-volume.
            Files.move(temporary.toPath(), target.toPath())
            return ImportResult(target, total, digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) })
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }
}
