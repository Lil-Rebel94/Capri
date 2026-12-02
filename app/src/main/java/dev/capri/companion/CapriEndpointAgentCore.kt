package dev.capri.companion

/**
 * Target-side capability inventory. This first endpoint implementation is deliberately
 * read-only: it describes the Android device and what its local agent can currently
 * provide. A remote transport must authenticate and obtain target-side grants before
 * dispatching any operation.
 */
data class CapriEndpointCapability(
    val id: String,
    val available: Boolean,
    val detail: String
)

data class CapriEndpointResourceInventory(
    val cpuCoreCount: Int,
    val totalPhysicalMemoryBytes: Long,
    val availablePhysicalMemoryBytes: Long,
    val totalDataStorageBytes: Long,
    val availableDataStorageBytes: Long,
    val capturedAtEpochMillis: Long
) {
    init {
        require(cpuCoreCount > 0)
        require(totalPhysicalMemoryBytes > 0)
        require(availablePhysicalMemoryBytes in 0..totalPhysicalMemoryBytes)
        require(totalDataStorageBytes > 0)
        require(availableDataStorageBytes in 0..totalDataStorageBytes)
        require(capturedAtEpochMillis > 0)
    }
}

data class CapriEndpointSnapshot(
    val endpointId: String,
    val displayName: String,
    val platform: String,
    val platformVersion: String,
    val agentVersion: String,
    val runtimeActive: Boolean,
    val capabilities: List<CapriEndpointCapability>,
    val capturedAtEpochMillis: Long,
    val resourceInventory: CapriEndpointResourceInventory? = null
)

object CapriEndpointAgentCore {
    const val CAPABILITY_DEVICE_INFO = "device.info.read"
    const val CAPABILITY_RUNTIME_STATUS = "runtime.status.read"

    fun snapshot(
        endpointId: String,
        displayName: String,
        platform: String,
        platformVersion: String,
        agentVersion: String,
        runtimeActive: Boolean,
        capturedAtEpochMillis: Long,
        resourceInventory: CapriEndpointResourceInventory? = null
    ): CapriEndpointSnapshot {
        require(endpointId.matches(Regex("[A-Za-z0-9_-]{8,80}")))
        require(displayName.isNotBlank() && displayName.length <= 80)
        require(platform.isNotBlank() && platform.length <= 40)
        require(platformVersion.isNotBlank() && platformVersion.length <= 80)
        require(agentVersion.isNotBlank() && agentVersion.length <= 40)
        require(capturedAtEpochMillis > 0)

        return CapriEndpointSnapshot(
            endpointId = endpointId,
            displayName = displayName,
            platform = platform,
            platformVersion = platformVersion,
            agentVersion = agentVersion,
            runtimeActive = runtimeActive,
            capabilities = listOf(
                CapriEndpointCapability(
                    CAPABILITY_DEVICE_INFO,
                    available = true,
                    detail = "Read-only device identity and platform information."
                ),
                CapriEndpointCapability(
                    CAPABILITY_RUNTIME_STATUS,
                    available = true,
                    detail = "Read-only Capri runtime state."
                ),
                CapriEndpointCapability(
                    CapriEndpointPairingCore.CAPABILITY_RESOURCE_INVENTORY,
                    available = resourceInventory != null,
                    detail = "Read-only processor, memory, and storage capacity."
                )
            ),
            capturedAtEpochMillis = capturedAtEpochMillis,
            resourceInventory = resourceInventory
        )
    }
}
