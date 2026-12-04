package dev.capri.companion

import org.junit.Assert.*
import org.junit.Test

class CapriPresenceRegistryTest {
    private fun endpoint(
        id: String = "device_0001",
        presence: CapriPresenceState = CapriPresenceState.ONLINE
    ) = CapriPairedEndpoint(
        deviceId = id,
        displayName = "Raven's tablet",
        endpointType = CapriEndpointType.ANDROID_TABLET,
        supportedCapabilities = setOf("presence.render", "files.read"),
        grantedCapabilities = setOf("presence.render"),
        presence = presence,
        pairedAtEpochMillis = 100,
        lastSeenEpochMillis = 200
    )

    @Test fun keepsMultipleEndpointsIndependent() {
        val registry = CapriPresenceRegistry()
        assertTrue(registry.pair(endpoint()))
        assertTrue(registry.pair(endpoint("device_0002")))
        assertEquals(2, registry.onlineEndpoints().size)
        assertTrue(registry.updatePresence("device_0001", CapriPresenceState.SLEEPING, 300))
        assertEquals(CapriPresenceState.ONLINE, registry.get("device_0002")?.presence)
    }

    @Test fun revocationRemovesCapabilitiesWithoutRemovingOtherDevices() {
        val registry = CapriPresenceRegistry()
        registry.pair(endpoint())
        registry.pair(endpoint("device_0002"))
        assertTrue(registry.revoke("device_0001"))
        assertFalse(registry.get("device_0001")!!.canUse("presence.render"))
        assertEquals(1, registry.onlineEndpoints().size)
    }

    @Test fun rejectsUnsupportedGrantsAndCapacityOverflow() {
        val invalid = endpoint().copy(grantedCapabilities = setOf("device.admin"))
        assertFalse(CapriPresenceRegistry().pair(invalid))
        val registry = CapriPresenceRegistry(maxEndpoints = 1)
        assertTrue(registry.pair(endpoint()))
        assertFalse(registry.pair(endpoint("device_0002")))
    }

    @Test fun refusesStalePresenceUpdatesAndUnknownDevices() {
        val registry = CapriPresenceRegistry()
        assertTrue(registry.pair(endpoint()))
        assertFalse(registry.updatePresence("device_0001", CapriPresenceState.OFFLINE, 199))
        assertFalse(registry.updatePresence("missing_01", CapriPresenceState.ONLINE, 500))
    }
}
