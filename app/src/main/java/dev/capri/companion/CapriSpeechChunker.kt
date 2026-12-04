package dev.capri.companion

/**
 * Breaks a completed reply into natural speech units so Kokoro can begin
 * synthesis/playback before the entire reply has been synthesized.
 * This is incremental TTS for an already-received reply, not token streaming
 * from the language model.
 */
internal object CapriSpeechChunker {
    const val DEFAULT_MAX_CHARS = 220

    fun split(text: String, maxChars: Int = DEFAULT_MAX_CHARS): List<String> {
        require(maxChars >= 40) { "Speech chunks must allow at least 40 characters." }
        val normalized = text.trim().replace(Regex("\\s+"), " ")
        if (normalized.isEmpty()) return emptyList()
        if (normalized.length <= maxChars) return listOf(normalized)

        val sentences = Regex("(?<=[.!?…])\\s+").split(normalized)
        val chunks = mutableListOf<String>()
        var current = StringBuilder()

        fun flush() {
            if (current.isNotEmpty()) {
                chunks += current.toString().trim()
                current = StringBuilder()
            }
        }

        for (sentence in sentences) {
            if (sentence.length > maxChars) {
                flush()
                var remaining = sentence.trim()
                while (remaining.length > maxChars) {
                    var cut = remaining.lastIndexOf(' ', maxChars)
                    if (cut < maxChars / 2) cut = maxChars
                    chunks += remaining.substring(0, cut).trim()
                    remaining = remaining.substring(cut).trim()
                }
                if (remaining.isNotEmpty()) {
                    if (current.isNotEmpty()) current.append(' ')
                    current.append(remaining)
                }
                continue
            }
            val needed = if (current.isEmpty()) sentence.length else current.length + 1 + sentence.length
            if (needed > maxChars) flush()
            if (current.isNotEmpty()) current.append(' ')
            current.append(sentence)
        }
        flush()
        return chunks.filter { it.isNotBlank() }
    }
}
