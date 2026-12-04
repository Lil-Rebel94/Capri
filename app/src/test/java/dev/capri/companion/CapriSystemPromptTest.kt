package dev.capri.companion

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriSystemPromptTest {
    @Test
    fun everyRelicLevelHasItsOwnCharacterInstruction() {
        val prompts = (1..5).map { CapriSystemPrompt.build(ProfanityStyle.NATURAL, it) }
        prompts.forEachIndexed { index, prompt ->
            assertTrue(prompt.contains("Current owner-selected relic level: ${index + 1}/5"))
        }
        assertTrue(prompts[0].contains("Level 1: nonsexual"))
        assertTrue(prompts[1].contains("Level 2: soft affection"))
        assertTrue(prompts[2].contains("Level 3: more teasing"))
        assertTrue(prompts[3].contains("Level 4: quite flirtatious"))
        assertTrue(prompts[4].contains("Level 5: boldly flirtatious"))
        assertFalse(prompts[0].contains("Level 5: boldly flirtatious"))
    }

    @Test
    fun profanityStyleIsIncludedInTheSharedBrainPrompt() {
        val light = CapriSystemPrompt.build(ProfanityStyle.LIGHT, 2)
        val unfiltered = CapriSystemPrompt.build(ProfanityStyle.UNFILTERED, 2)
        assertTrue(light.contains(ProfanityStyle.LIGHT.instruction))
        assertTrue(unfiltered.contains(ProfanityStyle.UNFILTERED.instruction))
        assertFalse(light.contains(ProfanityStyle.UNFILTERED.instruction))
    }
    @Test
    fun compactPhonePromptRetainsRelicAndPersonalityWithoutLongReferenceSections() {
        val levelOne = CapriSystemPrompt.buildCompact(ProfanityStyle.LIGHT, 1)
        val levelFive = CapriSystemPrompt.buildCompact(ProfanityStyle.UNFILTERED, 5)
        assertTrue(levelOne.contains("Relic level 1/5"))
        assertTrue(levelOne.contains("friendly and nonsexual"))
        assertTrue(levelOne.contains(ProfanityStyle.LIGHT.instruction))
        assertTrue(levelFive.contains("Relic level 5/5"))
        assertTrue(levelFive.contains("boldly flirtatious"))
        assertTrue(levelFive.contains(ProfanityStyle.UNFILTERED.instruction))
        assertFalse(levelOne.contains("SECURITY RESEARCH AND ADVERSARIAL TESTING"))
    }

}
