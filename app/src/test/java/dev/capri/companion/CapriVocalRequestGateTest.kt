package dev.capri.companion

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriVocalRequestGateTest {
    @Test fun cancellationInvalidatesAnInFlightRequestAcrossCallers() {
        val request = CapriVocalRequestGate.begin()
        assertTrue(CapriVocalRequestGate.isCurrent(request))

        CapriVocalRequestGate.cancel()
        assertFalse(CapriVocalRequestGate.isCurrent(request))
    }

    @Test fun newerRequestInvalidatesOlderRequest() {
        val older = CapriVocalRequestGate.begin()
        val newer = CapriVocalRequestGate.begin()

        assertFalse(CapriVocalRequestGate.isCurrent(older))
        assertTrue(CapriVocalRequestGate.isCurrent(newer))
    }
}
