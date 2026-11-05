package dev.capri.companion

/**
 * Recognizes explicit owner requests for a vocal performance.
 *
 * This is intent routing only. It does not claim that the current Kokoro
 * speech engine can yet produce non-speech moans or melodic singing.
 */
internal object CapriVocalCommand {
    enum class Kind { MOAN, SING }

    data class Request(
        val kind: Kind,
        /** Optional song title or owner-provided singing direction. */
        val direction: String = ""
    )

    private val moanPatterns = listOf(
        Regex("""^(?:please\s+)?moan(?:\s+for\s+me)?(?:\s+please)?[.!?]*$""", RegexOption.IGNORE_CASE),
        Regex("""^let\s+me\s+hear\s+you\s+moan[.!?]*$""", RegexOption.IGNORE_CASE),
        Regex("""^give\s+me\s+a\s+moan[.!?]*$""", RegexOption.IGNORE_CASE)
    )

    private val singPattern = Regex(
        """^(?:please\s+)?(?:sing(?:\s+for\s+me)?|sing\s+me\s+(.+)|sing\s+(.+)|can\s+you\s+sing(?:\s+(.+))?)(?:\s+please)?[.!?]*$""",
        RegexOption.IGNORE_CASE
    )

    fun parse(command: String): Request? {
        val normalized = command.trim().replace(Regex("""\s+"""), " ")
        if (normalized.isEmpty()) return null
        if (moanPatterns.any { it.matches(normalized) }) {
            return Request(Kind.MOAN)
        }
        val match = singPattern.matchEntire(normalized) ?: return null
        val direction = (match.groups[1]?.value
            ?: match.groups[2]?.value
            ?: match.groups[3]?.value
            ?: "").trim().trimEnd('.', '!', '?')
        return Request(Kind.SING, direction)
    }
}
