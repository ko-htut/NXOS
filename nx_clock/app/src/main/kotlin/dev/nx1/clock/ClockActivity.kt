package dev.nx1.clock

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.icu.text.TimeZoneNames
import android.icu.util.ULocale
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.AlarmClock
import android.text.Editable
import android.text.TextWatcher
import android.text.format.DateFormat
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import dev.nx1.common.NxColors
import dev.nx1.common.NxKit
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * NX Clock (NX core app A2): Alarm, Timer, Stopwatch and World clock tabs over an NX bottom bar, in the theme pack's
 * colours and font, sized for 320 × 584 dp. Also answers the AlarmClock intents (set alarm / timer, show alarms) so
 * the assistant, Settings and other apps can use it.
 */
class ClockActivity : Activity() {
    private lateinit var c: NxColors
    private var tab = 0
    private lateinit var content: FrameLayout
    private val handler = Handler(Looper.getMainLooper())
    /** Refreshes the moving parts of the current tab. */
    private var tick: (() -> Unit)? = null
    private val ticker = object : Runnable {
        override fun run() {
            tick?.invoke()
            handler.postDelayed(this, if (tab == 2 && swRunning()) 37 else 250)
        }
    }
    /** Alarm whose sound is being picked (the ringtone picker returns to onActivityResult). */
    private var pickingFor = -1

    private fun dp(v: Number) = NxKit.dp(this, v.toFloat())
    private val loc get() = resources.configuration.locales[0]
    private val is24 get() = DateFormat.is24HourFormat(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tab = savedInstanceState?.getInt("tab") ?: getPreferences(MODE_PRIVATE).getInt("tab", 0)
        Timers.channels(this)
        if (handle(intent)) return
        build()
        askNotifications()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (!handle(intent)) build()
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putInt("tab", tab)
    }

    override fun onResume() {
        super.onResume()
        if (::content.isInitialized) showTab()
        handler.post(ticker)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(ticker)
        getPreferences(MODE_PRIVATE).edit().putInt("tab", tab).apply()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        build()
    }

    /** Alarms and the timer ring through notifications: ask once (the person answers on the phone). */
    private fun askNotifications() {
        val p = getPreferences(MODE_PRIVATE)
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED && !p.getBoolean("asked", false)) {
            p.edit().putBoolean("asked", true).apply()
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    // -- AlarmClock intents ---------------------------------------------------------------------------------------------

    /** Handles the intent; true when the activity finished (SKIP_UI). */
    private fun handle(i: Intent?): Boolean {
        when (i?.action) {
            SHOW_ALARMS, AlarmClock.ACTION_SHOW_ALARMS -> tab = 0
            SHOW_TIMERS, AlarmClock.ACTION_SHOW_TIMERS -> tab = 1
            AlarmClock.ACTION_SET_ALARM -> {
                tab = 0
                if (!i.hasExtra(AlarmClock.EXTRA_HOUR)) { ensureBuilt(); newAlarm(); return false }
                val days = i.getIntegerArrayListExtra(AlarmClock.EXTRA_DAYS).orEmpty()
                    .fold(0) { acc, d -> acc or (1 shl Alarm.dayBit(d)) }
                val alarm = Alarm(Alarms.newId(this), i.getIntExtra(AlarmClock.EXTRA_HOUR, 7).coerceIn(0, 23),
                    i.getIntExtra(AlarmClock.EXTRA_MINUTES, 0).coerceIn(0, 59), days,
                    label = i.getStringExtra(AlarmClock.EXTRA_MESSAGE).orEmpty(),
                    vibrate = i.getBooleanExtra(AlarmClock.EXTRA_VIBRATE, true),
                    sound = i.getStringExtra(AlarmClock.EXTRA_RINGTONE)?.takeIf { it != AlarmClock.VALUE_RINGTONE_SILENT })
                Alarms.put(this, alarm)
                Toast.makeText(this, getString(R.string.alarm_set_for, time(alarm.hour, alarm.minute)), Toast.LENGTH_SHORT).show()
                if (i.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI, false)) { finish(); return true }
            }
            AlarmClock.ACTION_SET_TIMER -> {
                tab = 1
                val seconds = i.getIntExtra(AlarmClock.EXTRA_LENGTH, 0)
                if (seconds > 0) {
                    Timers.start(this, seconds * 1000L)
                    if (i.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI, false)) { finish(); return true }
                }
            }
            AlarmClock.ACTION_DISMISS_ALARM -> RingService.current?.let { RingService.send(this, RingService.ACTION_DISMISS) }
            AlarmClock.ACTION_SNOOZE_ALARM -> RingService.current?.let { RingService.send(this, RingService.ACTION_SNOOZE) }
        }
        return false
    }

    // -- Shell ----------------------------------------------------------------------------------------------------------

    private fun ensureBuilt() { if (!::content.isInitialized) build() }

    private fun build() {
        c = NxColors(this)
        NxKit.edgeToEdge(this, c)
        content = FrameLayout(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(c.page)
            addView(content, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(navBar())
        }
        NxKit.padForBars(root)
        setContentView(root)
        showTab()
    }

    private val tabs = listOf(R.string.tab_alarm to R.drawable.ic_alarm, R.string.tab_timer to R.drawable.ic_timer,
        R.string.tab_stopwatch to R.drawable.ic_stopwatch, R.string.tab_world to R.drawable.ic_world)

    private fun navBar() = LinearLayout(this).apply {
        setPadding(dp(8), dp(6), dp(8), dp(6))
        setBackgroundColor(c.card)
        tabs.forEachIndexed { n, (label, icon) ->
            val on = n == tab
            addView(LinearLayout(this@ClockActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                addView(ImageView(this@ClockActivity).apply {
                    setImageDrawable(getDrawable(icon)?.mutate()?.apply { setTint(if (on) c.onSecondaryContainer else c.muted) })
                    scaleType = ImageView.ScaleType.CENTER
                    if (on) background = NxKit.rounded(c.secondaryContainer, dp(16).toFloat())
                }, LinearLayout.LayoutParams(dp(56), dp(32)))
                addView(NxKit.text(this@ClockActivity, getString(label), 12f, if (on) c.ink else c.muted,
                    if (on) NxKit.headline(this@ClockActivity) else NxKit.body(this@ClockActivity)).apply {
                    gravity = Gravity.CENTER; maxLines = 1
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(2) })
                background = NxKit.pressable(c.card, dp(16).toFloat(), c.ink)
                contentDescription = getString(label)
                setOnClickListener { if (tab != n) { tab = n; it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); build() } }
            }, LinearLayout.LayoutParams(0, dp(60), 1f))
        }
    }

    private fun showTab() {
        content.removeAllViews()
        tick = null
        content.addView(when (tab) { 0 -> alarmsTab(); 1 -> timerTab(); 2 -> stopwatchTab(); else -> worldTab() })
        tick?.invoke()
    }

    private fun title(s: Int) = NxKit.text(this, getString(s), 32f, c.ink, NxKit.headline(this)).apply {
        setPadding(dp(24), dp(20), dp(24), dp(4))
    }

    private fun pill(label: String, fill: Int, ink: Int, onClick: (View) -> Unit) = NxKit.text(this, label, 16f, ink, NxKit.headline(this)).apply {
        gravity = Gravity.CENTER
        setPadding(dp(20), 0, dp(20), 0)
        background = NxKit.pressable(fill, dp(28).toFloat(), ink)
        setOnClickListener { it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); onClick(it) }
    }

    private fun fab(onClick: () -> Unit) = ImageView(this).apply {
        setImageDrawable(getDrawable(R.drawable.ic_add)?.mutate()?.apply { setTint(c.onPrimaryContainer) })
        scaleType = ImageView.ScaleType.CENTER
        background = NxKit.pressable(c.primaryContainer, dp(20).toFloat(), c.ink)
        elevation = dp(3).toFloat()
        contentDescription = getString(R.string.add)
        setOnClickListener { onClick() }
    }

    private fun fabParams() = FrameLayout.LayoutParams(dp(60), dp(60), Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, dp(20), dp(20)) }

    // -- Time text ------------------------------------------------------------------------------------------------------

    private fun ampm(hour: Int) = java.text.DateFormatSymbols.getInstance(loc).amPmStrings[if (hour < 12) 0 else 1]

    private fun clock(hour: Int, minute: Int) = if (is24) String.format(loc, "%d:%02d", hour, minute)
        else String.format(loc, "%d:%02d", (hour + 11) % 12 + 1, minute)

    private fun time(hour: Int, minute: Int) = if (is24) clock(hour, minute) else "${clock(hour, minute)} ${ampm(hour)}"

    /** "in 7 h 12 min" until [at]. */
    private fun until(at: Long): String {
        val mins = ((at - System.currentTimeMillis() + 59_999) / 60_000).toInt()
        val d = mins / 1440; val h = mins % 1440 / 60; val m = mins % 60
        return when {
            d > 0 -> getString(R.string.in_days_hours, d, h)
            h > 0 -> getString(R.string.in_hours_minutes, h, m)
            else -> getString(R.string.in_minutes, m)
        }
    }

    /** Weekday names from Monday (bit 0) to Sunday (bit 6). */
    private fun weekdays(narrow: Boolean): List<String> {
        val s = android.icu.text.DateFormatSymbols.getInstance(loc)
            .getWeekdays(android.icu.text.DateFormatSymbols.STANDALONE,
                if (narrow) android.icu.text.DateFormatSymbols.NARROW else android.icu.text.DateFormatSymbols.ABBREVIATED)
        return (0..6).map { s[(it + 1) % 7 + 1] }
    }

    /** Day bits in the order the week starts here (Sunday or Monday first). */
    private fun weekOrder(): List<Int> {
        val first = Alarm.dayBit(Calendar.getInstance(loc).firstDayOfWeek)
        return (0..6).map { (first + it) % 7 }
    }

    private fun daysText(a: Alarm): String = when (a.days) {
        0 -> {
            val next = a.copy(enabled = true, snoozedUntil = 0).next(System.currentTimeMillis()) ?: 0
            val today = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
            getString(if (Calendar.getInstance().apply { timeInMillis = next }.get(Calendar.DAY_OF_YEAR) == today) R.string.today else R.string.tomorrow)
        }
        0x7F -> getString(R.string.every_day)
        0x1F -> getString(R.string.weekdays)
        0x60 -> getString(R.string.weekends)
        else -> weekOrder().filter { a.days and (1 shl it) != 0 }.joinToString(", ") { weekdays(false)[it] }
    }

    // -- Alarms ---------------------------------------------------------------------------------------------------------

    private fun cal(at: Long) = Calendar.getInstance().apply { timeInMillis = at }
    private fun timeAt(at: Long) = cal(at).let { time(it.get(Calendar.HOUR_OF_DAY), it.get(Calendar.MINUTE)) }
    private fun dayName(at: Long) = weekdays(false)[Alarm.dayBit(cal(at).get(Calendar.DAY_OF_WEEK))]

    private fun alarmsTab(): View {
        val now = System.currentTimeMillis()
        val alarms = Alarms.all(this)
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), 0, dp(16), dp(96)) }

        // Title with the settings button.
        column.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(title(R.string.tab_alarm).apply { setPadding(dp(8), dp(20), 0, dp(8)) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(ImageView(this@ClockActivity).apply {
                setImageDrawable(getDrawable(R.drawable.ic_tune)?.mutate()?.apply { setTint(c.ink) })
                scaleType = ImageView.ScaleType.CENTER
                contentDescription = getString(R.string.alarm_settings)
                background = NxKit.pressable(c.card, dp(20).toFloat(), c.ink)
                setOnClickListener { settingsSheet() }
            }, LinearLayout.LayoutParams(dp(40), dp(40)).apply { topMargin = dp(12) })
        })

        // Hero: the next alarm, with Skip / Turn off.
        val heroTime = NxKit.text(this, "", 44f, c.onPrimaryContainer, NxKit.headline(this))
        val heroSub = NxKit.text(this, "", 14f, c.onPrimaryContainer)
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(16), dp(22), dp(18))
            background = NxKit.rounded(c.primaryContainer, dp(28).toFloat())
            addView(NxKit.text(this@ClockActivity, getString(R.string.next_alarm_title), 13f, c.onPrimaryContainer, NxKit.headline(this@ClockActivity)).apply { alpha = .75f })
            addView(heroTime); addView(heroSub)
        }
        val up = Alarms.upcoming(this)
        if (up != null) {
            val first = up.second.first()
            hero.addView(LinearLayout(this).apply {
                setPadding(0, dp(12), 0, 0)
                addView(pill(getString(if (first.days == 0 && first.snoozedUntil <= now) R.string.turn_off else R.string.skip_once),
                    c.onPrimaryContainer, c.primaryContainer) {
                    up.second.forEach { Alarms.skipNext(this@ClockActivity, it.id) }; showTab()
                }.apply { textSize = 14f }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36)))
            })
        }
        column.addView(hero, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) })

        // Quick alarms (a nap): one-time alarms from now.
        column.addView(NxKit.text(this, getString(R.string.quick), 14f, c.muted, NxKit.headline(this)).apply { setPadding(dp(8), dp(14), 0, dp(6)) })
        column.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            listOf(15, 30, 60, 120).forEach { mins ->
                addView(pill(if (mins < 60) getString(R.string.plus_minutes, mins) else getString(R.string.plus_hours, mins / 60), c.card, c.ink) {
                    quickAlarm(mins)
                }.apply { textSize = 14f; setPadding(dp(4), 0, dp(4), 0) }, LinearLayout.LayoutParams(0, dp(38), 1f).apply { if (mins > 15) marginStart = dp(6) })
            }
        })

        if (alarms.isEmpty()) column.addView(NxKit.text(this, getString(R.string.no_alarms), 15f, c.muted).apply {
            gravity = Gravity.CENTER; setPadding(dp(16), dp(40), dp(16), dp(16))
        }) else column.addView(NxKit.text(this, getString(R.string.all_alarms), 14f, c.muted, NxKit.headline(this)).apply { setPadding(dp(8), dp(14), 0, dp(8)) })
        alarms.forEach { column.addView(alarmCard(it, now), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }) }

        tick = {
            val u = Alarms.upcoming(this)
            if (u == null) {
                heroTime.text = getString(R.string.no_upcoming); heroTime.textSize = 24f
                heroSub.text = getString(R.string.no_upcoming_hint)
            } else {
                heroTime.text = timeAt(u.first); heroTime.textSize = 44f
                heroSub.text = listOf("${dayName(u.first)} · ${until(u.first)}", u.second.first().label).filter { it.isNotEmpty() }.joinToString(" · ")
            }
        }
        return FrameLayout(this).apply {
            addView(ScrollView(this@ClockActivity).apply { isVerticalScrollBarEnabled = false; addView(column) })
            addView(fab { newAlarm() }, fabParams())
        }
    }

    private fun alarmCard(a: Alarm, now: Long): View {
        val snoozed = a.snoozedUntil > now
        val on = a.enabled || snoozed
        val ink = if (on) c.ink else c.muted
        val top = LinearLayout(this).apply {
            gravity = Gravity.BOTTOM
            addView(TextView(this@ClockActivity).apply {
                text = clock(a.hour, a.minute); textSize = 40f; setTextColor(ink); typeface = NxKit.headline(this@ClockActivity)
                setOnClickListener { pickTime(a.hour, a.minute) { h, m -> Alarms.put(this@ClockActivity, a.copy(hour = h, minute = m, enabled = true, snoozedUntil = 0, skip = 0)); showTab() } }
            })
            if (!is24) addView(NxKit.text(this@ClockActivity, ampm(a.hour), 16f, ink, NxKit.headline(this@ClockActivity)).apply { setPadding(dp(6), 0, 0, dp(8)) })
            addView(View(this@ClockActivity), LinearLayout.LayoutParams(0, 1, 1f))
            addView(Switch(this@ClockActivity).apply {
                isChecked = a.enabled
                contentDescription = getString(R.string.alarm)
                setOnCheckedChangeListener { _, checked ->
                    Alarms.put(this@ClockActivity, a.copy(enabled = checked, snoozedUntil = 0, skip = 0))
                    if (checked) Alarms.get(this@ClockActivity, a.id)?.next(System.currentTimeMillis())?.let {
                        Toast.makeText(this@ClockActivity, getString(R.string.alarm_rings, until(it)), Toast.LENGTH_SHORT).show()
                    }
                    showTab()
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        }
        // Days: the week's letters, the alarm's days in the primary colour; or "Once · Tomorrow".
        val days = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        if (a.days == 0) days.addView(NxKit.text(this, getString(R.string.once) + " · " + daysText(a), 14f, c.muted))
        else weekOrder().forEach { bit ->
            val set = a.days and (1 shl bit) != 0
            days.addView(NxKit.text(this, weekdays(true)[bit], 13f, if (set && on) c.onSecondaryContainer else c.muted,
                if (set) NxKit.headline(this) else NxKit.body(this)).apply {
                gravity = Gravity.CENTER
                if (set) background = NxKit.rounded(if (on) c.secondaryContainer else c.page, dp(12).toFloat())
            }, LinearLayout.LayoutParams(dp(24), dp(24)).apply { marginEnd = dp(4) })
        }
        val status = when {
            snoozed -> getString(R.string.snoozed_until, timeAt(a.snoozedUntil))
            a.skipping(now) -> getString(R.string.skipping, dayName(a.skip) + " " + timeAt(a.skip))
            else -> null
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(10), dp(16), dp(14))
            background = NxKit.pressable(if (on) c.card else c.cardHigh, dp(24).toFloat(), c.ink)
            if (a.label.isNotEmpty()) addView(NxKit.text(this@ClockActivity, a.label, 15f, ink, NxKit.headline(this@ClockActivity)).apply { setPadding(0, dp(4), 0, 0) })
            addView(top)
            addView(days)
            status?.let {
                addView(NxKit.text(this@ClockActivity, it, 13f, c.onTertiaryContainer, NxKit.headline(this@ClockActivity)).apply {
                    setPadding(dp(10), dp(4), dp(10), dp(4))
                    background = NxKit.rounded(c.tertiaryContainer, dp(12).toFloat())
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })
            }
            setOnClickListener { editAlarm(a) }
        }
    }

    private fun pickTime(hour: Int, minute: Int, done: (Int, Int) -> Unit) {
        TimePickerDialog(this, { _, h, m -> done(h, m) }, hour, minute, is24).show()
    }

    private fun newAlarm() {
        val now = Calendar.getInstance()
        pickTime((now.get(Calendar.HOUR_OF_DAY) + 1) % 24, 0) { h, m ->
            val a = Alarm(Alarms.newId(this), h, m)
            Alarms.put(this, a)
            a.next(System.currentTimeMillis())?.let { Toast.makeText(this, getString(R.string.alarm_rings, until(it)), Toast.LENGTH_SHORT).show() }
            showTab()
        }
    }

    /** A one-time alarm [minutes] from now (a nap). */
    private fun quickAlarm(minutes: Int) {
        val at = cal(System.currentTimeMillis() + minutes * 60_000L)
        val a = Alarm(Alarms.newId(this), at.get(Calendar.HOUR_OF_DAY), at.get(Calendar.MINUTE), label = getString(R.string.quick_label))
        Alarms.put(this, a)
        Toast.makeText(this, getString(R.string.alarm_set_for, time(a.hour, a.minute)), Toast.LENGTH_SHORT).show()
        showTab()
    }

    private fun editAlarm(start: Alarm) {
        var a = start
        var skip = start.skipping(System.currentTimeMillis())
        val view = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(8), dp(24), 0) }
        // Days, with quick sets.
        view.addView(NxKit.text(this, getString(R.string.repeat), 14f, c.muted))
        val days = LinearLayout(this).apply { setPadding(0, dp(8), 0, dp(8)) }
        val names = weekdays(true)
        fun paintDays() {
            for (k in 0 until days.childCount) {
                val bit = days.getChildAt(k).tag as Int
                val set = a.days and (1 shl bit) != 0
                (days.getChildAt(k) as TextView).apply {
                    setTextColor(if (set) c.onPrimary else c.ink)
                    background = NxKit.rounded(if (set) c.primary else c.cardHigh, dp(18).toFloat())
                }
            }
        }
        weekOrder().forEachIndexed { n, bit ->
            days.addView(NxKit.text(this, names[bit], 14f, c.ink, NxKit.headline(this)).apply {
                tag = bit; gravity = Gravity.CENTER
                setOnClickListener { a = a.copy(days = a.days xor (1 shl bit)); paintDays() }
            }, LinearLayout.LayoutParams(0, dp(36), 1f).apply { if (n > 0) marginStart = dp(4) })
        }
        paintDays()
        view.addView(days)
        view.addView(LinearLayout(this).apply {
            setPadding(0, 0, 0, dp(8))
            listOf(R.string.once to 0, R.string.weekdays to 0x1F, R.string.every_day to 0x7F).forEachIndexed { n, (label, set) ->
                addView(NxKit.text(this@ClockActivity, getString(label), 13f, c.onSecondaryContainer, NxKit.headline(this@ClockActivity)).apply {
                    gravity = Gravity.CENTER; setPadding(dp(10), 0, dp(10), 0)
                    background = NxKit.pressable(c.secondaryContainer, dp(14).toFloat(), c.ink)
                    setOnClickListener { a = a.copy(days = set); paintDays() }
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(30)).apply { if (n > 0) marginStart = dp(6) })
            }
        })
        // Label
        val label = EditText(this).apply { hint = getString(R.string.label); setText(a.label); setSingleLine(); textSize = 16f }
        view.addView(label)
        // Sound
        view.addView(NxKit.text(this, getString(R.string.sound_is, soundTitle(a.sound)), 16f, c.ink).apply {
            setPadding(0, dp(14), 0, dp(10))
            setOnClickListener {
                pickingFor = a.id
                Alarms.put(this@ClockActivity, a.copy(label = label.text.toString()))
                startActivityForResult(Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, a.sound?.let(Uri::parse)
                        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)), PICK_SOUND)
            }
        })
        fun switchRow(text: Int, checked: Boolean, onChange: (Boolean) -> Unit) = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(4))
            addView(NxKit.text(this@ClockActivity, getString(text), 16f, c.ink), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(Switch(this@ClockActivity).apply { isChecked = checked; setOnCheckedChangeListener { _, v -> onChange(v) } })
        }
        view.addView(switchRow(R.string.vibrate, a.vibrate) { a = a.copy(vibrate = it) })
        if (start.days != 0 && start.enabled) view.addView(switchRow(R.string.skip_next, skip) { skip = it })
        AlertDialog.Builder(this)
            .setTitle(time(a.hour, a.minute))
            .setView(ScrollView(this).apply { addView(view) })
            .setPositiveButton(R.string.done) { _, _ ->
                Alarms.put(this, a.copy(label = label.text.toString().trim()))
                if (a.days != 0 && a.enabled && skip != start.skipping(System.currentTimeMillis())) Alarms.skipNext(this, a.id, skip)
                showTab()
            }
            .setNegativeButton(R.string.delete) { _, _ -> Alarms.remove(this, a.id); showTab() }
            .setNeutralButton(android.R.string.cancel, null)
            .show()
    }

    /** Alarm settings: snooze length, ring time, gradual volume, the upcoming notice and the alarm volume. */
    private fun settingsSheet() {
        val view = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(8), dp(24), dp(8)) }
        fun choices(title: Int, key: String, current: Int, values: List<Int>) {
            view.addView(NxKit.text(this, getString(title), 14f, c.muted).apply { setPadding(0, dp(10), 0, dp(6)) })
            val row = LinearLayout(this)
            fun paint() {
                val now = Alarms.prefs(this).getInt(key, current)
                for (k in 0 until row.childCount) (row.getChildAt(k) as TextView).apply {
                    val on = values[k] == now
                    setTextColor(if (on) c.onPrimary else c.ink)
                    background = NxKit.rounded(if (on) c.primary else c.cardHigh, dp(16).toFloat())
                }
            }
            values.forEachIndexed { n, v ->
                row.addView(NxKit.text(this, String.format(loc, "%d", v), 14f, c.ink, NxKit.headline(this)).apply {
                    gravity = Gravity.CENTER
                    setOnClickListener { Alarms.setting(this@ClockActivity, key, v); paint() }
                }, LinearLayout.LayoutParams(0, dp(34), 1f).apply { if (n > 0) marginStart = dp(6) })
            }
            paint()
            view.addView(row)
        }
        choices(R.string.snooze_length, "snoozeMinutes", 10, listOf(5, 10, 15, 20, 30))
        choices(R.string.ring_length, "ringMinutes", 10, listOf(5, 10, 15, 20))
        fun toggle(title: Int, key: String, checked: Boolean) = view.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, 0)
            addView(NxKit.text(this@ClockActivity, getString(title), 16f, c.ink), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(Switch(this@ClockActivity).apply { isChecked = checked; setOnCheckedChangeListener { _, v -> Alarms.setting(this@ClockActivity, key, v) } })
        })
        toggle(R.string.gradual_volume, "gradual", Alarms.gradual(this))
        toggle(R.string.upcoming_notice, "upcoming", Alarms.upcomingNotice(this))
        // Alarm volume (the alarm stream).
        val audio = getSystemService(android.media.AudioManager::class.java)
        view.addView(NxKit.text(this, getString(R.string.alarm_volume), 14f, c.muted).apply { setPadding(0, dp(14), 0, dp(2)) })
        view.addView(android.widget.SeekBar(this).apply {
            max = audio.getStreamMaxVolume(android.media.AudioManager.STREAM_ALARM)
            min = audio.getStreamMinVolume(android.media.AudioManager.STREAM_ALARM)
            progress = audio.getStreamVolume(android.media.AudioManager.STREAM_ALARM)
            setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: android.widget.SeekBar?, v: Int, fromUser: Boolean) {
                    if (fromUser) audio.setStreamVolume(android.media.AudioManager.STREAM_ALARM, v, android.media.AudioManager.FLAG_PLAY_SOUND)
                }
                override fun onStartTrackingTouch(s: android.widget.SeekBar?) {}
                override fun onStopTrackingTouch(s: android.widget.SeekBar?) {}
            })
        })
        AlertDialog.Builder(this).setTitle(R.string.alarm_settings).setView(ScrollView(this).apply { addView(view) })
            .setPositiveButton(R.string.done) { _, _ -> showTab() }.show()
    }

    private fun soundTitle(uri: String?): String = runCatching {
        val u = uri?.let(Uri::parse) ?: RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
        RingtoneManager.getRingtone(this, u)?.getTitle(this)
    }.getOrNull() ?: getString(R.string.default_sound)

    @Deprecated("Ringtone picker result")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != PICK_SOUND || resultCode != RESULT_OK || pickingFor < 0) return
        @Suppress("DEPRECATION")
        val uri = data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        val a = Alarms.get(this, pickingFor) ?: return
        val default = uri == null || uri == RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        Alarms.put(this, a.copy(sound = if (default) null else uri.toString()))
        pickingFor = -1
        showTab()
        Alarms.get(this, a.id)?.let { editAlarm(it) }
    }

    // -- Timer ----------------------------------------------------------------------------------------------------------

    private var timerInput = ""

    private fun hms(ms: Long, centis: Boolean = false): String {
        val total = if (centis) ms / 10 else (ms + 999) / 1000  // timers round up, so 0 shows only at the end
        val s = if (centis) total / 100 else total
        val h = s / 3600; val m = s % 3600 / 60; val sec = s % 60
        val base = if (h > 0) String.format(loc, "%d:%02d:%02d", h, m, sec) else String.format(loc, "%d:%02d", m, sec)
        return if (centis) base + String.format(loc, ".%02d", total % 100) else base
    }

    private fun timerTab(): View {
        val s = Timers.state(this)
        return if (s.status == Timers.Status.IDLE) timerSetup(s) else timerRunning()
    }

    private fun timerSetup(s: Timers.State): View {
        val display = TextView(this).apply {
            gravity = Gravity.CENTER; textSize = 44f; typeface = NxKit.headline(this@ClockActivity)
        }
        fun paint() {
            val d = timerInput.padStart(6, '0')
            display.text = getString(R.string.timer_entry, d.substring(0, 2), d.substring(2, 4), d.substring(4))  // "00h 00m 00s"; Myanmar "၀၀:၀၀:၀၀"
                .replace(Regex("[0-9]")) { r -> String.format(loc, "%d", r.value.toInt()) }
            display.setTextColor(if (timerInput.isEmpty()) c.muted else c.ink)
        }
        paint()
        val presets = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(dp(16), 0, dp(16), 0)
            val last = s.duration
            (listOf(60_000L, 300_000L, 600_000L) + listOfNotNull(last.takeIf { it > 0 && it !in listOf(60_000L, 300_000L, 600_000L) }))
                .forEachIndexed { n, ms ->
                    addView(pill(hms(ms), c.card, c.ink) { Timers.start(this@ClockActivity, ms); showTab() },
                        LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36)).apply { if (n > 0) marginStart = dp(8) })
                }
        }
        val keys = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), 0, dp(24), 0) }
        listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("00", "0", "⌫")).forEachIndexed { r, row ->
            keys.addView(LinearLayout(this).apply {
                row.forEachIndexed { k, key ->
                    val back = key == "⌫"
                    addView(NxKit.text(this@ClockActivity, if (back) key else key.replace(Regex("[0-9]")) { String.format(loc, "%d", it.value.toInt()) },
                        24f, if (back) c.onSecondaryContainer else c.ink, NxKit.headline(this@ClockActivity)).apply {
                        gravity = Gravity.CENTER
                        if (back) contentDescription = getString(R.string.delete)
                        background = NxKit.pressable(if (back) c.secondaryContainer else c.cardHigh, dp(24).toFloat(), c.ink)
                        setOnClickListener {
                            it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            timerInput = when {
                                back -> timerInput.dropLast(1)
                                timerInput.isEmpty() && key.startsWith("0") -> ""
                                else -> (timerInput + key).take(6)
                            }
                            paint()
                        }
                        if (back) setOnLongClickListener { timerInput = ""; paint(); true }
                    }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { if (k > 0) marginStart = dp(10) })
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)).apply { if (r > 0) topMargin = dp(8) })
        }
        val startButton = pill(getString(R.string.start), c.primary, c.onPrimary) {
            val d = timerInput.padStart(6, '0')
            val ms = (d.substring(0, 2).toLong() * 3600 + d.substring(2, 4).toLong() * 60 + d.substring(4).toLong()) * 1000
            if (ms > 0) { timerInput = ""; Timers.start(this, ms); showTab() }
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(title(R.string.tab_timer))
            addView(View(this@ClockActivity), LinearLayout.LayoutParams(0, 0, 1f))
            addView(display)
            // Four presets (with the last duration) are wider than 320 dp: they scroll.
            addView(android.widget.HorizontalScrollView(this@ClockActivity).apply {
                isHorizontalScrollBarEnabled = false; isFillViewport = true; addView(presets)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8); bottomMargin = dp(16) })
            addView(keys)
            addView(View(this@ClockActivity), LinearLayout.LayoutParams(0, 0, 1f))
            addView(startButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)).apply { setMargins(dp(24), 0, dp(24), dp(16)) })
        }
    }

    private fun timerRunning(): View {
        val ring = RingView(this, c)
        val left = TextView(this).apply { gravity = Gravity.CENTER; textSize = 48f; setTextColor(c.ink); typeface = NxKit.headline(this@ClockActivity) }
        val total = NxKit.text(this, "", 14f, c.muted).apply { gravity = Gravity.CENTER }
        val dial = FrameLayout(this).apply {
            addView(ring, FrameLayout.LayoutParams(dp(236), dp(236), Gravity.CENTER))
            addView(LinearLayout(this@ClockActivity).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                addView(left); addView(total)
            }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        val paused = Timers.state(this).status == Timers.Status.PAUSED
        val buttons = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            addView(pill(getString(R.string.reset), c.card, c.ink) { Timers.reset(this@ClockActivity); showTab() },
                LinearLayout.LayoutParams(0, dp(56), 1f))
            addView(pill(getString(if (paused) R.string.resume else R.string.pause), c.primary, c.onPrimary) {
                if (paused) Timers.resume(this@ClockActivity) else Timers.pause(this@ClockActivity); showTab()
            }, LinearLayout.LayoutParams(0, dp(56), 1.3f).apply { marginStart = dp(10); marginEnd = dp(10) })
            addView(pill(getString(R.string.plus_minute), c.secondaryContainer, c.onSecondaryContainer) { Timers.addMinute(this@ClockActivity); showTab() },
                LinearLayout.LayoutParams(0, dp(56), 1f))
        }
        tick = {
            val s = Timers.state(this)
            if (s.status == Timers.Status.IDLE) showTab() else {
                val l = s.left()
                left.text = hms(l)
                total.text = hms(s.duration)
                ring.progress = if (s.duration > 0) l.toFloat() / s.duration else 0f
                left.alpha = if (s.status == Timers.Status.PAUSED && SystemClock.uptimeMillis() / 600 % 2 == 0L) .35f else 1f
            }
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(title(R.string.tab_timer))
            addView(dial, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(buttons, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(dp(20), 0, dp(20), dp(20)) })
        }
    }

    /** The timer's ring: the remaining part of the time in the primary colour over a track. */
    private class RingView(context: Context, val c: NxColors) : View(context) {
        var progress = 1f
            set(v) { field = v; invalidate() }
        private val stroke = NxKit.dp(context, 10f).toFloat()
        private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = stroke; color = c.cardHigh }
        private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = stroke; color = c.primary; strokeCap = Paint.Cap.ROUND
        }
        private val box = RectF()
        override fun onDraw(canvas: Canvas) {
            box.set(stroke, stroke, width - stroke, height - stroke)
            canvas.drawOval(box, track)
            canvas.drawArc(box, -90f, 360f * progress, false, arc)
        }
    }

    // -- Stopwatch ------------------------------------------------------------------------------------------------------

    private val sw get() = getSharedPreferences("stopwatch", MODE_PRIVATE)
    private fun swRunning() = sw.getBoolean("running", false)
    private fun swElapsed() = sw.getLong("acc", 0) + if (swRunning()) SystemClock.elapsedRealtime() - sw.getLong("start", 0) else 0
    private fun swLaps() = (sw.getString("laps", "") ?: "").split(',').mapNotNull { it.toLongOrNull() }

    private fun stopwatchTab(): View {
        val time = TextView(this).apply { gravity = Gravity.CENTER; textSize = 52f; setTextColor(c.ink); typeface = NxKit.headline(this@ClockActivity) }
        val laps = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), 0, dp(16), dp(8)) }
        val lapTimes = swLaps()
        lapTimes.withIndex().reversed().forEach { (n, total) ->
            val lap = total - (if (n > 0) lapTimes[n - 1] else 0)
            laps.addView(LinearLayout(this).apply {
                setPadding(dp(16), dp(10), dp(16), dp(10))
                addView(NxKit.text(this@ClockActivity, getString(R.string.lap_n, n + 1), 15f, c.muted), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(NxKit.text(this@ClockActivity, hms(lap, true), 15f, c.ink).apply { gravity = Gravity.END },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(NxKit.text(this@ClockActivity, hms(total, true), 15f, c.muted).apply { gravity = Gravity.END },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            })
        }
        val lapCard = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            addView(laps)
            visibility = if (lapTimes.isEmpty()) View.INVISIBLE else View.VISIBLE
        }
        val running = swRunning()
        val started = swElapsed() > 0
        val buttons = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            addView(pill(getString(if (running) R.string.lap else R.string.reset), c.card, c.ink) {
                if (running) sw.edit().putString("laps", (swLaps() + swElapsed()).joinToString(",")).apply()
                else sw.edit().clear().apply()
                showTab()
            }.apply { isEnabled = started; alpha = if (started) 1f else .4f }, LinearLayout.LayoutParams(0, dp(56), 1f))
            addView(pill(getString(if (running) R.string.pause else R.string.start), c.primary, c.onPrimary) {
                if (running) sw.edit().putBoolean("running", false).putLong("acc", swElapsed()).apply()
                else sw.edit().putBoolean("running", true).putLong("start", SystemClock.elapsedRealtime()).apply()
                showTab()
            }, LinearLayout.LayoutParams(0, dp(56), 1.4f).apply { marginStart = dp(12) })
        }
        tick = { time.text = hms(swElapsed(), true) }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(title(R.string.tab_stopwatch))
            addView(time, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(120)))
            addView(lapCard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { setMargins(dp(16), 0, dp(16), dp(12)) })
            lapCard.background = NxKit.rounded(c.card, dp(24).toFloat())
            addView(buttons, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(dp(20), 0, dp(20), dp(20)) })
        }
    }

    // -- World clock ----------------------------------------------------------------------------------------------------

    private val worldPrefs get() = getSharedPreferences("world", MODE_PRIVATE)
    private fun cities() = (worldPrefs.getString("cities", null) ?: DEFAULT_CITIES).split(',').filter { it.isNotBlank() }
    private fun saveCities(list: List<String>) = worldPrefs.edit().putString("cities", list.joinToString(",")).apply()

    private fun cityName(id: String) = runCatching { TimeZoneNames.getInstance(ULocale.forLocale(loc)).getExemplarLocationName(id) }
        .getOrNull() ?: id.substringAfterLast('/').replace('_', ' ')

    /** "Today, 1 h ahead" relative to this phone's time zone. */
    private fun relative(id: String): String {
        val now = System.currentTimeMillis()
        val diff = (TimeZone.getTimeZone(id).getOffset(now) - TimeZone.getDefault().getOffset(now)) / 60_000
        val there = Calendar.getInstance(TimeZone.getTimeZone(id)).apply { timeInMillis = now }
        val here = Calendar.getInstance().apply { timeInMillis = now }
        val dayDiff = there.get(Calendar.YEAR) * 400 + there.get(Calendar.DAY_OF_YEAR) - (here.get(Calendar.YEAR) * 400 + here.get(Calendar.DAY_OF_YEAR))
        val day = getString(when { dayDiff > 0 -> R.string.tomorrow; dayDiff < 0 -> R.string.yesterday; else -> R.string.today })
        if (diff == 0) return "$day · ${getString(R.string.same_time)}"
        val h = Math.abs(diff) / 60; val m = Math.abs(diff) % 60
        val amount = when { m == 0 -> getString(R.string.hours_n, h); h == 0 -> getString(R.string.minutes_n, m); else -> getString(R.string.hours_minutes_n, h, m) }
        return "$day · " + getString(if (diff > 0) R.string.ahead else R.string.behind, amount)
    }

    private fun worldTab(): View {
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(8), dp(24), dp(16))
            addView(TextClock(this@ClockActivity).apply {
                textSize = 56f; setTextColor(c.ink); typeface = NxKit.headline(this@ClockActivity)
                if (!is24) format12Hour = "h:mm"
            })
            addView(TextClock(this@ClockActivity).apply {
                textSize = 15f; setTextColor(c.muted); typeface = NxKit.body(this@ClockActivity)
                val f = DateFormat.getBestDateTimePattern(loc, "EEEEMMMMd")
                format12Hour = f; format24Hour = f
            })
        }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), 0, dp(16), dp(96)) }
        cities().forEach { id ->
            list.addView(LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(20), dp(14), dp(20), dp(14))
                background = NxKit.pressable(c.card, dp(24).toFloat(), c.ink)
                addView(LinearLayout(this@ClockActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(NxKit.text(this@ClockActivity, cityName(id), 18f, c.ink, NxKit.headline(this@ClockActivity)))
                    addView(NxKit.text(this@ClockActivity, relative(id), 13f, c.muted))
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(TextClock(this@ClockActivity).apply {
                    timeZone = id; textSize = 30f; setTextColor(c.ink); typeface = NxKit.headline(this@ClockActivity)
                    format12Hour = "h:mm a"; format24Hour = "H:mm"
                })
                setOnLongClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    AlertDialog.Builder(this@ClockActivity).setMessage(getString(R.string.remove_city, cityName(id)))
                        .setPositiveButton(R.string.delete) { _, _ -> saveCities(cities() - id); showTab() }
                        .setNegativeButton(android.R.string.cancel, null).show()
                    true
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
        }
        if (cities().isNotEmpty()) list.addView(NxKit.text(this, getString(R.string.city_hint), 13f, c.muted).apply { gravity = Gravity.CENTER })
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(title(R.string.tab_world)); addView(header); addView(list)
        }
        return FrameLayout(this).apply {
            addView(ScrollView(this@ClockActivity).apply { isVerticalScrollBarEnabled = false; addView(column) })
            addView(fab { addCity() }, fabParams())
        }
    }

    private fun addCity() {
        val regions = setOf("Africa", "America", "Asia", "Atlantic", "Australia", "Europe", "Indian", "Pacific")
        val zones = TimeZone.getAvailableIDs().filter { it.substringBefore('/') in regions && '/' in it }
            .map { it to cityName(it) }.distinctBy { it.second }.sortedBy { it.second.lowercase(loc) }
        fun row(z: Pair<String, String>): String {
            val off = TimeZone.getTimeZone(z.first).getOffset(System.currentTimeMillis()) / 60_000
            return String.format(loc, "%s  ·  GMT%s%d%s", z.second, if (off < 0) "−" else "+", Math.abs(off) / 60,
                if (off % 60 != 0) String.format(loc, ":%02d", Math.abs(off) % 60) else "")
        }
        var shown = zones
        val adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, shown.map { row(it) }.toMutableList())
        val list = ListView(this).apply { this.adapter = adapter }
        val search = EditText(this).apply { hint = getString(R.string.search_city); setSingleLine() }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0)
            addView(search); addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(320)))
        }
        val dialog = AlertDialog.Builder(this).setTitle(R.string.add_city).setView(box)
            .setNegativeButton(android.R.string.cancel, null).show()
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, d: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, d: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s.toString().trim().lowercase(loc)
                shown = zones.filter { q.isEmpty() || it.second.lowercase(loc).contains(q) || it.first.lowercase(Locale.ROOT).contains(q) }
                adapter.clear(); adapter.addAll(shown.map { row(it) })
            }
        })
        list.setOnItemClickListener { _, _, pos, _ ->
            val id = shown[pos].first
            if (id !in cities()) saveCities(cities() + id)
            dialog.dismiss(); showTab()
        }
    }

    companion object {
        const val SHOW_ALARMS = "dev.nx1.clock.SHOW_ALARMS"
        const val SHOW_TIMERS = "dev.nx1.clock.SHOW_TIMERS"
        private const val PICK_SOUND = 7
        private const val DEFAULT_CITIES = "Asia/Yangon,Asia/Singapore,Asia/Tokyo,Europe/London,America/New_York"
    }
}
