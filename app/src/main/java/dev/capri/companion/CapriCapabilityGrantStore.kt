package dev.capri.companion

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persistent app-level grants. This is not an Android OS permission store and cannot
 * replace USB, Bluetooth, accessibility, MediaProjection, pairing, or target consent.
 */
class CapriCapabilityGrantStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME, Context.MODE_PRIVATE
    )

    @Synchronized
    fun list(): List<CapriCapabilityGrant> = decode(preferences.getString(KEY_GRANTS, "[]").orEmpty())

    @Synchronized
    fun grant(grant: CapriCapabilityGrant): Boolean {
        if (CapriCapabilityPolicy.validateGrant(grant).isNotEmpty()) return false
        val current = list().filterNot {
            it.toolId == grant.toolId && it.capability == grant.capability
        }
        if (current.size >= MAX_GRANTS) return false
        return persist(current + grant)
    }

    @Synchronized
    fun isGranted(toolId: String, capability: String, nowEpochMillis: Long): Boolean =
        CapriCapabilityPolicy.isGranted(list(), toolId, capability, nowEpochMillis)

    @Synchronized
    fun revoke(toolId: String, capability: String): Boolean =
        persist(CapriCapabilityPolicy.revoke(list(), toolId, capability))

    @Synchronized
    fun clear(): Boolean = persist(emptyList())

    private fun persist(grants: List<CapriCapabilityGrant>): Boolean {
        if (grants.size > MAX_GRANTS || grants.any { CapriCapabilityPolicy.validateGrant(it).isNotEmpty() }) {
            return false
        }
        val encoded = encode(grants)
        if (encoded.length > MAX_SERIALIZED_CHARS) return false
        return preferences.edit().putString(KEY_GRANTS, encoded).commit()
    }

    companion object {
        private const val PREFS_NAME = "capri_capability_grants"
        private const val KEY_GRANTS = "grants_json"
        private const val MAX_GRANTS = 512
        private const val MAX_SERIALIZED_CHARS = 256_000

        internal fun encode(grants: List<CapriCapabilityGrant>): String =
            JSONArray().apply {
                grants.forEach { grant ->
                    put(JSONObject().apply {
                        put("tool_id", grant.toolId)
                        put("capability", grant.capability)
                        put("granted_at", grant.grantedAtEpochMillis)
                        if (grant.expiresAtEpochMillis == null) put("expires_at", JSONObject.NULL)
                        else put("expires_at", grant.expiresAtEpochMillis)
                    })
                }
            }.toString()

        internal fun decode(encoded: String): List<CapriCapabilityGrant> {
            if (encoded.length > MAX_SERIALIZED_CHARS) return emptyList()
            return runCatching {
                val json = JSONArray(encoded)
                require(json.length() <= MAX_GRANTS)
                buildList {
                    for (index in 0 until json.length()) {
                        val item = json.getJSONObject(index)
                        val expiry = if (item.isNull("expires_at")) null else item.getLong("expires_at")
                        val grant = CapriCapabilityGrant(
                            toolId = item.getString("tool_id"),
                            capability = item.getString("capability"),
                            grantedAtEpochMillis = item.getLong("granted_at"),
                            expiresAtEpochMillis = expiry
                        )
                        if (CapriCapabilityPolicy.validateGrant(grant).isEmpty()) add(grant)
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
}
