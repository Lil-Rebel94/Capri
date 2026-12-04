package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Test

class CapriUsbProtocolRegistryTest {
    @Test fun recognizesCommonInterfaceFamiliesWithoutClaimingControl() {
        assertEquals(CapriUsbProtocolFamily.HID, CapriUsbProtocolRegistry.classify(0x03, 0, 0).family)
        assertEquals(CapriUsbProtocolFamily.MASS_STORAGE, CapriUsbProtocolRegistry.classify(0x08, 6, 80).family)
        assertEquals(CapriUsbProtocolFamily.SERIAL, CapriUsbProtocolRegistry.classify(0x02, 2, 1).family)
        assertEquals(CapriUsbProtocolFamily.AUDIO, CapriUsbProtocolRegistry.classify(0x01, 1, 0).family)
        assertEquals(CapriUsbProtocolFamily.VIDEO, CapriUsbProtocolRegistry.classify(0x0E, 2, 0).family)
    }

    @Test fun vendorSpecificInterfacesStayExplicitlyUntrusted() {
        val hint = CapriUsbProtocolRegistry.classify(0xFF, 0, 0)
        assertEquals(CapriUsbProtocolFamily.VENDOR_SPECIFIC, hint.family)
        org.junit.Assert.assertTrue(hint.family.accessNotes.contains("Do not send writes"))
    }

    @Test fun unknownClassesRemainReadOnlyOther() {
        assertEquals(CapriUsbProtocolFamily.OTHER, CapriUsbProtocolRegistry.classify(0x99, 0, 0).family)
    }
}
