package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Test

class CapriRuntimeSnapshotTest {
    @Test
    fun heartbeatFreshnessRejectsMissingAndExpiredSnapshots() {
        assertEquals(true, CapriRuntimeSnapshot.isStale(0L, 100_000L))
        assertEquals(false, CapriRuntimeSnapshot.isStale(90_000L, 100_000L))
        assertEquals(true, CapriRuntimeSnapshot.isStale(69_999L, 100_000L))
    }

    @Test
    fun displayStateReflectsPersistedRuntimeFlags() {
        assertEquals("STOPPED", CapriRuntimeSnapshot(false, false, false, "stopped", 1).displayState)
        assertEquals("PAUSED", CapriRuntimeSnapshot(true, true, true, "paused", 1).displayState)
        assertEquals("STARTING", CapriRuntimeSnapshot(true, false, false, "starting", 1).displayState)
        assertEquals("ACTIVE", CapriRuntimeSnapshot(true, false, true, "active", 1).displayState)
        assertEquals("UNKNOWN", CapriRuntimeSnapshot(false, false, false, "No recent runtime heartbeat; state is unknown.", 1).displayState)
    }
}
