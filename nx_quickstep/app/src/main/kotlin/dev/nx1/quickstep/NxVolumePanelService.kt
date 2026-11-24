package dev.nx1.quickstep

import android.animation.ValueAnimator
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * NX volume panel (C5): replaces the stock full-screen volume bottom sheet.
 *
 * One UI / HyperOS pattern: a compact card at the volume-key edge with vertical pill sliders side by side
 * (Media, Ring, Notification, Alarm), a ringer-mode switch on top and "Sound settings" below. About 45% of the
 * screen instead of all of it. Colours are Monet (follows NX Themes), light and dark.
 *
 * Opened by SystemUI's volume-dialog settings button through dev.nx1.status.NxVolumeBridge (startService).
 * Window: TYPE_VOLUME_OVERLAY (INTERNAL_SYSTEM_WINDOW). Tap outside, Back, or 6 s idle closes it.
 */
class NxVolumePanelService : Service() {
    private data class Stream(val stream: Int, val icon: Int, val label: Int)

    private val streams = listOf(
        Stream(AudioManager.STREAM_MUSIC, R.drawable.nx_vol_media, R.string.vol_media),
        Stream(AudioManager.STREAM_RING, R.drawable.nx_vol_ring, R.string.vol_ring),
        Stream(AudioManager.STREAM_NOTIFICATION, R.drawable.nx_vol_notification, R.string.vol_notification),
        Stream(AudioManager.STREAM_ALARM, R.drawable.nx_vol_alarm, R.string.vol_alarm),
    )

    private lateinit var wm: WindowManager
    private lateinit var audio: AudioManager
    private val handler = Handler(Looper.getMainLooper())
    private val idle = Runnable { dismiss() }
    private var root: FrameLayout? = null
    private var card: LinearLayout? = null
    private val pills = mutableListOf<Pill>()
    private var ringerRow: LinearLayout? = null

    private val volumeChanged = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            pills.forEach { it.syncFromSystem() }
            if (i.action == AudioManager.RINGER_MODE_CHANGED_ACTION) renderRinger()
        }
    }

    private val closeDialogs = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { dismiss() }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WindowManager::class.java)
        audio = getSystemService(AudioManager::class.java)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (root == null) show() else poke()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        removeNow()
        super.onDestroy()
    }

    // ------------------------------------------------------------------ colours (Monet, light/dark)

    private val dark get() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    private fun sys(id: Int) = getColor(id)
    private val surface get() = sys(if (dark) android.R.color.system_neutral1_900 else android.R.color.system_neutral1_50)
    private val onSurface get() = sys(if (dark) android.R.color.system_neutral1_50 else android.R.color.system_neutral1_900)
    private val muted get() = sys(if (dark) android.R.color.system_neutral2_300 else android.R.color.system_neutral2_600)
    private val track get() = sys(if (dark) android.R.color.system_accent1_800 else android.R.color.system_accent1_100)
    private val fill get() = sys(if (dark) android.R.color.system_accent1_200 else android.R.color.system_accent1_600)
    private val onFill get() = sys(if (dark) android.R.color.system_accent1_900 else android.R.color.white)

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    // ------------------------------------------------------------------ window

    private fun show() {
        val r = object : FrameLayout(this) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) { dismiss(); return true }
                if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
                    if (event.action == KeyEvent.ACTION_DOWN) {
                        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                            if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0)
                        poke()
                    }
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }
        r.setBackgroundColor(Color.argb(if (dark) 90 else 46, 0, 0, 0))
        r.setOnClickListener { dismiss() }
        r.isFocusableInTouchMode = true

        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(14), dp(14), dp(14), dp(10))
            background = GradientDrawable().apply { setColor(surface); cornerRadius = dp(28).toFloat() }
            elevation = dp(8).toFloat()
            isClickable = true  // eat taps so they don't close the panel
        }
        ringerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
            background = GradientDrawable().apply { setColor(track); cornerRadius = dp(22).toFloat() }
        }
        c.addView(ringerRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        renderRinger()

        val sliders = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(14), 0, 0) }
        pills.clear()
        streams.forEachIndexed { index, s ->
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
            val pill = Pill(s)
            pills += pill
            col.addView(pill, LinearLayout.LayoutParams(dp(50), dp(200)))
            col.addView(TextView(this).apply {
                text = getString(s.label); textSize = 12f; setTextColor(muted); gravity = Gravity.CENTER
                setPadding(0, dp(6), 0, 0); maxLines = 1
            }, LinearLayout.LayoutParams(dp(60), ViewGroup.LayoutParams.WRAP_CONTENT))
            sliders.addView(col, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { if (index > 0) marginStart = dp(2) })
        }
        c.addView(sliders, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        c.addView(TextView(this).apply {
            text = getString(R.string.vol_settings); textSize = 14f; setTextColor(fill); gravity = Gravity.CENTER
            setPadding(dp(16), dp(12), dp(16), dp(6))
            setOnClickListener {
                runCatching {
                    startActivity(Intent(Settings.ACTION_SOUND_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }.onFailure { Log.w(TAG, "sound settings", it) }
                dismiss()
            }
        })
        r.addView(c, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.END or Gravity.CENTER_VERTICAL).apply { marginEnd = dp(12) })

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, TYPE_VOLUME_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            title = "NXVolumePanel"
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            fitInsetsTypes = 0
        }
        try {
            wm.addView(r, lp)
        } catch (e: Throwable) {
            Log.e(TAG, "addView failed", e); stopSelf(); return
        }
        root = r; card = c
        r.requestFocus()
        c.alpha = 0f; c.translationX = dp(40).toFloat()
        c.animate().alpha(1f).translationX(0f).setDuration(200).setInterpolator(DecelerateInterpolator()).start()
        registerReceiver(volumeChanged, IntentFilter().apply {
            addAction("android.media.VOLUME_CHANGED_ACTION"); addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
        }, RECEIVER_NOT_EXPORTED)
        // Home, Recents and the shade close system dialogs; the NX panel goes with them (audit round 8).
        registerReceiver(closeDialogs, IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS), RECEIVER_EXPORTED)
        poke()
    }

    private fun poke() {
        handler.removeCallbacks(idle)
        handler.postDelayed(idle, 6000)
    }

    private fun dismiss() {
        val c = card ?: return removeNow()
        handler.removeCallbacks(idle)
        c.animate().alpha(0f).translationX(dp(40).toFloat()).setDuration(160).withEndAction { removeNow(); stopSelf() }.start()
    }

    private fun removeNow() {
        handler.removeCallbacks(idle)
        root?.let {
            runCatching { unregisterReceiver(volumeChanged) }
            runCatching { unregisterReceiver(closeDialogs) }
            runCatching { wm.removeViewImmediate(it) }
        }
        root = null; card = null
    }

    // ------------------------------------------------------------------ ringer mode

    private fun renderRinger() {
        val row = ringerRow ?: return
        row.removeAllViews()
        val mode = audio.ringerMode
        listOf(
            AudioManager.RINGER_MODE_NORMAL to (R.drawable.nx_vol_ring to R.string.vol_mode_ring),
            AudioManager.RINGER_MODE_VIBRATE to (R.drawable.nx_vol_vibrate to R.string.vol_mode_vibrate),
            AudioManager.RINGER_MODE_SILENT to (R.drawable.nx_vol_silent to R.string.vol_mode_silent),
        ).forEach { (m, res) ->
            val selected = m == mode
            row.addView(ImageView(this).apply {
                setImageResource(res.first)
                setColorFilter(if (selected) onFill else onSurface)
                contentDescription = getString(res.second)
                scaleType = ImageView.ScaleType.CENTER
                background = GradientDrawable().apply { setColor(if (selected) fill else Color.TRANSPARENT); cornerRadius = dp(18).toFloat() }
                setOnClickListener {
                    setRinger(m)
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    renderRinger(); pills.forEach { it.syncFromSystem() }; poke()
                }
            }, LinearLayout.LayoutParams(dp(56), dp(36)))
        }
    }

    /**
     * Like SystemUI: setRingerModeInternal (volume-controller path, STATUS_BAR_SERVICE) does not need
     * Do Not Disturb access, unlike the public setRingerMode, which refuses Silent for us.
     */
    private fun setRinger(mode: Int) {
        val internal = runCatching {
            AudioManager::class.java.getMethod("setRingerModeInternal", Int::class.javaPrimitiveType).invoke(audio, mode)
        }
        if (internal.isFailure) {
            Log.w(TAG, "setRingerModeInternal", internal.exceptionOrNull())
            try { audio.ringerMode = mode } catch (e: SecurityException) { Log.w(TAG, "ringer mode", e) }
        }
    }

    // ------------------------------------------------------------------ vertical pill slider

    private inner class Pill(val s: Stream) : View(this@NxVolumePanelService) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()
        private val max = audio.getStreamMaxVolume(s.stream).coerceAtLeast(1)
        private val min = runCatching { audio.getStreamMinVolume(s.stream) }.getOrDefault(0)
        private var level = audio.getStreamVolume(s.stream)
        private var shown = level.toFloat()
        private var anim: ValueAnimator? = null
        private val icon = getDrawable(s.icon)!!.mutate()

        init {
            contentDescription = getString(s.label)
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        }

        private val locked get() = (s.stream == AudioManager.STREAM_RING || s.stream == AudioManager.STREAM_NOTIFICATION) &&
            audio.ringerMode != AudioManager.RINGER_MODE_NORMAL

        fun syncFromSystem() {
            val v = audio.getStreamVolume(s.stream)
            if (v != level) { level = v; animateTo(v) } else invalidate()
        }

        private fun animateTo(v: Int) {
            anim?.cancel()
            anim = ValueAnimator.ofFloat(shown, v.toFloat()).setDuration(120).apply {
                addUpdateListener { shown = it.animatedValue as Float; invalidate() }; start()
            }
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat(); val h = height.toFloat(); val r = w / 2
            alpha = if (locked) 0.4f else 1f
            rect.set(0f, 0f, w, h); paint.color = track
            canvas.drawRoundRect(rect, r, r, paint)
            val frac = (shown / max).coerceIn(0f, 1f)
            val top = h - (h - w) * frac - w  // the fill is at least one circle tall, so the icon always sits on it
            if (frac > 0f) {
                rect.set(0f, top, w, h); paint.color = fill
                canvas.drawRoundRect(rect, r, r, paint)
            }
            val size = dp(24); val cx = (w / 2).toInt(); val cy = (h - w / 2).toInt()
            icon.setBounds(cx - size / 2, cy - size / 2, cx + size / 2, cy + size / 2)
            icon.setTint(if (frac > 0f) onFill else onSurface)
            icon.draw(canvas)
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            if (locked) { if (e.action == MotionEvent.ACTION_UP) poke(); return true }
            when (e.action) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    parent.requestDisallowInterceptTouchEvent(true)
                    val w = width.toFloat(); val h = height.toFloat()
                    val frac = ((h - w / 2 - e.y) / (h - w)).coerceIn(0f, 1f)
                    val v = Math.round(frac * max).coerceIn(min, max)
                    if (v != level) {
                        level = v
                        audio.setStreamVolume(s.stream, v, 0)
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    anim?.cancel(); shown = frac * max; invalidate(); poke()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    animateTo(level)
                    if (s.stream != AudioManager.STREAM_MUSIC && e.action == MotionEvent.ACTION_UP) {
                        // A short preview tone, like the stock panel.
                        audio.adjustStreamVolume(s.stream, AudioManager.ADJUST_SAME, AudioManager.FLAG_PLAY_SOUND)
                    }
                }
            }
            return true
        }
    }

    companion object {
        private const val TAG = "NXVolume"
        private const val TYPE_VOLUME_OVERLAY = 2020
    }
}
