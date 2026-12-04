package dev.capri.companion

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.file.Files
import java.security.MessageDigest

/**
 * App-private catalogue for imported GGUF files.
 *
 * Import is not approval. A model becomes eligible for a future runtime load
 * only after the owner supplies its identity/source/license and confirms review.
 * Every approval is bound to the imported file's SHA-256 and re-verified at load time.
 */
class CapriLocalModelRegistry(
    private val appFilesDirectory: File
) {
    data class ModelRecord(
        val fileName: String,
        val sizeBytes: Long,
        val sha256: String,
        val importedAtEpochMillis: Long,
        val modelName: String,
        val sourceUrl: String,
        val licenseName: String,
        val licenseUrl: String,
        val approved: Boolean,
        val approvedAtEpochMillis: Long
    )

    data class ApprovalResult(val approved: Boolean, val message: String, val record: ModelRecord?)

    private val modelsDirectory = File(appFilesDirectory, "models")
    private val catalogueFile = File(appFilesDirectory, CATALOGUE_NAME)

    @Synchronized
    fun registerImport(result: CapriGgufModelImporter.ImportResult): ModelRecord {
        require(result.file.canonicalFile.parentFile == modelsDirectory.canonicalFile) {
            "Imported model is outside Capri's private model directory."
        }
        require(result.file.isFile && result.file.length() == result.sizeBytes) {
            "Imported model file is missing or has changed."
        }
        require(sha256(result.file).equals(result.sha256, ignoreCase = true)) {
            "Imported model hash does not match the import result."
        }
        val records = readRecords().filterNot { it.sha256.equals(result.sha256, true) }.toMutableList()
        val record = ModelRecord(
            fileName = result.file.name,
            sizeBytes = result.sizeBytes,
            sha256 = result.sha256.lowercase(),
            importedAtEpochMillis = System.currentTimeMillis(),
            modelName = "",
            sourceUrl = "",
            licenseName = "",
            licenseUrl = "",
            approved = false,
            approvedAtEpochMillis = 0L
        )
        records.add(record)
        writeRecords(records)
        return record
    }

    @Synchronized
    fun records(): List<ModelRecord> = readRecords().sortedByDescending { it.importedAtEpochMillis }

    /**
     * Review is explicit and cannot be inferred from import or model-card claims.
     * Only HTTPS source/license references are accepted for auditability.
     */
    @Synchronized
    fun approve(
        fileName: String,
        expectedSha256: String,
        modelName: String,
        sourceUrl: String,
        licenseName: String,
        licenseUrl: String,
        ownerConfirmedReview: Boolean
    ): ApprovalResult {
        if (!ownerConfirmedReview) return ApprovalResult(false, "Owner review confirmation is required.", null)
        if (modelName.isBlank() || licenseName.isBlank() ||
            !isHttpsUrl(sourceUrl) || !isHttpsUrl(licenseUrl)
        ) return ApprovalResult(false, "Enter the model name, HTTPS source, license name, and HTTPS license reference.", null)

        val records = readRecords().toMutableList()
        val index = records.indexOfFirst {
            it.fileName == fileName && it.sha256.equals(expectedSha256, ignoreCase = true)
        }
        if (index < 0) return ApprovalResult(false, "Imported model record was not found.", null)
        val current = records[index]
        val file = File(modelsDirectory, current.fileName)
        if (!isSafeModelFile(file) || file.length() != current.sizeBytes ||
            !sha256(file).equals(current.sha256, ignoreCase = true)
        ) return ApprovalResult(false, "Model file verification failed. Re-import it before review.", null)
        val metadata = runCatching { CapriGgufMetadataReader.read(file) }.getOrElse {
            return ApprovalResult(false, "GGUF metadata validation failed: " + (it.message ?: "invalid file"), null)
        }
        if (metadata.architecture.isNullOrBlank() || !metadata.chatTemplatePresent) {
            return ApprovalResult(false, "This runtime requires a GGUF architecture and embedded chat template. This model cannot be approved yet.", null)
        }

        val approved = current.copy(
            modelName = modelName.trim(),
            sourceUrl = sourceUrl.trim(),
            licenseName = licenseName.trim(),
            licenseUrl = licenseUrl.trim(),
            approved = true,
            approvedAtEpochMillis = System.currentTimeMillis()
        )
        records[index] = approved
        writeRecords(records)
        return ApprovalResult(true, "Owner review recorded. Model is approved for future local loading; it has not been loaded.", approved)
    }

    @Synchronized
    fun revoke(fileName: String, expectedSha256: String): Boolean {
        val records = readRecords().toMutableList()
        val index = records.indexOfFirst {
            it.fileName == fileName && it.sha256.equals(expectedSha256, ignoreCase = true)
        }
        if (index < 0) return false
        records[index] = records[index].copy(approved = false, approvedAtEpochMillis = 0L)
        writeRecords(records)
        return true
    }

    /**
     * Call immediately before any future native load. Approval is tied to the exact
     * file hash; replacing or modifying the GGUF invalidates eligibility.
     */
    @Synchronized
    fun verifiedApprovedFile(fileName: String, expectedSha256: String): File? {
        val record = readRecords().firstOrNull {
            it.fileName == fileName && it.sha256.equals(expectedSha256, ignoreCase = true) && it.approved
        } ?: return null
        val file = File(modelsDirectory, record.fileName)
        if (!isSafeModelFile(file) || file.length() != record.sizeBytes) return null
        if (!sha256(file).equals(record.sha256, ignoreCase = true)) return null
        return file
    }

    private fun isSafeModelFile(file: File): Boolean = runCatching {
        file.canonicalFile.parentFile == modelsDirectory.canonicalFile && file.isFile
    }.getOrDefault(false)

    private fun readRecords(): List<ModelRecord> {
        if (!catalogueFile.isFile) return emptyList()
        val root = JSONObject(catalogueFile.readText(Charsets.UTF_8))
        val array = root.optJSONArray("models") ?: JSONArray()
        return (0 until array.length()).mapNotNull { index ->
            runCatching {
                val item = array.getJSONObject(index)
                ModelRecord(
                    fileName = item.getString("fileName"),
                    sizeBytes = item.getLong("sizeBytes"),
                    sha256 = item.getString("sha256"),
                    importedAtEpochMillis = item.getLong("importedAtEpochMillis"),
                    modelName = item.optString("modelName"),
                    sourceUrl = item.optString("sourceUrl"),
                    licenseName = item.optString("licenseName"),
                    licenseUrl = item.optString("licenseUrl"),
                    approved = item.optBoolean("approved", false),
                    approvedAtEpochMillis = item.optLong("approvedAtEpochMillis")
                )
            }.getOrNull()
        }
    }

    private fun writeRecords(records: List<ModelRecord>) {
        if (!appFilesDirectory.exists() && !appFilesDirectory.mkdirs()) {
            throw IllegalStateException("Could not create Capri's private catalogue directory.")
        }
        val array = JSONArray()
        records.forEach { record ->
            array.put(JSONObject()
                .put("fileName", record.fileName)
                .put("sizeBytes", record.sizeBytes)
                .put("sha256", record.sha256)
                .put("importedAtEpochMillis", record.importedAtEpochMillis)
                .put("modelName", record.modelName)
                .put("sourceUrl", record.sourceUrl)
                .put("licenseName", record.licenseName)
                .put("licenseUrl", record.licenseUrl)
                .put("approved", record.approved)
                .put("approvedAtEpochMillis", record.approvedAtEpochMillis))
        }
        val temporary = File.createTempFile("capri-model-catalogue-", ".tmp", appFilesDirectory)
        try {
            FileOutputStream(temporary).use { output ->
                output.write(JSONObject().put("version", 1).put("models", array).toString().toByteArray(Charsets.UTF_8))
                output.fd.sync()
            }
            try {
                Files.move(
                    temporary.toPath(),
                    catalogueFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE
                )
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                Files.move(
                    temporary.toPath(),
                    catalogueFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING
                )
            }
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }

    private fun isHttpsUrl(value: String): Boolean =
        value.trim().startsWith("https://", ignoreCase = true) &&
            runCatching { java.net.URI(value.trim()).host?.isNotBlank() == true }.getOrDefault(false)

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(1024 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    companion object {
        private const val CATALOGUE_NAME = "capri-local-models.json"
    }
}
