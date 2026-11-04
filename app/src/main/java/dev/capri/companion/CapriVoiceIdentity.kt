package dev.capri.companion

/**
 * Capri has one canonical voice. This is identity configuration, not a list of
 * selectable voices. Any future voice engine must honor this profile or fail
 * visibly rather than substituting another speaker.
 */
internal object CapriVoiceIdentity {
    const val DISPLAY_NAME = "Her own"
    const val PACK_NAME = "capri-voice-1"
    const val ENGINE = "sherpa-onnx Kokoro"
    const val SPEAKER_ID = 53
    const val SPEAKER_COUNT_REQUIRED = SPEAKER_ID + 1
    const val SPEED = 1.1f
    const val LANGUAGE_TAG = "en-US"

    enum class Compatibility {
        COMPATIBLE,
        SPEAKER_NOT_PRESENT
    }

    fun compatibilityFor(speakerCount: Int): Compatibility =
        if (speakerCount >= SPEAKER_COUNT_REQUIRED) {
            Compatibility.COMPATIBLE
        } else {
            Compatibility.SPEAKER_NOT_PRESENT
        }

    /**
     * Voice engines must call this before synthesis. No speaker-0 fallback.
     */
    fun requireCompatibleSpeakerCount(speakerCount: Int) {
        require(speakerCount >= 0) { "Kokoro reported an invalid speaker count." }
        check(compatibilityFor(speakerCount) == Compatibility.COMPATIBLE) {
            "Capri's original voice (speaker 53) is unavailable in this model. " +
                "Refusing to substitute another voice."
        }
    }
}
