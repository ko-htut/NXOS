package dev.nx1.clock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Boot, clock and time-zone changes and app updates set the alarms and the timer again (exported: system
 * broadcasts only; it acts on nothing else). */
class ClockReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        if (intent.action !in SYSTEM) return
        Alarms.schedule(c)
        Timers.reschedule(c)
    }

    companion object {
        const val TIMER_RESET = "dev.nx1.clock.TIMER_RESET"
        const val UPCOMING = "dev.nx1.clock.UPCOMING"
        const val DISMISS_EARLY = "dev.nx1.clock.DISMISS_EARLY"
        private val SYSTEM = setOf(Intent.ACTION_LOCKED_BOOT_COMPLETED, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_MY_PACKAGE_REPLACED)
    }
}

/** This app's own notification actions (not exported, so other apps can't skip alarms): the timer notification's
 * Cancel, the "upcoming alarm" notice two hours before, and its "Dismiss now". */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        when (intent.action) {
            ClockReceiver.TIMER_RESET -> Timers.reset(c)
            ClockReceiver.UPCOMING -> Alarms.showUpcoming(c)
            ClockReceiver.DISMISS_EARLY -> Alarms.dismissEarly(c)
        }
    }
}
