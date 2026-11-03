package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Test

class CapriGatewayUrlTest {
    @Test
    fun baseAddressIsPreserved() {
        assertEquals("https://brain.example", CapriGatewayUrl.base("https://brain.example"))
    }

    @Test
    fun knownChatAndStatusRoutesNormalizeToBase() {
        assertEquals(
            "https://brain.example",
            CapriGatewayUrl.base("https://brain.example/v1/chat/completions")
        )
        assertEquals(
            "https://brain.example",
            CapriGatewayUrl.base("https://brain.example/v1/status")
        )
    }

    @Test
    fun proposalRouteNormalizesToBase() {
        assertEquals(
            "https://brain.example",
            CapriGatewayUrl.base("https://brain.example/v1/improvement-proposals")
        )
    }

    @Test
    fun workerAndTaskRoutesNormalizeToBase() {
        assertEquals(
            "https://brain.example",
            CapriGatewayUrl.base("https://brain.example/v1/worker/heartbeat")
        )
        assertEquals(
            "https://brain.example",
            CapriGatewayUrl.base("https://brain.example/v1/tasks")
        )
        assertEquals(
            "https://brain.example",
            CapriGatewayUrl.base("https://brain.example/v1/goals")
        )
    }
}
