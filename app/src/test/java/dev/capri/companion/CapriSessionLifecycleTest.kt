package dev.capri.companion

import org.junit.Assert.*
import org.junit.Test

class CapriSessionLifecycleTest {
    @Test fun releasesResourcesInReverseOrderAndConfirmsCleanClose() {
        val order = mutableListOf<String>()
        val lifecycle = CapriSessionLifecycle { "session-001" }
        val session = lifecycle.open(nowEpochMillis = 100)
        assertTrue(lifecycle.registerCleanup(session.sessionId, "socket") { order += "socket"; true })
        assertTrue(lifecycle.registerCleanup(session.sessionId, "worker") { order += "worker"; true })

        val receipt = lifecycle.close(session.sessionId, 200)!!
        assertEquals(listOf("worker", "socket"), order)
        assertEquals(CapriSessionState.CLOSED_CLEAN, receipt.state)
        assertEquals(listOf("worker", "socket"), receipt.resources.map { it.resourceId })
        assertTrue(receipt.resources.all { it.released })
    }

    @Test fun recordsFailedCleanupInsteadOfClaimingSuccess() {
        val lifecycle = CapriSessionLifecycle { "session-002" }
        val session = lifecycle.open(nowEpochMillis = 100)
        lifecycle.registerCleanup(session.sessionId, "temporary-file") { false }

        val receipt = lifecycle.close(session.sessionId, 150)!!
        assertEquals(CapriSessionState.CLEANUP_INCOMPLETE, receipt.state)
        assertFalse(receipt.resources.single().released)
    }

    @Test fun interruptionNeverClaimsRemoteClosureWasVerified() {
        val lifecycle = CapriSessionLifecycle { "session-003" }
        val session = lifecycle.open(endpointId = "device_0001", nowEpochMillis = 100)
        lifecycle.registerCleanup(session.sessionId, "local-stream") { true }

        val receipt = lifecycle.markConnectionLost(session.sessionId, 125)!!
        assertEquals(CapriSessionState.CLOSURE_UNVERIFIED, receipt.state)
        assertTrue(receipt.interruptionObserved)
        assertTrue(receipt.resources.single().released)
    }

    @Test fun closeIsIdempotentAndUnknownSessionsAreNotCreated() {
        var releases = 0
        val lifecycle = CapriSessionLifecycle { "session-004" }
        val session = lifecycle.open(nowEpochMillis = 100)
        lifecycle.registerCleanup(session.sessionId, "socket") { releases++; true }

        lifecycle.close(session.sessionId, 110)
        val repeated = lifecycle.close(session.sessionId, 120)!!
        assertEquals(1, releases)
        assertEquals(110L, repeated.closedAtEpochMillis)
        assertNull(lifecycle.get("missing-session"))
    }

    @Test fun rejectsDuplicateResourcesAndInvalidEndpointIds() {
        val lifecycle = CapriSessionLifecycle { "session-005" }
        assertTrue(runCatching { lifecycle.open(endpointId = "bad id", nowEpochMillis = 100) }.isFailure)
        val session = lifecycle.open(nowEpochMillis = 100)
        assertTrue(lifecycle.registerCleanup(session.sessionId, "socket") { true })
        assertFalse(lifecycle.registerCleanup(session.sessionId, "socket") { true })
    }
}
