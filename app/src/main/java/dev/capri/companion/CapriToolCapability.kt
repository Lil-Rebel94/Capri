package dev.capri.companion

/**
 * Evidence state for a capability Capri may discover, build, or invoke.
 *
 * This model records claims; it does not itself probe hardware, authenticate,
 * or prove that a remote operation succeeded. Callers must supply evidence
 * from the real implementation and target environment.
 */
enum class CapriCapabilityStatus {
    DOCUMENTED,
    IMPLEMENTED,
    TESTED,
    AVAILABLE,
    DEGRADED,
    UNAVAILABLE,
    MOCK_TEST_ONLY
}

/**
 * Describes a real or proposed capability without conflating documentation
 * with executable functionality.
 *
 * A capability is considered currently callable only when status is AVAILABLE
 * and the record contains a concrete implementation entry point plus a
 * successful runtime verification timestamp and environment.
 */
data class CapriToolCapability(
    val id: String,
    val name: String,
    val version: String?,
    val implementationEntryPoint: String?,
    val supportedInputs: List<String>,
    val supportedOutputs: List<String>,
    val requiredPermissions: List<String>,
    val dependencies: List<String>,
    val limitations: List<String>,
    val status: CapriCapabilityStatus,
    val evidenceDescription: String?,
    val verifiedAtEpochMillis: Long?,
    val verifiedEnvironment: String?
) {
    init {
        require(id.isNotBlank()) { "Capability id must not be blank" }
        require(name.isNotBlank()) { "Capability name must not be blank" }
        require(status != CapriCapabilityStatus.AVAILABLE ||
            (!implementationEntryPoint.isNullOrBlank() &&
                !evidenceDescription.isNullOrBlank() &&
                verifiedAtEpochMillis != null &&
                verifiedAtEpochMillis > 0 &&
                !verifiedEnvironment.isNullOrBlank())
        ) {
            "AVAILABLE requires an implementation entry point and recorded runtime verification"
        }
        require(status != CapriCapabilityStatus.MOCK_TEST_ONLY ||
            implementationEntryPoint.isNullOrBlank() ||
            implementationEntryPoint.startsWith("test:", ignoreCase = true)
        ) {
            "Mock/test-only capabilities must use a clearly test-only entry point"
        }
    }

    /**
     * This is a catalogue gate, not a substitute for a fresh runtime health
     * check immediately before an operation.
     */
    fun mayBeInvokedAfterFreshRuntimeCheck(): Boolean =
        status == CapriCapabilityStatus.AVAILABLE &&
            !implementationEntryPoint.isNullOrBlank() &&
            !evidenceDescription.isNullOrBlank() &&
            verifiedAtEpochMillis != null &&
            verifiedAtEpochMillis > 0 &&
            !verifiedEnvironment.isNullOrBlank()
}
