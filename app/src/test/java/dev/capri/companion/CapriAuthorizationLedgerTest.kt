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