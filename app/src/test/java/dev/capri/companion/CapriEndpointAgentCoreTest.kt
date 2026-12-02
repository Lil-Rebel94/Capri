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
                CapriEndpointAgentCore.CAPABILITY_RUNTIME_STATUS,
                CapriEndpointPairingCore.CAPABILITY_RESOURCE_INVENTORY
            ),
            snapshot.capabilities.map { it.id }.toSet()
        )
        assertFalse(snapshot.capabilities.first { it.id == CapriEndpointPairingCore.CAPABILITY_RESOURCE_INVENTORY }.available)
        assertTrue(snapshot.capabilities.filter { it.id != CapriEndpointPairingCore.CAPABILITY_RESOURCE_INVENTORY }.all { it.available })
        assertTrue(snapshot.capabilities.all { it.detail.startsWith("Read-only") })
    }

    
    @Test fun publishesResourceInventoryOnlyWhenTelemetryIsAvailable() {
        val inventory = CapriEndpointResourceInventory(
            cpuCoreCount = 8,
            totalPhysicalMemoryBytes = 8_000_000_000,
            availablePhysicalMemoryBytes = 3_000_000_000,
            totalDataStorageBytes = 128_000_000_000,
            availableDataStorageBytes = 64_000_000_000,
            capturedAtEpochMillis = 2_000
        )
        val snapshot = CapriEndpointAgentCore.snapshot(
            endpointId = "endpoint_0002",
            displayName = "Device",
            platform = "Android",
            platformVersion = "15",
            agentVersion = "0.1",
            runtimeActive = false,
            capturedAtEpochMillis = 2_000,
            resourceInventory = inventory
        )
        assertEquals(inventory, snapshot.resourceInventory)
        assertTrue(snapshot.capabilities.first {
            it.id == CapriEndpointPairingCore.CAPABILITY_RESOURCE_INVENTORY
        }.available)
    }

    @Test fun rejectsImpossibleResourceInventoryValues() {
        assertFalse(runCatching {
            CapriEndpointResourceInventory(
                cpuCoreCount = 0,
                totalPhysicalMemoryBytes = 1,
                availablePhysicalMemoryBytes = 2,
                totalDataStorageBytes = 1,
                availableDataStorageBytes = 0,
                capturedAtEpochMillis = 1
            )
        }.isSuccess)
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
