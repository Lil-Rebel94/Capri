package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class CapriLocalPromptBudgetTest {
    @Test fun preservesSystemPromptCurrentMessageAndNewestHistory() {
        val messages = listOf(
            "system" to "identity",
            "user" to "old question",
            "assistant" to "old answer",
            "user" to "new question",
            "assistant" to "new answer",
            "user" to "current"
        )

        val fitted = CapriLocalPromptBudget.fit(messages)

        assertEquals("system", fitted.first().first)
        assertEquals("identity", fitted.first().second)
        assertEquals("current", fitted.last().second)
        assertTrue(fitted.any { it.second == "new answer" })
        assertTrue(fitted.none { it.second == "old question" }.not())
    }

    @Test fun trimsOldestHistoryUntilWithinBudget() {
        val largeOld = "x".repeat(2_000)
        val largeNew = "y".repeat(1_500)
        val messages = listOf(
            "system" to "s".repeat(1_000),
            "user" to largeOld,
            "assistant" to largeNew,
            "user" to "current"
        )

        val fitted = CapriLocalPromptBudget.fit(messages)

        assertEquals(listOf("system", "assistant", "user"), fitted.map { it.first })
        assertTrue(fitted.sumOf { it.second.length } <= CapriLocalPromptBudget.MAX_INPUT_CHARACTERS)
    }

    @Test fun rejectsCurrentMessageThatCannotFitWithSystemPrompt() {
        try {
            CapriLocalPromptBudget.fit(
                listOf("system" to "s".repeat(2_500), "user" to "u".repeat(2_000))
            )
            fail("Expected an over-budget prompt to be rejected.")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().contains("2K local context"))
        }
    }

    @Test fun rejectsMalformedMessageEnvelope() {
        try {
            CapriLocalPromptBudget.fit(listOf("user" to "no system prompt"))
            fail("Expected a missing current message to be rejected.")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }
    }
}
