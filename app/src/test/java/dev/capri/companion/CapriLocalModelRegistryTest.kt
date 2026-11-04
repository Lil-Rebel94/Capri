package dev.capri.companion

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import java.nio.file.Files
import java.io.ByteArrayOutputStream

class CapriLocalModelRegistryTest {
    @Test
    fun importedModelIsNotApprovedUntilExplicitReview() {
        val root = Files.createTempDirectory("capri-registry-test").toFile()
        try {
            val models = File(root, "models").apply { mkdirs() }
            val model = File(models, "candidate.gguf").apply { writeBytes(validGguf()) }
            val hash = model.sha256()
            val importerResult = CapriGgufModelImporter.ImportResult(model, model.length(), hash)
            val registry = CapriLocalModelRegistry(root)

            registry.registerImport(importerResult)
            assertNull(registry.verifiedApprovedFile(model.name, hash))

            val denied = registry.approve(
                model.name, hash, "Candidate", "https://example.com/model",
                "MIT", "https://example.com/license", ownerConfirmedReview = false
            )
            assertFalse(denied.approved)
            assertNull(registry.verifiedApprovedFile(model.name, hash))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun explicitReviewApprovesOnlyTheExactUnmodifiedFileHash() {
        val root = Files.createTempDirectory("capri-registry-test").toFile()
        try {
            val models = File(root, "models").apply { mkdirs() }
            val model = File(models, "candidate.gguf").apply { writeBytes(byteArrayOf(0x47, 0x47, 0x55, 0x46, 1, 2, 3)) }
            val hash = model.sha256()
            val registry = CapriLocalModelRegistry(root)
            registry.registerImport(CapriGgufModelImporter.ImportResult(model, model.length(), hash))

            val approved = registry.approve(
                model.name, hash, "Candidate RP", "https://example.com/model",
                "Apache-2.0", "https://example.com/license", ownerConfirmedReview = true
            )
            assertTrue(approved.approved)
            assertEquals(model.canonicalFile, registry.verifiedApprovedFile(model.name, hash)?.canonicalFile)

            model.appendBytes(byteArrayOf(9))
            assertNull("Modified model must fail hash verification", registry.verifiedApprovedFile(model.name, hash))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun revokeImmediatelyRemovesLoadEligibility() {
        val root = Files.createTempDirectory("capri-registry-test").toFile()
        try {
            val models = File(root, "models").apply { mkdirs() }
            val model = File(models, "candidate.gguf").apply { writeBytes(validGguf()) }
            val hash = model.sha256()
            val registry = CapriLocalModelRegistry(root)
            registry.registerImport(CapriGgufModelImporter.ImportResult(model, model.length(), hash))
            assertTrue(registry.approve(
                model.name, hash, "Candidate", "https://example.com/model",
                "MIT", "https://example.com/license", true
            ).approved)

            assertTrue(registry.revoke(model.name, hash))
            assertNull(registry.verifiedApprovedFile(model.name, hash))
        } finally {
            root.deleteRecursively()
        }
    }


    private fun validGguf(): ByteArray = ByteArrayOutputStream().apply {
        write(byteArrayOf(0x47, 0x47, 0x55, 0x46))
        u32(3); u64(0); u64(3)
        string("general.architecture"); u32(8); string("llama")
        string("llama.context_length"); u32(4); u32(1024)
        string("tokenizer.chat_template"); u32(8); string("{{ messages }}")
    }.toByteArray()

    private fun ByteArrayOutputStream.u32(value: Long) {
        repeat(4) { index -> write(((value ushr (index * 8)) and 0xff).toInt()) }
    }

    private fun ByteArrayOutputStream.u64(value: Long) {
        repeat(8) { index -> write(((value ushr (index * 8)) and 0xff).toInt()) }
    }

    private fun ByteArrayOutputStream.string(value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        u64(bytes.size.toLong())
        write(bytes)
    }

    private fun File.sha256(): String {
        val digest = MessageDigest.getInstance("SHA-256")
        inputStream().use { input ->
            val buffer = ByteArray(4096)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }
}
