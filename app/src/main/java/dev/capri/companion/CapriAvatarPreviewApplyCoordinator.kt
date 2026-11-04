package dev.capri.companion

/**
 * Narrow persistence boundary for applying one approved avatar snapshot.
 * Implementations must persist the complete configuration/asset revision as
 * one atomic change where the underlying store supports it.
 */
interface CapriAvatarSnapshotStore {
    fun currentSnapshot(): CapriAvatarSnapshot
    fun applySnapshot(snapshot: CapriAvatarSnapshot)
}

/**
 * Applies only an explicitly approved preview and verifies the result.
 * If application fails or produces a different active snapshot, it attempts
 * to restore and verify the exact Before snapshot.
 */
class CapriAvatarPreviewApplyCoordinator {
    fun applyApproved(
        prepared: CapriAvatarPreparedPreview,
        approved: CapriAvatarPreviewSession,
        store: CapriAvatarSnapshotStore
    ): CapriAvatarPreviewSession {
        require(approved.id == prepared.session.id)
        require(approved.before == prepared.session.before)
        require(approved.proposedAfter == prepared.session.proposedAfter)
        check(approved.status == CapriAvatarPreviewStatus.APPROVED) {
            "The preview must be approved before application"
        }

        val applying = approved.beginApply()
        val before = prepared.session.before
        val proposed = prepared.session.proposedAfter

        val currentBeforeApply = runCatching { store.currentSnapshot() }.getOrNull()
        if (currentBeforeApply != before) {
            return applying.markFailed(
                "The active avatar changed after this preview was prepared. Nothing was applied."
            )
        }

        val applyFailure = runCatching { store.applySnapshot(proposed) }.exceptionOrNull()
        val currentAfterApply = runCatching { store.currentSnapshot() }.getOrNull()
        if (applyFailure == null && currentAfterApply == proposed) {
            return applying.markApplied("The active avatar matches the approved proposed snapshot.")
        }

        val failureReason = if (applyFailure != null) {
            "Applying the proposed avatar failed (${applyFailure.javaClass.simpleName})."
        } else {
            "The applied avatar did not match the approved proposed snapshot."
        }
        val rollbackVerified = runCatching {
            store.applySnapshot(before)
            store.currentSnapshot() == before
        }.getOrDefault(false)

        return applying.markFailed(
            if (rollbackVerified) {
                "$failureReason The previous avatar was restored and verified."
            } else {
                "$failureReason Automatic rollback could not be verified; manual recovery is required."
            }
        )
    }
}
