package dev.capri.companion

import android.content.Context

/**
 * Single process-wide access point for Capri's persisted embodied state.
 *
 * Activity chat requests and the foreground runtime both use this store so
 * their read/advance/write operations cannot overwrite one another in-process.
 */
object CapriEmbodiedExperienceStore {
    private const val PREFERENCES = "capri_local_memory"
    private const val STATE_KEY = "capri_embodied_experience_state_v1"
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

    fun advance(context: Context, nowMs: Long = System.currentTimeMillis()): CapriEmbodiedExperienceState =
        update(context) { it.advance(nowMs) }

    fun setLibido(context: Context, level: Int): CapriEmbodiedExperienceState =
        update(context, level) { it.setLibido(level) }

    fun setSensitiveMode(context: Context, enabled: Boolean): CapriEmbodiedExperienceState =
        update(context) { it.setSensitiveMode(enabled) }
}
