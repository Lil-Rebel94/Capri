package dev.capri.companion

/**
 * Remote capability boundary. The transport supplies an authenticated peer ID;
 * this dispatcher checks the target's current grant before returning capability data.
 */
data class CapriEndpointRemoteRequest(
    val requestId: String,
    val capabilityId: String
)

data class CapriEndpointDeviceInfo(
    val endpointId: String,
    val displayName: String,
    val platform: String,
    val platformVersion: String,
    val agentVersion: String
)

enum class CapriEndpointRemoteStatus {
    OK,
    INVALID_REQUEST,
    UNAUTHORIZED,
    UNSUPPORTED
}

data class CapriEndpointRemoteResult(
    val requestId: String,
    val status: CapriEndpointRemoteStatus,
    val deviceInfo: CapriEndpointDeviceInfo? = null,
    val runtimeActive: Boolean? = null,
    val resourceInventory: CapriEndpointResourceInventory? = null
)

class CapriEndpointCapabilityDispatcher(
    private val pairing: CapriEndpointPairingCore,
    private val snapshotProvider: () -> CapriEndpointSnapshot
) {
    fun dispatch(peerId: String, request: CapriEndpointRemoteRequest): CapriEndpointRemoteResult {
        if (!peerId.matches(PEER_ID_PATTERN) ||
            !request.requestId.matches(REQUEST_ID_PATTERN) ||
            request.capabilityId.isBlank() ||
            request.capabilityId.length > MAX_CAPABILITY_ID_LENGTH
        ) {
            return CapriEndpointRemoteResult(request.requestId.take(MAX_REQUEST_ID_LENGTH), CapriEndpointRemoteStatus.INVALID_REQUEST)
        }

        if (request.capabilityId !in CapriEndpointPairingCore.ALLOWED_CAPABILITIES) {
            return CapriEndpointRemoteResult(request.requestId, CapriEndpointRemoteStatus.UNSUPPORTED)
        }
        if (!pairing.isPeerAuthorized(peerId, request.capabilityId)) {
            return CapriEndpointRemoteResult(request.requestId, CapriEndpointRemoteStatus.UNAUTHORIZED)
        }

        val snapshot = snapshotProvider()
        return when (request.capabilityId) {
            CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO -> CapriEndpointRemoteResult(
                requestId = request.requestId,
                status = CapriEndpointRemoteStatus.OK,
                deviceInfo = CapriEndpointDeviceInfo(
                    snapshot.endpointId,
                    snapshot.displayName,
                    snapshot.platform,
                    snapshot.platformVersion,
                    snapshot.agentVersion
                )
            )
            CapriEndpointPairingCore.CAPABILITY_RUNTIME_STATUS -> CapriEndpointRemoteResult(
                requestId = request.requestId,
                status = CapriEndpointRemoteStatus.OK,
                runtimeActive = snapshot.runtimeActive
            )
            CapriEndpointPairingCore.CAPABILITY_RESOURCE_INVENTORY -> {
                val inventory = snapshot.resourceInventory
                    ?: return CapriEndpointRemoteResult(request.requestId, CapriEndpointRemoteStatus.UNSUPPORTED)
                CapriEndpointRemoteResult(
                    requestId = request.requestId,
                    status = CapriEndpointRemoteStatus.OK,
                    resourceInventory = inventory
                )
            }
            else -> CapriEndpointRemoteResult(request.requestId, CapriEndpointRemoteStatus.UNSUPPORTED)
        }
    }

    companion object {
        private const val MAX_CAPABILITY_ID_LENGTH = 96
        private const val MAX_REQUEST_ID_LENGTH = 128
        private val PEER_ID_PATTERN = Regex("[A-Za-z0-9._:-]{8,160}")
        private val REQUEST_ID_PATTERN = Regex("[A-Za-z0-9._:-]{8,128}")
    }
}
