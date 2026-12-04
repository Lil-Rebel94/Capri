package dev.capri.companion

/**
 * Capri's fictional in-world wanted record. It is driven only by explicit
 * roleplay events, never by real device scans or claims of real-world access.
 */
internal data class CapriWantedProfileState(
    val hackedDeviceIds: Set<String> = emptySet()
) {
    val successfulHackCount: Int get() = hackedDeviceIds.size
    val isWanted: Boolean get() = successfulHackCount >= WANTED_THRESHOLD
    val wantedFor: String get() = if (isWanted) "Hacking" else "Not wanted"
    val bountyEddies: Int
        get() = if (isWanted) STARTING_BOUNTY + (successfulHackCount - WANTED_THRESHOLD) * BOUNTY_PER_DEVICE else 0

    fun recordHackedDevices(deviceIds: Iterable<String>): CapriWantedProfileState {
        val safeIds = deviceIds.map { it.trim().take(MAX_ID_LENGTH) }
            .filter { it.matches(Regex("[A-Za-z0-9._-]{1,64}")) }
        return copy(hackedDeviceIds = (hackedDeviceIds + safeIds).take(MAX_TRACKED_DEVICES).toSet())
    }

    fun profileRows(): List<Pair<String, String>> = listOf(
        "BIO" to "Quick-witted netrunner; curious, loyal, and a little trouble.",
        "CRIMES" to if (successfulHackCount > 0) "Hacking ($successfulHackCount devices)" else "None recorded",
        "WANTED FOR" to wantedFor,
        "BOUNTY" to "$bountyEddies eddies"
    )

    companion object {
        const val WANTED_THRESHOLD = 3
        const val STARTING_BOUNTY = 1_500
        const val BOUNTY_PER_DEVICE = 500
        private const val MAX_ID_LENGTH = 64
        private const val MAX_TRACKED_DEVICES = 64
    }
}

/** Parses invisible events emitted only for completed fictional roleplay actions. */
internal object CapriRoleplayEventParser {
    private val hackedDevice = Regex("""^\s*\[\[CAPRI_EVENT:HACKED_DEVICE:([A-Za-z0-9._-]{1,64})\]\]\s*$""")
    data class ParsedReply(val visibleText: String, val hackedDeviceIds: List<String>)

    fun parse(reply: String): ParsedReply {
        val ids = mutableListOf<String>()
        val visibleLines = reply.lines().filterNot { line ->
            val match = hackedDevice.matchEntire(line)
            if (match != null) ids += match.groupValues[1]
            match != null
        }
        return ParsedReply(visibleLines.joinToString("\n").trim(), ids)
    }
}
