package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriSecurityObservationTest {
    private fun item(source: CapriObservationSource, subject: String = "device") =
        CapriSecurityObservation(
            source, CapriObservationKind.DEVICE_SEEN, subject,
            "Advertisement or inventory fact observed", 100L
        )

    @Test fun ordinaryBleAndNsdInventoryAreNotAccessTriageSignals() {
        val store = CapriSecurityObservationStore()
        store.record(item(CapriObservationSource.BLE))
        store.record(item(CapriObservationSource.NSD, "printer service"))
        assertEquals(2, store.snapshot().size)
        // Inventory is deliberately a separate model; it cannot be fed to access triage implicitly.
        assertTrue(store.snapshot().all { it.kind == CapriObservationKind.DEVICE_SEEN })
    }

    @Test fun sourceAndTimestampArePreserved() {
        val store = CapriSecurityObservationStore()
        store.record(item(CapriObservationSource.USB).copy(observedAtEpochMillis = 1234L))
        val saved = store.snapshot().single()
        assertEquals(CapriObservationSource.USB, saved.source)
        assertEquals(1234L, saved.observedAtEpochMillis)
    }

    @Test fun storeIsBoundedAndKeepsNewestObservations() {
        val store = CapriSecurityObservationStore(maxEntries = 2)
        store.record(item(CapriObservationSource.BLE, "one"))
        store.record(item(CapriObservationSource.NSD, "two"))
        store.record(item(CapriObservationSource.USB, "three"))
        assertEquals(listOf("two", "three"), store.snapshot().map { it.subject })
    }

    @Test fun clockRollbackDoesNotDiscardARepeatedSighting() {
        val store = CapriSecurityObservationStore()
        store.record(item(CapriObservationSource.BLE).copy(
            observedAtEpochMillis = 2_000L, firstObservedAtEpochMillis = 2_000L
        ))
        store.record(item(CapriObservationSource.BLE).copy(
            observedAtEpochMillis = 1_000L, firstObservedAtEpochMillis = 1_000L
        ))
        val saved = store.snapshot().single()
        assertEquals(2, saved.sightings)
        assertEquals(1_000L, saved.firstObservedAtEpochMillis)
        assertEquals(1_000L, saved.observedAtEpochMillis)
    }

    @Test fun clearRemovesSessionObservations() {
        val store = CapriSecurityObservationStore()
        store.record(item(CapriObservationSource.BLE))
        store.clear()
        assertTrue(store.snapshot().isEmpty())
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnboundedCapacity() {
        CapriSecurityObservationStore(maxEntries = 1001)
    }
}
