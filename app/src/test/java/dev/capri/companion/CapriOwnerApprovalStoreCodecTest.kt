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
            CapriOwnerApprovalCoordinator.biometricResult(awaitingBio, true)
        )
        val restored = CapriOwnerApprovalStore.decode(
            CapriOwnerApprovalStore.encode(listOf(authenticated))
        ).single()
        assertEquals(CapriOwnerApprovalState.AWAITING_OWNER_DECISION, restored.state)
    }

    @Test fun fullReviewDetailsAndHashSurvivePersistence() {
        val detailed = request.copy(
            detailText = "diff --git a/brain/main.py b/brain/main.py\\n+new guarded route",
            contentHash = "b".repeat(64)
        )
        val record = requireNotNull(CapriOwnerApprovalCoordinator.create(detailed))
        val restored = CapriOwnerApprovalStore.decode(
            CapriOwnerApprovalStore.encode(listOf(record))
        ).single()
        assertEquals(detailed, restored.request)
    }

    @Test fun legacyRecordWithoutNewFieldsRestoresWithEmptyDetails() {
        val legacy = """[{"request_id":"request_0002","resource":"Bluetooth sensor","operation":"USE","rationale":"Read sensor metadata","scope":"Metadata only","risk_summary":"Read-only","created_at":1000,"state":"AWAITING_OWNER_DECISION","deferred_at":null,"remind_at":null}]"""
        val restored = CapriOwnerApprovalStore.decode(legacy).single()
        assertEquals("", restored.request.detailText)
        assertEquals("", restored.request.contentHash)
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
