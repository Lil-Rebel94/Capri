package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CapriVoiceIdentityTest {
    @Test fun canonicalVoiceIsTheDesktopHerOwnPreset() {
        assertEquals("Her own", CapriVoiceIdentity.DISPLAY_NAME)
        assertEquals("capri-voice-1", CapriVoiceIdentity.PACK_NAME)
        assertEquals("sherpa-onnx Kokoro", CapriVoiceIdentity.ENGINE)
        assertEquals(53, CapriVoiceIdentity.SPEAKER_ID)
        assertEquals(1.1f, CapriVoiceIdentity.SPEED)
        assertEquals("en-US", CapriVoiceIdentity.LANGUAGE_TAG)
    }

    @Test fun requiresAtLeast54SpeakersForSpeaker53() {
        assertEquals(
            CapriVoiceIdentity.Compatibility.SPEAKER_NOT_PRESENT,
            CapriVoiceIdentity.compatibilityFor(53)
        )
        assertEquals(
            CapriVoiceIdentity.Compatibility.COMPATIBLE,
            CapriVoiceIdentity.compatibilityFor(54)
        )
    }

    @Test fun rejectsMissingVoiceInsteadOfFallingBackToSpeakerZero() {
        assertThrows(IllegalStateException::class.java) {
            CapriVoiceIdentity.requireCompatibleSpeakerCount(53)
        }
    }

    @Test fun acceptsTheCanonicalSpeakerWhenPresent() {
        CapriVoiceIdentity.requireCompatibleSpeakerCount(54)
    }

    @Test fun rejectsInvalidSpeakerCount() {
        assertThrows(IllegalArgumentException::class.java) {
            CapriVoiceIdentity.requireCompatibleSpeakerCount(-1)
        }
    }
}
