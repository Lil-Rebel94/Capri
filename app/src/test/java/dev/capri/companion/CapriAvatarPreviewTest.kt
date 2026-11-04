package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriAvatarPreviewTest {
    private val before = CapriAvatarSnapshot("base", "assets-v1", "Current avatar")
    private val after = CapriAvatarSnapshot("maid", "assets-v2", "Proposed maid outfit")
    private val twoDCapabilities = CapriAvatarViewportCapabilities(
        supportsOrbit = false,
        supportsZoom = true,
        supportsPan = true,
        supportsSynchronizedComparison = true
    )

    private fun readySession() = CapriAvatarPreviewSession(
        id = "preview-1",
        before = before,
        proposedAfter = after,
        capabilities = twoDCapabilities
    ).markReady()

    @Test fun previewDoesNotClaimOrbitWithoutRendererSupport() {
        val preview = readySession()
        assertFalse(preview.canOrbit)
        assertTrue(preview.canZoom)
        assertTrue(preview.canPan)
        assertTrue(preview.canSynchronizeComparison)
    }

    @Test fun applyCannotBeginBeforeExplicitApproval() {
        assertThrows(IllegalStateException::class.java) {
            readySession().beginApply()
        }
    }

    @Test fun approvalIsRequiredBeforeApplyAndVerificationBeforeApplied() {
        val applying = readySession().approve().beginApply()
        assertEquals(CapriAvatarPreviewStatus.APPLYING, applying.status)
        assertThrows(IllegalArgumentException::class.java) {
            applying.markApplied(" ")
        }
        assertEquals(
            CapriAvatarPreviewStatus.APPLIED,
            applying.markApplied("Active avatar matches approved revision").status
        )
    }

    @Test fun rejectionLeavesProposalUnapplied() {
        val rejected = readySession().reject("Not the look I wanted")
        assertEquals(CapriAvatarPreviewStatus.REJECTED, rejected.status)
        assertThrows(IllegalStateException::class.java) {
            rejected.beginApply()
        }
    }

    @Test fun failedApplyRetainsBeforeSnapshotForRollback() {
        val applying = readySession().approve().beginApply()
        val failed = applying.markFailed("Renderer verification failed")
        assertEquals(before, failed.before)
        assertEquals(after, failed.proposedAfter)
        assertEquals(CapriAvatarPreviewStatus.FAILED, failed.status)
    }
}
