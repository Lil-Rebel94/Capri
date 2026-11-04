package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriAvatarViewportTest {
    private val full = CapriAvatarViewportCapabilities(true, true, true, true)
    private val flat = CapriAvatarViewportCapabilities(false, true, true, true)

    @Test fun orbitWrapsYawAndClampsPitch() {
        val viewport = CapriAvatarViewportController(full)
        val result = viewport.orbit(725f, 100f)
        assertEquals(5f, result.yawDegrees, 0.001f)
        assertEquals(85f, result.pitchDegrees, 0.001f)
    }

    @Test fun orbitIsRejectedForFlatTwoDRenderer() {
        val viewport = CapriAvatarViewportController(flat)
        assertThrows(IllegalStateException::class.java) { viewport.orbit(20f, 0f) }
    }

    @Test fun zoomAndPanStayWithinSafeBounds() {
        val viewport = CapriAvatarViewportController(full)
        assertEquals(4f, viewport.zoomBy(100f).zoom, 0.001f)
        val panned = viewport.panBy(5f, -5f)
        assertEquals(1f, panned.panX, 0.001f)
        assertEquals(-1f, panned.panY, 0.001f)
        assertEquals(0.5f, viewport.zoomBy(0.001f).zoom, 0.001f)
    }

    @Test fun synchronizedComparisonCopiesCameraState() {
        val viewport = CapriAvatarViewportController(full)
        viewport.orbit(35f, -12f)
        viewport.zoomBy(1.5f)
        viewport.panBy(0.2f, -0.1f)
        val comparison = CapriAvatarComparisonViewport(full)
        assertEquals(viewport.state, comparison.updateFrom(viewport))
    }

    @Test fun resetReturnsToDefaultView() {
        val viewport = CapriAvatarViewportController(full)
        viewport.orbit(90f, 20f)
        viewport.zoomBy(2f)
        viewport.panBy(0.4f, 0.4f)
        assertEquals(CapriAvatarViewportState(), viewport.reset())
    }

    @Test fun comparisonCannotClaimUnsupportedSynchronization() {
        val comparison = CapriAvatarComparisonViewport(flat.copy(supportsSynchronizedComparison = false))
        assertThrows(IllegalStateException::class.java) {
            comparison.updateFrom(CapriAvatarViewportController(flat))
        }
    }
}
