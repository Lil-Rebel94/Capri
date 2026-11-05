package dev.capri.companion

import org.json.JSONArray
import org.json.JSONObject

/**
 * Constructs the deliberately minimal remote-chat body.
 * Private memory and device context are not accepted as inputs.
 */
internal object CapriRemoteChatPayload {
    fun create(messages: JSONArray, profanityStyle: String, libidoLevel: Int = 1): JSONObject {
        require(messages.length() in 1..41) { "Remote chat must contain 1 to 41 messages." }
        require(profanityStyle.isNotBlank()) { "A profanity style is required." }
        return JSONObject()
            .put("messages", messages)
            .put("capri_profanity_style", profanityStyle)
            .put("capri_libido_level", libidoLevel.coerceIn(1, 5))
    }

    /**
     * Builds the strict dedicated AI Horde request. The model is a single
     * exact identifier; the gateway independently enforces its owner allowlist.
     */
    fun createAiHorde(messages: JSONArray, modelId: String, profanityStyle: String, libidoLevel: Int = 1): JSONObject {
        require(messages.length() in 1..19) { "AI Horde chat must contain 1 to 19 messages." }
        require(modelId.isNotBlank() && modelId.length <= 200 && !modelId.contains(',')) {
            "One exact AI Horde model ID is required."
        }
        require(profanityStyle.isNotBlank()) { "A profanity style is required." }
        return JSONObject()
            .put("messages", messages)
            .put("models", JSONArray().put(modelId))
            .put("public_context_confirmed", true)
            .put("capri_profanity_style", profanityStyle)
            .put("capri_libido_level", libidoLevel.coerceIn(1, 5))
    }
}
