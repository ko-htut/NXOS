package dev.nx1.quickstep

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.service.dreams.DreamService
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Date
import kotlin.random.Random

/**
 * NX charging clock: the NX1's stand-in for an always-on display (the hardware has no doze/AOD).
 *
 * A screensaver shown while charging (or docked): black background, a big NX clock, the date, the battery
 * level with a charging mark and a small mascot. The block drifts to a new spot every minute so nothing stays
 * on the same pixels, and the screen is dimmed. Touch wakes the phone (non-interactive dream).
 */
class NxClockDream : DreamService() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var block: LinearLayout
    private lateinit var time: TextView
    private lateinit var date: TextView
    private lateinit var battery: TextView
    private var level = -1
    private var charging = false

    private val tick = object : Runnable {
        override fun run() {
            update()
            val now = System.currentTimeMillis()
            handler.postDelayed(this, 60_000 - now % 60_000 + 50)
        }
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) * 100 / i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            charging = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            if (::battery.isInitialized) renderBattery()
        }
    }

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        isScreenBright = false
        val accent = getColor(android.R.color.system_accent1_200)
        val soft = getColor(android.R.color.system_neutral2_300)
        block = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            addView(ImageView(context).apply { setImageResource(R.drawable.nx_mascot); alpha = 0.85f },
                LinearLayout.LayoutParams(dp(56), dp(56)))
            time = TextView(context).apply {
                textSize = 72f; setTextColor(Color.WHITE); typeface = Typeface.create("casual", Typeface.BOLD)
                fontFeatureSettings = "tnum"; includeFontPadding = false; setPadding(0, dp(8), 0, 0)
            }
            addView(time)
            date = TextView(context).apply { textSize = 16f; setTextColor(soft); setPadding(0, dp(4), 0, 0) }
            addView(date)
            battery = TextView(context).apply { textSize = 15f; setTextColor(accent); typeface = Typeface.DEFAULT_BOLD; setPadding(0, dp(14), 0, 0) }
            addView(battery)
        }
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(block, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        })
        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        handler.post(tick)
    }

    override fun onDreamingStopped() {
        handler.removeCallbacks(tick)
        super.onDreamingStopped()
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(tick)
        runCatching { unregisterReceiver(batteryReceiver) }
        super.onDetachedFromWindow()
    }

    private fun update() {
        val now = Date()
        time.text = DateFormat.format(if (DateFormat.is24HourFormat(this)) "HH:mm" else "h:mm", now)
        date.text = DateFormat.format(DateFormat.getBestDateTimePattern(resources.configuration.locales[0], "EEEMMMd"), now)
        renderBattery()
        drift()
    }

    private fun renderBattery() {
        battery.text = if (level < 0) "" else (if (charging) "⚡ " else "") + getString(R.string.dream_battery, level)
    }

    /** Moves the block to a random spot inside the screen (burn-in protection). */
    private fun drift() {
        val parent = block.parent as? FrameLayout ?: return
        parent.post {
            // Measure the block with its new text first; a stale size pushed it past the screen edge.
            val unbounded = android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED)
            block.measure(unbounded, unbounded)
            val margin = dp(16)
            val maxX = (parent.width - block.measuredWidth - 2 * margin).coerceAtLeast(0)
            val maxY = (parent.height - block.measuredHeight - 2 * margin).coerceAtLeast(0)
            block.animate().translationX((margin + Random.nextInt(maxX + 1)).toFloat())
                .translationY((margin + Random.nextInt(maxY + 1)).toFloat()).setDuration(1200).start()
        }
    }
}
