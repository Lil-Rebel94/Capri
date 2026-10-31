package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Test

class CapriActionPolicyTest {
    private val grant = CapriCapabilityGrant(
        toolId = "termux_bridge",
        capability = "termux.project.inspect",
        grantedAtEpochMillis = 100L,
        expiresAtEpochMillis = 1_000L
    )
    private val request = CapriToolActionRequest(
        toolId = "termux_bridge",
        capability = "termux.project.inspect",
        targetId = "approved-project",
        actionId = "git_status",
        risk = CapriToolActionRisk.READ_ONLY,
        summary = "Inspect working tree status"
    )

    @Test fun observeOnlyAllowsReadOnlyWithGrant() {
        assertEquals(
            CapriActionDisposition.ALLOW_EXECUTION,
            CapriActionPolicy.authorize(
                request, CapriAutonomyLevel.OBSERVE_ONLY, listOf(grant), 500L
            ).disposition
        )
    }

    @Test fun observeOnlyRejectsMutationEvenWithGrant() {
        assertEquals(
            CapriActionDisposition.DENY,
            CapriActionPolicy.authorize(
                request.copy(risk = CapriToolActionRisk.REVERSIBLE),
                CapriAutonomyLevel.OBSERVE_ONLY, listOf(grant), 500L
            ).disposition
        )
    }

    @Test fun preauthorizedModeAllowsReversibleActionButNotSensitiveAction() {
        val reversible = request.copy(risk = CapriToolActionRisk.REVERSIBLE)
        assertEquals(
            CapriActionDisposition.ALLOW_EXECUTION,
            CapriActionPolicy.authorize(
                reversible, CapriAutonomyLevel.PREAUTHORIZED_LOW_IMPACT,
                listOf(grant), 500L
            ).disposition
        )
        assertEquals(
            CapriActionDisposition.REQUIRE_CONFIRMATION,
            CapriActionPolicy.authorize(
                reversible.copy(risk = CapriToolActionRisk.SENSITIVE),
                CapriAutonomyLevel.PREAUTHORIZED_LOW_IMPACT, listOf(grant), 500L
            ).disposition
        )
    }

    @Test fun sensitiveAndDestructiveActionsAlwaysRequireFreshConfirmation() {
        for (risk in listOf(CapriToolActionRisk.SENSITIVE, CapriToolActionRisk.DESTRUCTIVE)) {
            assertEquals(
                CapriActionDisposition.REQUIRE_CONFIRMATION,
                CapriActionPolicy.authorize(
                    request.copy(risk = risk),
                    CapriAutonomyLevel.PREAUTHORIZED_LOW_IMPACT,
                    listOf(grant), 500L
                ).disposition
            )
            assertEquals(
                CapriActionDisposition.ALLOW_EXECUTION,
                CapriActionPolicy.authorize(
                    request.copy(risk = risk),
                    CapriAutonomyLevel.PREAUTHORIZED_LOW_IMPACT,
                    listOf(grant), 500L, explicitConfirmation = true
                ).disposition
            )
        }
    }

    @Test fun missingOrExpiredGrantDeniesExecution() {
        assertEquals(
            CapriActionDisposition.DENY,
            CapriActionPolicy.authorize(
                request, CapriAutonomyLevel.PREAUTHORIZED_LOW_IMPACT, emptyList(), 500L
            ).disposition
        )
        assertEquals(
            CapriActionDisposition.DENY,
            CapriActionPolicy.authorize(
                request, CapriAutonomyLevel.PREAUTHORIZED_LOW_IMPACT, listOf(grant), 1_000L
            ).disposition
        )
    }

    @Test fun recommendOnlyNeverExecutes() {
        assertEquals(
            CapriActionDisposition.RECOMMEND_ONLY,
            CapriActionPolicy.authorize(
                request.copy(risk = CapriToolActionRisk.REVERSIBLE),
                CapriAutonomyLevel.RECOMMEND_ONLY, listOf(grant), 500L
            ).disposition
        )
    }

    @Test fun malformedRequestsAreDenied() {
        assertEquals(
            CapriActionDisposition.DENY,
            CapriActionPolicy.authorize(
                request.copy(targetId = " "),
                CapriAutonomyLevel.PREAUTHORIZED_LOW_IMPACT, listOf(grant), 500L
            ).disposition
        )
    }
}
