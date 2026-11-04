package dev.capri.companion

import org.json.JSONArray
import org.json.JSONObject

/**
 * JSON persistence boundary for user-authored preference submissions.
 * Original wording is stored verbatim; no network or model call occurs here.
 */
object CapriPreferenceSubmissionCodec {
    fun encodeAll(items: List<CapriPreferenceSubmission>): String {
        val array = JSONArray()
        items.forEach { item ->
            array.put(JSONObject()
                .put("id", item.id)
                .put("originalText", item.originalText)
                .put("createdAtEpochMs", item.createdAtEpochMs)
                .put("domain", item.domain.name)
                .put("stage", item.stage.name)
                .putNullable("interpretation", item.interpretation)
                .putNullable("proposedChange", item.proposedChange)
                .putNullable("outcomeNote", item.outcomeNote))
        }
        return array.toString()
    }

    fun decodeAll(json: String): List<CapriPreferenceSubmission> {
        val array = JSONArray(json)
        return (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            CapriPreferenceSubmission(
                id = item.getString("id"),
                originalText = item.getString("originalText"),
                createdAtEpochMs = item.getLong("createdAtEpochMs"),
                domain = enumValueOrDefault(item.optString("domain"), CapriPreferenceDomain.OTHER),
                stage = enumValueOrDefault(item.optString("stage"), CapriPreferenceStage.RECEIVED),
                interpretation = item.optNullableString("interpretation"),
                proposedChange = item.optNullableString("proposedChange"),
                outcomeNote = item.optNullableString("outcomeNote")
            )
        }
    }

    private fun JSONObject.putNullable(key: String, value: String?): JSONObject =
        put(key, value ?: JSONObject.NULL)

    private fun JSONObject.optNullableString(key: String): String? =
        if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

    private inline fun <reified T : Enum<T>> enumValueOrDefault(value: String, fallback: T): T =
        runCatching { enumValueOf<T>(value) }.getOrDefault(fallback)
}
