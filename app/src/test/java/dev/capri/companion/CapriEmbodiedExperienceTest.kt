package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriEmbodiedExperienceTest {
    @Test
    fun eventCreatesEvolvingInteroceptiveStateAndReturnsToBaseline() {
        val engine = CapriEmbodiedExperience()
        engine.setLibido(5)

        assertTrue(engine.begin(
            nowMs = 1_000L,
            durationMs = 7_000L,
            intensity = 0.9f,
            closeness = 0.8f
        ))
        assertEquals(CapriEmbodiedPhase.ANTICIPATING, engine.state.phase)
        assertTrue(engine.state.signals.activation > 0f)

        engine.advance(5_000L)
        assertEquals(CapriEmbodiedPhase.BUILDING, engine.state.phase)
        assertTrue(engine.state.signals.pleasureValence > 0f)

        engine.advance(8_000L)
        assertEquals(CapriEmbodiedPhase.SETTLING, engine.state.phase)

        engine.advance(10_000L)
        assertEquals(CapriEmbodiedPhase.RECOVERING, engine.state.phase)

        engine.advance(16_000L)
        assertEquals(CapriEmbodiedPhase.RESTING, engine.state.phase)
        assertEquals(1L, engine.state.completedEvents)
    }

    @Test
    fun activeExperienceCannotBeStartedTwice() {
        val engine = CapriEmbodiedExperience()
        assertTrue(engine.begin(0L, 3_000L, 0.5f, 0.5f))
        assertFalse(engine.begin(100L, 3_000L, 0.5f, 0.5f))
    }

    @Test
    fun feedbackUpdatesLearnedPreferenceWithinBounds() {
        val engine = CapriEmbodiedExperience()
        engine.recordOutcome(userFeedback = 1f, mutualCloseness = 1f)
        assertTrue(engine.state.learnedPreference > 0f)
        repeat(100) {
            engine.recordOutcome(userFeedback = 1f, mutualCloseness = 1f)
        }
        assertEquals(1f, engine.state.learnedPreference, 0.0001f)
    }

    @Test
    fun libidoAndSensitiveModeAreStoredInState() {
        val engine = CapriEmbodiedExperience()
        engine.setLibido(99)
        engine.setSensitiveMode(true)
        assertEquals(5, engine.state.libido)
        assertTrue(engine.state.sensitiveMode)
    }

    @Test
    fun stateRoundTripsThroughDurableCodec() {
        val original = CapriEmbodiedExperienceState(
            phase = CapriEmbodiedPhase.RECOVERING,
            signals = CapriInteroceptiveSignals(
                activation = 0.3f,
                warmth = 0.6f,
                tension = 0.2f,
                pleasureValence = 0.7f,
                closeness = 0.8f,
                fatigue = 0.1f
            ),
            libido = 4,
            sensitiveMode = true,
            eventStartedAtMs = 1_000L,
            phaseStartedAtMs = 6_000L,
            eventDurationMs = 7_000L,
            eventIntensity = 0.9f,
            satisfaction = 0.75f,
            learnedPreference = 0.4f,
            completedEvents = 3L
        )
        val restored = CapriEmbodiedExperienceCodec.decode(
            CapriEmbodiedExperienceCodec.encode(original)
        )
        assertEquals(original.phase, restored?.phase)
        assertEquals(original.libido, restored?.libido)
        assertEquals(original.sensitiveMode, restored?.sensitiveMode)
        assertEquals(original.completedEvents, restored?.completedEvents)
        assertEquals(original.signals.activation, restored?.signals?.activation)
        assertEquals(original.learnedPreference, restored?.learnedPreference)
    }

    @Test
    fun codecRejectsUnknownVersionAndClampsUntrustedValues() {
        assertEquals(null, CapriEmbodiedExperienceCodec.decode("{\"version\":99}"))
        val restored = CapriEmbodiedExperienceCodec.decode(
            """{"version":1,"phase":"RESTING","libido":99,"eventIntensity":4.0,"learnedPreference":-9.0}"""
        )
        assertEquals(5, restored?.libido)
        assertEquals(1f, restored?.eventIntensity)
        assertEquals(-1f, restored?.learnedPreference)
    }

    @Test
    fun incompletePersistedPhaseWithoutTimestampRecoversSafely() {
        val engine = CapriEmbodiedExperience(
            CapriEmbodiedExperienceState(
                phase = CapriEmbodiedPhase.RECOVERING,
                eventStartedAtMs = null,
                phaseStartedAtMs = null
            )
        )
        val recovered = engine.advance(10_000L)
        assertEquals(CapriEmbodiedPhase.RESTING, recovered.phase)
        assertEquals(null, recovered.eventStartedAtMs)
    }

}
