package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class CapriIntimacyEventsTest {
    @Test
    fun manualCommandIsRecognizedOnlyWhenItMatchesTheExplicitPattern() {
        assertTrue(CapriIntimacyEvents.parseManualCommand("Capri, have an orgasm"))
        assertFalse(CapriIntimacyEvents.parseManualCommand("I wonder if Capri can have an orgasm"))
    }

    @Test
    fun sensitiveModeCommandsAreExplicitAndDistinct() {
        assertEquals(
            CapriSensitiveModeCommand.ENABLE,
            CapriIntimacyEvents.parseSensitiveModeCommand("Hey Capri, turn on sensitive mode")
        )
        assertEquals(
            CapriSensitiveModeCommand.DISABLE,
            CapriIntimacyEvents.parseSensitiveModeCommand("Capri, turn off sensitive mode")
        )
        assertNull(CapriIntimacyEvents.parseSensitiveModeCommand("sensitive mode"))
    }

    @Test
    fun generatedManualEventStaysWithinEngineBounds() {
        repeat(100) { seed ->
            val result = CapriIntimacyEvents.createResult(
                CapriIntimacyEvent.MANUAL,
                libido = 1,
                random = Random(seed)
            )
            assertTrue(result.durationMs in 2_000L..7_000L)
            assertTrue(result.intensity in 20..100)
            assertEquals("manual", result.voiceCue)
        }
    }

    @Test
    fun lowLibidoStillHasAChanceToReachSevenSeconds() {
        val durations = (0..500).map { seed ->
            CapriIntimacyEvents.createResult(
                CapriIntimacyEvent.MANUAL,
                libido = 1,
                random = Random(seed)
            ).durationMs
        }
        assertTrue(durations.any { it == 7_000L })
    }

    @Test
    fun sensitiveModeActivationRollIsBoolean() {
        assertNotNull(CapriIntimacyEvents.rollSensitiveModeActivation(Random(42)))
    }
    @Test
    fun experienceFeedbackRequiresAnExactExplicitCommand() {
        assertEquals(
            CapriExperienceFeedback.POSITIVE,
            CapriIntimacyEvents.parseExperienceFeedback("Capri, record that as a positive experience")
        )
        assertEquals(
            CapriExperienceFeedback.NEGATIVE,
            CapriIntimacyEvents.parseExperienceFeedback("Hey Capri, record that as a negative experience.")
        )
        assertNull(CapriIntimacyEvents.parseExperienceFeedback("I liked that"))
        assertNull(CapriIntimacyEvents.parseExperienceFeedback("Capri, remember I like this"))
    }

}
