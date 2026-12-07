package dev.nx1.clock

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/**
 * The countdown timer (one at a time). Running: an exact alarm at the end time starts RingService, and an ongoing
 * notification counts down. State lives in device-protected storage next to the alarms.
 */
object Timers {
    enum class Status { IDLE, RUNNING, PAUSED }

    data class State(val status: Status, val duration: Long, val endAt: Long, val remaining: Long) {
        fun left(now: Long = System.currentTimeMillis()) = when (status) {
            Status.RUNNING -> maxOf(0L, endAt - now)
            Status.PAUSED -> remaining
            Status.IDLE -> duration
        }
    }

    private const val NOTIFICATION = 2
    const val CHANNEL = "timer"

    private fun prefs(c: Context) = Alarms.prefs(c)

    fun state(c: Context): State = prefs(c).run {
        State(Status.entries.getOrElse(getInt("timerStatus", 0)) { Status.IDLE }, getLong("timerDuration", 0),
            getLong("timerEnd", 0), getLong("timerRemaining", 0))
    }

    private fun save(c: Context, s: State) {
        prefs(c).edit().putInt("timerStatus", s.status.ordinal).putLong("timerDuration", s.duration)
            .putLong("timerEnd", s.endAt).putLong("timerRemaining", s.remaining).commit()
    }

    private fun ring(c: Context) = PendingIntent.getForegroundService(c, 1,
        Intent(c, RingService::class.java).setAction(RingService.ACTION_TIMER),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun start(c: Context, duration: Long) = run(c, State(Status.RUNNING, duration, 0, duration), duration)

    fun resume(c: Context) = state(c).let { if (it.status == Status.PAUSED) run(c, it, it.remaining) }

    /** Adds a minute to a running or paused timer. */
    fun addMinute(c: Context) {
        val s = state(c)
        when (s.status) {
            Status.RUNNING -> run(c, s.copy(duration = s.duration + 60_000), s.left() + 60_000)
            Status.PAUSED -> save(c, s.copy(duration = s.duration + 60_000, remaining = s.remaining + 60_000))
            Status.IDLE -> {}
        }
    }

    private fun run(c: Context, s: State, left: Long) {
        val end = System.currentTimeMillis() + left
        save(c, s.copy(status = Status.RUNNING, endAt = end))
        c.getSystemService(AlarmManager::class.java).setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, ring(c))
        notify(c, end)
    }

    fun pause(c: Context) {
        val s = state(c)
        if (s.status != Status.RUNNING) return
        c.getSystemService(AlarmManager::class.java).cancel(ring(c))
        save(c, s.copy(status = Status.PAUSED, remaining = s.left()))
        cancelNotification(c)
    }

    fun reset(c: Context) {
        c.getSystemService(AlarmManager::class.java).cancel(ring(c))
        save(c, state(c).copy(status = Status.IDLE))
        cancelNotification(c)
    }

    /** After a reboot or a clock change: ring now if the end passed, else set the alarm again. */
    fun reschedule(c: Context) {
        val s = state(c)
        if (s.status != Status.RUNNING) return
        c.getSystemService(AlarmManager::class.java).setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, s.endAt, ring(c))
        notify(c, s.endAt)
    }

    /** The timer finished ringing: back to its duration, ready to start again. */
    fun finished(c: Context) {
        save(c, state(c).copy(status = Status.IDLE))
        cancelNotification(c)
    }

    fun channels(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, c.getString(R.string.channel_timer), NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(RingService.CHANNEL, c.getString(R.string.channel_ringing),
            NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null); enableVibration(false) })
    }

    private fun notify(c: Context, end: Long) {
        channels(c)
        val open = PendingIntent.getActivity(c, 2, Intent(c, ClockActivity::class.java).setAction(ClockActivity.SHOW_TIMERS),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getBroadcast(c, 3, Intent(c, ActionReceiver::class.java).setAction(ClockReceiver.TIMER_RESET),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_timer)
            .setContentTitle(c.getString(R.string.timer_running))
            .setUsesChronometer(true).setChronometerCountDown(true).setWhen(end).setShowWhen(true)
            .setOngoing(true).setOnlyAlertOnce(true).setCategory(Notification.CATEGORY_STOPWATCH)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, c.getString(R.string.timer_cancel), stop).build())
            .build()
        runCatching { c.getSystemService(NotificationManager::class.java).notify(NOTIFICATION, n) }
    }

    private fun cancelNotification(c: Context) = c.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION)
}
