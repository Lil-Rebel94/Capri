package dev.capri.companion

import org.junit.Assert.*
import org.junit.Test

class CapriPreferenceInboxStoreTest {
    private class Memory {
        var encoded = "[]"
        val store = CapriPreferenceInboxStore({ encoded }, { encoded = it }, maxItems = 2)
    }

    private fun item(id: String, text: String = "Instruction $id") =
        CapriPreferenceSubmission(id, text, id.last().digitToInt().toLong())

    @Test fun addKeepsNewestWithinLimitAndPreservesVerbatimText() {
        val memory = Memory()
        memory.store.add(item("1", "  exact wording\\nkept  "))
        memory.store.add(item("2"))
        val result = memory.store.add(item("3"))
        assertEquals(listOf("2", "3"), result.map { it.id })
        assertEquals("  exact wording\\nkept  ", memory.store.all().firstOrNull { it.id == "1" }?.originalText ?: "evicted")
    }

    @Test fun updateChangesLifecycleWithoutChangingOriginalText() {
        val memory = Memory()
        val original = item("1", "Keep every character.  ")
        memory.store.add(original)
        val changed = original.markUnderstood(CapriPreferenceDomain.PERSONALITY, "A personality preference")
        assertTrue(memory.store.update(changed))
        assertEquals("Keep every character.  ", memory.store.all().single().originalText)
        assertEquals(CapriPreferenceStage.UNDERSTOOD, memory.store.all().single().stage)
    }

    @Test fun deleteOnlyRemovesMatchingItem() {
        val memory = Memory()
        memory.store.add(item("1"))
        memory.store.add(item("2"))
        assertFalse(memory.store.delete("missing"))
        assertTrue(memory.store.delete("1"))
        assertEquals(listOf("2"), memory.store.all().map { it.id })
    }

    @Test fun clearEmptiesInbox() {
        val memory = Memory()
        memory.store.add(item("1"))
        memory.store.clear()
        assertTrue(memory.store.all().isEmpty())
    }

    @Test fun malformedStoredJsonReadsAsEmptyAndCanRecover() {
        val memory = Memory()
        memory.encoded = "not-json"
        assertTrue(memory.store.all().isEmpty())
        memory.store.add(item("1"))
        assertEquals("1", memory.store.all().single().id)
    }
}
