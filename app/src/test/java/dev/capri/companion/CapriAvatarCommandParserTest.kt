package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CapriAvatarCommandParserTest {
    @Test fun recognizesAllFourDirectCommands() {
        assertEquals(CapriAvatarMode.NORMAL, CapriAvatarCommandParser.parse("Capri, switch to normal avatar."))
        assertEquals(CapriAvatarMode.MAID, CapriAvatarCommandParser.parse("Capri, switch to maid avatar."))
        assertEquals(CapriAvatarMode.CAT, CapriAvatarCommandParser.parse("Capri, switch to cat avatar."))
        assertEquals(CapriAvatarMode.NSFW, CapriAvatarCommandParser.parse("Capri, switch to NSFW avatar."))
    }

    @Test fun acceptsShortAndAlternativePhrasing() {
        assertEquals(CapriAvatarMode.CAT, CapriAvatarCommandParser.parse("switch avatar to cat"))
        assertEquals(CapriAvatarMode.MAID, CapriAvatarCommandParser.parse("put on maid outfit"))
        assertEquals(CapriAvatarMode.NORMAL, CapriAvatarCommandParser.parse("please change to normal mode"))
    }

    @Test fun doesNotTreatOrdinaryConversationAsACommand() {
        assertNull(CapriAvatarCommandParser.parse("I like the maid avatar best"))
        assertNull(CapriAvatarCommandParser.parse("Can we talk about NSFW mode?"))
    }
}
