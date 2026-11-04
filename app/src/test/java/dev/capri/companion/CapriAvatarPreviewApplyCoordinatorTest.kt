package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriAvatarPreviewApplyCoordinatorTest {
    private val before = CapriAvatarSnapshot("normal-v1", "assets-1", "Current appearance")
    private val proposed = CapriAvatarSnapshot("maid-v2", "assets-2", "Maid appearance")
    private val capabilities = CapriAvatarViewportCapabilities(false, true, true, true)

    private fun prepared(): CapriAvatarPreparedPreview {
        val session = CapriAvatarPreviewSession("preview-1", before, proposed, capabilities).markReady()
        return CapriAvatarPreparedPreview(
            session,
            CapriAvatarPreviewArtifact("before-image", before, capabilities),
            CapriAvatarPreviewArtifact("after-image", proposed, capabilities)
        )
    }

    private class FakeStore(
        var active: CapriAvatarSnapshot,
        private val applyBehavior: (FakeStore, CapriAvatarSnapshot) -> Unit = { store, snapshot ->
            store.active = snapshot
        }
    ) : CapriAvatarSnapshotStore {
        var applyCount = 0
        override fun currentSnapshot() = active
        override fun applySnapshot(snapshot: CapriAvatarSnapshot) {
            applyCount++
            applyBehavior(this, snapshot)
        }
    }

    @Test
    fun appliesOnlyApprovedProposalAndVerifiesExactSnapshot() {
        val prepared = prepared()
        val store = FakeStore(before)

        val result = CapriAvatarPreviewApplyCoordinator().applyApproved(
            prepared, prepared.session.approve(), store
        )

        assertEquals(CapriAvatarPreviewStatus.APPLIED, result.status)
        assertEquals(proposed, store.active)
        assertTrue(result.outcomeNote!!.contains("matches the approved"))
    }

    @Test
    fun refusesToApplyIfActiveAvatarChangedAfterPreview() {
        val prepared = prepared()
        val changed = CapriAvatarSnapshot("other", "assets-3", "Different active avatar")
        val store = FakeStore(changed)

        val result = CapriAvatarPreviewApplyCoordinator().applyApproved(
            prepared, prepared.session.approve(), store
        )

        assertEquals(CapriAvatarPreviewStatus.FAILED, result.status)
        assertEquals(0, store.applyCount)
        assertEquals(changed, store.active)
    }

    @Test
    fun restoresAndVerifiesBeforeSnapshotWhenApplyProducesWrongResult() {
        val prepared = prepared()
        val store = FakeStore(before) { target, snapshot ->
            target.active = if (snapshot == proposed) {
                CapriAvatarSnapshot("unexpected", "assets-x", "Unexpected renderer result")
            } else snapshot
        }

        val result = CapriAvatarPreviewApplyCoordinator().applyApproved(
            prepared, prepared.session.approve(), store
        )

        assertEquals(CapriAvatarPreviewStatus.FAILED, result.status)
        assertEquals(before, store.active)
        assertTrue(result.outcomeNote!!.contains("restored and verified"))
    }

    @Test
    fun reportsWhenRollbackCannotBeVerified() {
        val prepared = prepared()
        val stuck = CapriAvatarSnapshot("stuck", "assets-x", "Unrecoverable state")
        val store = FakeStore(before) { target, _ -> target.active = stuck }

        val result = CapriAvatarPreviewApplyCoordinator().applyApproved(
            prepared, prepared.session.approve(), store
        )

        assertEquals(CapriAvatarPreviewStatus.FAILED, result.status)
        assertTrue(result.outcomeNote!!.contains("manual recovery is required"))
    }

    @Test
    fun refusesUnapprovedPreview() {
        val prepared = prepared()
        val store = FakeStore(before)
        var rejected = false

        try {
            CapriAvatarPreviewApplyCoordinator().applyApproved(prepared, prepared.session, store)
        } catch (_: IllegalStateException) {
            rejected = true
        }

        assertTrue(rejected)
        assertEquals(0, store.applyCount)
    }
}
