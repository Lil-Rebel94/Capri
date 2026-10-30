package dev.capri.companion

/**
 * Normalized, user-visible observations collected during an active Capri session.
 * Inventory facts are context, not security indicators and never raise suspicion by themselves.
 */
enum class CapriObservationSource { BLE, NSD, USB, MANUAL, SYSTEM_PACKAGE_SELF_CHECK }
enum class CapriObservationKind { DEVICE_SEEN, SERVICE_RESOLVED, USB_ATTACHED, USB_PERMISSION, NOTE }

data class CapriSecurityObservation(
    val source: CapriObservationSource,
    val kind: CapriObservationKind,
    val subject: String,
    val evidence: String,
    val observedAtEpochMillis: Long,
    val approvedByUser: Boolean = false
) {
    fun displayLine(): String {
        val date = java.text.DateFormat.getDateTimeInstance(
            java.text.DateFormat.SHORT, java.text.DateFormat.SHORT
        ).format(java.util.Date(observedAtEpochMillis))
        val approval = if (approvedByUser) " [USER-APPROVED]" else ""
        return "$date  [${source.name}] ${kind.name}$approval\n$subject\n$evidence"
    }
}

/** Bounded in-memory session store; clearing or ending the app session discards these observations. */
class CapriSecurityObservationStore(private val maxEntries: Int = DEFAULT_MAX_ENTRIES) {
    private val entries = ArrayDeque<CapriSecurityObservation>()

    init { require(maxEntries in 1..MAX_ALLOWED_ENTRIES) }

    @Synchronized
    fun record(observation: CapriSecurityObservation) {
        require(observation.subject.isNotBlank() && observation.evidence.isNotBlank())
        require(observation.observedAtEpochMillis >= 0)
        entries.addLast(observation)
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
