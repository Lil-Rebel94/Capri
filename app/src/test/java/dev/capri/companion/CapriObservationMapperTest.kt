package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class CapriObservationMapperTest {
    @Test fun bleSnapshotBecomesADeviceObservationWithoutTrustInference() {
        val uuid = UUID.fromString("0000180d-0000-1000-8000-00805f9b34fb")
        val result = CapriObservationMapper.fromBle(
            CapriBleDevice("AA:BB:CC:DD:EE:FF", "Sensor", -61, listOf(uuid)), 123L
        )
        assertEquals(CapriObservationSource.BLE, result.source)
        assertEquals(CapriObservationKind.DEVICE_SEEN, result.kind)
        assertTrue(result.evidence.contains("-61 dBm"))
        assertFalse(result.approvedByUser)
        assertEquals(123L, result.observedAtEpochMillis)
    }

    @Test fun resolvedServiceRetainsAdvertisedEndpointAsEvidence() {
        val result = CapriObservationMapper.fromNsd(
            CapriDiscoveredService("Living room display", "_googlecast._tcp.", "192.0.2.8", 8009),
            456L
        )
        assertEquals(CapriObservationKind.SERVICE_RESOLVED, result.kind)
        assertTrue(result.evidence.contains("192.0.2.8:8009"))
        assertFalse(result.approvedByUser)
    }

    @Test fun usbCreatesSeparateAttachmentAndPermissionFacts() {
        val results = CapriObservationMapper.fromUsb(
            CapriUsbDevice("usb1", 1234, 5678, 0, 1, "class=3", false), 789L
        )
        assertEquals(2, results.size)
        assertEquals(CapriObservationKind.USB_ATTACHED, results[0].kind)
        assertEquals(CapriObservationKind.USB_PERMISSION, results[1].kind)
        assertFalse(results[1].approvedByUser)
        assertTrue(results[1].evidence.contains("not currently granted"))
    }

    @Test fun usbGrantedPermissionIsRecordedWithoutAssumingUserApproval() {
        val results = CapriObservationMapper.fromUsb(
            CapriUsbDevice("usb2", 1234, 5679, 0, 1, "class=3", true), 789L
        )
        assertFalse(results[1].approvedByUser)
        assertTrue(results[1].evidence.contains("currently granted"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidNsdEndpoint() {
        CapriObservationMapper.fromNsd(
            CapriDiscoveredService("bad", "_http._tcp.", "", 0), 1L
        )
    }
}
