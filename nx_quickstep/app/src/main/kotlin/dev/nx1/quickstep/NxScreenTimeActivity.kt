package dev.nx1.quickstep

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.provider.Settings
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import java.util.Calendar
import java.util.concurrent.Executors

/**
 * NX Screen time (NX OS 1.2): how long the phone was used today and this week, when, and in which apps.
 * Built from UsageStatsManager events (PACKAGE_USAGE_STATS, granted to the platform-signed Quickstep):
 * foreground time per app from ACTIVITY_RESUMED/PAUSED, closed by screen off and keyguard;
 * unlocks from KEYGUARD_HIDDEN; notifications from NOTIFICATION_INTERRUPTION.
 */
class NxScreenTimeActivity : NxPage() {
    private class Day(val start: Long) {
        val apps = HashMap<String, Long>()
        val hours = LongArray(24)
        var unlocks = 0
        var notifications = 0
        val total get() = apps.values.sum()
    }

    private val worker = Executors.newSingleThreadExecutor()
    private var days: List<Day>? = null

    override fun onResume() {
        super.onResume()
        worker.execute {
            val loaded = runCatching { load(this) }.getOrNull()
            runOnUiThread { days = loaded; if (!isDestroyed) render() }
        }
    }

    override fun onDestroy() { worker.shutdownNow(); super.onDestroy() }

    override fun render() {
        header(getString(R.string.screen_time_title))
        val week = days
        if (week == null) {
            list.addView(note(getString(R.string.screen_time_loading)))
            return
        }
        val today = week.last()
        val average = week.dropLast(1).filter { it.total > 0 }.map { it.total }.average().takeIf { !it.isNaN() }?.toLong()

        // Hero: today's total and the comparison with the daily average.
        list.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(20), dp(20), dp(18))
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#E9F5EE"), Color.parseColor("#DCEFE4"))).apply { cornerRadius = dp(28).toFloat() }
            addView(text(getString(R.string.screen_time_today), 14f, muted))
            addView(text(duration(today.total), 36f, ink, true).apply { setPadding(0, dp(2), 0, dp(2)) })
            if (average != null && average > 0) {
                val pct = ((today.total - average) * 100 / average).toInt()
                addView(text(getString(if (pct >= 0) R.string.screen_time_above else R.string.screen_time_below,
                    kotlin.math.abs(pct), duration(average)), 13f, mint))
            }
            addView(Bars(context, today.hours.map { it.toFloat() }, (0 until 24).map { if (it % 6 == 0) hourLabel(it) else "" }, -1),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(120)).apply { topMargin = dp(14) })
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(14), 0, 0)
                addView(stat(today.unlocks.toString(), getString(R.string.screen_time_unlocks)), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(stat(today.notifications.toString(), getString(R.string.screen_time_notifications)), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(10) })
            })
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })

        section(getString(R.string.screen_time_week))
        list.addView(card(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(16), dp(18), dp(14))
            addView(text(getString(R.string.screen_time_week_total, duration(week.sumOf { it.total } / week.count { it.total > 0 }.coerceAtLeast(1))), 14f, muted))
            addView(Bars(context, week.map { it.total.toFloat() },
                week.map { dayLabel(it.start) }, week.lastIndex),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(130)).apply { topMargin = dp(10) })
        }))

        section(getString(R.string.screen_time_apps))
        val top = today.apps.entries.filter { it.value >= 60_000 }.sortedByDescending { it.value }.take(12)
        if (top.isEmpty()) {
            list.addView(card(text(getString(R.string.screen_time_none), 14f, muted).apply { setPadding(dp(18), dp(16), dp(18), dp(16)) }))
        } else {
            val most = top.first().value.toFloat()
            val rows = mutableListOf<View>()
            top.forEachIndexed { i, (pkg, ms) ->
                if (i > 0) rows += divider()
                rows += appRow(pkg, ms, ms / most)
            }
            list.addView(card(*rows.toTypedArray()))
        }
        list.addView(note(getString(R.string.screen_time_note)))
    }

    private fun stat(value: String, label: String) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(10), dp(14), dp(10))
        background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(18).toFloat() }
        addView(text(value, 20f, ink, true))
        addView(text(label, 12f, muted))
    }

    private fun appRow(pkg: String, ms: Long, share: Float): View {
        val pm = packageManager
        val info = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull()
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(18), dp(12))
            addView(ImageView(context).apply { setImageDrawable(info?.loadIcon(pm) ?: pm.defaultActivityIcon) }, LinearLayout.LayoutParams(dp(36), dp(36)))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, 0, 0)
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    addView(text(info?.loadLabel(pm)?.toString() ?: pkg, 15f, ink).apply { maxLines = 1 },
                        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    addView(text(duration(ms), 14f, muted))
                })
                // Usage bar: this app's share of the most-used app's time.
                addView(LinearLayout(context).apply {
                    weightSum = 1f
                    addView(View(context).apply {
                        background = GradientDrawable().apply { setColor(mint); cornerRadius = dp(3).toFloat() }
                    }, LinearLayout.LayoutParams(0, dp(6), share.coerceIn(0.02f, 1f)))
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            isClickable = true
            background = obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground)).run { getDrawable(0).also { recycle() } }
            setOnClickListener {
                runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", pkg, null))) }
            }
        }
    }

    /** Short weekday (M, T…) where the language has one; otherwise the day of the month, so labels never overlap. */
    private fun dayLabel(start: Long): String {
        val narrow = DateFormat.format("EEE", start).toString()
        return if (narrow.length <= 3) narrow else DateFormat.format("d", start).toString()
    }

    private fun hourLabel(h: Int): String {
        val c = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, 0) }
        return DateFormat.format(if (DateFormat.is24HourFormat(this)) "HH" else "ha", c).toString()
    }

    private fun duration(ms: Long): String {
        val minutes = ms / 60_000
        return when {
            minutes < 1 -> getString(R.string.screen_time_less_min)
            minutes < 60 -> getString(R.string.screen_time_min, minutes)
            else -> getString(R.string.screen_time_h_min, minutes / 60, minutes % 60)
        }
    }

    /** Rounded bar chart; [highlight] is drawn in NX green, the rest in soft mint. */
    private inner class Bars(context: Context, private val values: List<Float>, private val labels: List<String>, private val highlight: Int) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = muted; textSize = dp(11).toFloat(); textAlign = Paint.Align.CENTER }
        override fun onDraw(canvas: Canvas) {
            val max = values.maxOrNull()?.takeIf { it > 0 } ?: 1f
            val labelSpace = dp(18).toFloat()
            val slot = width.toFloat() / values.size
            val barW = (slot * 0.62f).coerceAtMost(dp(28).toFloat())
            val chartH = height - labelSpace
            values.forEachIndexed { i, v ->
                val cx = slot * i + slot / 2
                val h = (v / max * (chartH - dp(4))).coerceAtLeast(dp(3).toFloat())
                paint.color = if (i == highlight || (highlight < 0 && v == max && v > 0)) mint else mintSoft
                canvas.drawRoundRect(RectF(cx - barW / 2, chartH - h, cx + barW / 2, chartH), barW / 2, barW / 2, paint)
                if (labels[i].isNotEmpty()) canvas.drawText(labels[i], cx, height - dp(3).toFloat(), label)
            }
        }
    }

    companion object {
        private val IGNORED = setOf("dev.nx1.home", "dev.nx1.quickstep", "com.android.systemui", "com.android.launcher3")

        private fun startOfDay(daysAgo: Int) = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, -daysAgo)
        }.timeInMillis

        /** Seven days, oldest first; the last is today. */
        private fun load(context: Context): List<Day> {
            val usm = context.getSystemService(UsageStatsManager::class.java)
            val days = (6 downTo 0).map { Day(startOfDay(it)) }
            val now = System.currentTimeMillis()
            val events = usm.queryEvents(days.first().start, now)
            val e = UsageEvents.Event()
            var current: String? = null
            var since = 0L

            fun dayIndex(t: Long) = days.indexOfLast { it.start <= t }
            fun close(end: Long) {
                val pkg = current ?: return
                current = null
                if (pkg in IGNORED || end <= since) return
                // Split the interval at hour and day boundaries.
                var t = since
                while (t < end) {
                    val d = dayIndex(t).takeIf { it >= 0 } ?: break
                    val day = days[d]
                    val hour = ((t - day.start) / 3_600_000).toInt().coerceIn(0, 23)
                    val hourEnd = minOf(end, day.start + (hour + 1) * 3_600_000L)
                    val piece = hourEnd - t
                    day.apps[pkg] = (day.apps[pkg] ?: 0) + piece
                    day.hours[hour] += piece
                    t = hourEnd
                }
            }

            while (events.hasNextEvent()) {
                events.getNextEvent(e)
                val t = e.timeStamp
                when (e.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED -> {
                        if (current != e.packageName) { close(t); current = e.packageName; since = t }
                    }
                    UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> if (current == e.packageName) close(t)
                    UsageEvents.Event.SCREEN_NON_INTERACTIVE, UsageEvents.Event.KEYGUARD_SHOWN -> close(t)
                    UsageEvents.Event.KEYGUARD_HIDDEN -> dayIndex(t).takeIf { it >= 0 }?.let { days[it].unlocks++ }
                    12 /* NOTIFICATION_INTERRUPTION */ -> dayIndex(t).takeIf { it >= 0 }?.let { days[it].notifications++ }
                }
            }
            close(now)
            return days
        }
    }
}
