package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CapriDisplayProfileTest {
    @Test
    fun requests120OnlyAtTheCurrentNativeResolution() {
        val modes = listOf(
            CapriDisplayMode(3040, 1440, 60f, 1),
            CapriDisplayMode(3040, 1440, 120f, 2),
            CapriDisplayMode(1920, 1080, 144f, 3)
        )
        assertEquals(2, CapriDisplayProfile.choose120Mode(3040, 1440, modes)?.modeId)
    }

    @Test
    fun doesNotRequestAnUnsupportedRefreshRate() {
        val modes = listOf(CapriDisplayMode(3040, 1440, 60f, 1))
        assertNull(CapriDisplayProfile.choose120Mode(3040, 1440, modes))
    }

    @Test
    fun doesNotSwitchTo120AtAnotherResolution() {
        val modes = listOf(CapriDisplayMode(1920, 1080, 120f, 2))
        assertNull(CapriDisplayProfile.choose120Mode(3040, 1440, modes))
    }
}
