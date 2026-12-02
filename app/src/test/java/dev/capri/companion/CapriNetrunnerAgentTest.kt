package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriNetrunnerAgentTest {
    private val now = 5_000L
    private val fakeProbe: (CapriAssessmentScope, String, Int, Long, String) -> CapriPortProbeResult =
        { _, host, port, _, _ ->
            CapriPortProbeResult(
                host, port,
                if (port == 443) CapriPortState.OPEN else CapriPortState.CLOSED_OR_REJECTED,
                "Test observation"
            )
        }

    @Test fun runsOnlyExplicitlyListedPortsOnPrivateTarget() {
        val agent = CapriNetrunnerAgent(checkPort = fakeProbe)
        val report = agent.run(
            CapriNetrunnerRequest("192.168.1.20", listOf(443, 80), true, 4_000, 8_000),
            now
        )
        assertEquals(listOf(80, 443), report.results.map { it.port })
        assertEquals(CapriPortState.OPEN, report.results.last().state)
        assertEquals(CapriSessionState.CLOSED_CLEAN, report.sessionReceipt?.state)
    }

    @Test fun defaultProbeTracksAndReleasesItsSocket() {
        java.net.ServerSocket(0).use { server ->
            val lifecycle = CapriSessionLifecycle { "netrunner-session" }
            val report = CapriNetrunnerAgent(sessionLifecycle = lifecycle).run(
                CapriNetrunnerRequest(
                    "127.0.0.1", listOf(server.localPort), true, 4_000, 8_000
                ),
                now
            )
            assertEquals(CapriPortState.OPEN, report.results.single().state)
            assertEquals(CapriSessionState.CLOSED_CLEAN, report.sessionReceipt?.state)
            assertEquals(1, report.sessionReceipt?.resources?.size)
            assertTrue(report.sessionReceipt?.resources?.single()?.released == true)
        }
    }

    @Test fun refusesWithoutOwnerConfirmation() {
        val agent = CapriNetrunnerAgent(checkPort = fakeProbe)
        assertTrue(runCatching {
            agent.run(CapriNetrunnerRequest("192.168.1.20", listOf(443), false, 4_000, 8_000), now)
        }.isFailure)
    }

    @Test fun refusesPublicTargetsAndHostnames() {
        val agent = CapriNetrunnerAgent(checkPort = fakeProbe)
        for (host in listOf("8.8.8.8", "example.com", "192.168.1.20/24")) {
            assertTrue(runCatching {
                agent.run(CapriNetrunnerRequest(host, listOf(443), true, 4_000, 8_000), now)
            }.isFailure)
        }
    }

    @Test fun refusesPortRangesDuplicatesAndOversizedRuns() {
        val agent = CapriNetrunnerAgent(checkPort = fakeProbe)
        val invalidPorts = listOf(
            listOf(80, 80),
            listOf(0),
            (1..17).toList()
        )
        invalidPorts.forEach { ports ->
            assertTrue(runCatching {
                agent.run(CapriNetrunnerRequest("127.0.0.1", ports, true, 4_000, 8_000), now)
            }.isFailure)
        }
    }

    @Test fun refusesExpiredAuthorization() {
        val agent = CapriNetrunnerAgent(checkPort = fakeProbe)
        assertTrue(runCatching {
            agent.run(CapriNetrunnerRequest("127.0.0.1", listOf(443), true, 1_000, 4_000), now)
        }.isFailure)
    }
}
