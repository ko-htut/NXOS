package com.android.packageinstaller

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.window.OnBackInvokedDispatcher
import java.io.File

/**
 * Entry point for every install request, with the stock component name:
 *  - ACTION_VIEW / ACTION_INSTALL_PACKAGE for an APK content:// URI
 *    (Files, browsers, chat apps): stage, confirm, install with a session.
 *  - ACTION_CONFIRM_INSTALL / ACTION_CONFIRM_PRE_APPROVAL: another app's session
 *    is waiting for the user; NX Installer only answers yes or no.
 */
class InstallStart : Activity() {
    private lateinit var sheet: NxSheet
    private val installer by lazy { packageManager.packageInstaller }
    private var staged: File? = null
    private var waitingSession = -1
    private var answered = false
    private var pendingGate: (() -> Unit)? = null
    private var resultReceiver: BroadcastReceiver? = null
    private var busy = false
    private var visible = false

    override fun onStart() {
        super.onStart()
        visible = true
    }

    override fun onStop() {
        visible = false
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Hidden.hideOverlays(window)
        sheet = NxSheet(this) { cancel() }
        onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) {
            if (sheet.cancellable) cancel()
        }
        when (intent.action) {
            CONFIRM_INSTALL, CONFIRM_PRE_APPROVAL -> confirmSession()
            CONFIRM_DEVELOPER_VERIFICATION -> message(getString(R.string.developer_verification_unsupported))
            Intent.ACTION_VIEW, Intent.ACTION_INSTALL_PACKAGE -> startFromUri()
            else -> message(getString(R.string.unsupported_request))
        }
    }

    override fun onResume() {
        super.onResume()
        // Coming back from "Install unknown apps" settings: check again.
        pendingGate?.let { pendingGate = null; it() }
    }

    override fun onDestroy() {
        resultReceiver?.let { unregisterReceiver(it) }
        staged?.delete()
        super.onDestroy()
    }

    // ---- Session confirmation --------------------------------------------------------------

    private fun confirmSession() {
        val id = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        val info = installer.getSessionInfo(id)
        if (info == null) {
            message(getString(R.string.session_gone))
            return
        }
        waitingSession = id
        val uid = Hidden.installerUid(info) ?: info.installerPackageName?.let {
            runCatching { packageManager.getPackageUid(it, PackageManager.PackageInfoFlags.of(0)) }.getOrNull()
        } ?: -1
        gate(uid, info.installerPackageName) {
            val pkg = info.appPackageName
            var label: CharSequence? = info.appLabel
            var icon: Drawable? = info.appIcon?.let { android.graphics.drawable.BitmapDrawable(resources, it) }
            var version: String? = null
            Hidden.resolvedBaseApkPath(info)?.let { path ->
                packageManager.getPackageArchiveInfo(path, PackageManager.PackageInfoFlags.of(0))?.let { archive ->
                    archive.applicationInfo?.let { app ->
                        app.sourceDir = path
                        app.publicSourceDir = path
                        if (label == null) label = app.loadLabel(packageManager)
                        if (icon == null) icon = app.loadIcon(packageManager)
                    }
                    version = archive.versionName
                }
            }
            val installed = pkg?.let { installedInfo(it) }
            confirm(
                icon = icon ?: pkg?.let { runCatching { packageManager.getApplicationIcon(it) }.getOrNull() },
                label = label ?: pkg ?: getString(R.string.app_name),
                installedVersion = installed?.versionName,
                newVersion = version,
                source = info.installerPackageName,
                onInstall = {
                    answer(true)
                    finish()
                },
            )
        }
    }

    private fun answer(accepted: Boolean) {
        if (waitingSession < 0 || answered) return
        answered = true
        try {
            Hidden.setPermissionsResult(installer, waitingSession, accepted)
        } catch (e: Exception) {
            Log.e(TAG, "Cannot answer session $waitingSession", e)
        }
    }

    // ---- APK from a content URI --------------------------------------------------------

    private fun startFromUri() {
        val uri = intent.data
        if (uri == null || uri.scheme != "content") {
            message(getString(R.string.unsupported_request))
            return
        }
        val launcher = Caller.of(this)
        // Trust EXTRA_ORIGINATING_UID only from the Downloads provider or a privileged app.
        val fromDownloads = launcher.uid == downloadsProviderUid()
        val extraUid = intent.getIntExtra(EXTRA_ORIGINATING_UID, -1)
        val caller = if (extraUid >= 0 && (fromDownloads || isPrivileged(launcher.packageName))) {
            Caller(extraUid, packageManager.getPackagesForUid(extraUid)?.firstOrNull())
        } else {
            launcher
        }
        gate(caller.uid, caller.packageName, fromDownloads && caller.uid == launcher.uid) { stage(uri, caller) }
    }

    private fun stage(uri: Uri, caller: Caller) {
        busy = true
        sheet.cancellable = false
        sheet.show(null, getString(R.string.reading), progressValue = -1)
        Thread {
            val result = runCatching {
                val file = File.createTempFile("staged", ".apk", cacheDir)
                staged = file
                contentResolver.openInputStream(uri)!!.use { input ->
                    file.outputStream().use { input.copyTo(it, 1 shl 16) }
                }
                file
            }
            runOnUiThread {
                busy = false
                sheet.cancellable = true
                result.onSuccess { review(it, uri, caller) }
                    .onFailure {
                        Log.w(TAG, "Cannot read $uri", it)
                        message(getString(R.string.not_an_app))
                    }
            }
        }.start()
    }

    private fun review(file: File, uri: Uri, caller: Caller) {
        val archive = packageManager.getPackageArchiveInfo(file.path, PackageManager.PackageInfoFlags.of(0))
        val app = archive?.applicationInfo
        if (archive == null || app == null) {
            message(getString(R.string.not_an_app))
            return
        }
        app.sourceDir = file.path
        app.publicSourceDir = file.path
        val installed = installedInfo(archive.packageName)
        confirm(
            icon = app.loadIcon(packageManager),
            label = app.loadLabel(packageManager),
            installedVersion = installed?.versionName,
            newVersion = archive.versionName,
            source = caller.packageName?.takeUnless { caller.trustedSystem },
            onInstall = { install(file, archive.packageName, app.loadLabel(packageManager), app.loadIcon(packageManager), uri, caller) },
        )
    }

    private fun install(
        file: File,
        packageName: String,
        label: CharSequence,
        icon: Drawable,
        uri: Uri,
        caller: Caller,
    ) {
        busy = true
        sheet.cancellable = false
        sheet.show(icon, label, getString(R.string.installing), progressValue = 0)
        val action = "com.android.packageinstaller.NX_INSTALL_RESULT.${System.nanoTime()}"
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, result: Intent) {
                onInstallResult(result, packageName, label, icon)
            }
        }
        registerReceiver(receiver, IntentFilter(action), RECEIVER_NOT_EXPORTED)
        resultReceiver = receiver
        Thread {
            val outcome = runCatching {
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                    setAppPackageName(packageName)
                    setSize(file.length())
                    setOriginatingUri(uri)
                    if (caller.uid >= 0) setOriginatingUid(caller.uid)
                    setInstallReason(PackageManager.INSTALL_REASON_USER)
                    setPackageSource(PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE)
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
                val id = installer.createSession(params)
                installer.openSession(id).use { session ->
                    session.openWrite("base.apk", 0, file.length()).use { out ->
                        file.inputStream().use { input ->
                            val buffer = ByteArray(1 shl 16)
                            var written = 0L
                            var last = -1
                            while (true) {
                                val read = input.read(buffer)
                                if (read < 0) break
                                out.write(buffer, 0, read)
                                written += read
                                val percent = (written * 90 / file.length().coerceAtLeast(1)).toInt()
                                if (percent != last) {
                                    last = percent
                                    runOnUiThread { sheet.setProgress(percent) }
                                }
                            }
                        }
                        session.fsync(out)
                    }
                    val sender = PendingIntent.getBroadcast(
                        this, id, Intent(action).setPackage(this.packageName),
                        PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    ).intentSender
                    session.commit(sender)
                }
            }
            runOnUiThread {
                outcome.onSuccess { sheet.setProgress(-1) }
                    .onFailure {
                        Log.e(TAG, "Install of $packageName failed to start", it)
                        failed(icon, label, it.message)
                    }
            }
        }.start()
    }

    private fun onInstallResult(result: Intent, packageName: String, label: CharSequence, icon: Drawable) {
        when (val status = result.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                (result.getParcelableExtra(Intent.EXTRA_INTENT) as? Intent)?.let { startActivity(it) }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                busy = false
                sheet.cancellable = true
                staged?.delete()
                setReturnResult(true)
                val launch = packageManager.getLaunchIntentForPackage(packageName)
                // Like the stock installer: if the user left while installing, say so.
                if (!visible) notifyInstalled(packageName, label, launch)
                sheet.show(
                    icon, label, getString(R.string.installed),
                    primaryAction = launch?.let {
                        NxSheet.Action(getString(R.string.open)) {
                            startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            finish()
                        }
                    },
                    secondaryAction = NxSheet.Action(getString(R.string.done)) { finish() },
                )
            }
            else -> {
                Log.w(TAG, "Install of $packageName ended with $status")
                failed(icon, label, result.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
            }
        }
    }

    private fun notifyInstalled(packageName: String, label: CharSequence, launch: Intent?) {
        try {
            val manager = getSystemService(android.app.NotificationManager::class.java)
            manager.createNotificationChannel(
                android.app.NotificationChannel(
                    CHANNEL_INSTALLS, getString(R.string.channel_installs),
                    android.app.NotificationManager.IMPORTANCE_DEFAULT,
                ),
            )
            val builder = android.app.Notification.Builder(this, CHANNEL_INSTALLS)
                .setSmallIcon(R.drawable.nx_mascot)
                .setColor(getColor(R.color.nx_mint))
                .setContentTitle(getString(R.string.notification_installed, label))
                .setAutoCancel(true)
            if (launch != null) {
                builder.setContentText(getString(R.string.notification_tap_to_open))
                builder.setContentIntent(
                    PendingIntent.getActivity(
                        this, packageName.hashCode(), launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        PendingIntent.FLAG_IMMUTABLE,
                    ),
                )
            }
            manager.notify(packageName, NOTIFICATION_INSTALLED, builder.build())
        } catch (e: Exception) {
            Log.w(TAG, "Cannot post the installed notification", e)
        }
    }

    private fun failed(icon: Drawable?, label: CharSequence, detail: String?) {
        busy = false
        sheet.cancellable = true
        setReturnResult(false)
        sheet.show(
            icon, label, getString(R.string.install_failed),
            messageText = detail?.let(::readable),
            primaryAction = NxSheet.Action(getString(R.string.done)) { finish() },
            tone = NxSheet.Tone.DANGER,
        )
    }

    /** Turns PackageManager failure codes into a sentence a person can act on. */
    private fun readable(detail: String): String = when {
        "UPDATE_INCOMPATIBLE" in detail || "signatures do not match" in detail ->
            "An app with the same name is already installed but was signed by someone else. Uninstall it first."
        "VERSION_DOWNGRADE" in detail -> "A newer version of this app is already installed."
        "INSUFFICIENT_STORAGE" in detail -> "There isn't enough storage space."
        "OLDER_SDK" in detail -> "This app needs a newer version of Android."
        "NO_MATCHING_ABIS" in detail -> "This app wasn't built for this phone's processor."
        else -> detail
    }

    private fun setReturnResult(success: Boolean) {
        if (!intent.getBooleanExtra(Intent.EXTRA_RETURN_RESULT, false)) return
        // PackageManager.INSTALL_SUCCEEDED / INSTALL_FAILED_INTERNAL_ERROR
        setResult(
            if (success) RESULT_OK else RESULT_FIRST_USER,
            Intent().putExtra(EXTRA_INSTALL_RESULT, if (success) 1 else -110),
        )
    }

    // ---- Shared screens --------------------------------------------------------------

    /** Runs [next] once the requesting app may install, or explains why it may not. */
    private fun gate(uid: Int, packageName: String?, fromDownloads: Boolean = false, next: () -> Unit) {
        when (val gate = checkInstallSource(uid, packageName, fromDownloads)) {
            SourceGate.Allowed -> next()
            is SourceGate.Refused -> message(gate.message)
            is SourceGate.NeedsSettings -> sheet.show(
                runCatching { packageManager.getApplicationIcon(gate.packageName) }.getOrNull(),
                getString(R.string.unknown_sources_title, gate.label),
                messageText = getString(R.string.unknown_sources_detail, gate.label),
                primaryAction = NxSheet.Action(getString(R.string.settings)) {
                    pendingGate = { gate(uid, packageName, fromDownloads, next) }
                    startActivity(
                        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${gate.packageName}")),
                    )
                },
                secondaryAction = NxSheet.Action(getString(R.string.cancel)) { cancel() },
            )
        }
    }

    private fun confirm(
        icon: Drawable?,
        label: CharSequence,
        installedVersion: String?,
        newVersion: String?,
        source: String?,
        onInstall: () -> Unit,
    ) {
        val update = installedVersion != null
        val detail = when {
            update -> getString(R.string.update_detail, installedVersion, newVersion ?: "?")
            newVersion != null -> getString(R.string.new_detail, newVersion)
            else -> null
        }
        sheet.show(
            icon, label,
            subtitleText = getString(if (update) R.string.update_question else R.string.install_question),
            messageText = listOfNotNull(detail, source?.let { getString(R.string.from_source, labelOf(it)) })
                .joinToString("\n"),
            primaryAction = NxSheet.Action(getString(if (update) R.string.update else R.string.install), onInstall),
            secondaryAction = NxSheet.Action(getString(R.string.cancel)) { cancel() },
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
        answer(false)
        setReturnResult(false)
        finish()
    }

    companion object {
        /** PackageInstaller.ACTION_CONFIRM_INSTALL (system API). */
        private const val CONFIRM_INSTALL = "android.content.pm.action.CONFIRM_INSTALL"

        /** PackageInstaller.ACTION_CONFIRM_PRE_APPROVAL (system API). */
        private const val CONFIRM_PRE_APPROVAL = "android.content.pm.action.CONFIRM_PRE_APPROVAL"

        /** PackageInstaller.ACTION_CONFIRM_DEVELOPER_VERIFICATION (Android 17). */
        private const val CONFIRM_DEVELOPER_VERIFICATION =
            "android.content.pm.action.CONFIRM_DEVELOPER_VERIFICATION"

        private const val CHANNEL_INSTALLS = "installs"
        private const val NOTIFICATION_INSTALLED = 1

        /** Intent.EXTRA_ORIGINATING_UID (system API) */
        private const val EXTRA_ORIGINATING_UID = "android.intent.extra.ORIGINATING_UID"

        /** Intent.EXTRA_INSTALL_RESULT */
        const val EXTRA_INSTALL_RESULT = "android.intent.extra.INSTALL_RESULT"
    }
}
