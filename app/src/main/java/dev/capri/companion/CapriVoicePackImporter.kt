package dev.capri.companion

import android.content.ContentResolver
import android.net.Uri
import android.os.StatFs
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipInputStream

/**
 * Imports the exact Capri Desktop local Kokoro voice pack into app-private storage.
 * Call on a worker thread. No network access is performed.
 */
object CapriVoicePackImporter {
    const val PACK_NAME = CapriVoiceIdentity.PACK_NAME
    const val EXPECTED_ARCHIVE_BYTES = 316_041_808L
    const val EXPECTED_ARCHIVE_SHA256 =
        "9fae085696d68a580d6b1a953d7b253129bfe506a2c016421b306b7237d3214c"

    private const val MAX_ENTRIES = 20_000
    private const val MAX_UNPACKED_BYTES = 1_073_741_824L
    private const val MAX_SINGLE_FILE_BYTES = 536_870_912L
    private const val MIN_FREE_BYTES = 805_306_368L

    private val rootFiles = setOf(
        "model.onnx", "voices.bin", "tokens.txt",
        "lexicon-us-en.txt", "lexicon-gb-en.txt"
    )

    data class ImportResult(
        val directory: File,
        val extractedBytes: Long,
        val extractedFiles: Int,
        val archiveSha256: String
    )

    @Throws(IOException::class)
    fun import(resolver: ContentResolver, archiveUri: Uri, filesDirectory: File, temporaryDirectory: File? = null, temporary: Boolean = false): ImportResult {
        val storageRoot = if (temporary) temporaryDirectory ?: throw IOException("Temporary voice storage is unavailable.") else filesDirectory
        val storage = File(storageRoot, "voice")
        if (!storage.exists() && !storage.mkdirs()) {
            throw IOException("Could not create Capri's private voice directory.")
        }
        val requiredFree = EXPECTED_ARCHIVE_BYTES + MIN_FREE_BYTES
        if (StatFs(storage.absolutePath).availableBytes < requiredFree) {
            throw IOException("At least 1.1 GiB of free storage is required to install Capri's voice safely.")
        }

        val archiveCopy = File(storage, ".$PACK_NAME-" + UUID.randomUUID() + ".zip")
        val staging = File(storage, ".$PACK_NAME-" + UUID.randomUUID() + ".staging")
        val destination = File(storage, PACK_NAME)
        val backup = File(storage, ".$PACK_NAME-" + UUID.randomUUID() + ".backup")

        try {
            val verifiedHash = copyAndVerifyArchive(resolver, archiveUri, archiveCopy)
            if (!staging.mkdirs()) throw IOException("Could not create a private staging directory.")
            val extracted = extractAssets(archiveCopy, staging)
            validateAssets(staging)

            var movedOld = false
            if (destination.exists()) {
                if (!destination.renameTo(backup)) {
                    throw IOException("Could not safely replace the previously installed voice pack.")
                }
                movedOld = true
            }
            if (!staging.renameTo(destination)) {
                if (movedOld) backup.renameTo(destination)
                throw IOException("Could not activate the verified voice pack.")
            }
            if (backup.exists()) backup.deleteRecursively()

            return ImportResult(destination, extracted.first, extracted.second, verifiedHash)
        } catch (error: Exception) {
            staging.deleteRecursively()
            if (backup.exists() && !destination.exists()) backup.renameTo(destination)
            if (error is IOException) throw error
            throw IOException("Capri's voice pack could not be imported safely.", error)
        } finally {
            archiveCopy.delete()
        }
    }

    private fun copyAndVerifyArchive(resolver: ContentResolver, uri: Uri, destination: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        var count = 0L
        val input = resolver.openInputStream(uri)
            ?: throw IOException("Android could not open the selected voice archive.")
        input.use { source ->
            FileOutputStream(destination).use { target ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = source.read(buffer)
                    if (read < 0) break
                    count += read
                    if (count > EXPECTED_ARCHIVE_BYTES) {
                        throw IOException("The selected archive is larger than the official Capri voice pack.")
                    }
                    digest.update(buffer, 0, read)
                    target.write(buffer, 0, read)
                }
                target.fd.sync()
            }
        }
        val hash = digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
        if (count != EXPECTED_ARCHIVE_BYTES || !hash.equals(EXPECTED_ARCHIVE_SHA256, true)) {
            throw IOException("Voice archive verification failed. The original Capri Desktop pack is required.")
        }
        return hash
    }

    private fun extractAssets(archive: File, staging: File): Pair<Long, Int> {
        var totalBytes = 0L
        var files = 0
        var entries = 0
        ZipInputStream(BufferedInputStream(archive.inputStream())).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries++
                if (entries > MAX_ENTRIES) throw IOException("The voice archive contains too many entries.")
                val relative = safeRelativePath(entry.name)
                if (relative != null && isAllowed(relative) && !entry.isDirectory) {
                    val output = File(staging, relative)
                    val root = staging.canonicalFile
                    val canonicalOutput = output.canonicalFile
                    if (!canonicalOutput.path.startsWith(root.path + File.separator)) {
                        throw IOException("The voice archive contains an unsafe file path.")
                    }
                    output.parentFile?.let {
                        if (!it.exists() && !it.mkdirs()) throw IOException("Could not create a voice asset directory.")
                    }
                    var fileBytes = 0L
                    FileOutputStream(output).use { target ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = zip.read(buffer)
                            if (read < 0) break
                            fileBytes += read
                            totalBytes += read
                            if (fileBytes > MAX_SINGLE_FILE_BYTES || totalBytes > MAX_UNPACKED_BYTES) {
                                throw IOException("The voice archive expands beyond the safe installation limit.")
                            }
                            target.write(buffer, 0, read)
                        }
                        target.fd.sync()
                    }
                    if (fileBytes <= 0L) throw IOException("A required voice asset is empty.")
                    files++
                }
                zip.closeEntry()
            }
        }
        return totalBytes to files
    }

    private fun safeRelativePath(raw: String): String? {
        if (raw.isBlank() || raw.startsWith("/") || raw.startsWith("\\") || raw.contains('\\')) return null
        val parts = raw.split('/')
        if (parts.any { it.isBlank() || it == "." || it == ".." }) return null
        return parts.joinToString("/")
    }

    private fun isAllowed(path: String): Boolean {
        if (path in rootFiles) return true
        return path.startsWith("espeak-ng-data/") &&
            path.removePrefix("espeak-ng-data/").isNotBlank()
    }

    private fun validateAssets(directory: File) {
        for (name in rootFiles) {
            val file = File(directory, name)
            if (!file.isFile || file.length() <= 0L) {
                throw IOException("The Capri voice archive is missing $name.")
            }
        }
        val phontab = File(directory, "espeak-ng-data/phontab")
        if (!phontab.isFile || phontab.length() <= 0L) {
            throw IOException("The Capri voice archive is missing eSpeak phoneme data.")
        }
    }
}
