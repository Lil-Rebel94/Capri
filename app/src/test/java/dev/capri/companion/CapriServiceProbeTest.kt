package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriServiceProbeTest {
    private val scope = CapriAssessmentScope(
        id = "probe-lab-01",
        hosts = setOf("127.0.0.1"),
        ports = setOf(1, 80),
        allowedTests = setOf(CapriAssessmentTestClass.ACTIVE_SERVICE_CHECK),
        startsAtEpochMillis = 100,
        expiresAtEpochMillis = 1_000
    )

    @Test fun blocksHostOrPortOutsideScopeBeforeConnecting() {
        val probe = CapriServiceProbe()
        val wrongHost = probe.checkTcpPort(scope, "127.0.0.2", 80, 500)
        val wrongPort = probe.checkTcpPort(scope, "127.0.0.1", 443, 500)
        assertEquals(CapriPortState.BLOCKED_BY_SCOPE, wrongHost.state)
        assertEquals(CapriPortState.BLOCKED_BY_SCOPE, wrongPort.state)
    }

    @Test fun rejectsUnreasonableTimeoutConfiguration() {
        assertTrue(runCatching { CapriServiceProbe(100) }.isFailure)
        assertTrue(runCatching { CapriServiceProbe(6_000) }.isFailure)
    }

    @Test fun allowedLoopbackProbeReturnsBoundedResult() {
        val result = CapriServiceProbe(250).checkTcpPort(scope, "127.0.0.1", 1, 500)
        assertTrue(result.state in setOf(
            CapriPortState.OPEN,
            CapriPortState.CLOSED_OR_REJECTED,
            CapriPortState.TIMED_OUT,
            CapriPortState.UNREACHABLE
        ))
    }
}
