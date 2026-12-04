package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriCapabilityPolicyTest {
    private val grant = CapriCapabilityGrant(
        toolId = "usb_reader",
        capability = "usb.inspect",
        grantedAtEpochMillis = 100,
        expiresAtEpochMillis = 200
    )

    @Test fun grantIsScopedAndExpires() {
        assertTrue(CapriCapabilityPolicy.isGranted(listOf(grant), "usb_reader", "usb.inspect", 150))
        assertFalse(CapriCapabilityPolicy.isGranted(listOf(grant), "other_tool", "usb.inspect", 150))
        assertFalse(CapriCapabilityPolicy.isGranted(listOf(grant), "usb_reader", "usb.control", 150))
        assertFalse(CapriCapabilityPolicy.isGranted(listOf(grant), "usb_reader", "usb.inspect", 200))
    }

    @Test fun revokedCapabilityIsRemovedWithoutTouchingOtherGrants() {
        val other = grant.copy(capability = "usb.read_descriptors")
        assertEquals(listOf(other), CapriCapabilityPolicy.revoke(listOf(grant, other), "usb_reader", "usb.inspect"))
    }

    @Test fun invalidExpiryIsRejectedAndCannotGrantAccess() {
        val invalid = grant.copy(expiresAtEpochMillis = 50)
        assertTrue(CapriCapabilityPolicy.validateGrant(invalid).isNotEmpty())
        assertFalse(CapriCapabilityPolicy.isGranted(listOf(invalid), "usb_reader", "usb.inspect", 120))
    }
}
