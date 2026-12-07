package dev.nx1.calendar

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract.CalendarAlerts
import android.text.format.DateUtils

/**
 * Event reminders. CalendarProvider broadcasts EVENT_REMINDER when a reminder is due and marks it in CalendarAlerts;
 * this posts one notification per due alert and marks it fired. While the stock Calendar's reminder receiver is
 * still enabled it does this itself, so NX Calendar stays quiet to avoid two notifications.
 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        if (stockCalendarActive(c)) return
        val pending = goAsync()
        Thread {
            runCatching { notifyDue(c) }
            pending.finish()
        }.start()
    }

    /** True while the stock Calendar's own reminder receiver is enabled (NX OS turns it off when NX Calendar replaces it). */
    private fun stockCalendarActive(c: Context) = runCatching {
        c.packageManager.queryBroadcastReceivers(Intent("android.intent.action.EVENT_REMINDER", android.net.Uri.parse("content://com.android.calendar/0")), 0)
            .any { it.activityInfo.packageName == "com.android.calendar" }
    }.getOrDefault(false)

    private fun notifyDue(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, c.getString(R.string.channel_reminders), NotificationManager.IMPORTANCE_HIGH))
        val now = System.currentTimeMillis()
        c.contentResolver.query(CalendarAlerts.CONTENT_URI, arrayOf(CalendarAlerts._ID, CalendarAlerts.EVENT_ID, CalendarAlerts.TITLE,
            CalendarAlerts.BEGIN, CalendarAlerts.END, CalendarAlerts.ALL_DAY, CalendarAlerts.EVENT_LOCATION),
            "${CalendarAlerts.STATE}=? AND ${CalendarAlerts.ALARM_TIME}<=?", arrayOf(CalendarAlerts.STATE_SCHEDULED.toString(), now.toString()),
            null)?.use { cur ->
            while (cur.moveToNext()) {
                val alertId = cur.getLong(0); val eventId = cur.getLong(1)
                val begin = cur.getLong(3); val end = cur.getLong(4); val allDay = cur.getInt(5) == 1
                val whenText = if (allDay) c.getString(R.string.all_day) else DateUtils.formatDateRange(c, begin, end, DateUtils.FORMAT_SHOW_TIME)
                val open = PendingIntent.getActivity(c, eventId.toInt(), Intent(c, EventActivity::class.java).putExtra(EventActivity.EXTRA_ID, eventId),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                val n = Notification.Builder(c, CHANNEL)
                    .setSmallIcon(R.drawable.ic_calendar)
                    .setContentTitle(cur.getString(2)?.ifEmpty { null } ?: c.getString(R.string.no_title))
                    .setContentText(listOf(whenText, cur.getString(6).orEmpty()).filter { it.isNotBlank() }.joinToString(" · "))
                    .setCategory(Notification.CATEGORY_EVENT)
                    .setContentIntent(open).setAutoCancel(true)
                    .build()
                runCatching { nm.notify(alertId.toInt(), n) }
                c.contentResolver.update(CalendarAlerts.CONTENT_URI, ContentValues().apply { put(CalendarAlerts.STATE, CalendarAlerts.STATE_FIRED) },
                    "${CalendarAlerts._ID}=?", arrayOf(alertId.toString()))
            }
        }
    }

    companion object {
        const val CHANNEL = "reminders"
    }
}
