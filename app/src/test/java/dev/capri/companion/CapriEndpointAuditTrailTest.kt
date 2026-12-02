package dev.capri.companion

import org.junit.Assert.*
import org.junit.Test

class CapriEndpointAuditTrailTest {
    @Test fun retainsNewestEventsWithinCapacity() {
        var now = 10L
        val trail = CapriEndpointAuditTrail(capacity = 2) { now++ }
        val peer = "sha256:" + "A".repeat(64)
        trail.record(peer, "device.info.read", CapriEndpointRemoteStatus.OK)
        trail.record(peer, "runtime.status.read", CapriEndpointRemoteStatus.UNAUTHORIZED)
        trail.record(peer, "resource.inventory.read", CapriEndpointRemoteStatus.OK)

        val events = trail.snapshot()
        assertEquals(2, events.size)
        assertEquals("resource.inventory.read", events[0].capabilityId)
        assertEquals(12L, events[0].occurredAtEpochMillis)
        assertEquals("runtime.status.read", events[1].capabilityId)
    }

    @Test fun rejectsMalformedMetadataAndBoundsSnapshot() {
        val trail = CapriEndpointAuditTrail(capacity = 3)
        trail.record("not-a-peer", "device.info.read", CapriEndpointRemoteStatus.OK)
        trail.record("sha256:" + "B".repeat(64), "", CapriEndpointRemoteStatus.OK)
        repeat(3) {
            trail.record("sha256:" + "B".repeat(64), "device.info.read", CapriEndpointRemoteStatus.OK)
        }
        assertEquals(0, trail.snapshot(0).size)
        assertEquals(2, trail.snapshot(2).size)
        assertEquals(3, trail.snapshot(99).size)
    }
}
