package dev.capri.companion

import java.util.Locale

/**
 * Recognizes direct avatar-mode commands from the normal chat composer.
 * The same parser can be used for typed text or a future speech transcript.
 */
object CapriAvatarCommandParser {
    private val leadingName = Regex("""^(?:hey\\s+)?capri[\\s,:-]+""", RegexOption.IGNORE_CASE)
    private val trailingPunctuation = Regex("""[.!?]+$""")
    private val commandPatterns = listOf(
        Regex("""^(?:please\\s+)?(?:can you\\s+)?(?:switch|change|set)\\s+(?:the\\s+)?(?:avatar\\s+)?(?:to\\s+)?(normal|maid|cat|nsfw)(?:\\s+(?:avatar|mode))?$"""),
        Regex("""^(?:please\\s+)?(?:can you\\s+)?(?:switch|change|set)\\s+(?:the\\s+)?avatar\\s+to\\s+(normal|maid|cat|nsfw)$"""),
        Regex("""^(?:please\\s+)?(?:put on|wear)\\s+(normal|maid|cat|nsfw)(?:\\s+(?:avatar|outfit|mode))?$""")
    )

    fun parse(message: String): CapriAvatarMode? {
        val normalized = message.trim()
            .replace(leadingName, "")
            .replace(trailingPunctuation, "")
            .trim()
            .lowercase(Locale.ROOT)

        val modeName = commandPatterns.firstNotNullOfOrNull { pattern ->
            pattern.matchEntire(normalized)?.groupValues?.getOrNull(1)
        } ?: return null

        return when (modeName) {
            "normal" -> CapriAvatarMode.NORMAL
            "maid" -> CapriAvatarMode.MAID
            "cat" -> CapriAvatarMode.CAT
            "nsfw" -> CapriAvatarMode.NSFW
            else -> null
        }
    }
}
