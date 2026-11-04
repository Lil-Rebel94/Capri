package dev.capri.companion

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriRemoteChatPayloadTest {
    @Test
    fun payloadContainsOnlyConversationAndStyle() {
        val messages = JSONArray().put(
            JSONObject().put("role", "user").put("content", "A public test prompt")
        )

        val payload = CapriRemoteChatPayload.create(messages, "NATURAL")

        assertEquals(setOf("messages", "capri_profanity_style"), payload.keySet())
        assertEquals("NATURAL", payload.getString("capri_profanity_style"))
        assertEquals("A public test prompt", payload.getJSONArray("messages")
            .getJSONObject(0).getString("content"))
        assertFalse(payload.has("capri_memory"))
        assertFalse(payload.has("device_context"))
    }

    @Test
    fun rejectsEmptyOrOversizedConversation() {
        assertTrue(runCatching {
            CapriRemoteChatPayload.create(JSONArray(), "NATURAL")
        }.isFailure)

        val tooMany = JSONArray()
        repeat(42) { tooMany.put(JSONObject().put("role", "user").put("content", "x")) }
        assertTrue(runCatching {
            CapriRemoteChatPayload.create(tooMany, "NATURAL")
        }.isFailure)
    }
}
