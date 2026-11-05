package dev.capri.companion

import android.app.Activity
import android.os.Build
import android.view.Display
import android.view.WindowManager

/**
 * Display policy for Capri's vector HUD.
 *
 * The 2160x3840 design space is a resolution-independent vector coordinate
 * system. Android rasterizes it at the active display's native resolution;
 * this does not allocate a giant 4K bitmap.
 *
 * Refresh is never overclocked. We request a 120Hz mode only when the active
 * display explicitly advertises a 120Hz mode at its current pixel dimensions.
 * Otherwise the system-selected mode is left alone (60Hz on Raven's S10 5G).
 */
data class CapriDisplayMode(val width: Int, val height: Int, val refreshHz: Float, val modeId: Int)

data class CapriDisplayProfile(
    val designWidth: Int = DESIGN_WIDTH,
    val designHeight: Int = DESIGN_HEIGHT,
    val physicalWidth: Int,
    val physicalHeight: Int,
    val currentRefreshHz: Float,
    val requestedRefreshHz: Int?
) {
    val summary: String
        get() = "2160p vector canvas • ${physicalWidth}×${physicalHeight} • " +
            "${currentRefreshHz.toInt()}Hz" +
            (requestedRefreshHz?.let { " • $it Hz requested" } ?: " • native refresh")

    companion object {
        const val DESIGN_WIDTH = 2160
        const val DESIGN_HEIGHT = 3840

        internal fun choose120Mode(
            currentWidth: Int,
            currentHeight: Int,
            modes: List<CapriDisplayMode>
        ): CapriDisplayMode? = modes
            .filter { it.width == currentWidth && it.height == currentHeight }
            .filter { it.refreshHz >= 119f }
            .maxByOrNull { it.refreshHz }

        fun apply(activity: Activity): CapriDisplayProfile {
            val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                activity.display
            } else {
                @Suppress("DEPRECATION")
                activity.windowManager.defaultDisplay
            }

            val current = display?.mode
            val width = current?.physicalWidth ?: activity.resources.displayMetrics.widthPixels
            val height = current?.physicalHeight ?: activity.resources.displayMetrics.heightPixels
            var requested: Int? = null

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && display != null) {
                val supported120 = choose120Mode(
                    width,
                    height,
                    display.supportedModes.map {
                        CapriDisplayMode(it.physicalWidth, it.physicalHeight, it.refreshRate, it.modeId)
                    }
                )

                if (supported120 != null) {
                    val attributes = activity.window.attributes
                    attributes.preferredDisplayModeId = supported120.modeId
                    activity.window.attributes = attributes
                    requested = 120
                }
            }

            val refreshed = current?.refreshRate ?: 60f
            return CapriDisplayProfile(
                physicalWidth = width,
                physicalHeight = height,
                currentRefreshHz = refreshed,
                requestedRefreshHz = requested
            )
        }
    }
}
