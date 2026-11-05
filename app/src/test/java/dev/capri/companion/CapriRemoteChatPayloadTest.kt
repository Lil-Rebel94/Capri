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

        val payload = CapriRemoteChatPayload.create(messages, "NATURAL", 4)

        assertEquals(setOf("messages", "capri_profanity_style", "capri_libido_level"), payload.keySet())
        assertEquals("NATURAL", payload.getString("capri_profanity_style"))
        assertEquals(4, payload.getInt("capri_libido_level"))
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

    @Test
    fun aiHordePayloadRequiresExplicitPublicContextAndExactModel() {
        val messages = JSONArray().put(
            JSONObject().put("role", "user").put("content", "Public fictional prompt")
        )
        val payload = CapriRemoteChatPayload.createAiHorde(messages, "approved-model-id", "NATURAL", 5)

        assertEquals(setOf("messages", "models", "public_context_confirmed", "capri_profanity_style", "capri_libido_level"),
            payload.keySet())
        assertEquals("approved-model-id", payload.getJSONArray("models").getString(0))
        assertTrue(payload.getBoolean("public_context_confirmed"))
        assertEquals(5, payload.getInt("capri_libido_level"))
        assertFalse(payload.has("capri_memory"))
        assertFalse(payload.has("device_context"))
    }

    @Test
    fun aiHordePayloadRejectsMissingOrAmbiguousModelAndOversizedHistory() {
        val oneMessage = JSONArray().put(
            JSONObject().put("role", "user").put("content", "Public prompt")
        )
        assertTrue(runCatching {
            CapriRemoteChatPayload.createAiHorde(oneMessage, "", "NATURAL")
        }.isFailure)
        assertTrue(runCatching {
            CapriRemoteChatPayload.createAiHorde(oneMessage, "model-a,model-b", "NATURAL")
        }.isFailure)

        val tooMany = JSONArray()
        repeat(20) { tooMany.put(JSONObject().put("role", "user").put("content", "x")) }
        assertTrue(runCatching {
            CapriRemoteChatPayload.createAiHorde(tooMany, "approved-model-id", "NATURAL")
        }.isFailure)
    }
}
