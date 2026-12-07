package dev.nx1.clock

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.text.format.DateFormat
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Date

/**
 * One alarm. [days] is a bit set, bit 0 = Monday … bit 6 = Sunday; 0 rings once (then turns itself off).
 * [snoozedUntil] is a wall-clock time while snoozed, else 0. [skip] is one ring time to leave out ("skip next").
 */
data class Alarm(
    val id: Int,
    val hour: Int,
    val minute: Int,
    val days: Int = 0,
    val enabled: Boolean = true,
    val label: String = "",
    val vibrate: Boolean = true,
    val sound: String? = null,
    val snoozedUntil: Long = 0,
    val skip: Long = 0,
) {
    fun json(): JSONObject = JSONObject().put("id", id).put("hour", hour).put("minute", minute).put("days", days)
        .put("enabled", enabled).put("label", label).put("vibrate", vibrate).put("sound", sound ?: "")
        .put("snoozedUntil", snoozedUntil).put("skip", skip)

    /** The next time this alarm rings after [now] (wall clock ms), or null when it is off. */
    fun next(now: Long): Long? {
        if (snoozedUntil > now) return snoozedUntil
        if (!enabled) return null
        val first = nominal(now) ?: return null
        return if (first == skip) nominal(first) else first
    }

    /** The next scheduled time after [now], ignoring snooze and skip. */
    private fun nominal(now: Long): Long? {
        val c = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        for (k in 0..7) {
            if (k > 0) c.add(Calendar.DAY_OF_YEAR, 1)
            if (c.timeInMillis <= now) continue
            if (days == 0 || days and (1 shl dayBit(c.get(Calendar.DAY_OF_WEEK))) != 0) return c.timeInMillis
        }
        return null
    }

    /** True when the next ring of this repeating alarm is skipped. */
    fun skipping(now: Long) = days != 0 && enabled && skip > now && snoozedUntil <= now && nominal(now) == skip

    companion object {
        /** Calendar.DAY_OF_WEEK (Sunday = 1) to the [days] bit (Monday = 0). */
        fun dayBit(calendarDay: Int) = (calendarDay + 5) % 7

        fun from(o: JSONObject) = Alarm(o.getInt("id"), o.getInt("hour"), o.getInt("minute"), o.optInt("days"),
            o.optBoolean("enabled", true), o.optString("label"), o.optBoolean("vibrate", true),
            o.optString("sound").ifEmpty { null }, o.optLong("snoozedUntil"), o.optLong("skip"))
    }
}

/**
 * Alarms in device-protected storage (they ring before the first unlock after a reboot), and their scheduling: only
 * the soonest one is set with AlarmManager.setAlarmClock (the status bar's alarm icon and "next alarm" in Settings),
 * carrying every alarm due at that minute. RingService reschedules after each one rings. Two hours before, an
 * "upcoming alarm" notification can dismiss it early.
 */
object Alarms {
    const val UPCOMING_CHANNEL = "upcoming"
    private const val UPCOMING_NOTIFICATION = 3
    private const val UPCOMING_LEAD = 2 * 3600_000L

    fun prefs(c: Context): SharedPreferences =
        c.createDeviceProtectedStorageContext().getSharedPreferences("alarms", Context.MODE_PRIVATE)

    // -- Settings -------------------------------------------------------------------------------------------------------

    fun snoozeMinutes(c: Context) = prefs(c).getInt("snoozeMinutes", 10)
    fun ringMinutes(c: Context) = prefs(c).getInt("ringMinutes", 10)
    fun gradual(c: Context) = prefs(c).getBoolean("gradual", true)
    fun upcomingNotice(c: Context) = prefs(c).getBoolean("upcoming", true)

    fun setting(c: Context, key: String, value: Any) {
        prefs(c).edit().apply {
            when (value) { is Int -> putInt(key, value); is Boolean -> putBoolean(key, value) }
        }.commit()
        schedule(c)
    }

    // -- Alarms ---------------------------------------------------------------------------------------------------------

    fun all(c: Context): List<Alarm> {
        val a = JSONArray(prefs(c).getString("list", "[]"))
        return (0 until a.length()).map { Alarm.from(a.getJSONObject(it)) }.sortedWith(compareBy({ it.hour }, { it.minute }, { it.id }))
    }

    private fun save(c: Context, list: List<Alarm>) {
        prefs(c).edit().putString("list", JSONArray(list.map { it.json() }).toString()).commit()
        schedule(c)
    }

    fun put(c: Context, alarm: Alarm) = save(c, all(c).filter { it.id != alarm.id } + alarm)

    fun remove(c: Context, id: Int) = save(c, all(c).filter { it.id != id })

    fun get(c: Context, id: Int) = all(c).firstOrNull { it.id == id }

    fun newId(c: Context) = (all(c).maxOfOrNull { it.id } ?: 0) + 1

    /** After [ids] rang and were dismissed: one-time alarms turn off, snoozes end. */
    fun dismissed(c: Context, ids: IntArray) = save(c, all(c).map {
        if (it.id in ids) it.copy(enabled = it.enabled && it.days != 0, snoozedUntil = 0) else it
    })

    fun snooze(c: Context, ids: IntArray) {
        val until = System.currentTimeMillis() + snoozeMinutes(c) * 60_000L
        save(c, all(c).map { if (it.id in ids) it.copy(snoozedUntil = until) else it })
    }

    /** Skips (or un-skips) the next ring of a repeating alarm; a one-time alarm turns off instead. */
    fun skipNext(c: Context, id: Int, on: Boolean = true) {
        val a = get(c, id) ?: return
        val now = System.currentTimeMillis()
        put(c, when {
            !on -> a.copy(skip = 0)
            a.snoozedUntil > now -> a.copy(snoozedUntil = 0, enabled = a.days != 0)
            a.days == 0 -> a.copy(enabled = false)
            else -> a.copy(skip = a.copy(skip = 0).next(now) ?: 0)
        })
    }

    /** The soonest ring time and the alarms due then. */
    fun upcoming(c: Context, now: Long = System.currentTimeMillis()): Pair<Long, List<Alarm>>? {
        val times = all(c).mapNotNull { a -> a.next(now)?.let { it to a } }
        val soonest = times.minOfOrNull { it.first } ?: return null
        return soonest to times.filter { it.first == soonest }.map { it.second }
    }

    fun schedule(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java)
        val ring = PendingIntent.getForegroundService(c, 0, Intent(c, RingService::class.java).setAction(RingService.ACTION_ALARM),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notice = PendingIntent.getBroadcast(c, 4, Intent(c, ActionReceiver::class.java).setAction(ClockReceiver.UPCOMING),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val next = upcoming(c)
        if (next == null) { am.cancel(ring); am.cancel(notice); cancelUpcoming(c); return }
        // The ids travel in prefs, not the intent: the PendingIntent is immutable and reused.
        prefs(c).edit().putString("due", next.second.joinToString(",") { it.id.toString() }).putLong("dueAt", next.first).commit()
        val show = PendingIntent.getActivity(c, 0, Intent(c, ClockActivity::class.java).setAction(ClockActivity.SHOW_ALARMS),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        am.setAlarmClock(AlarmManager.AlarmClockInfo(next.first, show), ring)
        // Upcoming notice: now if within two hours, else at two hours before (a snooze has its own notification).
        cancelUpcoming(c)
        am.cancel(notice)
        val snoozed = next.second.all { it.snoozedUntil == next.first }
        if (upcomingNotice(c) && !snoozed) {
            val at = next.first - UPCOMING_LEAD
            if (at <= System.currentTimeMillis()) showUpcoming(c) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, notice)
        }
    }

    /** The alarm ids set to ring at the scheduled time. */
    fun due(c: Context): IntArray =
        (prefs(c).getString("due", "") ?: "").split(',').mapNotNull { it.toIntOrNull() }.toIntArray()

    fun showUpcoming(c: Context) {
        val next = upcoming(c) ?: return
        if (!upcomingNotice(c) || next.first - System.currentTimeMillis() > UPCOMING_LEAD + 60_000) return
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(UPCOMING_CHANNEL, c.getString(R.string.channel_upcoming), NotificationManager.IMPORTANCE_LOW))
        val a = next.second.first()
        val open = PendingIntent.getActivity(c, 5, Intent(c, ClockActivity::class.java).setAction(ClockActivity.SHOW_ALARMS),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val dismiss = PendingIntent.getBroadcast(c, 6, Intent(c, ActionReceiver::class.java).setAction(ClockReceiver.DISMISS_EARLY),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(c, UPCOMING_CHANNEL)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(c.getString(R.string.upcoming_alarm))
            .setContentText(listOf(DateFormat.getTimeFormat(c).format(Date(next.first)), a.label).filter { it.isNotEmpty() }.joinToString(" · "))
            .setContentIntent(open)
            .setCategory(Notification.CATEGORY_REMINDER)
            .addAction(Notification.Action.Builder(null, c.getString(R.string.dismiss_now), dismiss).build())
            .build()
        runCatching { nm.notify(UPCOMING_NOTIFICATION, n) }
    }

    /** "Dismiss now" on the upcoming notice: skips the next ring of the alarms due. */
    fun dismissEarly(c: Context) {
        val next = upcoming(c) ?: return
        next.second.forEach { skipNext(c, it.id) }
        cancelUpcoming(c)
    }

    fun cancelUpcoming(c: Context) = c.getSystemService(NotificationManager::class.java).cancel(UPCOMING_NOTIFICATION)
}
