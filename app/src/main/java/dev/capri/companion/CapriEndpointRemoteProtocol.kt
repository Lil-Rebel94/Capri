package dev.capri.companion

import org.json.JSONObject

/** Bounded versioned wire format for read-only remote endpoint requests. */
object CapriEndpointRemoteProtocol {
    const val VERSION = 1
    const val MAX_FRAME_BYTES = 16 * 1024

    fun encodeRequest(request: CapriEndpointRemoteRequest): ByteArray =
        JSONObject().apply {
            put("version", VERSION)
            put("request_id", request.requestId)
            put("capability_id", request.capabilityId)
        }.toString().toByteArray(Charsets.UTF_8).also {
            require(it.size in 1..MAX_FRAME_BYTES)
        }

    fun decodeRequest(bytes: ByteArray): CapriEndpointRemoteRequest {
        require(bytes.size in 1..MAX_FRAME_BYTES)
        val json = JSONObject(bytes.toString(Charsets.UTF_8))
        require(json.getInt("version") == VERSION)
        return CapriEndpointRemoteRequest(
            requestId = json.getString("request_id"),
            capabilityId = json.getString("capability_id")
        )
    }

    fun encodeResult(result: CapriEndpointRemoteResult): ByteArray =
        JSONObject().apply {
            put("version", VERSION)
            put("request_id", result.requestId)
            put("status", result.status.name)
            result.deviceInfo?.let { info ->
                put("device_info", JSONObject().apply {
                    put("endpoint_id", info.endpointId)
                    put("display_name", info.displayName)
                    put("platform", info.platform)
                    put("platform_version", info.platformVersion)
                    put("agent_version", info.agentVersion)
                })
            }
            result.runtimeActive?.let { put("runtime_active", it) }
            result.resourceInventory?.let { inventory ->
                put("resource_inventory", JSONObject().apply {
                    put("cpu_cores", inventory.cpuCoreCount)
                    put("total_ram_bytes", inventory.totalPhysicalMemoryBytes)
                    put("available_ram_bytes", inventory.availablePhysicalMemoryBytes)
                    put("total_storage_bytes", inventory.totalDataStorageBytes)
                    put("available_storage_bytes", inventory.availableDataStorageBytes)
                    put("captured_at", inventory.capturedAtEpochMillis)
                })
            }
        }.toString().toByteArray(Charsets.UTF_8).also {
            require(it.size in 1..MAX_FRAME_BYTES)
        }

    fun decodeResult(bytes: ByteArray): CapriEndpointRemoteResult {
        require(bytes.size in 1..MAX_FRAME_BYTES)
        val json = JSONObject(bytes.toString(Charsets.UTF_8))
        require(json.getInt("version") == VERSION)
        val info = json.optJSONObject("device_info")?.let {
            CapriEndpointDeviceInfo(
                endpointId = it.getString("endpoint_id"),
                displayName = it.getString("display_name"),
                platform = it.getString("platform"),
                platformVersion = it.getString("platform_version"),
                agentVersion = it.getString("agent_version")
            )
        }
        val resources = json.optJSONObject("resource_inventory")?.let {
            CapriEndpointResourceInventory(
                cpuCoreCount = it.getInt("cpu_cores"),
                totalPhysicalMemoryBytes = it.getLong("total_ram_bytes"),
                availablePhysicalMemoryBytes = it.getLong("available_ram_bytes"),
                totalDataStorageBytes = it.getLong("total_storage_bytes"),
                availableDataStorageBytes = it.getLong("available_storage_bytes"),
                capturedAtEpochMillis = it.getLong("captured_at")
            )
        }
        return CapriEndpointRemoteResult(
            requestId = json.getString("request_id"),
            status = CapriEndpointRemoteStatus.valueOf(json.getString("status")),
            deviceInfo = info,
            runtimeActive = if (json.has("runtime_active")) json.getBoolean("runtime_active") else null,
            resourceInventory = resources
        )
    }
}
