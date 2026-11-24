package dev.nx1.quickstep

import android.app.ActivityManager
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log

/**
 * Quick switch: swipe sideways along the NX handle. Swipe right → the previous (older) app, swipe left → back
 * towards the newer one. Like Pixel, the order is frozen while you keep switching (a "session" that ends 3 s after
 * the last switch), so repeated swipes walk through the list instead of bouncing between two apps.
 */
object QuickSwitch {
    private const val SESSION_MS = 3000L

    private var order: List<Int> = emptyList()
    private var index = -1
    private var lastSwitch = 0L

    fun switch(context: Context, toRight: Boolean) {
        val now = SystemClock.uptimeMillis()
        if (now - lastSwitch > SESSION_MS || order.isEmpty()) {
            order = SystemTasks.recents(context).map { it.taskId }
            index = if (isAppInFront(context, order.firstOrNull())) 0 else -1
        }
        val next = index + if (toRight) 1 else -1
        if (next < 0 || next >= order.size) {
            if (next < 0 && index == 0) {
                // Newest app already showing; a left swipe past it goes Home.
                SystemTasks.goHome(context)
                index = -1
                lastSwitch = now
            }
            return
        }
        val options = ActivityOptions.makeCustomAnimation(
            context,
            if (toRight) R.anim.nx_enter_from_left else R.anim.nx_enter_from_right,
            if (toRight) R.anim.nx_exit_to_right else R.anim.nx_exit_to_left,
        ).toBundle()
        // moveTaskToFront keeps the custom slide (startActivityFromRecents drops it and cuts instantly).
        if (SystemTasks.bringToFront(context, order[next], options) || SystemTasks.launch(context, order[next], options)) {
            index = next
            lastSwitch = now
        } else {
            Log.w(NxQuickstepService.TAG, "quick switch to task ${order[next]} failed")
        }
    }

    /** True when an app (not Home, not NX Recents) is the top task. */
    fun appInFront(context: Context): Boolean =
        isAppInFront(context, SystemTasks.recents(context).firstOrNull()?.taskId)

    /** True when the top task is the newest recents entry (an app is showing, not Home). */
    private fun isAppInFront(context: Context, newest: Int?): Boolean {
        if (newest == null) return false
        @Suppress("DEPRECATION")
        val top = runCatching {
            context.getSystemService(ActivityManager::class.java).getRunningTasks(1).firstOrNull()
        }.getOrNull() ?: return false
        val homes = context.packageManager
            .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            .map { it.activityInfo.packageName }
        val topPackage = top.topActivity?.packageName
        return top.taskId == newest || (topPackage != null && topPackage !in homes && topPackage != context.packageName)
    }
}
