package dev.capri.companion

import java.io.EOFException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Bounded GGUF header/metadata reader. It does not map tensors, allocate model
 * weights, or execute model content. Values not needed for review are skipped.
 */
object CapriGgufMetadataReader {
    private const val MAX_METADATA_ENTRIES = 100_000L
    private const val MAX_TENSORS = 10_000_000L
    private const val MAX_STRING_BYTES = 4L * 1024L * 1024L
    private const val MAX_ARRAY_ITEMS = 10_000_000L

    data class Metadata(
        val version: Long,
        val tensorCount: Long,
        val metadataCount: Long,
        val modelName: String?,
        val architecture: String?,
        val parameterCount: Long?,
        val contextLength: Long?,
        val fileType: Long?,
        val quantizationVersion: Long?,
        val chatTemplatePresent: Boolean,
        val chatTemplateCharacters: Int
    )

    fun read(file: java.io.File): Metadata {
        require(file.isFile && file.length() >= 24L) { "GGUF file is missing or too small." }
        RandomAccessFile(file, "r").use { input ->
            val magic = ByteArray(4)
            input.readFully(magic)
            require(magic.contentEquals(byteArrayOf(0x47, 0x47, 0x55, 0x46))) { "Invalid GGUF magic." }

            val version = readU32(input)
            require(version in 2L..3L) { "Unsupported GGUF version: $version" }
            val tensors = readU64(input)
            val metadataEntries = readU64(input)
            require(tensors in 0..MAX_TENSORS) { "GGUF tensor count is outside safe limits." }
            require(metadataEntries in 0..MAX_METADATA_ENTRIES) { "GGUF metadata count is outside safe limits." }

            var modelName: String? = null
            var architecture: String? = null
            var parameterCount: Long? = null
            var contextLength: Long? = null
            var fileType: Long? = null
            var quantizationVersion: Long? = null
            var templateLength = 0

            repeat(metadataEntries.toInt()) {
                val key = readString(input)
                val type = readU32(input)
                when (key) {
                    "general.name" -> modelName = readStringValue(input, type)
                    "general.architecture" -> architecture = readStringValue(input, type)
                    "tokenizer.chat_template" -> templateLength = readStringValue(input, type)?.length ?: 0
                    "general.parameter_count" -> parameterCount = readLongValue(input, type)
                    "general.file_type" -> fileType = readLongValue(input, type)
                    "general.quantization_version" -> quantizationVersion = readLongValue(input, type)
                    else -> {
                        val arch = architecture
                        if (arch != null && key == "$arch.context_length") {
                            contextLength = readLongValue(input, type)
                        } else {
                            skipValue(input, type, 0)
                        }
                    }
                }
                if (input.filePointer > input.length()) throw EOFException("GGUF metadata exceeds file length.")
            }

            // Some architecture-specific keys precede general.architecture. A
            // second pass is intentionally avoided; report only values found in order.
            return Metadata(
                version, tensors, metadataEntries, modelName, architecture,
                parameterCount, contextLength, fileType, quantizationVersion,
                templateLength > 0, templateLength
            )
        }
    }

    private fun readStringValue(input: RandomAccessFile, type: Long): String? =
        if (type == 8L) readString(input) else {
            skipValue(input, type, 0)
            null
        }

    private fun readLongValue(input: RandomAccessFile, type: Long): Long? = when (type) {
        0L -> readU8(input)
        1L -> input.readByte().toLong()
        2L -> readU16(input)
        3L -> readI16(input).toLong()
        4L -> readU32(input)
        5L -> readI32(input).toLong()
        10L -> readU64(input)
        11L -> readI64(input)
        else -> {
            skipValue(input, type, 0)
            null
        }
    }

    private fun skipValue(input: RandomAccessFile, type: Long, depth: Int) {
        require(depth <= 1) { "Nested GGUF metadata arrays are not supported." }
        val bytes = when (type) {
            0L, 1L, 7L -> 1L
            2L, 3L -> 2L
            4L, 5L, 6L -> 4L
            10L, 11L, 12L -> 8L
            8L -> {
                val length = readU64(input)
                require(length in 0..MAX_STRING_BYTES) { "GGUF metadata string exceeds safe limits." }
                length
            }
            9L -> {
                val elementType = readU32(input)
                val count = readU64(input)
                require(count in 0..MAX_ARRAY_ITEMS) { "GGUF metadata array exceeds safe limits." }
                if (elementType == 8L) {
                    repeat(count.toInt()) {
                        val length = readU64(input)
                        require(length in 0..MAX_STRING_BYTES) { "GGUF metadata string exceeds safe limits." }
                        skipBytesChecked(input, length)
                    }
                    return
                }
                val elementSize = when (elementType) {
                    0L, 1L, 7L -> 1L
                    2L, 3L -> 2L
                    4L, 5L, 6L -> 4L
                    10L, 11L, 12L -> 8L
                    else -> throw IllegalArgumentException("Unsupported GGUF array element type: $elementType")
                }
                require(count == 0L || elementSize <= Long.MAX_VALUE / count) { "GGUF array size overflow." }
                elementSize * count
            }
            else -> throw IllegalArgumentException("Unsupported GGUF metadata type: $type")
        }
        skipBytesChecked(input, bytes)
    }

    private fun readString(input: RandomAccessFile): String {
        val length = readU64(input)
        require(length in 0..MAX_STRING_BYTES && length <= input.length() - input.filePointer) {
            "GGUF string length is invalid."
        }
        val bytes = ByteArray(length.toInt())
        input.readFully(bytes)
        return bytes.toString(Charsets.UTF_8)
    }

    private fun skipBytesChecked(input: RandomAccessFile, count: Long) {
        require(count >= 0L && count <= input.length() - input.filePointer) {
            "GGUF metadata points beyond end of file."
        }
        input.seek(input.filePointer + count)
    }

    private fun readU8(input: RandomAccessFile): Long = input.readUnsignedByte().toLong()
    private fun readU16(input: RandomAccessFile): Long = java.lang.Short.toUnsignedLong(
        java.lang.Short.reverseBytes(input.readShort())
    )
    private fun readI16(input: RandomAccessFile): Short = java.lang.Short.reverseBytes(input.readShort())
    private fun readU32(input: RandomAccessFile): Long = Integer.toUnsignedLong(
        Integer.reverseBytes(input.readInt())
    )
    private fun readI32(input: RandomAccessFile): Int = Integer.reverseBytes(input.readInt())
    private fun readU64(input: RandomAccessFile): Long {
        val value = java.lang.Long.reverseBytes(input.readLong())
        require(value >= 0L) { "GGUF unsigned integer exceeds supported file limits." }
        return value
    }
    private fun readI64(input: RandomAccessFile): Long = java.lang.Long.reverseBytes(input.readLong())
}
