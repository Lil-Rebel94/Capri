package dev.capri.companion

/**
 * Tracks one directly attached USB endpoint from discovery through Android permission.
 * User consent and Android's permission grant are deliberately separate facts.
 *
 * This is an in-memory session record, not a persistent device identity or control grant.
 */
enum class CapriUsbSessionState {
    DETECTED,
    AWAITING_USER_DECISION,
    USER_DECLINED,
    AWAITING_ANDROID_PERMISSION,
    ACCESS_GRANTED,
    ACCESS_DENIED,
    DISCONNECTED
}

data class CapriUsbSession(
    val deviceKey: String,
    val vendorId: Int,
    val productId: Int,
    val state: CapriUsbSessionState,
    val userConsented: Boolean = false,
    val androidPermissionGranted: Boolean = false,
    val updatedAtEpochMillis: Long
) {
    val mayInspectDescriptors: Boolean
        get() = state == CapriUsbSessionState.ACCESS_GRANTED &&
            userConsented && androidPermissionGranted
}

/**
 * Small, synchronized state holder for currently connected USB devices.
 * Disconnect invalidates the matching session; late permission callbacks are ignored.
 */
class CapriUsbSessionRegistry(
    private val now: () -> Long = System::currentTimeMillis
) {
    private val sessions = LinkedHashMap<String, CapriUsbSession>()

    @Synchronized
    fun detected(device: CapriUsbDevice): CapriUsbSession {
        val key = key(device)
        val existing = sessions[key]
        if (existing != null && existing.state != CapriUsbSessionState.DISCONNECTED) {
            return existing
        }
        return CapriUsbSession(
            deviceKey = key,
            vendorId = device.vendorId,
            productId = device.productId,
            state = CapriUsbSessionState.AWAITING_USER_DECISION,
            updatedAtEpochMillis = timestamp()
        ).also { sessions[key] = it }
    }

    @Synchronized
    fun userDecision(device: CapriUsbDevice, continueToAndroidPrompt: Boolean): CapriUsbSession? {
        val current = active(device) ?: return null
        val next = if (continueToAndroidPrompt) current.copy(
            state = CapriUsbSessionState.AWAITING_ANDROID_PERMISSION,
            userConsented = true,
            updatedAtEpochMillis = timestamp()
        ) else current.copy(
            state = CapriUsbSessionState.USER_DECLINED,
            userConsented = false,
            androidPermissionGranted = false,
            updatedAtEpochMillis = timestamp()
        )
        sessions[current.deviceKey] = next
        return next
    }

    @Synchronized
    fun androidPermissionResult(device: CapriUsbDevice, granted: Boolean): CapriUsbSession? {
        val current = active(device) ?: return null
        if (current.state != CapriUsbSessionState.AWAITING_ANDROID_PERMISSION ||
            !current.userConsented) return null
        val next = current.copy(
            state = if (granted) CapriUsbSessionState.ACCESS_GRANTED else CapriUsbSessionState.ACCESS_DENIED,
            androidPermissionGranted = granted,
            updatedAtEpochMillis = timestamp()
        )
        sessions[current.deviceKey] = next
        return next
    }

    @Synchronized
    fun disconnected(device: CapriUsbDevice): CapriUsbSession? {
        val key = key(device)
        val current = sessions[key] ?: return null
        val next = current.copy(
            state = CapriUsbSessionState.DISCONNECTED,
            userConsented = false,
            androidPermissionGranted = false,
            updatedAtEpochMillis = timestamp()
        )
        sessions[key] = next
        return next
    }

    @Synchronized
    fun snapshot(): List<CapriUsbSession> = sessions.values.toList()

    @Synchronized
    fun clear() = sessions.clear()

    private fun active(device: CapriUsbDevice): CapriUsbSession? =
        sessions[key(device)]?.takeIf { it.state != CapriUsbSessionState.DISCONNECTED }

    private fun key(device: CapriUsbDevice): String =
        "${device.deviceName}|${device.vendorId}|${device.productId}"

    private fun timestamp(): Long = now().also { require(it >= 0) }
}
