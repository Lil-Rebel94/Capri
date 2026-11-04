package dev.capri.companion

import android.app.ActivityManager
import android.content.Context

/**
 * Reads current OS memory telemetry for the model admission policy.
 *
 * RAM Plus/storage-backed expansion is not a stable public Android API. The
 * optional value is informational only and never affects the admission budget.
 */
object CapriAndroidMemorySnapshot {
    fun read(
        context: Context,
        configuredStorageExpansionMb: Int = 0
    ): CapriMemorySnapshot {
        require(configuredStorageExpansionMb >= 0)
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        manager.getMemoryInfo(info)
        return CapriMemorySnapshot(
            totalPhysicalBytes = info.totalMem,
            availablePhysicalBytes = info.availMem,
            appMemoryClassMb = manager.memoryClass,
            lowMemory = info.lowMemory,
            storageBackedExpansionMb = configuredStorageExpansionMb
        )
    }
}
