package dev.capri.companion

import org.junit.Assert.*
import org.junit.Test

class CapriAuthorizationLedgerTest {
    private var clock = 1000L
    private val repository = CapriInMemoryAuthorizationRepository()
    private val ledger = CapriAuthorizationLedger(repository) { clock }

    private fun grant(
        id: String = "grant-1",
        target: String = "tv-serial-123",
        capability: String = "display.read",
        scope: String = "status",
        decision: CapriAccessDecision = CapriAccessDecision.GRANTED,
        expires: Long? = 2000L
    ) = CapriAccessGrant(id, target, capability, scope, decision, clock, expires)

    @Test fun requiresExactTargetCapabilityAndScope() {
        ledger.recordDecision(grant())
        assertTrue(ledger.mayUse("tv-serial-123", "display.read", "status"))
        assertFalse(ledger.mayUse("other-device", "display.read", "status"))
        assertFalse(ledger.mayUse("tv-serial-123", "display.control", "status"))
        assertFalse(ledger.mayUse("tv-serial-123", "display.read", "all"))
    }

    @Test fun grantIdsAreImmutableAndCannotBeReassignedToAnotherTask() {
        val original = grant().copy(taskId = "task-a")
        ledger.recordDecision(original)
        try {
            ledger.recordDecision(original.copy(taskId = "task-b", targetId = "other-device"))
            fail("A previously used grant ID must never be reassigned")
        } catch (_: IllegalArgumentException) { }
        assertEquals(original, ledger.findGrant(original.id))
        assertTrue(ledger.mayUse(original.id, "task-a", "tv-serial-123", "display.read", "status"))
        assertFalse(ledger.mayUse(original.id, "task-b", "tv-serial-123", "display.read", "status"))
    }

    @Test fun taskBoundGrantRequiresExactTaskId() {
        ledger.recordDecision(grant().copy(taskId = "task-a"))
        assertTrue(ledger.mayUse("grant-1", "task-a", "tv-serial-123", "display.read", "status"))
        assertFalse(ledger.mayUse("grant-1", "task-b", "tv-serial-123", "display.read", "status"))
        assertFalse(ledger.mayUse("grant-1", "", "tv-serial-123", "display.read", "status"))
    }

    @Test fun declinedDecisionNeverAuthorizes() {
        ledger.recordDecision(grant(decision = CapriAccessDecision.DECLINED))
        assertFalse(ledger.mayUse("tv-serial-123", "display.read", "status"))
    }

    @Test fun expiredGrantNoLongerAuthorizes() {
        ledger.recordDecision(grant(expires = 1100L))
        clock = 1100L
        assertFalse(ledger.mayUse("tv-serial-123", "display.read", "status"))
    }

    @Test fun revocationImmediatelyRemovesAuthorization() {
        ledger.recordDecision(grant())
        assertTrue(ledger.mayUse("tv-serial-123", "display.read", "status"))
        ledger.revoke("grant-1")
        assertFalse(ledger.mayUse("tv-serial-123", "display.read", "status"))
    }

    @Test fun missingOrBlankScopeNeverAuthorizes() {
        ledger.recordDecision(grant())
        assertFalse(ledger.mayUse("", "display.read", "status"))
        assertFalse(ledger.mayUse("tv-serial-123", "display.read", ""))
    }
}