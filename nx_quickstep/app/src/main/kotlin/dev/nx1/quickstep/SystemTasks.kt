package dev.nx1.quickstep

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.drawable.Drawable
import android.hardware.HardwareBuffer
import android.os.Bundle
import android.util.Log

/** One app in Recents. */
data class RecentTask(
    val taskId: Int,
    val component: ComponentName,
    val label: CharSequence,
    val icon: Drawable?,
)

/**
 * Thin wrappers over ActivityTaskManager. They are hidden APIs, reachable because NX Quickstep is
 * platform-signed (signature permissions, no hidden-API restriction). Every call degrades instead of
 * crashing if a later GSI renames something.
 */
object SystemTasks {
    private const val ACTIVITY_TYPE_STANDARD = 1
    private const val ACTIVITY_TYPE_UNDEFINED = 0

    private val atm: Any? by lazy {
        runCatching {
            Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null)
        }.onFailure { Log.w(NxQuickstepService.TAG, "no ActivityTaskManager service", it) }.getOrNull()
    }

    fun recents(context: Context, max: Int = 30): List<RecentTask> {
        val am = context.getSystemService(ActivityManager::class.java)
        val pm = context.packageManager
        val homes = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            .map { ComponentName(it.activityInfo.packageName, it.activityInfo.name) }.toSet()
        @Suppress("DEPRECATION")
        val infos = am.getRecentTasks(max, ActivityManager.RECENT_IGNORE_UNAVAILABLE)
        return infos.mapNotNull { info ->
            val component = info.baseActivity ?: info.baseIntent.component ?: return@mapNotNull null
            if (component.packageName == context.packageName) return@mapNotNull null
            val type = activityType(info)
            if (type != ACTIVITY_TYPE_STANDARD && type != ACTIVITY_TYPE_UNDEFINED) return@mapNotNull null
            if (type == ACTIVITY_TYPE_UNDEFINED && (component in homes || info.topActivity in homes)) return@mapNotNull null
            val top = info.topActivity ?: component
            val label = runCatching { pm.getActivityInfo(top, 0).loadLabel(pm) }.getOrNull()
                ?: runCatching { pm.getApplicationLabel(pm.getApplicationInfo(component.packageName, 0)) }.getOrNull()
                ?: component.packageName
            val icon = runCatching { pm.getActivityIcon(top) }.getOrNull()
                ?: runCatching { pm.getApplicationIcon(component.packageName) }.getOrNull()
            RecentTask(info.taskId, component, label, icon)
        }
    }

    /** TaskInfo.topActivityType is hidden; read it reflectively. */
    private fun activityType(info: ActivityManager.RecentTaskInfo): Int = runCatching {
        val field = Class.forName("android.app.TaskInfo").getDeclaredField("topActivityType")
        field.isAccessible = true
        field.getInt(info)
    }.getOrDefault(ACTIVITY_TYPE_UNDEFINED)

    private const val RESOLUTION_ANY = 3

    /**
     * The task's last screenshot from WindowManager's snapshot cache, or null. Android 17 serves it from
     * android.window.TaskSnapshotManager.getTaskSnapshot(taskId, resolution); older builds from
     * IActivityTaskManager.getTaskSnapshot(taskId, isLowResolution).
     */
    fun snapshot(taskId: Int): Bitmap? {
        val snapshot = runCatching {
            val manager = Class.forName("android.window.TaskSnapshotManager").getMethod("getInstance").invoke(null)
            manager.javaClass.getMethod("getTaskSnapshot", Integer.TYPE, Integer.TYPE)
                .invoke(manager, taskId, RESOLUTION_ANY)
        }.onFailure { Log.w(NxQuickstepService.TAG, "TaskSnapshotManager $taskId failed", it) }.getOrNull()
            ?: legacySnapshot(taskId)
        if (snapshot == null) return null
        // Android 17: TaskSnapshot.wrapToBitmap(); getHardwareBuffer() is deprecated there.
        runCatching { snapshot.javaClass.getMethod("wrapToBitmap").invoke(snapshot) as? Bitmap }
            .onFailure { Log.w(NxQuickstepService.TAG, "wrapToBitmap $taskId failed", it) }
            .getOrNull()?.let { return it }
        return runCatching {
            val buffer = snapshot.javaClass.getMethod("getHardwareBuffer").invoke(snapshot) as? HardwareBuffer
                ?: return null
            val colorSpace = runCatching {
                snapshot.javaClass.getMethod("getColorSpace").invoke(snapshot) as? ColorSpace
            }.getOrNull()
            Bitmap.wrapHardwareBuffer(buffer, colorSpace)
        }.onFailure { Log.w(NxQuickstepService.TAG, "snapshot bitmap $taskId failed", it) }.getOrNull()
    }

    private fun legacySnapshot(taskId: Int): Any? {
        val service = atm ?: return null
        return runCatching {
            val method = service.javaClass.methods.firstOrNull { it.name == "getTaskSnapshot" } ?: return null
            val args = method.parameterTypes.mapIndexed { index, type ->
                when {
                    index == 0 -> taskId
                    type == java.lang.Boolean.TYPE -> false
                    type == Integer.TYPE -> 0
                    else -> null
                }
            }
            method.invoke(service, *args.toTypedArray())
        }.getOrNull()
    }

    /** Brings the task back exactly as it was (startActivityFromRecents), else reorders it to front. */
    fun launch(context: Context, taskId: Int, options: Bundle?): Boolean {
        atm?.let { service ->
            val ok = runCatching {
                service.javaClass.getMethod("startActivityFromRecents", Integer.TYPE, Bundle::class.java)
                    .invoke(service, taskId, options)
                true
            }.onFailure { Log.w(NxQuickstepService.TAG, "startActivityFromRecents failed", it) }.getOrDefault(false)
            if (ok) return true
        }
        return runCatching {
            context.getSystemService(ActivityManager::class.java).moveTaskToFront(taskId, 0, options)
            true
        }.getOrDefault(false)
    }

    /** Reorders a running task to the front with the given (custom-animation) options. */
    fun bringToFront(context: Context, taskId: Int, options: Bundle?): Boolean = runCatching {
        context.getSystemService(ActivityManager::class.java).moveTaskToFront(taskId, 0, options)
        true
    }.onFailure { Log.w(NxQuickstepService.TAG, "moveTaskToFront $taskId failed", it) }.getOrDefault(false)

    fun remove(taskId: Int): Boolean {
        val service = atm ?: return false
        return runCatching {
            service.javaClass.getMethod("removeTask", Integer.TYPE).invoke(service, taskId) as? Boolean ?: true
        }.onFailure { Log.w(NxQuickstepService.TAG, "removeTask $taskId failed", it) }.getOrDefault(false)
    }

    fun goHome(context: Context) {
        context.startActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
