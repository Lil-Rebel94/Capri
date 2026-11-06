package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CapriVocalCommandTest {
    @Test fun recognizesDirectMoanRequests() {
        assertEquals(CapriVocalCommand.Request(CapriVocalCommand.Kind.MOAN),
            CapriVocalCommand.parse("moan"))
        assertEquals(CapriVocalCommand.Request(CapriVocalCommand.Kind.MOAN),
            CapriVocalCommand.parse("Please moan for me!"))
        assertEquals(CapriVocalCommand.Request(CapriVocalCommand.Kind.MOAN),
            CapriVocalCommand.parse("let me hear you moan"))
        assertEquals(CapriVocalCommand.Request(CapriVocalCommand.Kind.MOAN),
            CapriVocalCommand.parse("can you moan?"))
        assertEquals(CapriVocalCommand.Request(CapriVocalCommand.Kind.MOAN),
            CapriVocalCommand.parse("make a moaning sound"))
        assertEquals(CapriVocalCommand.Request(CapriVocalCommand.Kind.MOAN),
            CapriVocalCommand.parse("do a moan"))
    }

    @Test fun recognizesNonVerbalVocalRequests() {
        assertEquals(CapriVocalCommand.Request(CapriVocalCommand.Kind.LAUGH),
            CapriVocalCommand.parse("laugh"))
        assertEquals(CapriVocalCommand.Request(CapriVocalCommand.Kind.LAUGH),
            CapriVocalCommand.parse("let me hear you giggle"))
        assertEquals(CapriVocalCommand.Request(CapriVocalCommand.Kind.KISS),
            CapriVocalCommand.parse("make a kiss sound"))
        assertEquals(CapriVocalCommand.Request(CapriVocalCommand.Kind.KISS),
            CapriVocalCommand.parse("blow me a kiss"))
        assertEquals(CapriVocalCommand.Request(CapriVocalCommand.Kind.SIGH),
            CapriVocalCommand.parse("sigh"))
        assertEquals(CapriVocalCommand.Request(CapriVocalCommand.Kind.GASP),
            CapriVocalCommand.parse("gasp"))
    }

    @Test fun recognizesSingingRequestsAndOptionalDirection() {
        assertEquals(CapriVocalCommand.Request(CapriVocalCommand.Kind.SING),
            CapriVocalCommand.parse("sing"))
        assertEquals(CapriVocalCommand.Request(CapriVocalCommand.Kind.SING),
            CapriVocalCommand.parse("Can you sing?"))
        assertEquals(CapriVocalCommand.Request(CapriVocalCommand.Kind.SING),
            CapriVocalCommand.parse("sing for me"))
        assertEquals(CapriVocalCommand.Request(CapriVocalCommand.Kind.SING),
            CapriVocalCommand.parse("can you sing for me?"))
        assertEquals(CapriVocalCommand.Request(CapriVocalCommand.Kind.SING, "an original song"),
            CapriVocalCommand.parse("sing an original song"))
        assertEquals(CapriVocalCommand.Request(CapriVocalCommand.Kind.SING, "Blue Moon"),
            CapriVocalCommand.parse("sing me Blue Moon"))
        assertEquals(CapriVocalCommand.Request(CapriVocalCommand.Kind.SING, "Blue Moon"),
            CapriVocalCommand.parse("can you sing Blue Moon?"))
    }

    @Test fun recognizesImmediateStopRequests() {
        assertEquals(CapriVocalCommand.Request(CapriVocalCommand.Kind.STOP),
            CapriVocalCommand.parse("stop"))
        assertEquals(CapriVocalCommand.Request(CapriVocalCommand.Kind.STOP),
            CapriVocalCommand.parse("stop singing"))
        assertEquals(CapriVocalCommand.Request(CapriVocalCommand.Kind.STOP),
            CapriVocalCommand.parse("stop moaning"))
        assertEquals(CapriVocalCommand.Request(CapriVocalCommand.Kind.STOP),
            CapriVocalCommand.parse("stop laughing"))
        assertEquals(CapriVocalCommand.Request(CapriVocalCommand.Kind.STOP),
            CapriVocalCommand.parse("stop kissing"))
        assertEquals(CapriVocalCommand.Request(CapriVocalCommand.Kind.STOP),
            CapriVocalCommand.parse("stop talking"))
        assertEquals(CapriVocalCommand.Request(CapriVocalCommand.Kind.STOP),
            CapriVocalCommand.parse("cancel voice"))
    }

    @Test fun ignoresOrdinaryConversationAndNegatedRequests() {
        assertNull(CapriVocalCommand.parse("I like singing"))
        assertNull(CapriVocalCommand.parse("don't moan"))
        assertNull(CapriVocalCommand.parse("what does singing mean"))
        assertNull(CapriVocalCommand.parse(" "))
    }
}
