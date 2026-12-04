package dev.capri.companion

/** Keeps the agreed five-step Relic selector mapped to the main avatar only. */
internal object CapriRelicAvatarMapping {
    const val SECONDARY_PORTRAIT_MODE = "NORMAL"

    fun modeForLevel(level: Int): String = when (level.coerceIn(1, 5)) {
        1 -> "CORE"
        2 -> "NORMAL"
        3 -> "MAID"
        4 -> "CAT"
        else -> "NSFW"
    }
}
