package dev.capri.companion

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import java.nio.file.Files

class CapriLocalModelRegistryTest {
    @Test
    fun importedModelIsNotApprovedUntilExplicitReview() {
        val root = Files.createTempDirectory("capri-registry-test").toFile()
        try {
            val models = File(root, "models").apply { mkdirs() }
            val model = File(models, "candidate.gguf").apply { writeBytes(byteArrayOf(0x47, 0x47, 0x55, 0x46, 1, 2, 3)) }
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
            val model = File(models, "candidate.gguf").apply { writeBytes(byteArrayOf(0x47, 0x47, 0x55, 0x46, 1)) }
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
