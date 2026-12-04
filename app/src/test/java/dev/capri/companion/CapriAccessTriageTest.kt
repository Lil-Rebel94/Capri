package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriAccessTriageTest {
    private fun observation(
        signal: CapriAccessSignal,
        evidence: String = "observed test indicator",
        corroborated: Boolean = false,
        approved: Boolean = false
    ) = CapriAccessObservation(signal, evidence, "unit-test", 100, corroborated, approved)

    @Test fun emptyInputDoesNotClaimSystemIsClean() {
        val finding = CapriAccessTriage.assess(emptyList())
        assertEquals(CapriFindingLevel.INFORMATIONAL, finding.level)
        assertTrue(finding.caveats.any { it.contains("does not prove the system is clean") })
    }

    @Test fun oneUnexplainedIndicatorNeedsReviewNotProof() {
        val finding = CapriAccessTriage.assess(
            listOf(observation(CapriAccessSignal.UNEXPECTED_PERSISTENCE))
        )
        assertEquals(CapriFindingLevel.NEEDS_REVIEW, finding.level)
        assertTrue(finding.caveats.any { it.contains("not proof") })
    }

    @Test fun approvedChangeIsExcludedFromSuspicion() {
        val finding = CapriAccessTriage.assess(
            listOf(observation(CapriAccessSignal.UNEXPECTED_PERSISTENCE, approved = true))
        )
        assertEquals(CapriFindingLevel.INFORMATIONAL, finding.level)
        assertTrue(finding.signals.isEmpty())
    }

    @Test fun corroboratedReentryAfterRevocationIsHighConcern() {
        val finding = CapriAccessTriage.assess(
            listOf(observation(CapriAccessSignal.REENTRY_AFTER_REVOCATION, corroborated = true))
        )
        assertEquals(CapriFindingLevel.HIGH_CONCERN, finding.level)
    }

    @Test fun invalidEvidenceIsIgnoredAndReported() {
        val finding = CapriAccessTriage.assess(
            listOf(observation(CapriAccessSignal.AUDIT_RECORD_GAP, evidence = " "))
        )
        assertTrue(finding.signals.isEmpty())
        assertTrue(finding.caveats.any { it.contains("ignored") })
    }
}
