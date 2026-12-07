package dev.nx1.calendar

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.CalendarContract
import android.text.InputType
import android.text.format.DateFormat
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.Toast
import dev.nx1.common.NxColors
import dev.nx1.common.NxKit
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.util.concurrent.Executors

/**
 * New / edit event: title, all day, start and end, repeat, reminder, location, notes, calendar, delete. Also answers
 * other apps' calendar intents (INSERT with begin / end / title extras, EDIT and VIEW of an event).
 */
class EventActivity : Activity() {
    private lateinit var c: NxColors
    private val loc get() = resources.configuration.locales[0]
    private val zone get() = ZoneId.systemDefault()
    private fun dp(v: Number) = NxKit.dp(this, v.toFloat())
    private val worker = Executors.newSingleThreadExecutor()

    /** The event being edited (null: new). Not `id`: inside view builders that would be View.getId(). */
    private var eventId: Long? = null
    private var calendarId = -1L
    private var calendars: List<CalendarInfo> = emptyList()
    private var allDay = false
    private var startDate = LocalDate.now()
    private var startTime = LocalTime.of(9, 0)
    private var endDate = LocalDate.now()
    private var endTime = LocalTime.of(10, 0)
    private var rrule: String? = null
    private var reminder = 10
    private lateinit var title: EditText
    private lateinit var location: EditText
    private lateinit var notes: EditText
    private var startTitle = ""
    private var startLocation = ""
    private var startNotes = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (checkSelfPermission(Manifest.permission.WRITE_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            startActivity(Intent(this, CalendarActivity::class.java)); finish(); return
        }
        c = NxColors(this)
        NxKit.edgeToEdge(this, c)
        worker.execute {
            val cals = Cal.calendars(this).filter { it.writable }.ifEmpty { listOfNotNull(Cal.ensureWritable(this, getString(R.string.calendar_name))) }
            val existing = (intent.getLongExtra(EXTRA_ID, -1).takeIf { it >= 0 }
                ?: intent.data?.let { runCatching { ContentUris.parseId(it) }.getOrNull() })?.let { Cal.event(this, it) }
            runOnUiThread { setup(cals, existing) }
        }
    }

    private fun setup(cals: List<CalendarInfo>, e: Event?) {
        calendars = cals
        if (cals.isEmpty()) { Toast.makeText(this, R.string.no_calendar, Toast.LENGTH_LONG).show(); finish(); return }
        if (e != null) {
            eventId = e.id; calendarId = e.calendarId; allDay = e.allDay; rrule = e.rrule; reminder = e.reminder
            startTitle = e.title; startLocation = e.location; startNotes = e.notes
            if (e.allDay) { startDate = Dates.utcDate(e.start); endDate = Dates.utcDate(maxOf(e.start, e.end - 1)) }
            else {
                val s = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(e.start), zone)
                val en = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(e.end), zone)
                startDate = s.toLocalDate(); startTime = s.toLocalTime(); endDate = en.toLocalDate(); endTime = en.toLocalTime()
            }
        } else {
            calendarId = cals.first().id
            val day = intent.getStringExtra(EXTRA_DAY)?.let { LocalDate.parse(it) }
            val begin = intent.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, -1)
            val end = intent.getLongExtra(CalendarContract.EXTRA_EVENT_END_TIME, -1)
            allDay = intent.getBooleanExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, false)
            startTitle = intent.getStringExtra(CalendarContract.Events.TITLE).orEmpty()
            startLocation = intent.getStringExtra(CalendarContract.Events.EVENT_LOCATION).orEmpty()
            startNotes = intent.getStringExtra(CalendarContract.Events.DESCRIPTION).orEmpty()
            if (begin > 0) {
                val s = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(begin), zone)
                startDate = s.toLocalDate(); startTime = s.toLocalTime()
                val en = if (end > begin) LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(end), zone) else s.plusHours(1)
                endDate = en.toLocalDate(); endTime = en.toLocalTime()
            } else {
                // The chosen day at the next whole hour (today) or 9:00.
                val now = LocalDateTime.now()
                val s = if (day == null || day == now.toLocalDate()) now.plusHours(1).withMinute(0).withSecond(0).withNano(0) else day.atTime(9, 0)
                startDate = s.toLocalDate(); startTime = s.toLocalTime()
                val en = s.plusHours(1); endDate = en.toLocalDate(); endTime = en.toLocalTime()
            }
        }
        build()
    }

    // -- Form -----------------------------------------------------------------------------------------------------------

    private lateinit var timesBox: LinearLayout
    private lateinit var repeatRow: LinearLayout
    private lateinit var reminderRow: LinearLayout

    private fun build() {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), 0, dp(16), dp(32)) }

        // Top bar
        val bar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(16), dp(8))
            addView(ImageView(this@EventActivity).apply {
                setImageDrawable(getDrawable(R.drawable.ic_close)?.mutate()?.apply { setTint(c.ink) })
                scaleType = ImageView.ScaleType.CENTER; contentDescription = getString(R.string.cancel)
                background = NxKit.pressable(c.page, dp(22).toFloat(), c.ink)
                setOnClickListener { finish() }
            }, LinearLayout.LayoutParams(dp(44), dp(44)))
            addView(NxKit.text(this@EventActivity, getString(if (eventId == null) R.string.new_event else R.string.edit_event), 20f, c.ink,
                NxKit.headline(this@EventActivity)).apply {
                // One line beside Save, shrinking to fit in longer languages.
                setPadding(dp(8), 0, 0, 0); maxLines = 1; gravity = Gravity.CENTER_VERTICAL
                setAutoSizeTextTypeUniformWithConfiguration(14, 20, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
            }, LinearLayout.LayoutParams(0, dp(44), 1f))
            addView(NxKit.text(this@EventActivity, getString(R.string.save), 16f, c.onPrimary, NxKit.headline(this@EventActivity)).apply {
                gravity = Gravity.CENTER; setPadding(dp(22), 0, dp(22), 0)
                background = NxKit.pressable(c.primary, dp(22).toFloat(), c.onPrimary)
                setOnClickListener { save() }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(44)))
        }

        title = field(getString(R.string.title_hint), startTitle, 22f).apply { setTypeface(NxKit.headline(this@EventActivity)) }
        col.addView(card(title))

        // When
        timesBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(card(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(LinearLayout(this@EventActivity).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(NxKit.text(this@EventActivity, getString(R.string.all_day), 16f, c.ink), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(Switch(this@EventActivity).apply { isChecked = allDay; setOnCheckedChangeListener { _, v -> allDay = v; drawTimes() } })
            })
            addView(timesBox)
        }))
        drawTimes()

        // Repeat and reminder
        repeatRow = LinearLayout(this)
        reminderRow = LinearLayout(this)
        col.addView(card(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(label(R.string.repeat)); addView(scroller(repeatRow))
            addView(label(R.string.reminder).apply { setPadding(0, dp(14), 0, dp(6)) }); addView(scroller(reminderRow))
        }))
        drawChoices()

        location = field(getString(R.string.location_hint), startLocation, 16f)
        notes = field(getString(R.string.notes_hint), startNotes, 16f).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            minLines = 2; maxLines = 6; isSingleLine = false
        }
        col.addView(card(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(row(R.drawable.ic_place, location))
            addView(View(this@EventActivity).apply { setBackgroundColor(c.line) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).apply { setMargins(dp(36), dp(4), 0, dp(4)) })
            addView(row(R.drawable.ic_notes, notes))
        }))

        if (calendars.size > 1) {
            val calRow = LinearLayout(this)
            fun drawCals() {
                calRow.removeAllViews()
                calendars.forEach { cal -> calRow.addView(chip(cal.name, cal.id == calendarId) { calendarId = cal.id; drawCals() }) }
            }
            drawCals()
            col.addView(card(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(label(R.string.calendar)); addView(scroller(calRow)) }))
        }

        if (eventId != null) col.addView(NxKit.text(this, getString(R.string.delete_event), 16f, c.error, NxKit.headline(this)).apply {
            gravity = Gravity.CENTER
            background = NxKit.pressable(c.card, dp(24).toFloat(), c.error)
            setOnClickListener { confirmDelete() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)).apply { topMargin = dp(12) })

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(c.page)
            addView(bar)
            addView(ScrollView(this@EventActivity).apply { isVerticalScrollBarEnabled = false; addView(col) },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        }
        NxKit.padForBars(root)
        setContentView(root)
        if (eventId == null && startTitle.isEmpty()) title.post { title.requestFocus() }
    }

    private fun card(v: View) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(14), dp(18), dp(14))
        background = NxKit.rounded(c.card, dp(24).toFloat())
        addView(v)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) }
    }

    private fun field(hint: String, text: String, sp: Float) = EditText(this).apply {
        this.hint = hint; setText(text); textSize = sp; setTextColor(c.ink); setHintTextColor(c.muted)
        typeface = NxKit.body(this@EventActivity); background = null; setPadding(0, dp(4), 0, dp(4))
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
    }

    private fun row(icon: Int, v: View) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(ImageView(this@EventActivity).apply { setImageDrawable(getDrawable(icon)?.mutate()?.apply { setTint(c.muted) }) }, LinearLayout.LayoutParams(dp(24), dp(24)))
        addView(v, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12) })
    }

    private fun label(s: Int) = NxKit.text(this, getString(s), 13f, c.muted, NxKit.headline(this)).apply { setPadding(0, 0, 0, dp(6)) }

    private fun scroller(row: LinearLayout) = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) }

    private fun chip(text: String, on: Boolean, click: () -> Unit) = NxKit.text(this, text, 14f, if (on) c.onPrimary else c.ink, NxKit.headline(this)).apply {
        gravity = Gravity.CENTER; setPadding(dp(14), 0, dp(14), 0)
        // One line: a long Myanmar date next to the time chip wrapped "၁၄:၀၀" into a hidden second line.
        maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
        background = if (on) NxKit.rounded(c.primary, dp(18).toFloat()) else NxKit.pressable(c.cardHigh, dp(18).toFloat(), c.ink)
        setOnClickListener { it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); click() }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36)).apply { marginEnd = dp(8) }
    }

    private fun drawChoices() {
        repeatRow.removeAllViews()
        listOf(null to R.string.repeat_none, "FREQ=DAILY" to R.string.repeat_daily, "FREQ=WEEKLY" to R.string.repeat_weekly,
            "FREQ=MONTHLY" to R.string.repeat_monthly, "FREQ=YEARLY" to R.string.repeat_yearly).forEach { (rule, label) ->
            val on = if (rule == null) rrule.isNullOrEmpty() else rrule?.startsWith(rule) == true
            repeatRow.addView(chip(getString(label), on) { rrule = rule; drawChoices() })
        }
        reminderRow.removeAllViews()
        val presets = listOf(-1, 0, 10, 30, 60, 1440)
        presets.forEach { m -> reminderRow.addView(chip(reminderLabel(m), reminder == m) { reminder = m; drawChoices() }) }
        // A reminder another app set (say 2 days): shown as days / hours where it divides, not "2880 min before".
        if (presets.none { it == reminder }) reminderRow.addView(chip(reminderLabel(reminder), true) {}, 1)
    }

    private fun reminderLabel(m: Int): String = when {
        m < 0 -> getString(R.string.reminder_none)
        m == 0 -> getString(R.string.reminder_at_time)
        m % 1440 == 0 -> resources.getQuantityString(R.plurals.days_before, m / 1440, m / 1440)
        m % 60 == 0 -> getString(R.string.hours_before, m / 60)
        else -> getString(R.string.minutes_before, m)
    }

    private fun drawTimes() {
        timesBox.removeAllViews()
        // The locale's digits too (၂၆ in Myanmar, like the grid and the time), not java.time's default ASCII ones.
        val dateFmt = { d: LocalDate -> DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(loc, if (d.year == LocalDate.now().year) "EEEdMMM" else "EEEdMMMyyyy"), loc)
            .withDecimalStyle(DecimalStyle.of(loc)).format(d) }
        fun timeText(t: LocalTime) = DateFormat.getTimeFormat(this).format(java.util.Date(LocalDateTime.of(LocalDate.now(), t).atZone(zone).toInstant().toEpochMilli()))
        fun line(label: Int, date: LocalDate, time: LocalTime, onDate: (LocalDate) -> Unit, onTime: (LocalTime) -> Unit) = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, 0)
            addView(NxKit.text(this@EventActivity, getString(label), 14f, c.muted), LinearLayout.LayoutParams(dp(48), ViewGroup.LayoutParams.WRAP_CONTENT))
            // The date takes the room left beside the time, so the time chip keeps its full width.
            addView(chip(dateFmt(date), false) {
                DatePickerDialog(this@EventActivity, { _, y, m, d -> onDate(LocalDate.of(y, m + 1, d)); fixOrder(); drawTimes() },
                    date.year, date.monthValue - 1, date.dayOfMonth).show()
            }.apply { layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f).apply { marginEnd = dp(8) } })
            if (!allDay) addView(chip(timeText(time), false) {
                TimePickerDialog(this@EventActivity, { _, h, mi -> onTime(LocalTime.of(h, mi)); fixOrder(); drawTimes() },
                    time.hour, time.minute, DateFormat.is24HourFormat(this@EventActivity)).show()
            })
        }
        timesBox.addView(line(R.string.starts, startDate, startTime, {
            // Moving the start keeps the length, like stock calendars.
            val len = java.time.Duration.between(startDate.atTime(startTime), endDate.atTime(endTime))
            startDate = it; val e = startDate.atTime(startTime).plus(len); endDate = e.toLocalDate(); endTime = e.toLocalTime()
        }, {
            val len = java.time.Duration.between(startDate.atTime(startTime), endDate.atTime(endTime))
            startTime = it; val e = startDate.atTime(startTime).plus(len); endDate = e.toLocalDate(); endTime = e.toLocalTime()
        }))
        timesBox.addView(line(R.string.ends, endDate, endTime, { endDate = it }, { endTime = it }))
    }

    /** The end never comes before the start. */
    private fun fixOrder() {
        if (allDay) { if (endDate < startDate) endDate = startDate; return }
        if (!endDate.atTime(endTime).isAfter(startDate.atTime(startTime))) {
            val e = startDate.atTime(startTime).plusHours(1); endDate = e.toLocalDate(); endTime = e.toLocalTime()
        }
    }

    // -- Save / delete --------------------------------------------------------------------------------------------------

    private fun save() {
        fixOrder()
        val (start, end) = if (allDay) Dates.utcMidnight(startDate) to Dates.utcMidnight(endDate.plusDays(1))
            else Dates.localMs(startDate.atTime(startTime), zone) to Dates.localMs(endDate.atTime(endTime), zone)
        val e = Event(eventId, calendarId, title.text.toString().trim(), allDay, start, end, location.text.toString().trim(),
            notes.text.toString().trim(), rrule, reminder)
        worker.execute {
            val saved = Cal.save(this, e)
            runOnUiThread {
                if (saved == null) Toast.makeText(this, R.string.save_failed, Toast.LENGTH_SHORT).show()
                else { setResult(RESULT_OK); finish() }
            }
        }
    }

    private fun confirmDelete() {
        val eid = eventId ?: return
        AlertDialog.Builder(this)
            .setTitle(R.string.delete_event_q)
            .setMessage(if (rrule.isNullOrEmpty()) R.string.delete_event_body else R.string.delete_event_body_repeat)
            .setPositiveButton(R.string.delete) { _, _ ->
                worker.execute { Cal.delete(this, eid); runOnUiThread { setResult(RESULT_OK); finish() } }
            }
            .setNegativeButton(R.string.cancel, null).show()
    }

    companion object {
        const val EXTRA_ID = "dev.nx1.calendar.EVENT_ID"
        const val EXTRA_DAY = "dev.nx1.calendar.DAY"
    }
}
