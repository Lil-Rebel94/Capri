package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriWantedProfileTest {
    @Test
    fun profileBecomesWantedAfterThreeDistinctFictionalHacks() {
        val state = CapriWantedProfileState()
            .recordHackedDevices(listOf("device-a", "device-b"))

        assertFalse(state.isWanted)
        assertEquals("Hacking (2 devices)", state.profileRows()[1].second)
        assertEquals("Not wanted", state.wantedFor)
        assertEquals(0, state.bountyEddies)

        val wanted = state.recordHackedDevices(listOf("device-c"))
        assertTrue(wanted.isWanted)
        assertEquals("Hacking", wanted.wantedFor)
        assertEquals(1_500, wanted.bountyEddies)
        assertEquals("Hacking (3 devices)", wanted.profileRows()[1].second)
    }

    @Test
    fun duplicateDeviceEventsDoNotIncreaseWantedLevelOrBounty() {
        val state = CapriWantedProfileState()
            .recordHackedDevices(listOf("device-a", "device-b", "device-c", "device-a"))

        assertEquals(3, state.successfulHackCount)
        assertEquals(1_500, state.bountyEddies)
    }

    @Test
    fun bountyRisesForEachAdditionalUniqueDevice() {
        val state = CapriWantedProfileState()
            .recordHackedDevices(listOf("a", "b", "c", "d"))

        assertEquals(2_000, state.bountyEddies)
    }

    @Test
    fun invalidDeviceIdentifiersAreIgnored() {
        val state = CapriWantedProfileState()
            .recordHackedDevices(listOf("valid-id", "contains spaces", "", "../bad"))

        assertEquals(setOf("valid-id"), state.hackedDeviceIds)
    }

    @Test
    fun roleplayMarkersAreRemovedFromVisibleReplyAndExtracted() {
        val parsed = CapriRoleplayEventParser.parse(
            "Heh, got it.\n[[CAPRI_EVENT:HACKED_DEVICE:device-42]]\nThat makes three."
        )

        assertEquals("Heh, got it.\nThat makes three.", parsed.visibleText)
        assertEquals(listOf("device-42"), parsed.hackedDeviceIds)
    }

    @Test
    fun ordinaryConversationDoesNotCreateProfileEvents() {
        val parsed = CapriRoleplayEventParser.parse("I like hacking in games.")

        assertEquals("I like hacking in games.", parsed.visibleText)
        assertTrue(parsed.hackedDeviceIds.isEmpty())
    }
}
