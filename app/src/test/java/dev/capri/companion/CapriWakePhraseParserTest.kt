package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Test

class CapriWakePhraseParserTest {
    @Test
    fun wakeWordAloneStartsCommandWindow() {
        assertEquals(
            CapriWakePhraseParser.Match(true, ""),
            CapriWakePhraseParser.parse("Capri")
        )
        assertEquals(
            CapriWakePhraseParser.Match(true, ""),
            CapriWakePhraseParser.parse("  CAPRI!  ")
        )
    }

    @Test
    fun leadingWakeWordExtractsCommand() {
        assertEquals(
            CapriWakePhraseParser.Match(true, "turn on the lights"),
            CapriWakePhraseParser.parse("Capri, turn on the lights")
        )
        assertEquals(
            CapriWakePhraseParser.Match(true, "what time is it"),
            CapriWakePhraseParser.parse("capri what time is it")
        )
    }

    @Test
    fun laterMentionIsNotAWakeWord() {
        assertEquals(
            CapriWakePhraseParser.Match(false, ""),
            CapriWakePhraseParser.parse("Hey, Capri, turn on the lights")
        )
        assertEquals(
            CapriWakePhraseParser.Match(false, ""),
            CapriWakePhraseParser.parse("I was talking about Capri")
        )
    }

    @Test
    fun blankTranscriptIsIgnored() {
        assertEquals(
            CapriWakePhraseParser.Match(false, ""),
            CapriWakePhraseParser.parse("   ")
        )
    }
}
