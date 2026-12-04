package dev.capri.companion

/**
 * Normalized, user-visible observations collected during an active Capri session.
 * Inventory facts are context, not security indicators and never raise suspicion by themselves.
 */
enum class CapriObservationSource { BLE, NSD, USB, MANUAL, SYSTEM_PACKAGE_SELF_CHECK }
enum class CapriObservationKind { DEVICE_SEEN, SERVICE_RESOLVED, SERVICE_LOST, USB_ATTACHED, USB_PERMISSION, USB_DETACHED, NOTE }

data class CapriSecurityObservation(
    val source: CapriObservationSource,
    val kind: CapriObservationKind,
    val subject: String,
    val evidence: String,
    val observedAtEpochMillis: Long,
    val approvedByUser: Boolean = false,
    val firstObservedAtEpochMillis: Long = observedAtEpochMillis,
    val sightings: Int = 1
) {
    fun displayLine(): String {
        val date = java.text.DateFormat.getDateTimeInstance(
            java.text.DateFormat.SHORT, java.text.DateFormat.SHORT
        ).format(java.util.Date(observedAtEpochMillis))
        val approval = if (approvedByUser) " [USER-APPROVED]" else ""
        val repeated = if (sightings > 1) " [SEEN $sightings TIMES]" else ""
        return "$date  [${source.name}] ${kind.name}$approval$repeated\n$subject\n$evidence"
    }
}

/**
 * Bounded in-memory session store. Repeated updates to the same source/kind/subject
 * refresh one record instead of allowing noisy signal updates to crowd out other devices.
 */
class CapriSecurityObservationStore(private val maxEntries: Int = DEFAULT_MAX_ENTRIES) {
    private val entries = ArrayDeque<CapriSecurityObservation>()

    init { require(maxEntries in 1..MAX_ALLOWED_ENTRIES) }

    @Synchronized
    fun record(observation: CapriSecurityObservation) {
        require(observation.subject.isNotBlank() && observation.evidence.isNotBlank())
        require(observation.observedAtEpochMillis >= 0)
        require(observation.firstObservedAtEpochMillis >= 0)
        require(observation.sightings >= 1)

        val previous = entries.firstOrNull {
            it.source == observation.source &&
                it.kind == observation.kind &&
                it.subject == observation.subject
        }
        val updated = if (previous == null) observation else observation.copy(
            // Wall clocks can move backwards (manual changes or time sync). Keep
            // the earliest known timestamp without rejecting a valid new sighting.
            firstObservedAtEpochMillis = minOf(
                previous.firstObservedAtEpochMillis,
                observation.firstObservedAtEpochMillis,
                observation.observedAtEpochMillis
            ),
            sightings = previous.sightings + 1
        )
        if (previous != null) entries.remove(previous)
        entries.addLast(updated)
        while (entries.size > maxEntries) entries.removeFirst()
    }

    @Synchronized
    fun snapshot(): List<CapriSecurityObservation> = entries.toList()

    @Synchronized
    fun clear() { entries.clear() }

    companion object {
        const val DEFAULT_MAX_ENTRIES = 250
        const val MAX_ALLOWED_ENTRIES = 1000
    }
}
