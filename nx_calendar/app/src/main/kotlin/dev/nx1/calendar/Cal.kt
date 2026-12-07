package dev.nx1.calendar

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import android.provider.CalendarContract.Reminders
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.TemporalAdjusters

/** Date arithmetic for the month view and all-day events (pure, unit-tested). */
object Dates {
    /** The 42 days (6 weeks) shown for [month], starting on [firstDay] of the week that holds the 1st. */
    fun monthGrid(month: java.time.YearMonth, firstDay: DayOfWeek): List<LocalDate> {
        val start = month.atDay(1).with(TemporalAdjusters.previousOrSame(firstDay))
        return (0 until 42).map { start.plusDays(it.toLong()) }
    }

    /** All-day events are stored at UTC midnight (CalendarContract rule). */
    fun utcMidnight(d: LocalDate): Long = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    fun utcDate(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()

    fun localDate(ms: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    fun localMs(dt: LocalDateTime, zone: ZoneId): Long = dt.atZone(zone).toInstant().toEpochMilli()

    /** The days an occurrence covers (all-day: its UTC dates, end exclusive; timed: local dates, end exclusive). */
    fun days(begin: Long, end: Long, allDay: Boolean, zone: ZoneId): ClosedRange<LocalDate> =
        if (allDay) utcDate(begin)..utcDate(maxOf(begin, end - 1))
        else localDate(begin, zone)..localDate(maxOf(begin, end - 1), zone)

    /** The ms in another app's "show this date" link, content://com.android.calendar/time/<ms> (its path "/time/<ms>"). */
    fun timeLinkMs(path: String?): Long? {
        val parts = path?.trim('/')?.split('/') ?: return null
        return if (parts.size == 2 && parts[0] == "time") parts[1].toLongOrNull() else null
    }
}

/** One occurrence of an event (an Instances row). */
data class Occurrence(val eventId: Long, val begin: Long, val end: Long, val title: String, val location: String,
                      val allDay: Boolean, val color: Int, val rrule: String?)

/** An event as edited. Times: all-day → UTC midnights (end exclusive); otherwise local wall-clock ms. */
data class Event(
    val id: Long? = null,
    val calendarId: Long,
    val title: String = "",
    val allDay: Boolean = false,
    val start: Long,
    val end: Long,
    val location: String = "",
    val notes: String = "",
    val rrule: String? = null,
    /** Minutes before; -1 = no reminder. */
    val reminder: Int = 10,
)

data class CalendarInfo(val id: Long, val name: String, val color: Int, val writable: Boolean)

/**
 * CalendarContract access for NX Calendar. With no account on the phone there is no calendar, so a local
 * "NX" calendar is created (as its own sync adapter, the documented way for local calendars).
 */
object Cal {
    const val LOCAL_ACCOUNT = "NX"
    private const val NX_GREEN = 0xFF216B48.toInt()

    fun calendars(c: Context): List<CalendarInfo> {
        val out = mutableListOf<CalendarInfo>()
        runCatching {
            c.contentResolver.query(Calendars.CONTENT_URI, arrayOf(Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME,
                Calendars.CALENDAR_COLOR, Calendars.CALENDAR_ACCESS_LEVEL), "${Calendars.VISIBLE}=1", null, Calendars._ID)?.use { cur ->
                while (cur.moveToNext()) out += CalendarInfo(cur.getLong(0), cur.getString(1) ?: "", cur.getInt(2),
                    cur.getInt(3) >= Calendars.CAL_ACCESS_CONTRIBUTOR)
            }
        }
        return out
    }

    private fun asSyncAdapter(uri: Uri) = uri.buildUpon()
        .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
        .appendQueryParameter(Calendars.ACCOUNT_NAME, LOCAL_ACCOUNT)
        .appendQueryParameter(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL).build()

    /** A calendar to write to: the first writable one, or a new local "NX" calendar. */
    fun ensureWritable(c: Context, name: String): CalendarInfo? {
        calendars(c).firstOrNull { it.writable }?.let { return it }
        val v = ContentValues().apply {
            put(Calendars.ACCOUNT_NAME, LOCAL_ACCOUNT)
            put(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            put(Calendars.NAME, name)
            put(Calendars.CALENDAR_DISPLAY_NAME, name)
            put(Calendars.CALENDAR_COLOR, NX_GREEN)
            put(Calendars.CALENDAR_ACCESS_LEVEL, Calendars.CAL_ACCESS_OWNER)
            put(Calendars.OWNER_ACCOUNT, LOCAL_ACCOUNT)
            put(Calendars.VISIBLE, 1)
            put(Calendars.SYNC_EVENTS, 1)
            put(Calendars.CALENDAR_TIME_ZONE, ZoneId.systemDefault().id)
        }
        runCatching { c.contentResolver.insert(asSyncAdapter(Calendars.CONTENT_URI), v) }
        return calendars(c).firstOrNull { it.writable }
    }

    /** Occurrences between [from] and [to] (ms), sorted by start. */
    fun occurrences(c: Context, from: Long, to: Long): List<Occurrence> {
        val out = mutableListOf<Occurrence>()
        val uri = Instances.CONTENT_URI.buildUpon().also { ContentUris.appendId(it, from); ContentUris.appendId(it, to) }.build()
        runCatching {
            c.contentResolver.query(uri, arrayOf(Instances.EVENT_ID, Instances.BEGIN, Instances.END, Instances.TITLE,
                Instances.EVENT_LOCATION, Instances.ALL_DAY, Instances.DISPLAY_COLOR, Instances.RRULE),
                "${Instances.VISIBLE}=1", null, "${Instances.ALL_DAY} DESC, ${Instances.BEGIN}")?.use { cur ->
                while (cur.moveToNext()) out += Occurrence(cur.getLong(0), cur.getLong(1), cur.getLong(2), cur.getString(3) ?: "",
                    cur.getString(4) ?: "", cur.getInt(5) == 1, cur.getInt(6), cur.getString(7))
            }
        }
        return out
    }

    fun event(c: Context, id: Long): Event? = runCatching {
        c.contentResolver.query(ContentUris.withAppendedId(Events.CONTENT_URI, id), arrayOf(Events.CALENDAR_ID, Events.TITLE,
            Events.ALL_DAY, Events.DTSTART, Events.DTEND, Events.DURATION, Events.EVENT_LOCATION, Events.DESCRIPTION, Events.RRULE),
            null, null, null)?.use { cur ->
            if (!cur.moveToFirst()) return@use null
            val start = cur.getLong(3)
            val end = if (!cur.isNull(4)) cur.getLong(4) else start + duration(cur.getString(5))
            Event(id, cur.getLong(0), cur.getString(1) ?: "", cur.getInt(2) == 1, start, end, cur.getString(6) ?: "",
                cur.getString(7) ?: "", cur.getString(8), reminder(c, id))
        }
    }.getOrNull()

    private fun reminder(c: Context, id: Long): Int = runCatching {
        c.contentResolver.query(Reminders.CONTENT_URI, arrayOf(Reminders.MINUTES), "${Reminders.EVENT_ID}=?", arrayOf(id.toString()),
            Reminders.MINUTES)?.use { if (it.moveToFirst()) it.getInt(0) else -1 }
    }.getOrNull() ?: -1

    /** "P3600S" / "P1D" / "PT1H" → ms (the forms CalendarProvider writes). */
    fun duration(d: String?): Long {
        if (d.isNullOrEmpty()) return 3600_000
        val m = Regex("""P(?:(\d+)W)?(?:(\d+)D)?(?:T?(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?)?""").matchEntire(d) ?: return 3600_000
        val (w, day, h, min, s) = m.destructured
        fun n(x: String) = x.toLongOrNull() ?: 0
        return ((n(w) * 7 + n(day)) * 86400 + n(h) * 3600 + n(min) * 60 + n(s)) * 1000
    }

    /** Inserts or updates [e] with its reminder; returns its id. Repeating events store DURATION, as the provider needs. */
    fun save(c: Context, e: Event): Long? = runCatching {
        val v = ContentValues().apply {
            put(Events.CALENDAR_ID, e.calendarId)
            put(Events.TITLE, e.title)
            put(Events.ALL_DAY, if (e.allDay) 1 else 0)
            put(Events.DTSTART, e.start)
            put(Events.EVENT_TIMEZONE, if (e.allDay) "UTC" else ZoneId.systemDefault().id)
            put(Events.EVENT_LOCATION, e.location)
            put(Events.DESCRIPTION, e.notes)
            put(Events.HAS_ALARM, if (e.reminder >= 0) 1 else 0)
            if (e.rrule.isNullOrEmpty()) {
                put(Events.DTEND, e.end); putNull(Events.DURATION); putNull(Events.RRULE)
            } else {
                putNull(Events.DTEND); put(Events.RRULE, e.rrule)
                put(Events.DURATION, if (e.allDay) "P${(e.end - e.start) / 86400_000}D" else "P${(e.end - e.start) / 1000}S")
            }
        }
        val id = if (e.id == null) c.contentResolver.insert(Events.CONTENT_URI, v)?.let { ContentUris.parseId(it) }
            else { c.contentResolver.update(ContentUris.withAppendedId(Events.CONTENT_URI, e.id), v, null, null); e.id }
        if (id != null) {
            c.contentResolver.delete(Reminders.CONTENT_URI, "${Reminders.EVENT_ID}=?", arrayOf(id.toString()))
            if (e.reminder >= 0) c.contentResolver.insert(Reminders.CONTENT_URI, ContentValues().apply {
                put(Reminders.EVENT_ID, id); put(Reminders.MINUTES, e.reminder); put(Reminders.METHOD, Reminders.METHOD_ALERT)
            })
        }
        id
    }.getOrNull()

    fun delete(c: Context, id: Long) = runCatching {
        c.contentResolver.delete(ContentUris.withAppendedId(Events.CONTENT_URI, id), null, null) > 0
    }.getOrDefault(false)
}
