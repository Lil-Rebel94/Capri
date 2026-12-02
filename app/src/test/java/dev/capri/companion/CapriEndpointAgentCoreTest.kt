package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriEndpointAgentCoreTest {
    @Test fun publishesReadOnlyAndroidCapabilities() {
        val snapshot = CapriEndpointAgentCore.snapshot(
            endpointId = "endpoint_0001",
            displayName = "Samsung Galaxy",
            platform = "Android",
            platformVersion = "Android 12 (API 31)",
            agentVersion = "0.1.0",
            runtimeActive = true,
            capturedAtEpochMillis = 1_000
        )

        assertEquals("endpoint_0001", snapshot.endpointId)
        assertTrue(snapshot.runtimeActive)
        assertEquals(
            setOf(
                CapriEndpointAgentCore.CAPABILITY_DEVICE_INFO,
                CapriEndpointAgentCore.CAPABILITY_RUNTIME_STATUS
            ),
            snapshot.capabilities.map { it.id }.toSet()
        )
        assertTrue(snapshot.capabilities.all { it.available })
        assertTrue(snapshot.capabilities.all { it.detail.startsWith("Read-only") })
    }

    @Test fun rejectsMalformedEndpointIdentityAndMetadata() {
        val invalid = runCatching {
            CapriEndpointAgentCore.snapshot(
                endpointId = "bad id",
                displayName = "Device",
                platform = "Android",
                platformVersion = "12",
                agentVersion = "0.1",
                runtimeActive = false,
                capturedAtEpochMillis = 1_000
            )
        }
        assertFalse(invalid.isSuccess)
    }

    @Test fun rejectsMissingCaptureTimestamp() {
        assertFalse(runCatching {
            CapriEndpointAgentCore.snapshot(
                endpointId = "endpoint_0001",
                displayName = "Device",
                platform = "Android",
                platformVersion = "12",
                agentVersion = "0.1",
                runtimeActive = false,
                capturedAtEpochMillis = 0
            )
        }.isSuccess)
    }
}
