package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriPersonalityTest {
    @Test fun allActingModesHaveDistinctSamples() {
        val samples = ActingMode.entries.map(CapriPersonality::sample)
        assertEquals(3, samples.toSet().size)
        assertTrue(samples.all { it.isNotBlank() })
    }
    @Test fun modesCoverThreeIntendedActingStyles() {
        assertEquals(3, ActingMode.entries.size)
        assertNotEquals(CapriPersonality.sample(ActingMode.PLAYFUL_CURIOSITY),
            CapriPersonality.sample(ActingMode.QUIET_INTENSITY))
    }
    @Test fun voiceDirectionIsProviderIndependent() {
        val direction = CapriPersonality.voiceDirection
        assertTrue(direction.timbre.isNotBlank())
        assertTrue(direction.cadence.isNotBlank())
        assertTrue(direction.persona.isNotBlank())
    }
}
