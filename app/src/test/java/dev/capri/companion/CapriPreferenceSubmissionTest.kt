package dev.capri.companion

import org.junit.Assert.*
import org.junit.Test

class CapriPreferenceSubmissionTest {
    private fun received() = CapriPreferenceSubmission(
        id = "pref-1",
        originalText = "Please customize Capri's presentation.",
        createdAtEpochMs = 100L
    )

    @Test fun originalUserTextIsRetained() {
        assertEquals("Please customize Capri's presentation.", received().originalText)
    }

    @Test fun requestCanBeUnderstoodAndProposed() {
        val proposed = received()
            .markUnderstood(CapriPreferenceDomain.APPEARANCE, "A visual preference.")
            .propose("Update a supported appearance setting.")
        assertEquals(CapriPreferenceStage.PROPOSED, proposed.stage)
        assertEquals(CapriPreferenceDomain.APPEARANCE, proposed.domain)
    }

    @Test fun approvalIsRequiredBeforeApplication() {
        val proposed = received()
            .markUnderstood(CapriPreferenceDomain.PERSONALITY, "A personality preference.")
            .propose("Update a supported personality setting.")
        assertFailsWith<IllegalArgumentException> { proposed.markApplied("Verified") }
        val applied = proposed.approve().markApplied("Setting read back successfully.")
        assertEquals(CapriPreferenceStage.APPLIED, applied.stage)
    }

    @Test fun clarificationCanResumeNormally() {
        val waiting = received().requestClarification("Which preset should this affect?")
        val understood = waiting.markUnderstood(CapriPreferenceDomain.OUTFIT, "The user means the cat preset.")
        assertEquals(CapriPreferenceStage.UNDERSTOOD, understood.stage)
    }

    @Test fun unsupportedRequestIsNotReportedAsApplied() {
        val unavailable = received().markNotImplementable("The current runtime does not support this feature.")
        assertEquals(CapriPreferenceStage.NOT_IMPLEMENTABLE, unavailable.stage)
    }
}
