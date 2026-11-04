package dev.capri.companion

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File

class CapriGgufMetadataReaderTest {
    @Test
    fun readsModelIdentityTemplateAndArchitectureContextRegardlessOfKeyOrder() {
        val bytes = ByteArrayOutputStream().apply {
            write(byteArrayOf(0x47, 0x47, 0x55, 0x46))
            u32(3); u64(0); u64(4)
            // Architecture-specific metadata intentionally precedes general.architecture.
            string("llama.context_length"); u32(4); u32(4096)
            string("general.architecture"); u32(8); string("llama")
            string("general.name"); u32(8); string("Test model")
            string("tokenizer.chat_template"); u32(8); string("{{ messages }}")
        }.toByteArray()
        val file = File.createTempFile("capri-gguf-metadata", ".gguf")
        try {
            file.writeBytes(bytes)
            val metadata = CapriGgufMetadataReader.read(file)
            assertEquals(3L, metadata.version)
            assertEquals("Test model", metadata.modelName)
            assertEquals("llama", metadata.architecture)
            assertEquals(4096L, metadata.contextLength)
            assertTrue(metadata.chatTemplatePresent)
            assertEquals("{{ messages }}".length, metadata.chatTemplateCharacters)
        } finally {
            file.delete()
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnsupportedVersion() {
        val bytes = ByteArrayOutputStream().apply {
            write(byteArrayOf(0x47, 0x47, 0x55, 0x46))
            u32(99); u64(0); u64(0)
        }.toByteArray()
        val file = File.createTempFile("capri-gguf-invalid", ".gguf")
        try {
            file.writeBytes(bytes)
            CapriGgufMetadataReader.read(file)
        } finally {
            file.delete()
        }
    }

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
}
