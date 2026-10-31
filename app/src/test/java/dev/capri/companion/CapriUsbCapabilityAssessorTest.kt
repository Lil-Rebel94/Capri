package dev.capri.companion

import org.junit.Assert.*
import org.junit.Test

class CapriUsbCapabilityAssessorTest {
    private val device = CapriUsbDevice(
        deviceName = "/dev/bus/usb/001/004",
        vendorId = 0x1234,
        productId = 0x5678,
        deviceClass = 0,
        interfaceCount = 2,
        interfaceSummary = "HID, vendor-specific",
        permissionGranted = false
    )

    @Test fun doesNotClaimDescriptorAccessWithoutBothGrants() {
        val result = CapriUsbCapabilityAssessor.assess(
            device, userConsented = true, androidPermissionGranted = false,
            interfaceEvidence = listOf(CapriUsbInterfaceEvidence(0, 0x03, 0, 0))
        )
        assertFalse(result.descriptorInspectionAllowed)
        assertEquals(CapriUsbCapabilityLevel.ANDROID_PERMISSION_REQUIRED, result.overallLevel)
    }

    @Test fun classifiesInterfacesButDoesNotPretendAnAdapterExists() {
        val result = CapriUsbCapabilityAssessor.assess(
            device, userConsented = true, androidPermissionGranted = true,
            interfaceEvidence = listOf(
                CapriUsbInterfaceEvidence(0, 0x03, 0, 0),
                CapriUsbInterfaceEvidence(1, 0xFF, 0, 0)
            )
        )
        assertTrue(result.descriptorInspectionAllowed)
        assertEquals(CapriUsbProtocolFamily.HID, result.interfaces[0].family)
        assertEquals(CapriUsbProtocolFamily.VENDOR_SPECIFIC, result.interfaces[1].family)
        assertTrue(result.interfaces.none { it.adapterVerified })
        assertEquals(CapriUsbCapabilityLevel.PROTOCOL_ADAPTER_REQUIRED, result.overallLevel)
    }

    @Test fun verifiedAdapterIsPendingValidationNotOperationalAuthorization() {
        val adapter = CapriUsbAdapterRegistration(
            CapriUsbProtocolFamily.SERIAL, "capri-usb-serial", "0.1.0", verified = true
        )
        val result = CapriUsbCapabilityAssessor.assess(
            device, userConsented = true, androidPermissionGranted = true,
            interfaceEvidence = listOf(CapriUsbInterfaceEvidence(0, 0x02, 0x02, 0x01)),
            installedAdapters = listOf(adapter)
        )
        assertEquals(CapriUsbCapabilityLevel.ADAPTER_AVAILABLE_PENDING_PROTOCOL_VALIDATION, result.overallLevel)
        assertEquals("capri-usb-serial", result.interfaces.single().adapterId)
        assertTrue(result.limitations.any { it.contains("does not prove device compatibility") })
    }

    @Test fun unverifiedAdapterIsNotCounted() {
        val adapter = CapriUsbAdapterRegistration(
            CapriUsbProtocolFamily.HID, "unverified-hid", "0.0.1", verified = false
        )
        val result = CapriUsbCapabilityAssessor.assess(
            device, userConsented = true, androidPermissionGranted = true,
            interfaceEvidence = listOf(CapriUsbInterfaceEvidence(0, 0x03, 0, 0)),
            installedAdapters = listOf(adapter)
        )
        assertFalse(result.interfaces.single().adapterVerified)
        assertNull(result.interfaces.single().adapterId)
        assertEquals(CapriUsbCapabilityLevel.PROTOCOL_ADAPTER_REQUIRED, result.overallLevel)
    }
}
