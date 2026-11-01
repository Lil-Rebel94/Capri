package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Test

class CapriOwnerApprovalStoreCodecTest {
    private val request = CapriOwnerApprovalRequest(
        requestId = "request_0002",
        resource = "Bluetooth sensor",
        operation = CapriOwnerOperation.USE,
        rationale = "Read sensor metadata",
        scope = "Metadata only",
        riskSummary = "Read-only",
        createdAtEpochMillis = 1_000L
    )

    @Test fun deferredRequestAndReminderSurvivePersistence() {
        val record = requireNotNull(CapriOwnerApprovalCoordinator.create(request))
        val deferred = requireNotNull(
            CapriOwnerApprovalCoordinator.decide(
                record, CapriOwnerDecision.DEFER, 1_100L, 9_000L
            )
        )
        val restored = CapriOwnerApprovalStore.decode(CapriOwnerApprovalStore.encode(listOf(deferred))).single()
        assertEquals(CapriOwnerApprovalState.DEFERRED, restored.state)
        assertEquals(9_000L, restored.remindAtEpochMillis)
        assertEquals(deferred.request, restored.request)
    }

    @Test fun biometricApprovalIsNeverRestoredAsAuthenticated() {
        val record = requireNotNull(CapriOwnerApprovalCoordinator.create(request))
        val awaitingBio = requireNotNull(
            CapriOwnerApprovalCoordinator.decide(record, CapriOwnerDecision.APPROVE, 1_100L)
        )
        val authenticated = requireNotNull(
            CapriOwnerApprovalCoordinator.biometricResult(awaitingBio, true, 1_200L)
        )
        val restored = CapriOwnerApprovalStore.decode(
            CapriOwnerApprovalStore.encode(listOf(authenticated))
        ).single()
        assertEquals(CapriOwnerApprovalState.AWAITING_OWNER_DECISION, restored.state)
    }

    @Test fun declinedRequestRemainsDeclined() {
        val record = requireNotNull(CapriOwnerApprovalCoordinator.create(request))
        val declined = requireNotNull(
            CapriOwnerApprovalCoordinator.decide(record, CapriOwnerDecision.DECLINE, 1_100L)
        )
        val restored = CapriOwnerApprovalStore.decode(
            CapriOwnerApprovalStore.encode(listOf(declined))
        ).single()
        assertEquals(CapriOwnerApprovalState.DECLINED, restored.state)
    }
}
