package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriAvatarPreviewFactoryTest {
    private val before = CapriAvatarSnapshot("base", "rev-1", "Current")
    private val after = CapriAvatarSnapshot("custom", "rev-2", "Proposed")
    private val capabilities = CapriAvatarViewportCapabilities(true, true, true, true)

    @Test fun preparesDistinctArtifactsForExactSnapshots() {
        val renderer = object : CapriAvatarSnapshotRenderer {
            override fun renderSnapshot(snapshot: CapriAvatarSnapshot) =
                CapriAvatarPreviewArtifact("render-${snapshot.configurationId}", snapshot, capabilities)
        }
        val prepared = CapriAvatarPreviewFactory().prepare("p1", before, after, renderer)
        assertEquals(CapriAvatarPreviewStatus.READY, prepared.session.status)
        assertEquals(before, prepared.beforeArtifact.snapshot)
        assertEquals(after, prepared.proposedAfterArtifact.snapshot)
        assertNotEquals(prepared.beforeArtifact.artifactId, prepared.proposedAfterArtifact.artifactId)
        assertTrue(prepared.session.canOrbit)
    }

    @Test fun previewCapabilitiesAreIntersectionOfBothRenders() {
        val renderer = object : CapriAvatarSnapshotRenderer {
            override fun renderSnapshot(snapshot: CapriAvatarSnapshot): CapriAvatarPreviewArtifact {
                val caps = if (snapshot == before) capabilities else capabilities.copy(supportsOrbit = false)
                return CapriAvatarPreviewArtifact(snapshot.configurationId, snapshot, caps)
            }
        }
        val prepared = CapriAvatarPreviewFactory().prepare("p2", before, after, renderer)
        assertFalse(prepared.session.canOrbit)
        assertTrue(prepared.session.canZoom)
    }

    @Test fun wrongSnapshotFromRendererFailsClosed() {
        val renderer = object : CapriAvatarSnapshotRenderer {
            override fun renderSnapshot(snapshot: CapriAvatarSnapshot) =
                CapriAvatarPreviewArtifact("wrong", before, capabilities)
        }
        assertThrows(IllegalArgumentException::class.java) {
            CapriAvatarPreviewFactory().prepare("p3", before, after, renderer)
        }
    }

    @Test fun sameArtifactCannotRepresentBeforeAndAfter() {
        val renderer = object : CapriAvatarSnapshotRenderer {
            override fun renderSnapshot(snapshot: CapriAvatarSnapshot) =
                CapriAvatarPreviewArtifact("same", snapshot, capabilities)
        }
        assertThrows(IllegalArgumentException::class.java) {
            CapriAvatarPreviewFactory().prepare("p4", before, after, renderer)
        }
    }
}
