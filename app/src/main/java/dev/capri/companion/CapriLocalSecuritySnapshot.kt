package dev.capri.companion

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build

/**
 * Read-only snapshot of Capri's own Android package configuration.
 *
 * This deliberately does not claim to inspect other apps, system processes, hidden
 * services, kernel state, or the wider device for covert access. Android sandboxing
 * prevents an ordinary app from reliably observing those areas.
 */
data class CapriPermissionSnapshot(
    val name: String,
    val declaredByApp: Boolean,
    val grantedToApp: Boolean
)

data class CapriLocalSecuritySnapshot(
    val packageName: String,
    val appVersionName: String,
    val appVersionCode: Long,
    val androidRelease: String,
    val androidApiLevel: Int,
    val appDebuggable: Boolean,
    val appBackupAllowed: Boolean,
    val permissions: List<CapriPermissionSnapshot>,
    val limitations: List<String>
) {
    fun toReport(): String = buildString {
        appendLine("CAPRI LOCAL SECURITY SNAPSHOT")
        appendLine("Package: $packageName")
        appendLine("Version: $appVersionName ($appVersionCode)")
        appendLine("Android: $androidRelease (API $androidApiLevel)")
        appendLine("Debuggable build: $appDebuggable")
        appendLine("App backup enabled: $appBackupAllowed")
        appendLine()
        appendLine("Permissions requested by Capri:")
        if (permissions.isEmpty()) appendLine("  None declared")
        permissions.forEach {
            appendLine("  - ${it.name}: declared=${it.declaredByApp}, granted=${it.grantedToApp}")
        }
        appendLine()
        appendLine("Visibility limits:")
        limitations.forEach { appendLine("  - $it") }
    }
}

object CapriLocalSecuritySnapshotCollector {
    fun collect(context: Context): CapriLocalSecuritySnapshot {
        val appContext = context.applicationContext
        val packageName = appContext.packageName
        val packageInfo = getPackageInfo(appContext, packageName)
        val appInfo = packageInfo.applicationInfo
            ?: throw IllegalStateException("Android did not return Capri's application metadata.")

        val requested = packageInfo.requestedPermissions.orEmpty().toSet()
        val permissions = requested.sorted().map { permission ->
            CapriPermissionSnapshot(
                name = permission,
                declaredByApp = true,
                grantedToApp = appContext.checkSelfPermission(permission) ==
                    PackageManager.PERMISSION_GRANTED
            )
        }

        val appFlags = appInfo.flags
        return CapriLocalSecuritySnapshot(
            packageName = packageName,
            appVersionName = packageInfo.versionName ?: "unknown",
            appVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                packageInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                packageInfo.versionCode.toLong()
            },
            androidRelease = Build.VERSION.RELEASE ?: "unknown",
            androidApiLevel = Build.VERSION.SDK_INT,
            appDebuggable = appFlags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0,
            appBackupAllowed = appFlags and android.content.pm.ApplicationInfo.FLAG_ALLOW_BACKUP != 0,
            permissions = permissions,
            limitations = listOf(
                "This report covers Capri's installed package configuration only.",
                "It cannot establish that the phone is free of malware or covert access.",
                "It does not inventory other apps, privileged system components, network traffic, or kernel state.",
                "Permission grant status can change after this snapshot is collected."
            )
        )
    }

    @Suppress("DEPRECATION")
    private fun getPackageInfo(context: Context, packageName: String): PackageInfo {
        val manager = context.packageManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager.getPackageInfo(
                packageName,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong())
            )
        } else {
            manager.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS)
        }
    }
}
