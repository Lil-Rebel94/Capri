package dev.capri.companion

import org.junit.Assert.*
import org.junit.Test

class CapriPreferenceReviewServiceTest {
    private class Memory {
        var encoded = "[]"
        val inbox = CapriPreferenceInboxStore({ encoded }, { encoded = it })
    }

    @Test fun sendsExactOriginalTextToLocalInterpreterAndPersistsUnderstanding() {
        val memory = Memory()
        val original = "  Keep my wording exactly.\\nNo trimming.  "
        memory.inbox.add(CapriPreferenceSubmission("one", original, 10L))
        var received: String? = null
        val service = CapriPreferenceReviewService(memory.inbox) { text ->
            received = text
            CapriPreferenceInterpretation.Understood(
                CapriPreferenceDomain.APPEARANCE,
                "A requested appearance customization"
            )
        }

        val result = service.interpret("one")

        assertEquals(original, received)
        assertEquals(CapriPreferenceStage.UNDERSTOOD, result?.stage)
        assertEquals(original, memory.inbox.all().single().originalText)
    }

    @Test fun clarificationIsRecordedWithoutApplyingAnything() {
        val memory = Memory()
        memory.inbox.add(CapriPreferenceSubmission("two", "Make this adjustable", 20L))
        val service = CapriPreferenceReviewService(memory.inbox) {
            CapriPreferenceInterpretation.NeedsClarification("Which profile should this affect?")
        }

        val result = service.interpret("two")

        assertEquals(CapriPreferenceStage.NEEDS_CLARIFICATION, result?.stage)
        assertEquals("Which profile should this affect?", result?.outcomeNote)
        assertNull(result?.proposedChange)
    }

    @Test fun missingSubmissionReturnsNull() {
        val memory = Memory()
        val service = CapriPreferenceReviewService(memory.inbox) {
            fail("Interpreter should not run for a missing item")
            CapriPreferenceInterpretation.UnableToInterpret("unreachable")
        }
        assertNull(service.interpret("missing"))
    }

    @Test fun approvedOrAppliedSubmissionCannotBeReinterpreted() {
        val memory = Memory()
        val original = CapriPreferenceSubmission("three", "A setting", 30L)
            .markUnderstood(CapriPreferenceDomain.INTERFACE, "An interface preference")
            .propose("Change a supported interface setting")
            .approve()
        memory.inbox.add(original)
        val service = CapriPreferenceReviewService(memory.inbox) {
            fail("Interpreter should not run for an approved item")
            CapriPreferenceInterpretation.UnableToInterpret("unreachable")
        }
        try {
            service.interpret("three")
            fail("Expected an invalid-stage rejection")
        } catch (_: IllegalArgumentException) {
            assertEquals(CapriPreferenceStage.APPROVED, memory.inbox.all().single().stage)
        }
    }
}
