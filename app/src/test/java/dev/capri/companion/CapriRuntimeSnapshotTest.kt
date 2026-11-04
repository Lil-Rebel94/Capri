package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Test

class CapriRuntimeSnapshotTest {
    @Test
    fun displayStateReflectsPersistedRuntimeFlags() {
        assertEquals("STOPPED", CapriRuntimeSnapshot(false, false, false, "stopped", 1).displayState)
        assertEquals("PAUSED", CapriRuntimeSnapshot(true, true, true, "paused", 1).displayState)
        assertEquals("STARTING", CapriRuntimeSnapshot(true, false, false, "starting", 1).displayState)
        assertEquals("ACTIVE", CapriRuntimeSnapshot(true, false, true, "active", 1).displayState)
        assertEquals("UNKNOWN", CapriRuntimeSnapshot(false, false, false, "No recent runtime heartbeat; state is unknown.", 1).displayState)
    }
}
