package dev.capri.companion

import org.junit.Assert.*
import org.junit.Test

class CapriAvatarModeTest {
    @Test fun allFourModesAreSelectable() {
        assertEquals(listOf("NORMAL", "MAID", "CAT", "NSFW"), CapriAvatarMode.entries.map { it.name })
    }

    @Test fun nsfwRequiresAdultVariant() {
        assertFailsWith<IllegalArgumentException> {
            CapriAvatarModeSettings(CapriAvatarMode.NSFW, adultVariantConfirmed = false)
        }
    }

    @Test fun privatePerformanceIsOptInAndRequiresFiveOfFive() {
        val settings = CapriPrivatePerformanceSettings(enabled = true)
        assertTrue(settings.mayRun(5, avatarAvailable = true, userEnabled = true))
        assertFalse(settings.mayRun(4, avatarAvailable = true, userEnabled = true))
        assertFalse(settings.mayRun(5, avatarAvailable = false, userEnabled = true))
        assertFalse(settings.mayRun(5, avatarAvailable = true, userEnabled = false))
        assertFalse(CapriPrivatePerformanceSettings().mayRun(5, true, true))
    }
}
