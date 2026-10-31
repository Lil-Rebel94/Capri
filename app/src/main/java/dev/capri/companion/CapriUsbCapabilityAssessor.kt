package dev.capri.companion

/**
 * Evidence-based capability assessment for one directly attached USB device.
 *
 * Classification is a protocol-family hint, never proof of operational support.
 * An adapter is reported as available only when the caller supplies a verified,
 * installed adapter registration for that exact family.
 */
data class CapriUsbInterfaceEvidence(
    val interfaceNumber: Int,
    val interfaceClass: Int,
    val interfaceSubclass: Int,
    val interfaceProtocol: Int
) {
    init {
        require(interfaceNumber >= 0)
        require(interfaceClass in 0..0xFF)
        require(interfaceSubclass in 0..0xFF)
        require(interfaceProtocol in 0..0xFF)
    }

    fun protocolHint(): CapriUsbProtocolHint =
        CapriUsbProtocolRegistry.classify(interfaceClass, interfaceSubclass, interfaceProtocol)
}

data class CapriUsbAdapterRegistration(
    val family: CapriUsbProtocolFamily,
    val adapterId: String,
    val version: String,
    val verified: Boolean
) {
    init {
        require(adapterId.isNotBlank())
        require(version.isNotBlank())
    }
}

enum class CapriUsbCapabilityLevel {
    DEVICE_DETECTED,
    USER_CONSENT_REQUIRED,
    ANDROID_PERMISSION_REQUIRED,
    DESCRIPTOR_INSPECTION_AVAILABLE,
    PROTOCOL_ADAPTER_REQUIRED,
    ADAPTER_AVAILABLE_PENDING_PROTOCOL_VALIDATION,
    READY_FOR_EXPLICITLY_AUTHORIZED_OPERATIONS
}

data class CapriUsbInterfaceAssessment(
    val interfaceNumber: Int,
    val family: CapriUsbProtocolFamily,
    val adapterId: String?,
    val adapterVerified: Boolean,
    val capabilityLevel: CapriUsbCapabilityLevel,
    val explanation: String
)

data class CapriUsbCapabilityAssessment(
    val deviceKey: String,
    val userConsented: Boolean,
    val androidPermissionGranted: Boolean,
    val descriptorInspectionAllowed: Boolean,
    val interfaces: List<CapriUsbInterfaceAssessment>,
    val overallLevel: CapriUsbCapabilityLevel,
    val limitations: List<String>
)

/**
 * Produces a conservative capability report. This class performs no USB I/O.
 * Adapter registration alone does not authorize device operations; a separate
 * action grant and protocol-specific validation are still required.
 */
object CapriUsbCapabilityAssessor {
    fun assess(
        device: CapriUsbDevice,
        userConsented: Boolean,
        androidPermissionGranted: Boolean,
        interfaceEvidence: List<CapriUsbInterfaceEvidence>,
        installedAdapters: List<CapriUsbAdapterRegistration> = emptyList()
    ): CapriUsbCapabilityAssessment {
        val descriptorAccess = userConsented && androidPermissionGranted
        val adapterByFamily = installedAdapters
            .filter { it.verified }
            .associateBy { it.family }

        val assessed = interfaceEvidence.map { evidence ->
            val hint = evidence.protocolHint()
            val adapter = adapterByFamily[hint.family]
            val level = when {
                !userConsented -> CapriUsbCapabilityLevel.USER_CONSENT_REQUIRED
                !androidPermissionGranted -> CapriUsbCapabilityLevel.ANDROID_PERMISSION_REQUIRED
                adapter == null -> CapriUsbCapabilityLevel.PROTOCOL_ADAPTER_REQUIRED
                else -> CapriUsbCapabilityLevel.ADAPTER_AVAILABLE_PENDING_PROTOCOL_VALIDATION
            }
            CapriUsbInterfaceAssessment(
                interfaceNumber = evidence.interfaceNumber,
                family = hint.family,
                adapterId = adapter?.adapterId,
                adapterVerified = adapter != null,
                capabilityLevel = level,
                explanation = when {
                    !userConsented -> "Explicit user consent is required before descriptor inspection."
                    !androidPermissionGranted -> "Android USB permission is required before descriptor inspection."
                    adapter == null -> hint.family.accessNotes
                    else -> "Verified adapter is installed; validate this device's protocol and capabilities before offering operations."
                }
            )
        }

        val overall = when {
            !userConsented -> CapriUsbCapabilityLevel.USER_CONSENT_REQUIRED
            !androidPermissionGranted -> CapriUsbCapabilityLevel.ANDROID_PERMISSION_REQUIRED
            interfaceEvidence.isEmpty() -> CapriUsbCapabilityLevel.DESCRIPTOR_INSPECTION_AVAILABLE
            assessed.all { it.adapterVerified } ->
                CapriUsbCapabilityLevel.ADAPTER_AVAILABLE_PENDING_PROTOCOL_VALIDATION
            else -> CapriUsbCapabilityLevel.PROTOCOL_ADAPTER_REQUIRED
        }

        val limitations = buildList {
            if (!userConsented) add("No explicit Capri-level consent recorded.")
            if (!androidPermissionGranted) add("Android has not granted USB access.")
            if (interfaceEvidence.isEmpty()) add("No interface descriptor evidence supplied; no protocol can be inferred.")
            if (assessed.any { it.family == CapriUsbProtocolFamily.VENDOR_SPECIFIC }) {
                add("Vendor-specific interfaces need vendor documentation or a reverse-engineered protocol in an authorized test environment.")
            }
            if (assessed.any { it.adapterVerified }) {
                add("Adapter presence does not prove device compatibility or grant permission for sensitive operations.")
            }
            add("This report performs no device communication and does not infer ownership, unlock state, or authorization.")
        }

        return CapriUsbCapabilityAssessment(
            deviceKey = "${device.deviceName}|${device.vendorId}|${device.productId}",
            userConsented = userConsented,
            androidPermissionGranted = androidPermissionGranted,
            descriptorInspectionAllowed = descriptorAccess,
            interfaces = assessed,
            overallLevel = overall,
            limitations = limitations
        )
    }
}
