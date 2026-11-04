package dev.capri.companion

/**
 * Immutable description of one avatar appearance revision.
 *
 * The renderer/asset pipeline owns the actual image data. This model stores
 * stable identifiers so a preview can compare two revisions without mutating
 * the active avatar.
 */
data class CapriAvatarSnapshot(
    val configurationId: String,
    val assetRevision: String,
    val description: String
) {
    init {
        require(configurationId.isNotBlank())
        require(assetRevision.isNotBlank())
    }
}

enum class CapriAvatarPreviewStatus {
    PREPARING,
    READY,
    APPROVED,
    REJECTED,
    APPLYING,
    APPLIED,
    FAILED
}

/** Capabilities reported by the real renderer; never infer 360 support. */
data class CapriAvatarViewportCapabilities(
    val supportsOrbit: Boolean,
    val supportsZoom: Boolean,
    val supportsPan: Boolean,
    val supportsSynchronizedComparison: Boolean
)

data class CapriAvatarPreviewSession(
    val id: String,
    val before: CapriAvatarSnapshot,
    val proposedAfter: CapriAvatarSnapshot,
    val capabilities: CapriAvatarViewportCapabilities,
    val status: CapriAvatarPreviewStatus = CapriAvatarPreviewStatus.PREPARING,
    val outcomeNote: String? = null
) {
    init {
        require(id.isNotBlank())
        require(before != proposedAfter)
    }

    fun markReady(): CapriAvatarPreviewSession {
        check(status == CapriAvatarPreviewStatus.PREPARING)
        return copy(status = CapriAvatarPreviewStatus.READY, outcomeNote = null)
    }

    fun approve(): CapriAvatarPreviewSession {
        check(status == CapriAvatarPreviewStatus.READY)
        return copy(status = CapriAvatarPreviewStatus.APPROVED, outcomeNote = null)
    }

    fun reject(note: String = "Rejected by user"): CapriAvatarPreviewSession {
        check(status == CapriAvatarPreviewStatus.PREPARING ||
            status == CapriAvatarPreviewStatus.READY)
        return copy(status = CapriAvatarPreviewStatus.REJECTED, outcomeNote = note)
    }

    fun beginApply(): CapriAvatarPreviewSession {
        check(status == CapriAvatarPreviewStatus.APPROVED)
        return copy(status = CapriAvatarPreviewStatus.APPLYING, outcomeNote = null)
    }

    fun markApplied(verifiedNote: String): CapriAvatarPreviewSession {
        check(status == CapriAvatarPreviewStatus.APPLYING)
        require(verifiedNote.isNotBlank()) { "Application must be verified before it is marked applied" }
        return copy(status = CapriAvatarPreviewStatus.APPLIED, outcomeNote = verifiedNote)
    }

    fun markFailed(note: String): CapriAvatarPreviewSession {
        check(status == CapriAvatarPreviewStatus.APPLYING)
        require(note.isNotBlank())
        return copy(status = CapriAvatarPreviewStatus.FAILED, outcomeNote = note)
    }

    val canOrbit: Boolean get() = capabilities.supportsOrbit
    val canZoom: Boolean get() = capabilities.supportsZoom
    val canPan: Boolean get() = capabilities.supportsPan
    val canSynchronizeComparison: Boolean get() = capabilities.supportsSynchronizedComparison
}
