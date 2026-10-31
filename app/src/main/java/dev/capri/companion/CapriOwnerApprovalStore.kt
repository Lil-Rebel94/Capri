package dev.capri.companion

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persists owner decisions and deferred requests.
 *
 * Biometric approval is deliberately never persisted: after process death, an
 * awaiting-biometric or authenticated request is restored as awaiting a fresh
 * owner decision. The trusted Android biometric prompt and action broker are
 * are provided by CapriApprovalActivity; action dispatch is delegated to the
 * separate one-time execution broker and registered handlers.
 */
class CapriOwnerApprovalStore(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val records = linkedMapOf<String, CapriOwnerApprovalRecord>()
    private var storageReadable = true

    init {
        val raw = preferences.getString(KEY_RECORDS, "[]").orEmpty()
        val decoded = runCatching {
            if (raw.startsWith("CAPRI1:")) CapriChatCipher.decrypt(raw, "approval") else raw
        }.getOrElse {
            storageReadable = false
            ""
        }
        val sourceArray = if (storageReadable) runCatching { JSONArray(decoded) }.getOrNull() else null
        if (sourceArray == null) {
            storageReadable = false
        } else {
            val restored = decode(decoded)
            val ids = restored.map { it.request.requestId }
            if (restored.size != sourceArray.length() || ids.distinct().size != ids.size) {
                storageReadable = false
            } else {
                records.putAll(restored.associateBy { it.request.requestId })
            }
        }
    }

    @Synchronized
    fun list(): List<CapriOwnerApprovalRecord> =
        records.values.sortedByDescending { it.request.createdAtEpochMillis }

    @Synchronized
    fun create(request: CapriOwnerApprovalRequest): Boolean {
        val record = CapriOwnerApprovalCoordinator.create(request) ?: return false
        if (records.containsKey(request.requestId) || records.size >= MAX_RECORDS) return false
        records[request.requestId] = record
        if (persist()) return true
        records.remove(request.requestId)
        return false
    }

    @Synchronized
    fun decide(
        requestId: String,
        decision: CapriOwnerDecision,
        nowEpochMillis: Long,
        remindAtEpochMillis: Long? = null
    ): Boolean {
        val current = records[requestId] ?: return false
        val updated = CapriOwnerApprovalCoordinator.decide(
            current, decision, nowEpochMillis, remindAtEpochMillis
        ) ?: return false
        val saved = replaceAndPersist(requestId, updated)
        if (saved && decision == CapriOwnerDecision.DEFER && remindAtEpochMillis != null) {
            // A saved deferred request remains safe even if Android cannot schedule its notification.
            CapriDeferredReminderScheduler.schedule(appContext, requestId, remindAtEpochMillis)
        }
        return saved
    }

    @Synchronized
    fun reopenDeferred(requestId: String, nowEpochMillis: Long): Boolean {
        val current = records[requestId] ?: return false
        val updated = CapriOwnerApprovalCoordinator.reopenDeferred(current, nowEpochMillis) ?: return false
        return replaceAndPersist(requestId, updated)
    }

    @Synchronized
    fun biometricResult(
        requestId: String,
        authenticated: Boolean,
        authenticatedAtEpochMillis: Long? = null
    ): Boolean {
        val current = records[requestId] ?: return false
        val updated = CapriOwnerApprovalCoordinator.biometricResult(current, authenticated, authenticatedAtEpochMillis) ?: return false
        return replaceAndPersist(requestId, updated)
    }

    /** Atomically consumes an authenticated request before an external handler runs. */
    @Synchronized
    fun beginExecution(requestId: String, nowEpochMillis: Long): CapriOwnerApprovalRequest? {
        val current = records[requestId] ?: return null
        val authenticatedAt = current.authenticatedAtEpochMillis ?: return null
        if (nowEpochMillis < authenticatedAt ||
            nowEpochMillis - authenticatedAt > AUTHORIZATION_TTL_MILLIS
        ) return null
        val updated = CapriOwnerApprovalCoordinator.beginExecution(current) ?: return null
        return if (replaceAndPersist(requestId, updated)) current.request else null
    }

    @Synchronized
    fun retryAfterAuthenticationFailure(requestId: String): Boolean {
        val current = records[requestId] ?: return false
        val updated = CapriOwnerApprovalCoordinator.retryAfterAuthenticationFailure(current) ?: return false
        return replaceAndPersist(requestId, updated)
    }

    @Synchronized
    fun markExecuted(requestId: String): Boolean {
        val current = records[requestId] ?: return false
        val updated = CapriOwnerApprovalCoordinator.markExecuted(current) ?: return false
        return replaceAndPersist(requestId, updated)
    }

    private fun replaceAndPersist(
        requestId: String,
        updated: CapriOwnerApprovalRecord
    ): Boolean {
        val previous = records[requestId] ?: return false
        records[requestId] = updated
        if (persist()) return true
        records[requestId] = previous
        return false
    }

    private fun persist(): Boolean {
        if (!storageReadable) return false
        val encoded = encode(records.values.toList())
        if (encoded.length > MAX_SERIALIZED_CHARS) return false
        val encrypted = runCatching { CapriChatCipher.encrypt(encoded, "approval") }.getOrNull() ?: return false
        return preferences.edit().putString(KEY_RECORDS, encrypted).commit()
    }

    companion object {
        private const val PREFS = "capri_owner_approval"
        private const val KEY_RECORDS = "approval_records"
        private const val MAX_RECORDS = 200
        private const val MAX_SERIALIZED_CHARS = 512_000
        private const val AUTHORIZATION_TTL_MILLIS = 60_000L

        internal fun encode(records: List<CapriOwnerApprovalRecord>): String =
            JSONArray().apply {
                records.forEach { record ->
                    val state = when (record.state) {
                        CapriOwnerApprovalState.AWAITING_BIOMETRIC,
                        CapriOwnerApprovalState.AUTHENTICATED_FOR_THIS_ACTION ->
                            CapriOwnerApprovalState.AWAITING_OWNER_DECISION
                        else -> record.state
                    }
                    put(JSONObject().apply {
                        put("request_id", record.request.requestId)
                        put("resource", record.request.resource)
                        put("operation", record.request.operation.name)
                        put("rationale", record.request.rationale)
                        put("scope", record.request.scope)
                        put("risk_summary", record.request.riskSummary)
                        put("created_at", record.request.createdAtEpochMillis)
                        put("state", state.name)
                        put("deferred_at", record.deferredAtEpochMillis ?: JSONObject.NULL)
                        put("remind_at", record.remindAtEpochMillis ?: JSONObject.NULL)
                    })
                }
            }.toString()

        internal fun decode(encoded: String): List<CapriOwnerApprovalRecord> {
            if (encoded.length > MAX_SERIALIZED_CHARS) return emptyList()
            return runCatching {
                val json = JSONArray(encoded)
                require(json.length() <= MAX_RECORDS)
                buildList {
                    for (i in 0 until json.length()) {
                        val item = json.getJSONObject(i)
                        val request = CapriOwnerApprovalRequest(
                            requestId = item.getString("request_id"),
                            resource = item.getString("resource"),
                            operation = CapriOwnerOperation.valueOf(item.getString("operation")),
                            rationale = item.getString("rationale"),
                            scope = item.getString("scope"),
                            riskSummary = item.getString("risk_summary"),
                            createdAtEpochMillis = item.getLong("created_at")
                        )
                        val state = CapriOwnerApprovalState.valueOf(item.getString("state"))
                        val restoredState = when (state) {
                            CapriOwnerApprovalState.AWAITING_BIOMETRIC,
                            CapriOwnerApprovalState.AUTHENTICATED_FOR_THIS_ACTION ->
                                CapriOwnerApprovalState.AWAITING_OWNER_DECISION
                            else -> state
                        }
                        val record = CapriOwnerApprovalRecord(
                            request = request,
                            state = restoredState,
                            deferredAtEpochMillis = if (item.isNull("deferred_at")) null else item.getLong("deferred_at"),
                            remindAtEpochMillis = if (item.isNull("remind_at")) null else item.getLong("remind_at")
                        )
                        if (CapriOwnerApprovalCoordinator.create(request) != null) add(record)
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
}
