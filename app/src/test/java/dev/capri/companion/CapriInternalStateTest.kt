package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriInternalStateTest {
    @Test
    fun ownerPraiseBuildsWarmthAndCompactMemory() {
        val before = CapriInternalStateSnapshot()
        val after = CapriInternalStateEngine.apply(
            before,
            CapriInternalEvent(CapriInternalEventKind.PRAISE, 1.0),
            1_000L
        )

        assertTrue(after.valence > before.valence)
        assertTrue(after.connection > before.connection)
        assertEquals(1, after.memories.size)
        assertTrue(after.memories.single().summary.contains("appreciated"))
    }

    @Test
    fun affectionChangesContinuityWithoutChangingLibidoOrConsent() {
        val after = CapriInternalStateEngine.apply(
            CapriInternalStateSnapshot(),
            CapriInternalEvent(CapriInternalEventKind.AFFECTION, 1.0),
            1_000L
        )

        assertTrue(after.connection > 0.45)
        assertTrue(after.activation > 0.35)
        assertFalse(after.memories.single().summary.contains("consent to"))
    }

    @Test
    fun correctionImprovesCuriosityWithoutPunishingConnection() {
        val before = CapriInternalStateSnapshot(connection = 0.7)
        val after = CapriInternalStateEngine.apply(
            before,
            CapriInternalEvent(CapriInternalEventKind.CORRECTION, 1.0),
            1_000L
        )

        assertTrue(after.curiosity > before.curiosity)
        assertTrue(after.connection > before.connection - 0.000001)
        assertTrue(after.memories.single().summary.contains("exact request"))
    }

    @Test
    fun neutralNoIsNotMisclassifiedAsRejectionOrConflict() {
        assertEquals(
            CapriInternalEventKind.CONVERSATION,
            CapriInternalStateEngine.classifyOwnerMessage("No, let's do something else.")
        )
    }

    @Test
    fun ownerFeedbackIsClassifiedWithNarrowPhrases() {
        assertEquals(CapriInternalEventKind.PRAISE,
            CapriInternalStateEngine.classifyOwnerMessage("That was a great job, thank you."))
        assertEquals(CapriInternalEventKind.CORRECTION,
            CapriInternalStateEngine.classifyOwnerMessage("That's not what I asked."))
        assertEquals(CapriInternalEventKind.AFFECTION,
            CapriInternalStateEngine.classifyOwnerMessage("I love you."))
    }

    @Test
    fun negatedAffectionAndPraiseDoNotBecomePositiveSignals() {
        assertEquals(
            CapriInternalEventKind.CONVERSATION,
            CapriInternalStateEngine.classifyOwnerMessage("Don't say I love you.")
        )
        assertEquals(
            CapriInternalEventKind.CORRECTION,
            CapriInternalStateEngine.classifyOwnerMessage("That wasn't a good job.")
        )
    }

    @Test
    fun stateNaturallyDriftsTowardBaselineOverTime() {
        val active = CapriInternalStateEngine.apply(
            CapriInternalStateSnapshot(),
            CapriInternalEvent(CapriInternalEventKind.AFFECTION, 1.0),
            1_000L
        )
        val later = CapriInternalStateEngine.apply(
            active,
            CapriInternalEvent(CapriInternalEventKind.CONVERSATION, 0.0),
            31L * 86_400_000L
        )

        assertTrue(later.connection < active.connection)
        assertTrue(later.valence < active.valence)
        assertEquals(31L * 86_400_000L, later.updatedAtEpochMillis)
    }

    @Test
    fun memoryIsCompactAndBounded() {
        var state = CapriInternalStateSnapshot()
        val kinds = listOf(
            CapriInternalEventKind.CORRECTION,
            CapriInternalEventKind.PRAISE,
            CapriInternalEventKind.AFFECTION
        )
        for (index in 1..40) {
            state = CapriInternalStateEngine.apply(
                state,
                CapriInternalEvent(kinds[(index - 1) % kinds.size], 1.0),
                index * 1_000L
            )
        }
        assertEquals(24, state.memories.size)
        assertTrue(state.memories.all { it.summary.length <= 240 })
    }

    @Test
    fun promptContextContainsContinuityButNotRawConversationText() {
        val state = CapriInternalStateEngine.apply(
            CapriInternalStateSnapshot(),
            CapriInternalEvent(CapriInternalEventKind.PRAISE, 1.0),
            1_000L
        )
        val prompt = CapriInternalStateEngine.promptContext(state)

        assertTrue(prompt.contains("PERSISTENT INTERNAL CONTINUITY"))
        assertTrue(prompt.contains("Raven appreciated Capri's work"))
        assertFalse(prompt.contains("the raw message"))
    }

    @Test
    fun invalidIntensityIsRejected() {
        try {
            CapriInternalStateEngine.apply(
                CapriInternalStateSnapshot(),
                CapriInternalEvent(CapriInternalEventKind.PRAISE, 2.0),
                1_000L
            )
            throw AssertionError("Expected invalid intensity to be rejected.")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }
    }
}
