package dev.capri.companion

/**
 * Parses only a leading "Capri" wake phrase. A mention later in ordinary
 * speech is not a wake event. This policy is intentionally independent of
 * Android audio APIs so it can be unit-tested without microphone access.
 */
internal object CapriWakePhraseParser {
    data class Match(
        val wakeDetected: Boolean,
        val command: String
    )

    private val wakePattern = Regex(
        """^capri[,.!?;:]?\\s*(.*)$""",
        RegexOption.IGNORE_CASE
    )

    fun parse(transcript: String): Match {
        val normalized = transcript.trim()
        if (normalized.isEmpty()) return Match(false, "")

        val match = wakePattern.matchEntire(normalized)
            ?: return Match(false, "")

        return Match(
            wakeDetected = true,
            command = match.groupValues.getOrNull(1).orEmpty().trim()
        )
    }
}
