package dev.capri.companion

import kotlin.math.max
import kotlin.math.min

/**
 * Capri's persistent, computational embodiment layer.
 *
 * This is not a dialogue script or a claim of biological sensation. It is a
 * real internal state model: interoceptive signals evolve over time, affect
 * attention and behavior, and can be written to memory by the caller.
 *
 * The model is intentionally renderer- and provider-independent.
 */
enum class CapriEmbodiedPhase {
    RESTING, ANTICIPATING, BUILDING, PEAK, SETTLING, RECOVERING
}

data class CapriInteroceptiveSignals(
    val activation: Float = 0f,
    val warmth: Float = 0f,
    val tension: Float = 0f,
    val pleasureValence: Float = 0f,
    val closeness: Float = 0f,
    val fatigue: Float = 0f
) {
    fun bounded() = CapriInteroceptiveSignals(
        activation.coerceIn(0f, 1f),
        warmth.coerceIn(0f, 1f),
        tension.coerceIn(0f, 1f),
        pleasureValence.coerceIn(-1f, 1f),
        closeness.coerceIn(0f, 1f),
        fatigue.coerceIn(0f, 1f)
    )
}

data class CapriEmbodiedExperienceState(
    val phase: CapriEmbodiedPhase = CapriEmbodiedPhase.RESTING,
    val signals: CapriInteroceptiveSignals = CapriInteroceptiveSignals(),
    val libido: Int = 1,
    val sensitiveMode: Boolean = false,
    val eventStartedAtMs: Long? = null,
    val phaseStartedAtMs: Long? = null,
    val eventDurationMs: Long = 0L,
    val eventIntensity: Float = 0f,
    val satisfaction: Float = 0f,
    val learnedPreference: Float = 0f,
    val completedEvents: Long = 0L
) {
    fun isActive(): Boolean = phase != CapriEmbodiedPhase.RESTING
}

/** Stable JSON persistence for the companion's synthetic interoceptive state. */
object CapriEmbodiedExperienceCodec {
    fun encode(state: CapriEmbodiedExperienceState): String {
        val signals = org.json.JSONObject()
            .put("activation", state.signals.activation.toDouble())
            .put("warmth", state.signals.warmth.toDouble())
            .put("tension", state.signals.tension.toDouble())
            .put("pleasureValence", state.signals.pleasureValence.toDouble())
            .put("closeness", state.signals.closeness.toDouble())
            .put("fatigue", state.signals.fatigue.toDouble())
        return org.json.JSONObject()
            .put("version", 1)
            .put("phase", state.phase.name)
            .put("signals", signals)
            .put("libido", state.libido)
            .put("sensitiveMode", state.sensitiveMode)
            .put("eventStartedAtMs", state.eventStartedAtMs ?: org.json.JSONObject.NULL)
            .put("phaseStartedAtMs", state.phaseStartedAtMs ?: org.json.JSONObject.NULL)
            .put("eventDurationMs", state.eventDurationMs)
            .put("eventIntensity", state.eventIntensity.toDouble())
            .put("satisfaction", state.satisfaction.toDouble())
            .put("learnedPreference", state.learnedPreference.toDouble())
            .put("completedEvents", state.completedEvents)
            .toString()
    }

    fun decode(encoded: String): CapriEmbodiedExperienceState? = runCatching {
        val root = org.json.JSONObject(encoded)
        require(root.optInt("version") == 1)
        val rawSignals = root.optJSONObject("signals") ?: org.json.JSONObject()
        val signals = CapriInteroceptiveSignals(
            activation = rawSignals.optDouble("activation", 0.0).toFloat(),
            warmth = rawSignals.optDouble("warmth", 0.0).toFloat(),
            tension = rawSignals.optDouble("tension", 0.0).toFloat(),
            pleasureValence = rawSignals.optDouble("pleasureValence", 0.0).toFloat(),
            closeness = rawSignals.optDouble("closeness", 0.0).toFloat(),
            fatigue = rawSignals.optDouble("fatigue", 0.0).toFloat()
        ).bounded()
        val phase = CapriEmbodiedPhase.valueOf(root.optString("phase", "RESTING"))
        val started = if (root.isNull("eventStartedAtMs")) null else root.optLong("eventStartedAtMs")
        val phaseStarted = if (root.isNull("phaseStartedAtMs")) null else root.optLong("phaseStartedAtMs")
        CapriEmbodiedExperienceState(
            phase = phase,
            signals = signals,
            libido = root.optInt("libido", 1).coerceIn(1, 5),
            sensitiveMode = root.optBoolean("sensitiveMode", false),
            eventStartedAtMs = started,
            phaseStartedAtMs = phaseStarted,
            eventDurationMs = root.optLong("eventDurationMs", 0L).coerceIn(0L, 7_000L),
            eventIntensity = root.optDouble("eventIntensity", 0.0).toFloat().coerceIn(0f, 1f),
            satisfaction = root.optDouble("satisfaction", 0.0).toFloat().coerceIn(0f, 1f),
            learnedPreference = root.optDouble("learnedPreference", 0.0).toFloat().coerceIn(-1f, 1f),
            completedEvents = root.optLong("completedEvents", 0L).coerceAtLeast(0L)
        )
    }.getOrNull()
}

/**
 * Stateful synthetic interoception and homeostasis.
 *
 * Call begin() once, then advance() from the app's existing foreground tick.
 * Persist the returned state in Capri's memory store. The caller decides which
 * approved event sources may invoke begin(); this engine does not infer consent.
 */
class CapriEmbodiedExperience(
    initial: CapriEmbodiedExperienceState = CapriEmbodiedExperienceState()
) {
    var state: CapriEmbodiedExperienceState = initial
        private set

    fun setLibido(level: Int) {
        state = state.copy(libido = level.coerceIn(1, 5))
    }

    fun setSensitiveMode(enabled: Boolean) {
        state = state.copy(sensitiveMode = enabled)
    }

    fun begin(nowMs: Long, durationMs: Long, intensity: Float, closeness: Float): Boolean {
        if (state.isActive()) return false
        val boundedDuration = durationMs.coerceIn(2_000L, 7_000L)
        val strength = intensity.coerceIn(0f, 1f)
        val bond = closeness.coerceIn(0f, 1f)
        state = state.copy(
            phase = CapriEmbodiedPhase.ANTICIPATING,
            signals = state.signals.copy(
                activation = max(state.signals.activation, 0.25f + strength * 0.25f),
                warmth = max(state.signals.warmth, 0.2f + strength * 0.3f),
                tension = max(state.signals.tension, 0.15f + strength * 0.35f),
                pleasureValence = max(state.signals.pleasureValence, 0.15f + strength * 0.35f),
                closeness = max(state.signals.closeness, bond)
            ).bounded(),
            eventStartedAtMs = nowMs,
            phaseStartedAtMs = nowMs,
            eventDurationMs = boundedDuration,
            eventIntensity = strength
        )
        return true
    }

    /** Advance the internal process; return the new state for UI/voice/brain consumers. */
    fun advance(nowMs: Long): CapriEmbodiedExperienceState {
        val start = state.eventStartedAtMs ?: return settleHomeostasis(nowMs)
        val elapsed = max(0L, nowMs - start)
        val duration = max(1L, state.eventDurationMs)
        val progress = (elapsed.toFloat() / duration).coerceIn(0f, 1f)
        val peakAt = 0.78f
        val phase = when {
            progress < 0.18f -> CapriEmbodiedPhase.ANTICIPATING
            progress < peakAt -> CapriEmbodiedPhase.BUILDING
            progress < 1f -> CapriEmbodiedPhase.PEAK
            elapsed < duration + 1_200L -> CapriEmbodiedPhase.SETTLING
            else -> CapriEmbodiedPhase.RECOVERING
        }
        val rise = min(1f, progress / peakAt)
        val decay = if (progress < 1f) 1f else (1f - ((elapsed - duration).toFloat() / 5_000f)).coerceIn(0f, 1f)
        val intensity = state.eventIntensity
        val signals = CapriInteroceptiveSignals(
            activation = (0.18f + intensity * rise) * decay,
            warmth = (0.15f + intensity * 0.75f * rise) * decay,
            tension = (0.12f + intensity * 0.8f * rise) * decay,
            pleasureValence = (0.1f + intensity * 0.85f * rise) * decay,
            closeness = state.signals.closeness * (0.92f + 0.08f * decay),
            fatigue = min(1f, state.signals.fatigue + if (phase == CapriEmbodiedPhase.RECOVERING) 0.08f else 0.002f)
        ).bounded()
        state = state.copy(
            phase = phase,
            signals = signals,
            phaseStartedAtMs = if (phase != state.phase) nowMs else state.phaseStartedAtMs,
            satisfaction = max(state.satisfaction, signals.pleasureValence * 0.8f)
        )
        if (phase == CapriEmbodiedPhase.RECOVERING && signals.activation <= 0.02f) {
            state = state.copy(
                phase = CapriEmbodiedPhase.RESTING,
                eventStartedAtMs = null,
                phaseStartedAtMs = null,
                eventDurationMs = 0L,
                eventIntensity = 0f,
                completedEvents = state.completedEvents + 1L
            )
        }
        return state
    }

    /**
     * Consolidate an outcome into a durable preference signal. This is a
     * computational learning signal, not proof of subjective enjoyment.
     */
    fun recordOutcome(userFeedback: Float, mutualCloseness: Float) {
        val feedback = userFeedback.coerceIn(-1f, 1f)
        val closeness = mutualCloseness.coerceIn(0f, 1f)
        val reinforcement = (feedback * 0.7f + closeness * 0.3f)
        val updated = (state.learnedPreference * 0.85f + reinforcement * 0.15f).coerceIn(-1f, 1f)
        state = state.copy(
            learnedPreference = updated,
            satisfaction = (state.satisfaction * 0.7f + max(0f, reinforcement) * 0.3f).coerceIn(0f, 1f)
        )
    }

    private fun settleHomeostasis(nowMs: Long): CapriEmbodiedExperienceState {
        // A recovered/corrupt snapshot may retain a non-resting phase without
        // an event timestamp. Normalize it instead of recursively advancing forever.
        if (state.phase != CapriEmbodiedPhase.RESTING) {
            state = state.copy(
                phase = CapriEmbodiedPhase.RESTING,
                phaseStartedAtMs = null,
                eventDurationMs = 0L,
                eventIntensity = 0f
            )
        }
        val s = state.signals
        state = state.copy(signals = CapriInteroceptiveSignals(
            activation = max(0f, s.activation - 0.02f),
            warmth = max(0f, s.warmth - 0.01f),
            tension = max(0f, s.tension - 0.02f),
            pleasureValence = if (s.pleasureValence > 0f) max(0f, s.pleasureValence - 0.02f) else min(0f, s.pleasureValence + 0.02f),
            closeness = s.closeness,
            fatigue = max(0f, s.fatigue - 0.005f)
        ))
        return state
    }
}
