package dev.capri.companion

import org.junit.Assert.*
import org.junit.Test

class CapriTakeoverPolicyTest {
    private fun endpoint() = CapriPairedEndpoint(
        deviceId = "device_0001",
        displayName = "Raven's PC",
        endpointType = CapriEndpointType.WINDOWS_PC,
        supportedCapabilities = setOf("presence.render", "files.read", "system.settings", "process.manage"),
        grantedCapabilities = setOf("presence.render", "files.read", "system.settings", "process.manage"),
        presence = CapriPresenceState.ONLINE,
        pairedAtEpochMillis = 100,
        lastSeenEpochMillis = 200
    )

    private fun lease(duration: Long? = 60_000) = requireNotNull(
        CapriTakeoverPolicy.createLease(
            endpoint(), "session_0001", setOf("files.read", "process.manage"),
            1_000, duration, userApproved = true, endpointAuthenticated = true
        )
    )

    @Test fun requiresBothUserApprovalAndAuthenticatedEndpoint() {
        assertNull(CapriTakeoverPolicy.createLease(
            endpoint(), "session_0001", setOf("files.read"), 1_000, 60_000,
            userApproved = false, endpointAuthenticated = true
        ))
        assertNull(CapriTakeoverPolicy.createLease(
            endpoint(), "session_0001", setOf("files.read"), 1_000, 60_000,
            userApproved = true, endpointAuthenticated = false
        ))
    }

    @Test fun persistentGrantHasNoArbitraryTimeoutAndCanBeRevoked() {
        val persistent = lease(duration = null)
        assertNull(persistent.expiresAtEpochMillis)
        assertTrue(persistent.isActiveAt(1_000_000_000_000L))
        assertFalse(CapriTakeoverPolicy.revoke(persistent).isActiveAt(1_000_000_000_000L))
    }

    @Test fun finiteGrantExpiresAndUnapprovedCapabilitiesAreRejected() {
        assertFalse(lease(60_000).isActiveAt(61_000))
        assertNull(CapriTakeoverPolicy.createLease(
            endpoint(), "session_0001", setOf("root.shell"), 1_000, 60_000, true, true
        ))
    }

    @Test fun readOnlyActionWorksButSensitiveActionNeedsFreshConfirmation() {
        val lease = lease()
        val read = CapriDeviceAction("action_read", "device_0001", "files.read", CapriActionRisk.READ_ONLY, "List selected files")
        val sensitive = CapriDeviceAction("action_proc", "device_0001", "process.manage", CapriActionRisk.SENSITIVE, "Stop selected process")
        assertTrue(CapriTakeoverPolicy.authorize(lease, endpoint(), read, 2_000).allowed)
        assertFalse(CapriTakeoverPolicy.authorize(lease, endpoint(), sensitive, 2_000).allowed)
        assertTrue(CapriTakeoverPolicy.authorize(lease, endpoint(), sensitive, 2_000, true).allowed)
    }

    @Test fun refusesWrongDeviceExpiredAndRevokedSessions() {
        val lease = lease()
        val action = CapriDeviceAction("action_read", "device_0001", "files.read", CapriActionRisk.READ_ONLY, "List selected files")
        assertFalse(CapriTakeoverPolicy.authorize(lease, endpoint().copy(deviceId = "device_0002"), action, 2_000).allowed)
        assertFalse(CapriTakeoverPolicy.authorize(lease, endpoint(), action, requireNotNull(lease.expiresAtEpochMillis)).allowed)
        assertFalse(CapriTakeoverPolicy.authorize(CapriTakeoverPolicy.revoke(lease), endpoint(), action, 2_000).allowed)
    }
}
