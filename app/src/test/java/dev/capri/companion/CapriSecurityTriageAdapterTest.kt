package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriSecurityTriageAdapterTest {
    @Test fun noExplicitIndicatorsProducesInformationalFinding() {
        // Passive BLE/NSD/USB inventory is intentionally not an adapter input.
        val finding = CapriSecurityTriageAdapter.assessExplicitIndicators(emptyList())
        assertEquals(CapriFindingLevel.INFORMATIONAL, finding.level)
        assertTrue(finding.signals.isEmpty())
        assertTrue(finding.caveats.any { it.contains("does not prove the system is clean") })
    }

    @Test fun explicitlyClassifiedEvidenceReachesTriageWithProvenance() {
        val finding = CapriSecurityTriageAdapter.assessExplicitIndicators(
            listOf(
                CapriClassifiedAccessIndicator(
                    signal = CapriAccessSignal.UNEXPECTED_REMOTE_CONTROL_CHANNEL,
                    evidence = "Unexpected authenticated control endpoint recorded",
                    source = "owner-reviewed endpoint audit",
                    observedAtEpochMillis = 1234
                )
            )
        )
        assertEquals(CapriFindingLevel.NEEDS_REVIEW, finding.level)
        assertTrue(finding.evidence.single().contains("owner-reviewed endpoint audit"))
        assertTrue(finding.evidence.single().contains("1234"))
    }

    @Test fun approvedExplicitChangeIsNotFlagged() {
        val finding = CapriSecurityTriageAdapter.assessExplicitIndicators(
            listOf(
                CapriClassifiedAccessIndicator(
                    signal = CapriAccessSignal.PRIVILEGE_CHANGE_WITHOUT_APPROVAL,
                    evidence = "Privilege change found in audit",
                    source = "system audit",
                    observedAtEpochMillis = 1234,
                    knownApprovedChange = true
                )
            )
        )
        assertEquals(CapriFindingLevel.INFORMATIONAL, finding.level)
        assertTrue(finding.signals.isEmpty())
    }
}
