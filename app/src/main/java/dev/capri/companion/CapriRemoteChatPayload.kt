package dev.capri.companion

import org.json.JSONArray
import org.json.JSONObject

/**
 * Constructs the deliberately minimal remote-chat body.
 * Private memory and device context are not accepted as inputs.
 */
internal object CapriRemoteChatPayload {
    fun create(messages: JSONArray, profanityStyle: String): JSONObject {
        require(messages.length() in 1..41) { "Remote chat must contain 1 to 41 messages." }
        require(profanityStyle.isNotBlank()) { "A profanity style is required." }
        return JSONObject()
            .put("messages", messages)
            .put("capri_profanity_style", profanityStyle)
    }
}
