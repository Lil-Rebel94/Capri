package dev.capri.companion

/** Device types that can host a Capri presence endpoint or provide a capability adapter. */
enum class CapriEndpointType {
    ANDROID_PHONE, ANDROID_TABLET, WINDOWS_PC, LINUX_PC, SMART_TV, BLUETOOTH_ACCESSORY, USB_PERIPHERAL, OTHER
}

enum class CapriPresenceState {
    ONLINE, SLEEPING, OFFLINE, RECONNECTING, PERMISSION_LIMITED, REVOKED
}

/**
 * Local registry metadata only. Cryptographic keys and live sockets belong in a secure
 * transport/session layer and must never be stored in this plain data model.
 */
data class CapriPairedEndpoint(
    val deviceId: String,
    val displayName: String,
    val endpointType: CapriEndpointType,
    val supportedCapabilities: Set<String>,
    val grantedCapabilities: Set<String>,
    val presence: CapriPresenceState,
    val pairedAtEpochMillis: Long,
    val lastSeenEpochMillis: Long
) {
    fun validate(): List<String> = buildList {
        if (!deviceId.matches(Regex("[a-zA-Z0-9_-]{8,80}"))) add("Invalid endpoint id.")
        if (displayName.isBlank() || displayName.length > 80) add("Invalid endpoint display name.")
        if (supportedCapabilities.size > 64 || supportedCapabilities.any {
                !it.matches(Regex("[a-z][a-z0-9_.-]{1,63}"))
            }) add("Invalid supported capability list.")
        if (grantedCapabilities.size > 64 || !supportedCapabilities.containsAll(grantedCapabilities)) {
            add("Granted capabilities must be supported by this endpoint.")
        }
        if (pairedAtEpochMillis < 0 || lastSeenEpochMillis < pairedAtEpochMillis) {
            add("Invalid endpoint timestamps.")
        }
    }

    fun canUse(capability: String): Boolean =
        presence != CapriPresenceState.REVOKED &&
            capability in supportedCapabilities && capability in grantedCapabilities
}

/** Bounded in-memory registry model; persistence and secure pairing are separate layers. */
class CapriPresenceRegistry(private val maxEndpoints: Int = DEFAULT_MAX_ENDPOINTS) {
    private val endpoints = linkedMapOf<String, CapriPairedEndpoint>()

    init {
        require(maxEndpoints in 1..MAX_ALLOWED_ENDPOINTS)
    }

    @Synchronized
    fun pair(endpoint: CapriPairedEndpoint): Boolean {
        if (endpoint.validate().isNotEmpty()) return false
        if (endpoint.deviceId !in endpoints && endpoints.size >= maxEndpoints) return false
        if (endpoint.presence == CapriPresenceState.REVOKED) return false
        endpoints[endpoint.deviceId] = endpoint
        return true
    }

    @Synchronized
    fun get(deviceId: String): CapriPairedEndpoint? = endpoints[deviceId]

    @Synchronized
    fun all(): List<CapriPairedEndpoint> = endpoints.values.toList()

    @Synchronized
    fun updatePresence(deviceId: String, state: CapriPresenceState, lastSeenEpochMillis: Long): Boolean {
        val current = endpoints[deviceId] ?: return false
        if (state == CapriPresenceState.REVOKED || lastSeenEpochMillis < current.lastSeenEpochMillis) return false
        endpoints[deviceId] = current.copy(presence = state, lastSeenEpochMillis = lastSeenEpochMillis)
        return true
    }

    @Synchronized
    fun revoke(deviceId: String): Boolean {
        val current = endpoints[deviceId] ?: return false
        endpoints[deviceId] = current.copy(
            grantedCapabilities = emptySet(),
            presence = CapriPresenceState.REVOKED
        )
        return true
    }

    @Synchronized
    fun onlineEndpoints(): List<CapriPairedEndpoint> =
        endpoints.values.filter { it.presence == CapriPresenceState.ONLINE }

    companion object {
        const val DEFAULT_MAX_ENDPOINTS = 64
        const val MAX_ALLOWED_ENDPOINTS = 256
    }
}
