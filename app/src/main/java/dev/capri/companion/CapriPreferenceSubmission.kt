package dev.capri.companion

enum class CapriPreferenceDomain {
    APPEARANCE, OUTFIT, PERSONALITY, VOICE, ANIMATION, AUTONOMY, INTERFACE, OTHER
}

enum class CapriPreferenceStage {
    RECEIVED, UNDERSTOOD, NEEDS_CLARIFICATION, PROPOSED, APPROVED, APPLIED, NOT_IMPLEMENTABLE
}

/**
 * Keeps the user's original wording intact while Capri interprets a request.
 * This is an intake record, not an executable instruction or capability grant.
 */
data class CapriPreferenceSubmission(
    val id: String,
    val originalText: String,
    val createdAtEpochMs: Long,
    val domain: CapriPreferenceDomain = CapriPreferenceDomain.OTHER,
    val stage: CapriPreferenceStage = CapriPreferenceStage.RECEIVED,
    val interpretation: String? = null,
    val proposedChange: String? = null,
    val outcomeNote: String? = null
) {
    init {
        require(id.isNotBlank())
        require(originalText.isNotBlank())
        require(createdAtEpochMs >= 0L)
        require(interpretation == null || interpretation.isNotBlank())
        require(proposedChange == null || proposedChange.isNotBlank())
        require(outcomeNote == null || outcomeNote.isNotBlank())
    }

    fun markUnderstood(domain: CapriPreferenceDomain, interpretation: String): CapriPreferenceSubmission {
        require(stage == CapriPreferenceStage.RECEIVED || stage == CapriPreferenceStage.NEEDS_CLARIFICATION)
        require(interpretation.isNotBlank())
        return copy(domain = domain, stage = CapriPreferenceStage.UNDERSTOOD, interpretation = interpretation, outcomeNote = null)
    }

    fun requestClarification(reason: String): CapriPreferenceSubmission {
        require(stage == CapriPreferenceStage.RECEIVED || stage == CapriPreferenceStage.UNDERSTOOD)
        require(reason.isNotBlank())
        return copy(stage = CapriPreferenceStage.NEEDS_CLARIFICATION, outcomeNote = reason)
    }

    fun propose(change: String): CapriPreferenceSubmission {
        require(stage == CapriPreferenceStage.UNDERSTOOD)
        require(change.isNotBlank())
        return copy(stage = CapriPreferenceStage.PROPOSED, proposedChange = change)
    }

    fun approve(): CapriPreferenceSubmission {
        require(stage == CapriPreferenceStage.PROPOSED)
        return copy(stage = CapriPreferenceStage.APPROVED, outcomeNote = "User approved this proposed change.")
    }

    fun markApplied(verification: String): CapriPreferenceSubmission {
        require(stage == CapriPreferenceStage.APPROVED)
        require(verification.isNotBlank())
        return copy(stage = CapriPreferenceStage.APPLIED, outcomeNote = verification)
    }

    fun markNotImplementable(reason: String): CapriPreferenceSubmission {
        require(stage != CapriPreferenceStage.APPLIED)
        require(reason.isNotBlank())
        return copy(stage = CapriPreferenceStage.NOT_IMPLEMENTABLE, outcomeNote = reason)
    }
}
