package dev.capri.companion

/**
 * Recognizes explicit owner requests for a vocal performance.
 *
 * This is intent routing only. Routes non-verbal performance requests to the separately hosted vocal engine;
 * generation remains dependent on that engine being configured and listening-tested.
 */
internal object CapriVocalCommand {
    enum class Kind { MOAN, LAUGH, KISS, SIGH, GASP, SING, STOP }

    data class Request(
        val kind: Kind,
        /** Optional song title or owner-provided singing direction. */
        val direction: String = ""
    )

    private val moanPatterns = listOf(
        Regex("""^(?:please\s+)?(?:can\s+you\s+)?moan(?:\s+for\s+me)?(?:\s+please)?[.!?]*$""", RegexOption.IGNORE_CASE),
        Regex("""^(?:please\s+)?(?:let\s+me\s+hear\s+you\s+moan|give\s+me\s+a\s+moan|(?:make|do)\s+(?:a\s+)?moan(?:ing\s+sound)?)(?:\s+please)?[.!?]*$""", RegexOption.IGNORE_CASE)
    )

    private val laughPatterns = listOf(
        Regex("""^(?:please\s+)?(?:laugh|giggle|chuckle)(?:\s+for\s+me)?(?:\s+please)?[.!?]*$""", RegexOption.IGNORE_CASE),
        Regex("""^(?:please\s+)?(?:let\s+me\s+hear\s+you\s+)?(?:laugh|giggle|chuckle)(?:\s+please)?[.!?]*$""", RegexOption.IGNORE_CASE)
    )
    private val kissPatterns = listOf(
        Regex("""^(?:please\s+)?(?:make\s+a\s+)?(?:kiss|smooch)(?:\s+sound)?(?:\s+for\s+me)?(?:\s+please)?[.!?]*$""", RegexOption.IGNORE_CASE),
        Regex("""^(?:please\s+)?blow\s+me\s+a\s+kiss[.!?]*$""", RegexOption.IGNORE_CASE)
    )
    private val sighPatterns = listOf(
        Regex("""^(?:please\s+)?(?:sigh|let\s+out\s+a\s+sigh)(?:\s+for\s+me)?[.!?]*$""", RegexOption.IGNORE_CASE)
    )
    private val gaspPatterns = listOf(
        Regex("""^(?:please\s+)?(?:gasp|make\s+a\s+gasping\s+sound)(?:\s+for\s+me)?[.!?]*$""", RegexOption.IGNORE_CASE)
    )

    private val stopPatterns = listOf(
        Regex("""^(?:please\s+)?(?:stop|stop\s+talking|stop\s+singing|stop\s+moaning|stop\s+laughing|stop\s+giggling|stop\s+kissing|stop\s+vocalizing|quiet|cancel\s+voice)(?:\s+please)?[.!?]*$""", RegexOption.IGNORE_CASE)
    )

    private val simpleSingPattern = Regex(
        """^(?:please\s+)?(?:sing(?:\s+for\s+me)?|can\s+you\s+sing(?:\s+for\s+me)?)(?:\s+please)?[.!?]*$""",
        RegexOption.IGNORE_CASE
    )
    private val directedSingPattern = Regex(
        """^(?:please\s+)?(?:sing(?:\s+me)?|can\s+you\s+sing)\s+(.+?)(?:\s+please)?[.!?]*$""",
        RegexOption.IGNORE_CASE
    )

    fun parse(command: String): Request? {
        val normalized = command.trim().replace(Regex("""\s+"""), " ")
        if (normalized.isEmpty()) return null
        if (stopPatterns.any { it.matches(normalized) }) return Request(Kind.STOP)
        if (moanPatterns.any { it.matches(normalized) }) return Request(Kind.MOAN)
        if (laughPatterns.any { it.matches(normalized) }) return Request(Kind.LAUGH)
        if (kissPatterns.any { it.matches(normalized) }) return Request(Kind.KISS)
        if (sighPatterns.any { it.matches(normalized) }) return Request(Kind.SIGH)
        if (gaspPatterns.any { it.matches(normalized) }) return Request(Kind.GASP)
        if (simpleSingPattern.matches(normalized)) return Request(Kind.SING)
        val directed = directedSingPattern.matchEntire(normalized) ?: return null
        val direction = directed.groupValues[1].trim().trimEnd('.', '!', '?')
        return Request(Kind.SING, direction)
    }
}
