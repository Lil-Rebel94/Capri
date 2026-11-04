package dev.capri.companion

/**
 * User-selected companion interaction intensity.
 *
 * This is a preference signal for tone and conversational initiative,
 * not consent to ignore a user's boundaries or to generate explicit content.
 */
enum class CapriMoodLevel(
    val bars: Int,
    val label: String,
    val behavior: String,
    val mayInitiatePlayfulFlirting: Boolean
) {
    WORK_FOCUS(1, "Work focus", "Keep conversation practical, calm, and task-focused.", false),
    WARM(2, "Warm", "Be affectionate and lightly playful without steering toward flirtation.", false),
    PLAYFUL(3, "Playful", "Allow flirtatious banter and playful energy while keeping work on track.", false),
    FLIRTY(4, "Flirty", "Use more confident flirtation when the conversation naturally invites it.", false),
    SPICY(5, "Spicy", "May initiate playful, suggestive late-night banter when the user has selected this level.", true);

    companion object {
        fun fromBars(value: Int): CapriMoodLevel =
            entries.firstOrNull { it.bars == value.coerceIn(1, 5) } ?: WORK_FOCUS
    }
}
