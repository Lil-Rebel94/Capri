package dev.capri.companion

/**
 * Safe-by-design scaffolding for Capri's future self-extension pipeline.
 *
 * This models proposals and their review lifecycle only. It deliberately does
 * not compile or execute generated code. A production builder must validate,
 * test, and run extensions in a restricted worker before registering them.
 */
enum class ToolBuildStage {
    PROPOSED,
    SPECIFIED,
    IMPLEMENTED,
    TESTED,
    NEEDS_PERMISSION,
    APPROVED_FOR_INSTALL,
    INSTALLED,
    REJECTED
}

enum class ToolRisk {
    READ_ONLY,
    LOCAL_MUTATION,
    NETWORK,
    DEVICE_CONTROL,
    PRIVILEGED_OR_DESTRUCTIVE
}

data class ToolBuildRequest(
    val id: String,
    val goal: String,
    val reasonMissing: String,
    val requestedCapabilities: Set<String>,
    val risk: ToolRisk,
    val requiresNetwork: Boolean = false
)

data class ToolBuildRecord(
    val request: ToolBuildRequest,
    val stage: ToolBuildStage,
    val implementationReference: String? = null,
    val testReportReference: String? = null,
    val grantedCapabilities: Set<String> = emptySet(),
    val note: String = ""
)

object CapriToolBuilder {
    /**
     * Creates a proposal, never an executable tool. Input is bounded to avoid
     * accidentally turning arbitrary prompts into unbounded build instructions.
     */
    fun propose(request: ToolBuildRequest): ToolBuildRecord {
        require(request.id.matches(Regex("[a-z][a-z0-9_]{2,63}"))) {
            "Tool id must be a stable lowercase identifier."
        }
        require(request.goal.isNotBlank() && request.goal.length <= 2_000) {
            "Goal must contain 1–2000 characters."
        }
        require(request.reasonMissing.isNotBlank() && request.reasonMissing.length <= 1_000) {
            "Explain what existing capability is missing (1–1000 characters)."
        }
        require(request.requestedCapabilities.isNotEmpty()) {
            "Declare the capabilities the proposed tool needs."
        }
        require(request.requestedCapabilities.all {
            it.matches(Regex("[a-z][a-z0-9_.-]{1,63}"))
        }) {
            "Capabilities must use stable identifiers."
        }
        return ToolBuildRecord(
            request = request,
            stage = ToolBuildStage.PROPOSED,
            note = "Proposal only. No code has been generated, executed, or granted access."
        )
    }

    /**
     * Advances only when concrete implementation and test evidence are supplied.
     * These references must later resolve to artifacts produced by the trusted
     * build pipeline; a model's assertion alone is not evidence.
     */
    fun recordImplementation(
        record: ToolBuildRecord,
        implementationReference: String
    ): ToolBuildRecord {
        require(record.stage == ToolBuildStage.SPECIFIED || record.stage == ToolBuildStage.PROPOSED)
        require(implementationReference.isNotBlank() && implementationReference.length <= 500)
        return record.copy(
            stage = ToolBuildStage.IMPLEMENTED,
            implementationReference = implementationReference,
            note = "Implementation recorded; tests and capability review are still required."
        )
    }

    fun recordPassingTests(
        record: ToolBuildRecord,
        testReportReference: String
    ): ToolBuildRecord {
        require(record.stage == ToolBuildStage.IMPLEMENTED)
        require(testReportReference.isNotBlank() && testReportReference.length <= 500)
        return record.copy(
            stage = ToolBuildStage.TESTED,
            testReportReference = testReportReference,
            note = "Test evidence recorded; permissions and installation remain separate steps."
        )
    }

    /**
     * Installation requires explicit grants for every requested capability.
     * Risky/destructive operations must be exposed for a separate, stronger
     * policy gate in the host app; this function never grants Android permissions.
     */
    fun approveForInstall(
        record: ToolBuildRecord,
        grantedCapabilities: Set<String>,
        explicitInstallApproval: Boolean
    ): ToolBuildRecord {
        require(record.stage == ToolBuildStage.TESTED)
        require(record.implementationReference != null && record.testReportReference != null)
        require(explicitInstallApproval) { "Explicit installation approval is required." }
        require(grantedCapabilities.containsAll(record.request.requestedCapabilities)) {
            "Every requested capability must be reviewed and granted."
        }
        require(record.request.risk != ToolRisk.PRIVILEGED_OR_DESTRUCTIVE) {
            "Privileged/destructive tools need a dedicated review flow, not generic approval."
        }
        return record.copy(
            stage = ToolBuildStage.APPROVED_FOR_INSTALL,
            grantedCapabilities = grantedCapabilities.toSet(),
            note = "Approved for installation; Android permissions and runtime policy still apply."
        )
    }

    fun markInstalled(record: ToolBuildRecord): ToolBuildRecord {
        require(record.stage == ToolBuildStage.APPROVED_FOR_INSTALL)
        return record.copy(
            stage = ToolBuildStage.INSTALLED,
            note = "Installed in the host's extension registry; runtime sandbox checks are still required."
        )
    }
}
