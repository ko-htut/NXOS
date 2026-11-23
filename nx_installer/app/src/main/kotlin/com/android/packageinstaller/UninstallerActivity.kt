package com.android.packageinstaller

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.content.pm.VersionedPackage
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.Process
import android.os.UserHandle
import android.util.Log
import android.window.OnBackInvokedDispatcher

/**
 * ACTION_DELETE / ACTION_UNINSTALL_PACKAGE for `package:<name>`, with the stock
 * component name. Callers need REQUEST_DELETE_PACKAGES (or DELETE_PACKAGES),
 * as Android requires since API 28.
 */
class UninstallerActivity : Activity() {
    private lateinit var sheet: NxSheet
    private var receiver: BroadcastReceiver? = null
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Hidden.hideOverlays(window)
        sheet = NxSheet(this) { cancel() }
        onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) {
            if (sheet.cancellable) cancel()
        }
        start()
    }

    override fun onDestroy() {
        receiver?.let { unregisterReceiver(it) }
        super.onDestroy()
    }

    private fun start() {
        val packageName = intent.data?.schemeSpecificPart
        if (packageName.isNullOrEmpty()) {
            message(getString(R.string.unsupported_request))
            return
        }
        val caller = Caller.of(this)
        if (!callerMayUninstall(caller)) {
            Log.w(TAG, "Uid ${caller.uid} (${caller.packageName}) may not request uninstalls")
            message(getString(R.string.unsupported_request))
            return
        }
        @Suppress("DEPRECATION")
        val user = intent.getParcelableExtra<UserHandle>(Intent.EXTRA_USER)
        if (user != null && user != Process.myUserHandle()) {
            message(getString(R.string.unsupported_request))
            return
        }
        val app = try {
            packageManager.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
        } catch (_: PackageManager.NameNotFoundException) {
            message(getString(R.string.app_not_found))
            return
        }
        val label = app.loadLabel(packageManager)
        val icon = app.loadIcon(packageManager)
        val system = app.flags and ApplicationInfo.FLAG_SYSTEM != 0
        val updated = app.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0
        if (system && !updated) {
            sheet.show(
                icon, label, messageText = getString(R.string.cannot_uninstall_system),
                primaryAction = NxSheet.Action(getString(R.string.done)) { cancel() },
            )
            return
        }
        val allUsers = intent.getBooleanExtra(EXTRA_UNINSTALL_ALL_USERS, false)
        sheet.show(
            icon, label,
            subtitleText = getString(if (updated) R.string.uninstall_updates_question else R.string.uninstall_question),
            messageText = getString(
                when {
                    updated -> R.string.uninstall_updates_detail
                    allUsers -> R.string.uninstall_all_users_detail
                    else -> R.string.uninstall_detail
                },
            ),
            primaryAction = NxSheet.Action(getString(R.string.uninstall)) {
                uninstall(packageName, label, icon, allUsers)
            },
            secondaryAction = NxSheet.Action(getString(R.string.cancel)) { cancel() },
            tone = NxSheet.Tone.DANGER,
        )
    }

    private fun callerMayUninstall(caller: Caller): Boolean {
        if (caller.trustedSystem) return true
        val pkg = caller.packageName ?: return false
        val granted = { permission: String ->
            packageManager.checkPermission(permission, pkg) == PackageManager.PERMISSION_GRANTED
        }
        if (granted(android.Manifest.permission.REQUEST_DELETE_PACKAGES) ||
            granted(android.Manifest.permission.DELETE_PACKAGES)
        ) {
            return true
        }
        // Apps targeting Android 8.1 or older did not need to declare it.
        val target = runCatching { packageManager.getApplicationInfo(pkg, 0).targetSdkVersion }.getOrDefault(0)
        return target in 1..27
    }

    private fun uninstall(packageName: String, label: CharSequence, icon: Drawable, allUsers: Boolean) {
        busy = true
        sheet.cancellable = false
        sheet.show(icon, label, getString(R.string.uninstalling), progressValue = -1)
        val action = "com.android.packageinstaller.NX_UNINSTALL_RESULT.${System.nanoTime()}"
        val result = object : BroadcastReceiver() {
            override fun onReceive(context: Context, data: Intent) = onResult(data, label, icon)
        }
        registerReceiver(result, IntentFilter(action), RECEIVER_NOT_EXPORTED)
        receiver = result
        val sender = PendingIntent.getBroadcast(
            this, 0, Intent(action).setPackage(this.packageName),
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        ).intentSender
        val target = VersionedPackage(packageName, PackageManager.VERSION_CODE_HIGHEST)
        try {
            val installer = packageManager.packageInstaller
            if (allUsers) {
                Hidden.uninstall(installer, target, Hidden.DELETE_ALL_USERS, sender)
            } else {
                installer.uninstall(target, sender)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Uninstall of $packageName failed to start", e)
            finished(false, label, icon, e.message)
        }
    }

    private fun onResult(data: Intent, label: CharSequence, icon: Drawable) {
        when (data.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                (data.getParcelableExtra(Intent.EXTRA_INTENT) as? Intent)?.let { startActivity(it) }
            }
            PackageInstaller.STATUS_SUCCESS -> finished(true, label, icon, null)
            else -> finished(false, label, icon, data.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
        }
    }

    private fun finished(success: Boolean, label: CharSequence, icon: Drawable, detail: String?) {
        busy = false
        sheet.cancellable = true
        setReturnResult(success)
        sheet.show(
            icon, label,
            getString(if (success) R.string.uninstalled else R.string.uninstall_failed),
            messageText = detail,
            primaryAction = NxSheet.Action(getString(R.string.done)) { finish() },
            tone = if (success) NxSheet.Tone.NORMAL else NxSheet.Tone.DANGER,
        )
    }

    private fun setReturnResult(success: Boolean) {
        if (!intent.getBooleanExtra(Intent.EXTRA_RETURN_RESULT, false)) return
        // PackageManager.DELETE_SUCCEEDED / DELETE_FAILED_INTERNAL_ERROR
        setResult(
            if (success) RESULT_OK else RESULT_FIRST_USER,
            Intent().putExtra(InstallStart.EXTRA_INSTALL_RESULT, if (success) 1 else -1),
        )
    }

    private fun message(text: CharSequence) {
        sheet.show(
            null, getString(R.string.app_name), messageText = text,
            primaryAction = NxSheet.Action(getString(R.string.done)) { cancel() },
        )
    }

    private fun cancel() {
        if (busy) return
        setReturnResult(false)
        finish()
    }

    private companion object {
        /** Intent.EXTRA_UNINSTALL_ALL_USERS (system API). */
        const val EXTRA_UNINSTALL_ALL_USERS = "android.intent.extra.UNINSTALL_ALL_USERS"
    }
}
