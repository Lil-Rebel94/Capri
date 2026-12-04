package dev.capri.companion

import org.junit.Assert.*
import org.junit.Test

class CapriOwnerApprovalCoordinatorTest {
    private val request = CapriOwnerApprovalRequest(
        requestId = "request_0001",
        resource = "USB device 1234:5678",
        operation = CapriOwnerOperation.USE,
        rationale = "Inspect supported device interfaces",
        scope = "Read descriptors only",
        riskSummary = "Read-only device inspection",
        createdAtEpochMillis = 100L
    )
    private val pending = requireNotNull(CapriOwnerApprovalCoordinator.create(request))

    @Test fun affirmativeRequiresBiometricBeforeExecution() {
        val awaitingBio = requireNotNull(
            CapriOwnerApprovalCoordinator.decide(pending, CapriOwnerDecision.APPROVE, 110L)
        )
        assertEquals(CapriOwnerApprovalState.AWAITING_BIOMETRIC, awaitingBio.state)
        assertNull(CapriOwnerApprovalCoordinator.markExecuted(awaitingBio))
        val authenticated = requireNotNull(
            CapriOwnerApprovalCoordinator.biometricResult(awaitingBio, true)
        )
        assertEquals(
            CapriOwnerApprovalState.AUTHENTICATED_FOR_THIS_ACTION,
            authenticated.state
        )
        val consumed = requireNotNull(CapriOwnerApprovalCoordinator.beginExecution(authenticated))
        assertEquals(CapriOwnerApprovalState.EXECUTION_ATTEMPTED, consumed.state)
        assertNull(CapriOwnerApprovalCoordinator.beginExecution(consumed))
        assertEquals(
            CapriOwnerApprovalState.EXECUTED,
            requireNotNull(CapriOwnerApprovalCoordinator.markExecuted(consumed)).state
        )
    }

    @Test fun declineClosesRequestAndCannotBeReopenedAsDeferred() {
        val declined = requireNotNull(
            CapriOwnerApprovalCoordinator.decide(pending, CapriOwnerDecision.DECLINE, 110L)
        )
        assertEquals(CapriOwnerApprovalState.DECLINED, declined.state)
        assertNull(CapriOwnerApprovalCoordinator.reopenDeferred(declined, 120L))
        assertNull(CapriOwnerApprovalCoordinator.biometricResult(declined, true))
    }

    @Test fun deferStoresOptionalReminderButNeverApproves() {
        val deferred = requireNotNull(
            CapriOwnerApprovalCoordinator.decide(
                pending, CapriOwnerDecision.DEFER, 110L, remindAtEpochMillis = 500L
            )
        )
        assertEquals(CapriOwnerApprovalState.DEFERRED, deferred.state)
        assertEquals(500L, deferred.remindAtEpochMillis)
        assertNull(CapriOwnerApprovalCoordinator.biometricResult(deferred, true))
        val reopened = requireNotNull(CapriOwnerApprovalCoordinator.reopenDeferred(deferred, 500L))
        assertEquals(CapriOwnerApprovalState.AWAITING_OWNER_DECISION, reopened.state)
        assertNull(reopened.remindAtEpochMillis)
    }

    @Test fun deferWithoutReminderStillPersistsAsDeferred() {
        val deferred = requireNotNull(
            CapriOwnerApprovalCoordinator.decide(pending, CapriOwnerDecision.DEFER, 110L)
        )
        assertEquals(CapriOwnerApprovalState.DEFERRED, deferred.state)
        assertNull(deferred.remindAtEpochMillis)
    }

    @Test fun failedBiometricNeverAllowsExecution() {
        val awaitingBio = requireNotNull(
            CapriOwnerApprovalCoordinator.decide(pending, CapriOwnerDecision.APPROVE, 110L)
        )
        val failed = requireNotNull(
            CapriOwnerApprovalCoordinator.biometricResult(awaitingBio, false)
        )
        assertEquals(CapriOwnerApprovalState.AUTHENTICATION_FAILED, failed.state)
        assertNull(CapriOwnerApprovalCoordinator.markExecuted(failed))
    }

    @Test fun failedAuthenticationReturnsToFreshOwnerDecision() {
        val awaitingBio = requireNotNull(
            CapriOwnerApprovalCoordinator.decide(pending, CapriOwnerDecision.APPROVE, 110L)
        )
        val failed = requireNotNull(
            CapriOwnerApprovalCoordinator.biometricResult(awaitingBio, false)
        )
        val reopened = requireNotNull(
            CapriOwnerApprovalCoordinator.retryAfterAuthenticationFailure(failed)
        )
        assertEquals(CapriOwnerApprovalState.AWAITING_OWNER_DECISION, reopened.state)
        assertNull(CapriOwnerApprovalCoordinator.retryAfterAuthenticationFailure(reopened))
    }

    @Test fun invalidTransitionsAreRejected() {
        assertNull(CapriOwnerApprovalCoordinator.decide(pending, CapriOwnerDecision.APPROVE, 99L))
        assertNull(CapriOwnerApprovalCoordinator.decide(pending, CapriOwnerDecision.DEFER, 110L, 110L))
        assertNull(CapriOwnerApprovalCoordinator.markExecuted(pending))
        assertNull(CapriOwnerApprovalCoordinator.beginExecution(pending))
        assertNull(CapriOwnerApprovalCoordinator.biometricResult(pending, true))
    }

    @Test fun malformedRequestCannotBeCreated() {
        assertNull(CapriOwnerApprovalCoordinator.create(request.copy(scope = " ")))
    }

    @Test fun oversizedReviewDetailAndMalformedHashAreRejected() {
        assertNull(CapriOwnerApprovalCoordinator.create(request.copy(detailText = "x".repeat(40_001))))
        assertNull(CapriOwnerApprovalCoordinator.create(request.copy(contentHash = "not-a-sha256")))
        assertNotNull(CapriOwnerApprovalCoordinator.create(request.copy(
            detailText = "complete patch text", contentHash = "a".repeat(64)
        )))
    }
}
