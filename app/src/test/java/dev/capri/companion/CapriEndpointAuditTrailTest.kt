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
    @Test fun dispatcherRecordsUnauthorizedCapabilityAttempt() {
        val trail = CapriEndpointAuditTrail()
        val pairing = CapriEndpointPairingCore(
            allowedCapabilities = setOf(CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO)
        )
        val dispatcher = CapriEndpointCapabilityDispatcher(pairing, {
            throw AssertionError("Unauthorized requests must not read endpoint data.")
        }, trail)
        val peer = "sha256:" + "C".repeat(64)

        val result = dispatcher.dispatch(
            peer,
            CapriEndpointRemoteRequest("audit-test-01", CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO)
        )

        assertEquals(CapriEndpointRemoteStatus.UNAUTHORIZED, result.status)
        val event = trail.snapshot().single()
        assertEquals(peer, event.peerId)
        assertEquals(CapriEndpointRemoteStatus.UNAUTHORIZED, event.status)
    }

}
