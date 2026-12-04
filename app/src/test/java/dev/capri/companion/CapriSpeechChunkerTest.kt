package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriSpeechChunkerTest {
    @Test fun keepsShortRepliesAsOneNaturalUnit() {
        assertEquals(listOf("Mhm, give me a second. Okay, choom!"),
            CapriSpeechChunker.split("  Mhm, give me a second.   Okay, choom!  "))
    }

    @Test fun groupsWholeSentencesWithoutExceedingTarget() {
        val chunks = CapriSpeechChunker.split(
            "First sentence is ready. Second sentence is also ready. Third sentence is here.",
            maxChars = 50
        )
        assertEquals(listOf("First sentence is ready.", "Second sentence is also ready.", "Third sentence is here."), chunks)
        assertTrue(chunks.all { it.length <= 50 })
    }

    @Test fun splitsAnOverlongSentenceAtWordBoundaries() {
        val text = "This is a deliberately long sentence that needs to be split into multiple natural chunks without losing any of its words or changing their order."
        val chunks = CapriSpeechChunker.split(text, maxChars = 55)
        assertTrue(chunks.size > 1)
        assertTrue(chunks.all { it.length <= 55 })
        assertEquals(text, chunks.joinToString(" "))
    }

    @Test fun handlesEmptyTextAndRejectsTinyChunkLimits() {
        assertTrue(CapriSpeechChunker.split("  ").isEmpty())
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            CapriSpeechChunker.split("hello", maxChars = 20)
        }
    }
}
