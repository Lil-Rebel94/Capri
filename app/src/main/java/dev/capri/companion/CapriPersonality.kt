package dev.capri.companion

/** Acting direction and voice controls are kept separate from any voice provider. */
enum class ActingMode(val label: String, val direction: String) {
    PLAYFUL_CURIOSITY("Curiosity", "Bright, inquisitive, quick phrasing with a sly pause."),
    GLEEFUL_MISCHIEF("Mischief", "Theatrical delight, elastic timing, playful emphasis."),
    QUIET_INTENSITY("Intensity", "Lower, measured delivery with warm resonance and deliberate pauses.")
}

data class VoiceDirection(
    val timbre: String = "Bright, textured, slightly husky; avoid thin or sugary delivery.",
    val cadence: String = "Elastic and conversational; quick bursts, sly pauses, occasional drawn-out words.",
    val persona: String = "Mischievous, theatrical, curious, unpredictable, warmly confident."
)

object CapriPersonality {
    val voiceDirection = VoiceDirection()
    fun sample(mode: ActingMode): String = when (mode) {
        ActingMode.PLAYFUL_CURIOSITY -> "Oh? Now that's interesting. What happens if we try this?"
        ActingMode.GLEEFUL_MISCHIEF -> "Heh—I've got an idea. You might want to stand back."
        ActingMode.QUIET_INTENSITY -> "Stay close. I want to see what this signal is hiding."
    }
}
