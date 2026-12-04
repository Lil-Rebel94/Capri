package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CapriConversationalFillerTest {
    @Test fun shortRequestsUseBriefNaturalAcknowledgements() {
        assertEquals("Mhm—one sec, choom.", CapriConversationalFiller.phraseFor("What's the weather?", 0))
        assertEquals("Heh—okay, choom. Give me a sec.", CapriConversationalFiller.phraseFor("What's the weather?", 1))
    }

    @Test fun involvedRequestsUseMoreContextualAcknowledgements() {
        val request = "Please compare the architecture, performance, memory use, latency, and tradeoffs across these different systems."
        assertEquals(
            "Mhm. There's a bit to untangle here—give me a sec.",
            CapriConversationalFiller.phraseFor(request, 0)
        )
    }

    @Test fun blankInputDoesNotProduceFiller() {
        assertNull(CapriConversationalFiller.phraseFor("  "))
    }

    @Test fun delayThresholdIsLongEnoughToAvoidFillingOrdinaryShortPauses() {
        assertEquals(1_400L, CapriConversationalFiller.MIN_DELAY_MS)
    }
}
