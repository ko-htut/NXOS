package dev.nx1.clock

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.CycleInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import dev.nx1.common.NxColors
import dev.nx1.common.NxKit

/**
 * Full screen while an alarm or the timer rings, also over the lock screen: a soft primary-container gradient, the
 * ringing bell with pulses, the time and date, the alarm's label, and Snooze (with its length) / Dismiss for an alarm
 * or +1 min / Stop for the timer. Closes itself when the ringing stops (from the notification too).
 */
class RingActivity : Activity() {
    private fun dp(v: Int) = NxKit.dp(this, v.toFloat())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        val ringing = RingService.current ?: run { finish(); return }
        val c = NxColors(this)
        NxKit.edgeToEdge(this, c)

        val bell = ImageView(this).apply {
            setImageDrawable(getDrawable(if (ringing.timer) R.drawable.ic_timer else R.drawable.ic_alarm)?.mutate()?.apply { setTint(c.onPrimary) })
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(30), dp(30), dp(30), dp(30))
            background = NxKit.rounded(c.primary, dp(52).toFloat())
            elevation = dp(4).toFloat()
        }
        ObjectAnimator.ofFloat(bell, View.ROTATION, 0f, 12f).apply {
            duration = 1400; interpolator = CycleInterpolator(3f); repeatCount = ObjectAnimator.INFINITE; startDelay = 300; start()
        }
        val bellBox = FrameLayout(this).apply {
            addView(Pulse(this@RingActivity, c.primary), FrameLayout.LayoutParams(dp(220), dp(220), Gravity.CENTER))
            addView(bell, FrameLayout.LayoutParams(dp(104), dp(104), Gravity.CENTER))
        }
        val time = TextClock(this).apply {
            textSize = 68f; setTextColor(c.ink); typeface = NxKit.headline(this@RingActivity); gravity = Gravity.CENTER
            if (!DateFormat.is24HourFormat(this@RingActivity)) format12Hour = "h:mm"
        }
        val date = TextClock(this).apply {
            textSize = 16f; setTextColor(c.muted); gravity = Gravity.CENTER
            val f = DateFormat.getBestDateTimePattern(resources.configuration.locales[0], "EEEEMMMMd")
            format12Hour = f; format24Hour = f
        }
        val title = NxKit.text(this, ringing.title, 24f, c.onPrimaryContainer, NxKit.headline(this)).apply {
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(8), dp(20), dp(8))
            background = NxKit.rounded(c.primaryContainer, dp(20).toFloat())
        }

        fun button(label: String, fill: Int, ink: Int, action: String) = NxKit.text(this, label, 18f, ink, NxKit.headline(this)).apply {
            gravity = Gravity.CENTER
            background = NxKit.pressable(fill, dp(32).toFloat(), ink)
            setOnClickListener { RingService.send(this@RingActivity, action); finish() }
        }
        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val (first, second) = if (ringing.timer)
                button(getString(R.string.timer_add_minute), c.secondaryContainer, c.onSecondaryContainer, RingService.ACTION_TIMER_ADD) to
                    button(getString(R.string.stop), c.primary, c.onPrimary, RingService.ACTION_STOP)
            else button(getString(R.string.snooze_n, Alarms.snoozeMinutes(this@RingActivity)), c.secondaryContainer, c.onSecondaryContainer, RingService.ACTION_SNOOZE) to
                button(getString(R.string.dismiss), c.primary, c.onPrimary, RingService.ACTION_DISMISS)
            addView(first, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(60)))
            addView(second, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64)).apply { topMargin = dp(12) })
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(c.primaryContainer, c.page, c.page))
            addView(View(this@RingActivity), LinearLayout.LayoutParams(0, 0, .6f))
            addView(time, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(date)
            addView(bellBox, LinearLayout.LayoutParams(dp(220), dp(220)).apply { topMargin = dp(8) })
            addView(title, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(View(this@RingActivity), LinearLayout.LayoutParams(0, 0, 1f))
            addView(buttons, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        NxKit.padForBars(root, dp(24))
        setContentView(root)
        RingService.listener = { runOnUiThread { if (RingService.current == null) finish() } }
    }

    override fun onDestroy() {
        if (RingService.listener != null) RingService.listener = null
        super.onDestroy()
    }

    /** Two rings growing out from the bell and fading, like sound. */
    private class Pulse(context: Context, color: Int) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.FILL }
        private var t = 0f
        private val anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1800; repeatCount = ValueAnimator.INFINITE
            addUpdateListener { t = it.animatedValue as Float; invalidate() }
        }
        override fun onAttachedToWindow() { super.onAttachedToWindow(); anim.start() }
        override fun onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow() }
        override fun onDraw(canvas: Canvas) {
            val r0 = width * .24f
            for (k in 0..1) {
                val p = (t + k * .5f) % 1f
                paint.alpha = ((1 - p) * 70).toInt()
                canvas.drawCircle(width / 2f, height / 2f, r0 + (width / 2f - r0) * p, paint)
            }
        }
    }
}
