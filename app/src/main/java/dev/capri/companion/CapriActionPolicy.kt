package dev.capri.companion

/**
 * Owner-configurable autonomy for tool execution.
 *
 * This policy is a local decision gate. It does not itself execute tools,
 * grant Android permissions, or prove that a target endpoint is trustworthy.
 */
enum class CapriAutonomyLevel {
    OBSERVE_ONLY,
    RECOMMEND_ONLY,
    PREAUTHORIZED_LOW_IMPACT,
    CONFIRM_EACH_ACTION
}

enum class CapriToolActionRisk {
    READ_ONLY,
    REVERSIBLE,
    SENSITIVE,
    DESTRUCTIVE
}

data class CapriToolActionRequest(
    val toolId: String,
    val capability: String,
    val targetId: String,
    val actionId: String,
    val risk: CapriToolActionRisk,
    val summary: String
)

enum class CapriActionDisposition {
    ALLOW_EXECUTION,
    REQUIRE_CONFIRMATION,
    RECOMMEND_ONLY,
    DENY
}

data class CapriActionAuthorization(
    val disposition: CapriActionDisposition,
    val reason: String
)

object CapriActionPolicy {
    fun authorize(
        request: CapriToolActionRequest,
        autonomy: CapriAutonomyLevel,
        grants: Collection<CapriCapabilityGrant>,
        nowEpochMillis: Long,
        explicitConfirmation: Boolean = false
    ): CapriActionAuthorization {
        if (!request.toolId.matches(Regex("[a-z][a-z0-9_]{2,63}")) ||
            !request.capability.matches(Regex("[a-z][a-z0-9_.-]{1,63}")) ||
            request.targetId.isBlank() || request.targetId.length > 160 ||
            request.actionId.isBlank() || request.actionId.length > 80 ||
            request.summary.isBlank() || request.summary.length > 240 ||
            nowEpochMillis < 0
        ) {
            return deny("Action metadata is invalid or outside supported bounds.")
        }

        if (!CapriCapabilityPolicy.isGranted(
                grants, request.toolId, request.capability, nowEpochMillis
            )
        ) {
            return deny("The required tool capability is not currently granted.")
        }

        if (autonomy == CapriAutonomyLevel.OBSERVE_ONLY) {
            return if (request.risk == CapriToolActionRisk.READ_ONLY) {
                allow("Read-only observation is permitted by the current autonomy level.")
            } else deny("Observe-only mode does not permit state-changing actions.")
        }

        if (autonomy == CapriAutonomyLevel.RECOMMEND_ONLY) {
            return CapriActionAuthorization(
                CapriActionDisposition.RECOMMEND_ONLY,
                "The action may be prepared and explained but not executed in recommend-only mode."
            )
        }

        val requiresConfirmation = when (request.risk) {
            CapriToolActionRisk.READ_ONLY -> autonomy == CapriAutonomyLevel.CONFIRM_EACH_ACTION
            CapriToolActionRisk.REVERSIBLE -> autonomy == CapriAutonomyLevel.CONFIRM_EACH_ACTION
            CapriToolActionRisk.SENSITIVE, CapriToolActionRisk.DESTRUCTIVE -> true
        }

        if (requiresConfirmation && !explicitConfirmation) {
            return CapriActionAuthorization(
                CapriActionDisposition.REQUIRE_CONFIRMATION,
                "This action requires a fresh, explicit owner confirmation."
            )
        }

        return allow(
            if (requiresConfirmation) {
                "Fresh confirmation and an active capability grant are present."
            } else {
                "Action is within the owner's pre-authorized low-impact autonomy setting."
            }
        )
    }

    private fun allow(reason: String) =
        CapriActionAuthorization(CapriActionDisposition.ALLOW_EXECUTION, reason)

    private fun deny(reason: String) =
        CapriActionAuthorization(CapriActionDisposition.DENY, reason)
}
