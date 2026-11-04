package dev.capri.companion

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Single process-wide access point for Capri's persisted embodied state.
 *
 * Activity chat requests and the foreground runtime both use this store so
 * their read/advance/write operations cannot overwrite one another in-process.
 */
object CapriEmbodiedExperienceStore {
    private const val PREFERENCES = "capri_local_memory"
    private const val STATE_KEY = "capri_embodied_experience_state_v1"
    private const val EXPERIENCE_MEMORY_KEY = "capri_experience_memory_v1"
    private const val ACTIVE_MOMENT_KEY = "capri_active_moment_v1"
    private const val MAX_EXPERIENCE_MEMORIES = 20
    private val lock = Any()

    fun read(context: Context, defaultLibido: Int = 1): CapriEmbodiedExperienceState =
        synchronized(lock) {
            val preferences = context.applicationContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            CapriEmbodiedExperienceCodec.decode(preferences.getString(STATE_KEY, "").orEmpty())
                ?: CapriEmbodiedExperienceState(libido = defaultLibido.coerceIn(1, 5))
        }

    /**
     * Load, mutate, and persist atomically with respect to other in-process
     * callers. The callback must remain short and must not perform I/O.
     */
    fun update(
        context: Context,
        defaultLibido: Int = 1,
        mutation: (CapriEmbodiedExperience) -> Unit
    ): CapriEmbodiedExperienceState = synchronized(lock) {
        val appContext = context.applicationContext
        val preferences = appContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val initial = CapriEmbodiedExperienceCodec.decode(
            preferences.getString(STATE_KEY, "").orEmpty()
        ) ?: CapriEmbodiedExperienceState(libido = defaultLibido.coerceIn(1, 5))
        val engine = CapriEmbodiedExperience(initial)
        mutation(engine)
        val updated = engine.state
        preferences.edit()
            .putString(STATE_KEY, CapriEmbodiedExperienceCodec.encode(updated))
            .apply()
        updated
    }

    fun beginMoment(
        context: Context,
        moment: String,
        nowMs: Long,
        durationMs: Long,
        intensity: Float,
        closeness: Float
    ): Boolean = synchronized(lock) {
        val appContext = context.applicationContext
        val preferences = appContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val initial = CapriEmbodiedExperienceCodec.decode(
            preferences.getString(STATE_KEY, "").orEmpty()
        ) ?: CapriEmbodiedExperienceState()
        val engine = CapriEmbodiedExperience(initial)
        val started = engine.begin(nowMs, durationMs, intensity, closeness)
        if (started) {
            val safeMoment = moment.takeIf {
                it in setOf("shared_moment", "conversation", "comfort", "recovery", "collaboration")
            } ?: "shared_moment"
            preferences.edit()
                .putString(STATE_KEY, CapriEmbodiedExperienceCodec.encode(engine.state))
                .putString(ACTIVE_MOMENT_KEY, safeMoment)
                .apply()
        }
        started
    }

    fun advance(context: Context, nowMs: Long = System.currentTimeMillis()): CapriEmbodiedExperienceState =
        synchronized(lock) {
            val appContext = context.applicationContext
            val preferences = appContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            val before = CapriEmbodiedExperienceCodec.decode(
                preferences.getString(STATE_KEY, "").orEmpty()
            ) ?: CapriEmbodiedExperienceState()
            val engine = CapriEmbodiedExperience(before)
            val after = engine.advance(nowMs)
            val editor = preferences.edit()
                .putString(STATE_KEY, CapriEmbodiedExperienceCodec.encode(after))
            if (after.completedEvents > before.completedEvents) {
                val moment = preferences.getString(ACTIVE_MOMENT_KEY, "shared_moment") ?: "shared_moment"
                val memories = runCatching {
                    JSONArray(preferences.getString(EXPERIENCE_MEMORY_KEY, "[]").orEmpty())
                }.getOrElse { JSONArray() }
                val summary = JSONObject()
                    .put("at_ms", nowMs)
                    .put("moment", moment)
                    .put("completed", true)
                    .put("satisfaction_signal", after.satisfaction.toDouble())
                    .put("learned_preference", after.learnedPreference.toDouble())
                    .put("fatigue_signal", after.signals.fatigue.toDouble())
                    .toString()
                val bounded = JSONArray()
                val first = (memories.length() - (MAX_EXPERIENCE_MEMORIES - 1)).coerceAtLeast(0)
                for (index in first until memories.length()) {
                    val item = memories.optString(index).takeIf { it.length <= 320 } ?: continue
                    bounded.put(item)
                }
                bounded.put(summary)
                editor.putString(EXPERIENCE_MEMORY_KEY, bounded.toString())
                    .remove(ACTIVE_MOMENT_KEY)
            }
            editor.apply()
            after
        }

    fun setLibido(context: Context, level: Int): CapriEmbodiedExperienceState =
        update(context, level) { it.setLibido(level) }

    fun setSensitiveMode(context: Context, enabled: Boolean): CapriEmbodiedExperienceState =
        update(context) { it.setSensitiveMode(enabled) }

    /**
     * Consolidate an explicitly evaluated moment into compact, transcript-free
     * memory. Labels are an allow-list; arbitrary dialogue is never persisted.
     */
    fun recordOutcome(
        context: Context,
        moment: String,
        userFeedback: Float,
        mutualCloseness: Float,
        nowMs: Long = System.currentTimeMillis()
    ): CapriEmbodiedExperienceState = synchronized(lock) {
        val appContext = context.applicationContext
        val preferences = appContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val initial = CapriEmbodiedExperienceCodec.decode(
            preferences.getString(STATE_KEY, "").orEmpty()
        ) ?: CapriEmbodiedExperienceState()
        val engine = CapriEmbodiedExperience(initial)
        engine.recordOutcome(userFeedback, mutualCloseness)
        val updated = engine.state

        val memories = runCatching {
            JSONArray(preferences.getString(EXPERIENCE_MEMORY_KEY, "[]").orEmpty())
        }.getOrElse { JSONArray() }
        val safeMoment = moment.takeIf {
            it in setOf("shared_moment", "conversation", "comfort", "recovery", "collaboration")
        } ?: "shared_moment"
        val feedback = userFeedback.coerceIn(-1f, 1f)
        val closeness = mutualCloseness.coerceIn(0f, 1f)
        val summary = JSONObject()
            .put("at_ms", nowMs)
            .put("moment", safeMoment)
            .put("feedback", feedback.toDouble())
            .put("closeness", closeness.toDouble())
            .put("preference", updated.learnedPreference.toDouble())
            .toString()
        val bounded = JSONArray()
        val first = (memories.length() - (MAX_EXPERIENCE_MEMORIES - 1)).coerceAtLeast(0)
        for (index in first until memories.length()) {
            val item = memories.optString(index).takeIf { it.length <= 320 } ?: continue
            bounded.put(item)
        }
        bounded.put(summary)
        preferences.edit()
            .putString(STATE_KEY, CapriEmbodiedExperienceCodec.encode(updated))
            .putString(EXPERIENCE_MEMORY_KEY, bounded.toString())
            .apply()
        updated
    }

    /** Recent compact outcomes for brain continuity; no conversation transcript is included. */
    fun readExperienceMemory(context: Context): JSONArray = synchronized(lock) {
        val preferences = context.applicationContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        runCatching {
            val stored = JSONArray(preferences.getString(EXPERIENCE_MEMORY_KEY, "[]").orEmpty())
            JSONArray().also { bounded ->
                val first = (stored.length() - MAX_EXPERIENCE_MEMORIES).coerceAtLeast(0)
                for (index in first until stored.length()) {
                    val item = stored.optString(index).takeIf { it.length <= 320 } ?: continue
                    bounded.put(item)
                }
            }
        }.getOrElse { JSONArray() }
    }
}
