package dev.capri.companion

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Durable, topic-neutral inbox for owner-directed and Capri-suggested development.
 * Requests are stored locally. This inbox never executes code or grants access.
 */
class CapriDevelopmentStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    fun submit(text: String): CapriDevelopmentRequest? {
        val request = CapriDevelopmentIntake.receive(UUID.randomUUID().toString(), text) ?: return null
        val all = readAll().toMutableList()
        all.add(0, request)
        writeAll(all.take(MAX_REQUESTS))
        return request
    }

    @Synchronized
    fun list(limit: Int = 20): List<CapriDevelopmentRequest> =
        readAll().take(limit.coerceIn(1, MAX_REQUESTS))

    @Synchronized
    fun advance(
        requestId: String,
        next: CapriDevelopmentStage,
        explicitOwnerApproval: Boolean = false
    ): CapriDevelopmentRequest? {
        val all = readAll().toMutableList()
        val index = all.indexOfFirst { it.requestId == requestId }
        if (index < 0) return null
        val updated = CapriDevelopmentIntake.advance(all[index], next, explicitOwnerApproval) ?: return null
        all[index] = updated
        writeAll(all)
        return updated
    }

    @Synchronized
    fun recordOutcome(requestId: String, notes: String): CapriDevelopmentRequest? {
        val all = readAll().toMutableList()
        val index = all.indexOfFirst { it.requestId == requestId }
        if (index < 0) return null
        val current = all[index]
        if (current.stage in setOf(CapriDevelopmentStage.COMPLETE, CapriDevelopmentStage.FAILED)) return null
        // A model reply is not proof that code was built or an action executed.
        // Only informational/design requests can close here; implementation and
        // execution requests remain paused until a real tool pipeline completes.
        val updated = current.copy(
            stage = CapriDevelopmentIntake.outcomeStage(current.intent),
            notes = notes.trim().take(8000)
        )
        all[index] = updated
        writeAll(all)
        return updated
    }

    private fun readAll(): List<CapriDevelopmentRequest> {
        val stored = prefs.getString(KEY_REQUESTS, "[]") ?: "[]"
        // Read the previous plaintext format once for backward compatibility.
        // New writes always use a dedicated Android Keystore AES-GCM key.
        val raw = try {
            if (stored.startsWith("CAPRI1:")) CapriChatCipher.decrypt(stored, "development") else stored
        } catch (error: Exception) {
            throw IllegalStateException("Capri's encrypted development inbox could not be opened; existing data was left untouched.", error)
        }
        return try {
            val json = JSONArray(raw)
            require(json.length() <= MAX_REQUESTS)
            buildList {
                for (i in 0 until json.length()) {
                    val item = json.getJSONObject(i)
                    add(
                        CapriDevelopmentRequest(
                            requestId = item.getString("id"),
                            originalRequest = item.getString("request"),
                            intent = CapriDevelopmentIntent.valueOf(item.getString("intent")),
                            stage = CapriDevelopmentStage.valueOf(item.getString("stage")),
                            ownerApprovalRequired = item.getBoolean("approval_required"),
                            ownerApproved = item.getBoolean("owner_approved"),
                            notes = item.optString("notes")
                        )
                    )
                }
            }
        } catch (error: Exception) {
            throw IllegalStateException("Capri's development inbox is unreadable; existing data was left untouched.", error)
        }
    }

    private fun writeAll(requests: List<CapriDevelopmentRequest>) {
        val json = JSONArray()
        requests.take(MAX_REQUESTS).forEach { request ->
            json.put(
                JSONObject()
                    .put("id", request.requestId)
                    .put("request", request.originalRequest)
                    .put("intent", request.intent.name)
                    .put("stage", request.stage.name)
                    .put("approval_required", request.ownerApprovalRequired)
                    .put("owner_approved", request.ownerApproved)
                    .put("notes", request.notes)
            )
        }
        val encrypted = CapriChatCipher.encrypt(json.toString(), "development")
        check(prefs.edit().putString(KEY_REQUESTS, encrypted).commit()) {
            "Could not persist Capri's development request."
        }
    }

    companion object {
        private const val PREFS = "capri_development_inbox"
        private const val KEY_REQUESTS = "requests_v1"
        private const val MAX_REQUESTS = 100
    }
}
