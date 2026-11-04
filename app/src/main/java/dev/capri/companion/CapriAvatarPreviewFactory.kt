package dev.capri.companion

/**
 * A rendered, immutable artifact produced for one exact avatar snapshot.
 * artifactId is an app-owned cache key/URI, never a guessed filesystem path.
 */
data class CapriAvatarPreviewArtifact(
    val artifactId: String,
    val snapshot: CapriAvatarSnapshot,
    val capabilities: CapriAvatarViewportCapabilities
) {
    init { require(artifactId.isNotBlank()) }
}

/** Implementations must render the supplied snapshot without changing the active avatar. */
interface CapriAvatarSnapshotRenderer {
    fun renderSnapshot(snapshot: CapriAvatarSnapshot): CapriAvatarPreviewArtifact
}

/**
 * Prepares both sides independently. A session becomes READY only when the
 * renderer returns verifiable artifacts for the exact before/proposed snapshots.
 */
class CapriAvatarPreviewFactory {
    fun prepare(
        sessionId: String,
        before: CapriAvatarSnapshot,
        proposedAfter: CapriAvatarSnapshot,
        renderer: CapriAvatarSnapshotRenderer
    ): CapriAvatarPreparedPreview {
        require(before != proposedAfter) { "A visual preview needs an actual proposed change" }
        val beforeArtifact = renderer.renderSnapshot(before)
        require(beforeArtifact.snapshot == before) {
            "Renderer returned an artifact for the wrong before snapshot"
        }
        val afterArtifact = renderer.renderSnapshot(proposedAfter)
        require(afterArtifact.snapshot == proposedAfter) {
            "Renderer returned an artifact for the wrong proposed snapshot"
        }
        require(beforeArtifact.artifactId != afterArtifact.artifactId) {
            "Before and proposed-after renders must be distinct artifacts"
        }

        val capabilities = CapriAvatarViewportCapabilities(
            supportsOrbit = beforeArtifact.capabilities.supportsOrbit &&
                afterArtifact.capabilities.supportsOrbit,
            supportsZoom = beforeArtifact.capabilities.supportsZoom &&
                afterArtifact.capabilities.supportsZoom,
            supportsPan = beforeArtifact.capabilities.supportsPan &&
                afterArtifact.capabilities.supportsPan,
            supportsSynchronizedComparison =
                beforeArtifact.capabilities.supportsSynchronizedComparison &&
                    afterArtifact.capabilities.supportsSynchronizedComparison
        )
        val session = CapriAvatarPreviewSession(
            id = sessionId,
            before = before,
            proposedAfter = proposedAfter,
            capabilities = capabilities
        ).markReady()
        return CapriAvatarPreparedPreview(session, beforeArtifact, afterArtifact)
    }
}

data class CapriAvatarPreparedPreview(
    val session: CapriAvatarPreviewSession,
    val beforeArtifact: CapriAvatarPreviewArtifact,
    val proposedAfterArtifact: CapriAvatarPreviewArtifact
)
