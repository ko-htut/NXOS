package dev.nx1.calendar

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.view.GestureDetector
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.nx1.common.NxColors
import dev.nx1.common.NxKit
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.concurrent.Executors
import kotlin.math.abs

/**
 * NX Calendar (NX core app A4): a month grid (event dots, today, the chosen day) and the chosen day's events
 * below, sized for 320 × 584 dp, in the theme pack's colours. Swipe the month sideways or use the arrows; Today
 * jumps back. + and an event open [EventActivity]. Reads and writes the phone's calendars (CalendarContract).
 */
class CalendarActivity : Activity() {
    private lateinit var c: NxColors
    private var month = YearMonth.now()
    private var selected = LocalDate.now()
    private var occurrences: List<Occurrence> = emptyList()
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var generation = 0

    private val loc get() = resources.configuration.locales[0]

    /** A date format for [skeleton] in the locale, with its digits (၂၀၂၆ in Myanmar, matching the grid). */
    private fun dateFormat(skeleton: String) =
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(loc, skeleton), loc).withDecimalStyle(DecimalStyle.of(loc))
    private val zone get() = ZoneId.systemDefault()
    private fun dp(v: Number) = NxKit.dp(this, v.toFloat())
    private val granted get() = checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED &&
        checkSelfPermission(Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.getString("day")?.let { selected = LocalDate.parse(it); month = YearMonth.from(selected) }
        if (savedInstanceState == null) openDate(intent)
        if (!granted) requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR), 1)
        else NxKit.askNotificationsOnce(this)  // reminders are notifications
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openDate(intent)  // onResume draws it
    }

    /** Another app's "show this date" link (content://com.android.calendar/time/<ms>): select that day and its month. */
    private fun openDate(i: Intent?) {
        if (i?.action != Intent.ACTION_VIEW) return
        val ms = Dates.timeLinkMs(i.data?.path) ?: return
        selected = Dates.localDate(ms, zone)
        month = YearMonth.from(selected)
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putString("day", selected.toString())
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        render()
        if (requestCode == 1 && granted) NxKit.askNotificationsOnce(this)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        render()
    }

    // -- Screen ---------------------------------------------------------------------------------------------------------

    private lateinit var grid: LinearLayout
    private lateinit var dayTitle: TextView
    private lateinit var dayList: LinearLayout

    private fun render() {
        c = NxColors(this)
        NxKit.edgeToEdge(this, c)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(c.page) }
        NxKit.padForBars(root)
        if (!granted) {
            root.addView(permissionCard())
            setContentView(root)
            return
        }
        root.addView(header())
        grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(12), dp(8)) }
        root.addView(grid)
        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = NxKit.rounded(c.card, dp(28).toFloat())
            setPadding(dp(16), dp(14), dp(16), dp(8))
        }
        dayTitle = NxKit.text(this, "", 16f, c.ink, NxKit.headline(this)).apply { setPadding(dp(6), 0, 0, dp(8)) }
        dayList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        sheet.addView(dayTitle)
        sheet.addView(ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(dayList) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        val body = FrameLayout(this).apply {
            addView(sheet, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
                setMargins(dp(8), 0, dp(8), 0)
            })
            addView(ImageView(this@CalendarActivity).apply {
                setImageDrawable(getDrawable(R.drawable.ic_add)?.mutate()?.apply { setTint(c.onPrimaryContainer) })
                scaleType = ImageView.ScaleType.CENTER
                background = NxKit.pressable(c.primaryContainer, dp(20).toFloat(), c.ink)
                elevation = dp(3).toFloat()
                contentDescription = getString(R.string.new_event)
                setOnClickListener { startActivity(Intent(this@CalendarActivity, EventActivity::class.java).putExtra(EventActivity.EXTRA_DAY, selected.toString())) }
            }, FrameLayout.LayoutParams(dp(60), dp(60), Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, dp(24), dp(20)) })
        }
        root.addView(body, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        drawGrid()
        load()
    }

    private fun permissionCard() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(24), dp(48), dp(24), dp(24))
        addView(ImageView(this@CalendarActivity).apply {
            setImageDrawable(getDrawable(R.drawable.ic_calendar)?.mutate()?.apply { setTint(c.onPrimaryContainer) })
            scaleType = ImageView.ScaleType.FIT_CENTER; setPadding(dp(22), dp(22), dp(22), dp(22))
            background = NxKit.rounded(c.primaryContainer, dp(32).toFloat())
        }, LinearLayout.LayoutParams(dp(88), dp(88)))
        addView(NxKit.text(this@CalendarActivity, getString(R.string.access_title), 20f, c.ink, NxKit.headline(this@CalendarActivity)).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(20), 0, dp(8))
        })
        addView(NxKit.text(this@CalendarActivity, getString(R.string.access_body), 15f, c.muted).apply { gravity = Gravity.CENTER })
        addView(NxKit.text(this@CalendarActivity, getString(R.string.access_button), 16f, c.onPrimary, NxKit.headline(this@CalendarActivity)).apply {
            gravity = Gravity.CENTER
            background = NxKit.pressable(c.primary, dp(28).toFloat(), c.onPrimary)
            setOnClickListener { requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR), 1) }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)).apply { topMargin = dp(24) })
    }

    private lateinit var monthTitle: TextView

    private fun header() = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(20), dp(14), dp(12), dp(6))
        monthTitle = NxKit.text(this@CalendarActivity, "", 26f, c.ink, NxKit.headline(this@CalendarActivity)).apply {
            // "November 2026" next to Today and the arrows: shrink to fit rather than cut the year.
            maxLines = 1
            setAutoSizeTextTypeUniformWithConfiguration(16, 26, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
        }
        addView(monthTitle, LinearLayout.LayoutParams(0, dp(40), 1f))
        addView(NxKit.text(this@CalendarActivity, getString(R.string.today), 14f, c.onSecondaryContainer, NxKit.headline(this@CalendarActivity)).apply {
            gravity = Gravity.CENTER; setPadding(dp(14), 0, dp(14), 0)
            background = NxKit.pressable(c.secondaryContainer, dp(18).toFloat(), c.ink)
            setOnClickListener { selected = LocalDate.now(); month = YearMonth.now(); drawGrid(); load() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36)))
        listOf(R.drawable.ic_prev to -1L, R.drawable.ic_next to 1L).forEach { (icon, step) ->
            addView(ImageView(this@CalendarActivity).apply {
                setImageDrawable(getDrawable(icon)?.mutate()?.apply { setTint(c.ink) })
                scaleType = ImageView.ScaleType.CENTER
                contentDescription = getString(if (step < 0) R.string.previous_month else R.string.next_month)
                background = NxKit.pressable(c.page, dp(20).toFloat(), c.ink)
                setOnClickListener { shift(step) }
            }, LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginStart = dp(4) })
        }
    }

    private fun shift(months: Long) {
        month = month.plusMonths(months)
        selected = if (month == YearMonth.now()) LocalDate.now() else month.atDay(1)
        drawGrid(); load()
    }

    // -- Month grid -----------------------------------------------------------------------------------------------------

    private val firstDay get() = WeekFields.of(loc).firstDayOfWeek

    private fun drawGrid() {
        monthTitle.text = dateFormat("MMMMyyyy").format(month)
        grid.removeAllViews()
        // Weekday letters
        grid.addView(LinearLayout(this).apply {
            (0..6).forEach { k ->
                addView(NxKit.text(this@CalendarActivity, firstDay.plus(k.toLong()).getDisplayName(TextStyle.NARROW_STANDALONE, loc), 12f, c.muted,
                    NxKit.headline(this@CalendarActivity)).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, dp(24), 1f))
            }
        })
        val days = Dates.monthGrid(month, firstDay)
        val today = LocalDate.now()
        val byDay = HashMap<LocalDate, MutableList<Int>>()
        occurrences.forEach { o ->
            val range = Dates.days(o.begin, o.end, o.allDay, zone)
            var d = range.start
            while (d <= range.endInclusive) { byDay.getOrPut(d) { mutableListOf() } += o.color; d = d.plusDays(1) }
        }
        // Drop the sixth week when the month fits in five.
        val weeks = if (days[35].month != month.month && days[35].isAfter(month.atEndOfMonth())) 5 else 6
        for (w in 0 until weeks) {
            grid.addView(LinearLayout(this).apply {
                for (k in 0..6) addView(dayCell(days[w * 7 + k], today, byDay[days[w * 7 + k]].orEmpty()), LinearLayout.LayoutParams(0, dp(42), 1f))
            })
        }
        swipe(grid)
        showDay()
    }

    private fun dayCell(d: LocalDate, today: LocalDate, colors: List<Int>): View {
        val inMonth = YearMonth.from(d) == month
        val isToday = d == today
        val isSel = d == selected
        val num = NxKit.text(this, String.format(loc, "%d", d.dayOfMonth), 15f,
            when { isToday -> c.onPrimary; isSel -> c.onSecondaryContainer; inMonth -> c.ink; else -> c.muted.withAlpha(110) },
            if (isToday || isSel) NxKit.headline(this) else NxKit.body(this)).apply {
            gravity = Gravity.CENTER
            background = when { isToday -> NxKit.rounded(c.primary, dp(15).toFloat()); isSel -> NxKit.rounded(c.secondaryContainer, dp(15).toFloat()); else -> null }
        }
        val dots = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            colors.distinct().take(3).forEach { col ->
                addView(View(this@CalendarActivity).apply { background = NxKit.rounded(if (inMonth) col else c.line, dp(2).toFloat()) },
                    LinearLayout.LayoutParams(dp(4), dp(4)).apply { setMargins(dp(1), 0, dp(1), 0) })
            }
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(2), 0, 0)
            addView(num, LinearLayout.LayoutParams(dp(30), dp(30)))
            addView(dots, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(6)).apply { topMargin = dp(2) })
            contentDescription = dateFormat("EEEEdMMMM").format(d)
            setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                selected = d
                if (!inMonth) { month = YearMonth.from(d); drawGrid(); load() } else drawGrid()
            }
        }
    }

    private fun Int.withAlpha(a: Int) = (this and 0x00FFFFFF) or (a shl 24)

    /** Sideways swipe on the grid: next / previous month. */
    private fun swipe(v: View) {
        val detector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                if (abs(vx) > abs(vy) * 1.5f && abs(vx) > 600) { shift(if (vx < 0) 1 else -1); return true }
                return false
            }
        })
        for (i in 0 until (v as ViewGroup).childCount) {
            val row = v.getChildAt(i) as ViewGroup
            for (k in 0 until row.childCount) row.getChildAt(k).setOnTouchListener { _, e -> detector.onTouchEvent(e); false }
        }
    }

    // -- Data -----------------------------------------------------------------------------------------------------------

    private fun load() {
        val gen = ++generation
        val days = Dates.monthGrid(month, firstDay)
        val from = days.first().atStartOfDay(zone).toInstant().toEpochMilli() - 86400_000
        val to = days.last().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() + 86400_000
        worker.execute {
            val list = Cal.occurrences(this, from, to)
            main.post { if (gen == generation) { occurrences = list; drawGrid() } }
        }
    }

    private fun showDay() {
        dayTitle.text = dateFormat("EEEEdMMMM").format(selected) +
            if (selected == LocalDate.now()) " · " + getString(R.string.today) else ""
        dayList.removeAllViews()
        val items = occurrences.filter { selected in Dates.days(it.begin, it.end, it.allDay, zone) }
        if (items.isEmpty()) dayList.addView(NxKit.text(this, getString(R.string.no_events), 14f, c.muted).apply {
            setPadding(dp(6), dp(16), dp(6), dp(16))
        })
        items.forEach { o -> dayList.addView(eventRow(o), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) }) }
        dayList.addView(View(this), LinearLayout.LayoutParams(1, dp(72)))  // room above the + button
    }

    private fun whenText(o: Occurrence): String = if (o.allDay) getString(R.string.all_day) else {
        val flags = DateUtils.FORMAT_SHOW_TIME or (if (Dates.localDate(o.begin, zone) != Dates.localDate(o.end - 1, zone))
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH else 0)
        DateUtils.formatDateRange(this, o.begin, o.end, flags)
    }

    private fun eventRow(o: Occurrence) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(12), dp(10), dp(12), dp(10))
        background = NxKit.pressable(c.page, dp(18).toFloat(), c.ink)
        addView(View(this@CalendarActivity).apply { background = NxKit.rounded(o.color, dp(3).toFloat()) }, LinearLayout.LayoutParams(dp(5), dp(38)))
        addView(LinearLayout(this@CalendarActivity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
            addView(NxKit.text(this@CalendarActivity, o.title.ifEmpty { getString(R.string.no_title) }, 16f, c.ink, NxKit.headline(this@CalendarActivity)).apply {
                maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            })
            val sub = listOf(whenText(o) + if (!o.rrule.isNullOrEmpty()) "  ↻" else "", o.location).filter { it.isNotBlank() }.joinToString(" · ")
            addView(NxKit.text(this@CalendarActivity, sub, 13f, c.muted).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        setOnClickListener { startActivity(Intent(this@CalendarActivity, EventActivity::class.java).putExtra(EventActivity.EXTRA_ID, o.eventId)) }
    }
}
