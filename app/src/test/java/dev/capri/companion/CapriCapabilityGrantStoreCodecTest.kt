package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriCapabilityGrantStoreCodecTest {
    @Test fun grantsRoundTripAndPreserveOptionalExpiry() {
        val grants = listOf(
            CapriCapabilityGrant("usb_inspector", "usb.inspect", 100L),
            CapriCapabilityGrant("tv_controller", "network.request", 200L, 500L)
        )
        assertEquals(grants, CapriCapabilityGrantStore.decode(CapriCapabilityGrantStore.encode(grants)))
    }

    @Test fun malformedAndOversizedInputFailClosed() {
        assertTrue(CapriCapabilityGrantStore.decode("not-json").isEmpty())
        assertTrue(CapriCapabilityGrantStore.decode("x".repeat(300_000)).isEmpty())
    }

    @Test fun invalidGrantsAreNotRestored() {
        val invalid = """[{"tool_id":"X","capability":"usb.inspect","granted_at":1,"expires_at":null}]"""
        assertTrue(CapriCapabilityGrantStore.decode(invalid).isEmpty())
    }
}
