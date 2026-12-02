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

class CapriEndpointCapabilityDispatcher private constructor(
    private val pairing: CapriEndpointPairingCore,
    private val snapshotProvider: () -> CapriEndpointSnapshot,
    private val auditTrail: CapriEndpointAuditTrail?
) {
    constructor(
        pairing: CapriEndpointPairingCore,
        snapshotProvider: () -> CapriEndpointSnapshot
    ) : this(pairing, snapshotProvider, null)

    constructor(
        pairing: CapriEndpointPairingCore,
        auditTrail: CapriEndpointAuditTrail,
        snapshotProvider: () -> CapriEndpointSnapshot
    ) : this(pairing, snapshotProvider, auditTrail)

    fun dispatch(peerId: String, request: CapriEndpointRemoteRequest): CapriEndpointRemoteResult {
        if (!peerId.matches(PEER_ID_PATTERN) ||
            !request.requestId.matches(REQUEST_ID_PATTERN) ||
            request.capabilityId.isBlank() ||
            request.capabilityId.length > MAX_CAPABILITY_ID_LENGTH
        ) {
            return CapriEndpointRemoteResult(request.requestId.take(MAX_REQUEST_ID_LENGTH), CapriEndpointRemoteStatus.INVALID_REQUEST)
        }

        val result = when {
            request.capabilityId !in CapriEndpointPairingCore.ALLOWED_CAPABILITIES ->
                CapriEndpointRemoteResult(request.requestId, CapriEndpointRemoteStatus.UNSUPPORTED)
            !pairing.isPeerAuthorized(peerId, request.capabilityId) ->
                CapriEndpointRemoteResult(request.requestId, CapriEndpointRemoteStatus.UNAUTHORIZED)
            else -> {
                val snapshot = snapshotProvider()
                when (request.capabilityId) {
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
                        if (inventory == null) {
                            CapriEndpointRemoteResult(request.requestId, CapriEndpointRemoteStatus.UNSUPPORTED)
                        } else {
                            CapriEndpointRemoteResult(
                                requestId = request.requestId,
                                status = CapriEndpointRemoteStatus.OK,
                                resourceInventory = inventory
                            )
                        }
                    }
                    else -> CapriEndpointRemoteResult(request.requestId, CapriEndpointRemoteStatus.UNSUPPORTED)
                }
            }
        }
        auditTrail?.record(peerId, request.capabilityId, result.status)
        return result
    }

    companion object {
        private const val MAX_CAPABILITY_ID_LENGTH = 96
        private const val MAX_REQUEST_ID_LENGTH = 128
        private val PEER_ID_PATTERN = Regex("[A-Za-z0-9._:-]{8,160}")
        private val REQUEST_ID_PATTERN = Regex("[A-Za-z0-9._:-]{8,128}")
    }
}
