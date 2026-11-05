package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Test

class CapriRelicAvatarMappingTest {
    @Test
    fun mapsRelicLevelsToAgreedMainPortraits() {
        assertEquals("NORMAL", CapriRelicAvatarMapping.modeForLevel(1))
        assertEquals("NORMAL", CapriRelicAvatarMapping.modeForLevel(2))
        assertEquals("MAID", CapriRelicAvatarMapping.modeForLevel(3))
        assertEquals("CAT", CapriRelicAvatarMapping.modeForLevel(4))
        assertEquals("NSFW", CapriRelicAvatarMapping.modeForLevel(5))
    }

    @Test
    fun clampsOutOfRangeRelicLevels() {
        assertEquals("NORMAL", CapriRelicAvatarMapping.modeForLevel(0))
        assertEquals("NSFW", CapriRelicAvatarMapping.modeForLevel(6))
    }

    @Test
    fun secondaryPortraitAlwaysRemainsNormal() {
        assertEquals("NORMAL", CapriRelicAvatarMapping.SECONDARY_PORTRAIT_MODE)
    }
}
