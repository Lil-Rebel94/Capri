package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriEnvironmentalObservationHubTest {
    private var clock = 10_000L
    private val store = CapriSecurityObservationStore()
    private val hub = CapriEnvironmentalObservationHub(store) { clock }

    @Test fun bleAndNsdEventsShareOneTimestampedTimeline() {
        hub.recordBle(CapriBleDevice("AA:BB", "Sensor", -50, emptyList()))
        clock++
        hub.recordNsd(CapriDiscoveredService("Display", "_http._tcp.", "192.0.2.5", 8080))
        val items = hub.snapshot()
        assertEquals(2, items.size)
        assertEquals(CapriObservationSource.BLE, items[0].source)
        assertEquals(10_000L, items[0].observedAtEpochMillis)
        assertEquals(CapriObservationSource.NSD, items[1].source)
        assertEquals(10_001L, items[1].observedAtEpochMillis)
    }

    @Test fun lostNsdAdvertisementIsRecordedAsASeparateFact() {
        val service = CapriDiscoveredService("Display", "_http._tcp.", "192.0.2.5", 8080)
        hub.recordNsdLost(service)
        assertEquals(CapriObservationKind.SERVICE_LOST, hub.snapshot().single().kind)
    }

    @Test fun usbInventoryEmitsOnlyChangesAndTracksDetach() {
        val attached = CapriUsbDevice("usb1", 123, 456, 0, 1, "class=3", false)
        hub.syncUsbInventory(listOf(attached))
        assertEquals(2, hub.snapshot().size)
        hub.syncUsbInventory(listOf(attached))
        assertEquals(2, hub.snapshot().size)

        clock++
        hub.syncUsbInventory(emptyList())
        val items = hub.snapshot()
        assertEquals(3, items.size)
        assertEquals(CapriObservationKind.USB_DETACHED, items.last().kind)
        assertFalse(items.last().approvedByUser)
    }

    @Test fun usbPermissionChangeIsRecordedWithoutInventingADeviceAttachment() {
        val denied = CapriUsbDevice("usb1", 123, 456, 0, 1, "class=3", false)
        val granted = denied.copy(permissionGranted = true)
        hub.syncUsbInventory(listOf(denied))
        clock++
        hub.syncUsbInventory(listOf(granted))
        val items = hub.snapshot()
        assertEquals(3, items.size)
        assertEquals(CapriObservationKind.USB_PERMISSION, items.last().kind)
        assertFalse(items.last().approvedByUser)
        assertTrue(items.last().evidence.contains("currently granted"))
        assertEquals(1, items.count { it.kind == CapriObservationKind.USB_ATTACHED })
    }

    @Test fun clearSessionClearsTimelineAndUsbBaseline() {
        val device = CapriUsbDevice("usb1", 123, 456, 0, 1, "class=3", false)
        hub.syncUsbInventory(listOf(device))
        hub.clearSession()
        assertTrue(hub.snapshot().isEmpty())
        hub.syncUsbInventory(listOf(device))
        assertEquals(2, hub.snapshot().size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNegativeClockValue() {
        CapriEnvironmentalObservationHub(now = { -1L })
            .recordBle(CapriBleDevice("AA:BB", "Sensor", -50, emptyList()))
    }
}
