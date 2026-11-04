package dev.capri.companion

import org.junit.Assert.*
import org.junit.Test

class CapriPreferenceSubmissionCodecTest {
    @Test fun roundTripPreservesOriginalTextAndLifecycleFields() {
        val original = "Keep my detailed instructions exactly as submitted."
        val item = CapriPreferenceSubmission(
            id = "id-1",
            originalText = original,
            createdAtEpochMs = 1234L,
            domain = CapriPreferenceDomain.APPEARANCE,
            stage = CapriPreferenceStage.PROPOSED,
            interpretation = "Appearance preference",
            proposedChange = "Update a supported appearance option",
            outcomeNote = "Awaiting approval"
        )
        val decoded = CapriPreferenceSubmissionCodec.decodeAll(
            CapriPreferenceSubmissionCodec.encodeAll(listOf(item))
        ).single()
        assertEquals(item, decoded)
        assertEquals(original, decoded.originalText)
    }

    @Test fun emptyInboxRoundTrips() {
        assertTrue(CapriPreferenceSubmissionCodec.decodeAll(
            CapriPreferenceSubmissionCodec.encodeAll(emptyList())
        ).isEmpty())
    }

    @Test fun unknownEnumValuesFallBackSafely() {
        val json = """[{"id":"id-2","originalText":"Request","createdAtEpochMs":5,"domain":"FUTURE_DOMAIN","stage":"FUTURE_STAGE"}]"""
        val decoded = CapriPreferenceSubmissionCodec.decodeAll(json).single()
        assertEquals(CapriPreferenceDomain.OTHER, decoded.domain)
        assertEquals(CapriPreferenceStage.RECEIVED, decoded.stage)
    }
}
