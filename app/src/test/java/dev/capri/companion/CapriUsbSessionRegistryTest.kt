package dev.capri.companion

import org.junit.Assert.*
import org.junit.Test

class CapriUsbSessionRegistryTest {
    private fun device(name: String = "/dev/bus/usb/001/002") = CapriUsbDevice(
        deviceName = name,
        vendorId = 0x1234,
        productId = 0x5678,
        deviceClass = 0,
        interfaceCount = 1,
        interfaceSummary = "class=3",
        permissionGranted = false
    )

    @Test fun descriptorInspectionRequiresBothUserConsentAndAndroidGrant() {
        var time = 100L
        val registry = CapriUsbSessionRegistry { time++ }
        val usb = device()
        assertFalse(registry.detected(usb).mayInspectDescriptors)
        assertFalse(registry.userDecision(usb, true)!!.mayInspectDescriptors)
        assertTrue(registry.androidPermissionResult(usb, true)!!.mayInspectDescriptors)
    }

    @Test fun decliningDoesNotAllowLatePermissionCallback() {
        val registry = CapriUsbSessionRegistry { 100L }
        val usb = device()
        registry.detected(usb)
        val declined = registry.userDecision(usb, false)!!
        assertEquals(CapriUsbSessionState.USER_DECLINED, declined.state)
        assertNull(registry.androidPermissionResult(usb, true))
        assertFalse(registry.snapshot().single().mayInspectDescriptors)
    }

    @Test fun denialAndDisconnectClearInspectionEligibility() {
        val registry = CapriUsbSessionRegistry { 100L }
        val usb = device()
        registry.detected(usb)
        registry.userDecision(usb, true)
        assertEquals(
            CapriUsbSessionState.ACCESS_DENIED,
            registry.androidPermissionResult(usb, false)!!.state
        )
        assertFalse(registry.snapshot().single().mayInspectDescriptors)

        registry.userDecision(usb, true)
        registry.androidPermissionResult(usb, true)
        val disconnected = registry.disconnected(usb)!!
        assertEquals(CapriUsbSessionState.DISCONNECTED, disconnected.state)
        assertFalse(disconnected.mayInspectDescriptors)
        assertNull(registry.androidPermissionResult(usb, true))
    }

    @Test fun sessionsAreBoundToExactUsbDevicePath() {
        val registry = CapriUsbSessionRegistry { 100L }
        val first = device("/dev/bus/usb/001/002")
        val second = device("/dev/bus/usb/001/003")
        registry.detected(first)
        assertNull(registry.userDecision(second, true))
        assertEquals(1, registry.snapshot().size)
    }
}
