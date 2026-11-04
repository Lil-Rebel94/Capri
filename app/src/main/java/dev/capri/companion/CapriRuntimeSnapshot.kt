package dev.capri.companion

import android.content.Context

/**
 * Read-only view of the last status written by CapriRuntimeService.
 * A missing or stale snapshot is reported as unknown, never assumed online.
 */
data class CapriRuntimeSnapshot(
    val active: Boolean,
    val paused: Boolean,
    val bootstrapped: Boolean,
    val status: String,
    val updatedAtMillis: Long
) {
    val displayState: String
        get() = when {
            status.startsWith("No recent runtime heartbeat") -> "UNKNOWN"
            !active -> "STOPPED"
            paused -> "PAUSED"
            !bootstrapped -> "STARTING"
            else -> "ACTIVE"
        }

    companion object {
        private const val PREFS = "capri_runtime_state"
        private const val STALE_AFTER_MILLIS = 30_000L

        internal fun isStale(updatedAtMillis: Long, nowMillis: Long): Boolean =
            updatedAtMillis <= 0L || nowMillis - updatedAtMillis > STALE_AFTER_MILLIS

        fun read(context: Context, nowMillis: Long = System.currentTimeMillis()): CapriRuntimeSnapshot {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val updated = prefs.getLong(CapriRuntimeService.KEY_UPDATED_AT, 0L)
            val stale = isStale(updated, nowMillis)
            val active = prefs.getBoolean(CapriRuntimeService.KEY_ACTIVE, false)
            val paused = prefs.getBoolean(CapriRuntimeService.KEY_PAUSED, false)
            val bootstrapped = prefs.getBoolean(CapriRuntimeService.KEY_BOOTSTRAPPED, false)
            return if (stale && active) {
                CapriRuntimeSnapshot(false, false, false, "No recent runtime heartbeat; state is unknown.", updated)
            } else {
                CapriRuntimeSnapshot(active, paused, bootstrapped,
                    prefs.getString(CapriRuntimeService.KEY_STATUS, "No runtime status recorded.")
                        ?: "No runtime status recorded.", updated)
            }
        }
    }
}
