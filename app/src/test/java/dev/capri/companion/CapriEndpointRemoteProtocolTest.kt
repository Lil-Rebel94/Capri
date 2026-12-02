package dev.capri.companion

import org.junit.Assert.*
import org.junit.Test

class CapriEndpointRemoteProtocolTest {
    @Test fun roundTripsRemoteRequest() {
        val request = CapriEndpointRemoteRequest(
            "request-0001",
            CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO
        )
        assertEquals(request, CapriEndpointRemoteProtocol.decodeRequest(
            CapriEndpointRemoteProtocol.encodeRequest(request)
        ))
    }

    @Test fun roundTripsScopedRemoteResult() {
        val result = CapriEndpointRemoteResult(
            requestId = "request-0002",
            status = CapriEndpointRemoteStatus.OK,
            deviceInfo = CapriEndpointDeviceInfo(
                "endpoint_0001", "Capri", "Android", "Android 15", "0.1.0"
            )
        )
        val decoded = CapriEndpointRemoteProtocol.decodeResult(
            CapriEndpointRemoteProtocol.encodeResult(result)
        )
        assertEquals(result, decoded)
    }

    @Test fun roundTripsResourceInventory() {
        val inventory = CapriEndpointResourceInventory(
            8, 8_000_000_000L, 4_000_000_000L,
            128_000_000_000L, 64_000_000_000L, 10_000L
        )
        val result = CapriEndpointRemoteResult(
            "request-0003", CapriEndpointRemoteStatus.OK,
            resourceInventory = inventory
        )
        assertEquals(
            inventory,
            CapriEndpointRemoteProtocol.decodeResult(
                CapriEndpointRemoteProtocol.encodeResult(result)
            ).resourceInventory
        )
    }

    @Test fun rejectsOversizedFramesAndUnknownVersions() {
        assertFalse(runCatching {
            CapriEndpointRemoteProtocol.decodeRequest(ByteArray(CapriEndpointRemoteProtocol.MAX_FRAME_BYTES + 1))
        }.isSuccess)
        val unknownVersion = """{"version":99,"request_id":"request-0004","capability_id":"device.info.read"}"""
        assertFalse(runCatching {
            CapriEndpointRemoteProtocol.decodeRequest(unknownVersion.toByteArray())
        }.isSuccess)
    }
}
