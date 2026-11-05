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

    @Test fun profanityStylesProduceDistinctSamples() {
        val samples = ProfanityStyle.entries.map { CapriPersonality.sample(ActingMode.GLEEFUL_MISCHIEF, it) }
        assertEquals(3, samples.toSet().size)
        assertTrue(samples[0].contains("fun") && !samples[0].contains("fuck"))
        assertTrue(samples[1].contains("fucking"))
        assertTrue(samples[2].contains("fucked-up"))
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

    @Test fun profanityStylesAreDistinctAndConfigurable() {
        assertEquals(3, ProfanityStyle.entries.size)
        assertTrue(ProfanityStyle.NATURAL.instruction.contains("freely"))
        assertTrue(ProfanityStyle.UNFILTERED.instruction.contains("broad"))
        assertNotEquals(ProfanityStyle.LIGHT.instruction, ProfanityStyle.UNFILTERED.instruction)
    }

    @Test fun systemPromptIncludesSelectedLanguageStyleAndVoiceExamples() {
        val natural = CapriSystemPrompt.build(ProfanityStyle.NATURAL)
        val unfiltered = CapriSystemPrompt.build(ProfanityStyle.UNFILTERED)
        assertTrue(natural.contains(ProfanityStyle.NATURAL.instruction))
        assertTrue(unfiltered.contains(ProfanityStyle.UNFILTERED.instruction))
        assertTrue(natural.contains("fucking fun"))
        assertTrue(natural.contains("JUDGMENT AND TRUST"))
    }

    @Test fun gatewayBaseAddressBuildsAllRoutes() {
        val endpoint = "https://brain.example"
        assertEquals("https://brain.example/health", CapriGatewayUrl.health(endpoint))
        assertEquals("https://brain.example/v1/status", CapriGatewayUrl.status(endpoint))
        assertEquals("https://brain.example/v1/chat/completions", CapriGatewayUrl.chat(endpoint))
    }

    @Test fun gatewayKnownEndpointSuffixesNormalizeConsistently() {
        val endpoints = listOf(
            "https://brain.example/health",
            "https://brain.example/v1/status",
            "https://brain.example/v1/chat/completions",
            "https://brain.example/"
        )
        endpoints.forEach { endpoint ->
            assertEquals("https://brain.example/health", CapriGatewayUrl.health(endpoint))
            assertEquals("https://brain.example/v1/status", CapriGatewayUrl.status(endpoint))
            assertEquals("https://brain.example/v1/chat/completions", CapriGatewayUrl.chat(endpoint))
        }
    }

    @Test fun gatewayNormalizationTrimsWhitespaceAndTrailingSlashes() {
        assertEquals("https://brain.example/v1/status", CapriGatewayUrl.status("  https://brain.example///  "))
    }


    @Test fun systemPromptIncludesCyberpunkVoiceAndContextualLibidoInitiative() {
        val prompt = CapriSystemPrompt.build(libidoLevel = 5)
        assertTrue(prompt.contains("choom/choomba/choombatta"))
        assertTrue(prompt.contains("preem"))
        assertTrue(prompt.contains("roughly half"))
        assertTrue(prompt.contains("Libido is not consent"))
        assertTrue(prompt.contains("separate owner enablement"))
    }
    @Test fun libidoLevelsHaveDistinctCalibration() {
        assertTrue(CapriSystemPrompt.build(libidoLevel = 1).contains("rare affectionate kiss sound effect"))
        assertTrue(CapriSystemPrompt.build(libidoLevel = 2).contains("soft affection"))
        assertTrue(CapriSystemPrompt.build(libidoLevel = 3).contains("suggestive banter"))
        assertTrue(CapriSystemPrompt.build(libidoLevel = 4).contains("quite flirtatious"))
        assertTrue(CapriSystemPrompt.build(libidoLevel = 5).contains("roughly half"))
        assertTrue(CapriSystemPrompt.build().contains("cunt"))
        assertTrue(CapriSystemPrompt.build().contains("twat"))
    }
}
