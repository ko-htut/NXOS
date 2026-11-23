package com.android.packageinstaller

import android.app.Activity
import android.app.AppOpsManager
import android.content.Context
import android.content.IntentSender
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.content.pm.VersionedPackage
import android.os.Process
import android.os.UserManager
import android.util.Log
import android.view.Window

internal const val TAG = "NXInstaller"

/**
 * System APIs NX Installer needs that the public SDK hides. Platform-signed
 * system apps such as this one may call them; each use is isolated here.
 */
internal object Hidden {
    /** Window.SYSTEM_FLAG_HIDE_NON_SYSTEM_OVERLAY_WINDOWS */
    private const val HIDE_NON_SYSTEM_OVERLAYS = 0x00080000

    /** PackageManager.DELETE_ALL_USERS */
    const val DELETE_ALL_USERS = 0x00000002

    fun hideOverlays(window: Window) {
        try {
            Window::class.java.getMethod("addSystemFlags", Int::class.javaPrimitiveType)
                .invoke(window, HIDE_NON_SYSTEM_OVERLAYS)
        } catch (e: ReflectiveOperationException) {
            Log.w(TAG, "Cannot hide overlay windows", e)
        }
    }

    /** Answers a session that is waiting for the user (CONFIRM_INSTALL / PRE_APPROVAL). */
    fun setPermissionsResult(installer: PackageInstaller, sessionId: Int, accepted: Boolean) {
        PackageInstaller::class.java
            .getMethod("setPermissionsResult", Int::class.javaPrimitiveType, Boolean::class.javaPrimitiveType)
            .invoke(installer, sessionId, accepted)
    }

    fun uninstall(installer: PackageInstaller, pkg: VersionedPackage, flags: Int, sender: IntentSender) {
        PackageInstaller::class.java
            .getMethod("uninstall", VersionedPackage::class.java, Int::class.javaPrimitiveType, IntentSender::class.java)
            .invoke(installer, pkg, flags, sender)
    }

    fun installerUid(info: PackageInstaller.SessionInfo): Int? = try {
        PackageInstaller.SessionInfo::class.java.getMethod("getInstallerUid").invoke(info) as Int
    } catch (_: ReflectiveOperationException) {
        null
    }

    fun resolvedBaseApkPath(info: PackageInstaller.SessionInfo): String? = try {
        PackageInstaller.SessionInfo::class.java.getMethod("getResolvedBaseApkPath").invoke(info) as String?
    } catch (_: ReflectiveOperationException) {
        null
    }
}

/** The app that started an activity, as Android reports it to the installer. */
internal data class Caller(val uid: Int, val packageName: String?) {
    val trustedSystem: Boolean
        get() = uid == Process.ROOT_UID || uid == Process.SYSTEM_UID || uid == Process.SHELL_UID

    companion object {
        fun of(activity: Activity): Caller {
            // The platform shares the real caller with the system installer.
            val uid = activity.launchedFromUid
            val launched = activity.launchedFromPackage
            val shared = activity.packageManager.getPackagesForUid(uid)?.toList()
            val pkg = launched ?: shared?.firstOrNull()
            Log.i(TAG, "caller uid=$uid launchedFrom=$launched uidPackages=$shared referrer=${activity.referrer}")
            return Caller(uid, pkg)
        }
    }
}

internal fun Context.labelOf(packageName: String?): CharSequence {
    if (packageName == null) return getString(R.string.app_name)
    return try {
        packageManager.getApplicationInfo(packageName, 0).loadLabel(packageManager)
    } catch (_: PackageManager.NameNotFoundException) {
        packageName
    }
}

internal fun Context.installedInfo(packageName: String): PackageInfo? = try {
    packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(PackageManager.MATCH_UNINSTALLED_PACKAGES.toLong()))
} catch (_: PackageManager.NameNotFoundException) {
    null
}

/** Result of the unknown-sources check, mirroring the stock PackageInstaller. */
internal sealed interface SourceGate {
    data object Allowed : SourceGate
    data class NeedsSettings(val packageName: String, val label: CharSequence) : SourceGate
    data class Refused(val message: CharSequence) : SourceGate
}

/** Uid of the system Downloads provider, which stock Android exempts from the declaration check. */
internal fun Context.downloadsProviderUid(): Int =
    packageManager.resolveContentProvider("downloads", PackageManager.ComponentInfoFlags.of(0))
        ?.applicationInfo?.uid ?: -1

internal fun Context.isPrivileged(packageName: String?): Boolean {
    if (packageName == null) return false
    return try {
        val flags = packageManager.getApplicationInfo(packageName, 0).flags
        flags and ApplicationInfo.FLAG_SYSTEM != 0 &&
            packageManager.checkPermission(android.Manifest.permission.INSTALL_PACKAGES, packageName) ==
            PackageManager.PERMISSION_GRANTED
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }
}

/**
 * Like the stock installer: the declared-permission check is skipped for the
 * system Downloads provider ([fromDownloads]); the "Install unknown apps"
 * app-op still applies to whoever is named as the source.
 */
internal fun Context.checkInstallSource(uid: Int, packageName: String?, fromDownloads: Boolean = false): SourceGate {
    if (uid == Process.ROOT_UID || uid == Process.SYSTEM_UID || uid == Process.SHELL_UID) {
        return SourceGate.Allowed
    }
    val pkg = packageName ?: packageManager.getPackagesForUid(uid)?.firstOrNull()
        ?: return SourceGate.Refused(getString(R.string.unknown_caller))
    val label = labelOf(pkg)
    // Privileged installers (app stores built into the system) are trusted.
    if (packageManager.checkPermission(android.Manifest.permission.INSTALL_PACKAGES, pkg) ==
        PackageManager.PERMISSION_GRANTED
    ) {
        return SourceGate.Allowed
    }
    val users = getSystemService(UserManager::class.java)
    if (users.hasUserRestriction(UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES) ||
        users.hasUserRestriction(UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY)
    ) {
        return SourceGate.Refused(getString(R.string.installs_blocked))
    }
    val info: ApplicationInfo
    val requested: Boolean
    try {
        info = packageManager.getApplicationInfo(pkg, 0)
        requested = packageManager
            .getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
            .requestedPermissions
            ?.contains(android.Manifest.permission.REQUEST_INSTALL_PACKAGES) == true
    } catch (_: PackageManager.NameNotFoundException) {
        return SourceGate.Refused(getString(R.string.unknown_caller))
    }
    if (!fromDownloads && info.targetSdkVersion >= 26 && !requested) {
        return SourceGate.Refused(getString(R.string.caller_missing_permission, label))
    }
    val mode = getSystemService(AppOpsManager::class.java)
        .unsafeCheckOpNoThrow("android:request_install_packages" /* OPSTR_REQUEST_INSTALL_PACKAGES */, uid, pkg)
    return if (mode == AppOpsManager.MODE_ALLOWED) SourceGate.Allowed else SourceGate.NeedsSettings(pkg, label)
}
