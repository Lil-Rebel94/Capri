package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CapriQuickCommandTest {
    @Test fun opensAndClosesProfile() {
        assertEquals(CapriQuickCommand.Request(CapriQuickCommand.Kind.OPEN_PROFILE),
            CapriQuickCommand.parse("open profile"))
        assertEquals(CapriQuickCommand.Request(CapriQuickCommand.Kind.CLOSE_PROFILE),
            CapriQuickCommand.parse("hide profile"))
    }

    @Test fun setsOnlyValidRelicLevels() {
        assertEquals(CapriQuickCommand.Request(CapriQuickCommand.Kind.SET_RELIC, 3),
            CapriQuickCommand.parse("set relic to 3"))
        assertEquals(CapriQuickCommand.Request(CapriQuickCommand.Kind.SET_RELIC, 5),
            CapriQuickCommand.parse("Relic level 5"))
        assertNull(CapriQuickCommand.parse("set relic to 6"))
    }

    @Test fun opensVoiceAndControlsRuntime() {
        assertEquals(CapriQuickCommand.Request(CapriQuickCommand.Kind.OPEN_VOICE),
            CapriQuickCommand.parse("open voice settings"))
        assertEquals(CapriQuickCommand.Request(CapriQuickCommand.Kind.POWER_ON),
            CapriQuickCommand.parse("power on Capri"))
        assertEquals(CapriQuickCommand.Request(CapriQuickCommand.Kind.POWER_OFF),
            CapriQuickCommand.parse("shutdown Capri"))
    }

    @Test fun leavesOrdinaryMessagesAlone() {
        assertNull(CapriQuickCommand.parse("Tell me about the relic"))
        assertNull(CapriQuickCommand.parse("hello Capri"))
    }
}
