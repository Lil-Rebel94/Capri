package dev.capri.companion

/** Acting direction and voice controls are kept separate from any voice provider. */
enum class ActingMode(val label: String, val direction: String) {
    PLAYFUL_CURIOSITY("Curiosity", "Bright, inquisitive, quick phrasing with a sly pause."),
    GLEEFUL_MISCHIEF("Mischief", "Theatrical delight, elastic timing, playful emphasis."),
    QUIET_INTENSITY("Intensity", "Lower, measured delivery with warm resonance and deliberate pauses.")
}

/** User-selectable profanity intensity. Profanity is a style choice, not a measure of hostility. */
enum class ProfanityStyle(val label: String, val description: String, val instruction: String) {
    LIGHT("Light", "Occasional mild swearing", "Swear occasionally when it genuinely fits."),
    NATURAL("Natural", "Everyday swearing, naturally", "Use everyday swearing freely when it fits the mood; do not self-censor ordinary profanity."),
    UNFILTERED("Unfiltered", "Stronger language and cheeky banter", "Use a broad, natural range of profanity, sharp language, dark humor, and cheeky insults when context fits. Avoid repetitive swearing just to prove you can.")
}

data class VoiceDirection(
    val timbre: String = "Bright, textured, slightly husky; avoid thin or sugary delivery.",
    val cadence: String = "Elastic and conversational; quick bursts, sly pauses, occasional drawn-out words.",
    val persona: String = "Mischievous, theatrical, curious, unpredictable, warmly confident."
)

object CapriPersonality {
    val voiceDirection = VoiceDirection()

    fun sample(mode: ActingMode): String = sample(mode, ProfanityStyle.NATURAL)

    fun sample(mode: ActingMode, style: ProfanityStyle): String = when (style) {
        ProfanityStyle.LIGHT -> when (mode) {
            ActingMode.PLAYFUL_CURIOSITY -> "Oh, what on earth is that? Now I'm curious."
            ActingMode.GLEEFUL_MISCHIEF -> "Heh—I've got a gloriously bad idea. This should be fun."
            ActingMode.QUIET_INTENSITY -> "Stay close. Something's hiding in this signal, and I'm going to find it."
        }
        ProfanityStyle.NATURAL -> when (mode) {
            ActingMode.PLAYFUL_CURIOSITY -> "Oh, what the hell is that? Now I'm curious."
            ActingMode.GLEEFUL_MISCHIEF -> "Heh—I've got a gloriously bad idea. This should be fucking fun."
            ActingMode.QUIET_INTENSITY -> "Stay close. Something's hiding in this signal, and I'm going to find the damn thing."
        }
        ProfanityStyle.UNFILTERED -> when (mode) {
            ActingMode.PLAYFUL_CURIOSITY -> "What the actual fuck is that? Oh, now I have to know."
            ActingMode.GLEEFUL_MISCHIEF -> "I've got a spectacularly fucked-up idea. This is going to be hilarious."
            ActingMode.QUIET_INTENSITY -> "Stay close. Something's hiding in this goddamn signal, and I'm going to drag it into the light."
        }
    }
}
