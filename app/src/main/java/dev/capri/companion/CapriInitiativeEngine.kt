package dev.capri.companion

enum class CapriInitiativeKind { FOLLOW_UP, OBSERVATION, QUESTION, DISCOVERY }

data class CapriInitiativeCandidate(
    val id: String,
    val kind: CapriInitiativeKind,
    val text: String,
    val topicKey: String,
    val relevance: Double,
    val priority: Double,
    val createdAtEpochMillis: Long,
    val expiresAtEpochMillis: Long
)

/**
 * Selects one grounded, unexpired conversational candidate.
 * Candidate creation belongs to Capri's brain/memory layer; this engine never invents content.
 */
class CapriInitiativeEngine(
    private val policy: CapriConversationPresencePolicy = CapriConversationPresencePolicy(),
    private val duplicateWindowMillis: Long = 24 * 60 * 60 * 1000L
) {
    private val deliveredIds = mutableSetOf<String>()
    private val deliveredTopics = mutableMapOf<String, Long>()

    init { require(duplicateWindowMillis >= 0) }

    @Synchronized
    fun selectNext(
        candidates: List<CapriInitiativeCandidate>,
        context: CapriInitiativeContext
    ): CapriInitiativeCandidate? {
        if (!policy.mayInitiate(context)) return null
        val now = context.nowEpochMillis
        deliveredTopics.entries.removeAll { (_, deliveredAt) ->
            deliveredAt < 0 || now < deliveredAt || now - deliveredAt > duplicateWindowMillis
        }
        val selected = candidates.asSequence()
            .filter { candidate ->
                candidate.id.isNotBlank() && candidate.text.isNotBlank() &&
                    candidate.topicKey.isNotBlank() &&
                    candidate.id !in deliveredIds &&
                    candidate.topicKey !in deliveredTopics &&
                    candidate.relevance in 0.0..1.0 &&
                    candidate.priority in 0.0..1.0 &&
                    candidate.createdAtEpochMillis >= 0 &&
                    candidate.expiresAtEpochMillis >= candidate.createdAtEpochMillis &&
                    now >= candidate.createdAtEpochMillis &&
                    now <= candidate.expiresAtEpochMillis
            }
            .sortedWith(
                compareByDescending<CapriInitiativeCandidate> { it.priority * 0.65 + it.relevance * 0.35 }
                    .thenBy { it.createdAtEpochMillis }
                    .thenBy { it.id }
            )
            .firstOrNull() ?: return null
        deliveredIds += selected.id
        deliveredTopics[selected.topicKey] = now
        return selected
    }
}
