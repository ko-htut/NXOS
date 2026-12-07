package dev.nx1.quickstep

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Region
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.hardware.display.DisplayManager
import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.telecom.TelecomManager
import android.text.TextPaint
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Choreographer
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.Surface
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewTreeObserver
import android.view.WindowManager
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * NX Island (prototype): a black pill that grows out of the NX1's camera notch for charging, low battery,
 * calls and the song that is playing. The idea comes from the China ROM's 「灵动岛」 (com.wtwd.dynamicIsland,
 * see work/nx-notch-china/FINDINGS.md); the code is NX's own.
 *
 * - Idle: nothing is drawn; the physical camera island is the island.
 * - Compact (ringing, call timer, music; and 3 s when plugged in): the island only widens sideways, a wing on each
 *   side, icon left, level/timer/bars right, on the status bar's clock line.
 * - Expanded (3 s: battery low, new song): a near full-width card; tile and value beside the camera, title and
 *   subtitle under it.
 * Size changes follow springs, so states can change mid-morph without a jump.
 *
 * Geometry: the NX1's real hole is a 220×68 px stadium at y 21–89, which its cutout reports since NX1Cutout 0.2.0
 * (see [hole] and work/nx-island/GEOMETRY.md). Nothing may be drawn where the hole is: there are no pixels there.
 *
 * The window is TYPE_STATUS_BAR_ADDITIONAL (needs STATUS_BAR_SERVICE): above the status bar and apps, below the
 * notification shade and the keyguard. Geometry comes from the live DisplayCutout (NX1Cutout RRO), never from px.
 * Only the pill takes touches: tap = open (in-call screen, the player, Battery Saver), long-press = hide,
 * drag down = notification shade. It hides in landscape.
 *
 * Off switch: `settings put secure nx_island_enabled 0`. Hole calibration: `settings put secure nx_island_hole l,t,r,b`.
 * Demo (shell only, DUMP): `am broadcast -a dev.nx1.quickstep.ISLAND_DEMO --es kind charging|low|ringing|call|music|calibrate|idle`.
 */
@SuppressLint("ViewConstructor")
object NxIsland {
    private const val TAG = "NXIsland"
    private const val TYPE_STATUS_BAR_ADDITIONAL = 2041
    const val SETTING = "nx_island_enabled"
    const val HOLE_SETTING = "nx_island_hole"
    private const val ACTION_DEMO = "dev.nx1.quickstep.ISLAND_DEMO"
    private const val TRANSIENT_MS = 3000L
    private const val MEDIA_STOP_GRACE_MS = 1000L

    /** Players that are video or the web: a lasting music pill would sit over the picture. */
    private val VIDEO_APPS = setOf(
        "com.google.android.youtube", "com.google.android.apps.youtube.music.tv",
        "com.android.chrome", "org.mozilla.firefox", "dev.nx1.browser", "dev.nx1.gallery",
        "com.facebook.katana", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.netflix.mediaclient",
        "com.instagram.android", "org.telegram.messenger", "com.viber.voip",
    )

    private val GREEN = Color.parseColor("#5EE08F")
    private val RED = Color.parseColor("#FF7A70")

    private val main = Handler(Looper.getMainLooper())
    private var wc: Context? = null
    private var view: IslandView? = null
    private val cleanup = mutableListOf<() -> Unit>()

    private var enabled = true
    private var landscape = false
    private var ringing = false
    private var callSince = 0L // elapsedRealtime when the call went off-hook; 0 = no call
    private var transient: Scene? = null
    private var media: MediaController? = null
    private var mediaHiddenTitle: String? = null
    private var lastTitle: String? = null
    private var demo: Scene? = null
    private val controllers = mutableMapOf<MediaController, MediaController.Callback>()

    /**
     * The island lives in the always-bound NX Quickstep process, which also draws the navigation bar: nothing in
     * here may throw out of a callback, or the NX navigation bar would go down with it.
     */
    private inline fun safe(what: String, block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            Log.e(TAG, "NX Island $what failed", t)
        }
    }

    fun attach(context: Context) = main.post {
        if (view != null) return@post
        safe("attach") {
            val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
            val c = context.createWindowContext(display, TYPE_STATUS_BAR_ADDITIONAL, null)
            wc = c
            enabled = Settings.Secure.getInt(c.contentResolver, SETTING, 1) == 1
            addWindow(c)
            listen(c)
            render()
        }
    }

    fun detach() = main.post {
        cleanup.forEach { runCatching(it) }
        cleanup.clear()
        controllers.forEach { (m, cb) -> runCatching { m.unregisterCallback(cb) } }
        controllers.clear()
        main.removeCallbacks(tick)
        main.removeCallbacks(transientEnd)
        main.removeCallbacks(mediaStopped)
        transient = null
        media = null
        demo = null
        view?.let { v -> runCatching { v.context.getSystemService(WindowManager::class.java).removeViewImmediate(v) } }
        view = null
        wc = null
    }

    // ------------------------------------------------------------------ window

    private fun addWindow(c: Context) {
        val v = IslandView(c)
        v.geometry(c.display, hole(c), reported(c))
        landscape = c.display.rotation != Surface.ROTATION_0
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, v.windowHeight, TYPE_STATUS_BAR_ADDITIONAL,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP
            title = "NXIsland"
            setFitInsetsTypes(0)
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            // Touches outside the pill pass through; a trusted overlay keeps apps below from being marked obscured.
            runCatching { WindowManager.LayoutParams::class.java.getMethod("setTrustedOverlay").invoke(this) }
        }
        runCatching { c.getSystemService(WindowManager::class.java).addView(v, lp) }
            .onSuccess { view = v; Log.i(TAG, "NX Island added, hole=${v.hole} height=${v.windowHeight}") }
            .onFailure { Log.e(TAG, "NX Island could not be added", it) }
    }

    private fun onDisplayChanged() {
        val c = wc ?: return
        val v = view ?: return
        val wasLandscape = landscape
        landscape = c.display.rotation != Surface.ROTATION_0
        if (!landscape) refreshGeometry()
        if (wasLandscape != landscape) render()
    }

    private fun refreshGeometry() {
        val c = wc ?: return
        val v = view ?: return
        val oldHeight = v.windowHeight
        v.geometry(c.display, hole(c), reported(c))
        if (v.windowHeight != oldHeight) {
            val lp = v.layoutParams as WindowManager.LayoutParams
            lp.height = v.windowHeight
            runCatching { c.getSystemService(WindowManager::class.java).updateViewLayout(v, lp) }
        }
    }

    /** The cutout Android reports (top). */
    private fun reported(c: Context): RectF = c.display.cutout?.boundingRectTop?.let { RectF(it) } ?: RectF()

    /**
     * The physical camera island, in screen px.
     *
     * Since NX1Cutout RRO 0.2.0 (NX OS super f, 2026-11-28) the NX1 reports the real hole: a 220×68 px stadium at
     * (160,21)–(380,89), checked by eye against the calibration ring. The older China value, (160,20)–(380,58), was only
     * the top of the hole (work/nx-island/GEOMETRY.md). `settings put secure nx_island_hole l,t,r,b` overrides it for
     * calibration.
     */
    private fun hole(c: Context): RectF {
        Settings.Secure.getString(c.contentResolver, HOLE_SETTING)
            ?.split(',')?.mapNotNull { it.trim().toFloatOrNull() }
            ?.takeIf { it.size == 4 && it[2] > it[0] && it[3] > it[1] }
            ?.let { return RectF(it[0], it[1], it[2], it[3]) }
        val r = c.display.cutout?.boundingRectTop ?: return RectF()
        if (r.isEmpty) return RectF()
        return RectF(r)
    }

    // ------------------------------------------------------------------ events

    private fun listen(c: Context) {
        // Settings kill switch.
        val settings = object : ContentObserver(main) {
            override fun onChange(selfChange: Boolean) {
                enabled = Settings.Secure.getInt(c.contentResolver, SETTING, 1) == 1
                render()
            }
        }
        c.contentResolver.registerContentObserver(Settings.Secure.getUriFor(SETTING), false, settings)
        cleanup += { c.contentResolver.unregisterContentObserver(settings) }
        val holeSetting = object : ContentObserver(main) {
            override fun onChange(selfChange: Boolean) = safe("hole") { refreshGeometry(); render() }
        }
        c.contentResolver.registerContentObserver(Settings.Secure.getUriFor(HOLE_SETTING), false, holeSetting)
        cleanup += { c.contentResolver.unregisterContentObserver(holeSetting) }

        // Rotation and cutout changes.
        val dm = c.getSystemService(DisplayManager::class.java)
        val displays = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(id: Int) {}
            override fun onDisplayRemoved(id: Int) {}
            override fun onDisplayChanged(id: Int) { if (id == Display.DEFAULT_DISPLAY) safe("display") { onDisplayChanged() } }
        }
        dm.registerDisplayListener(displays, main)
        cleanup += { dm.unregisterDisplayListener(displays) }

        // Power.
        val power = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, i: Intent) = safe("power") {
                when (i.action) {
                    Intent.ACTION_POWER_CONNECTED -> showTransient(chargingScene(c))
                    Intent.ACTION_BATTERY_LOW -> showTransient(batteryLowScene(c))
                }
            }
        }
        c.registerReceiver(power, IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_BATTERY_LOW)
        }, Context.RECEIVER_NOT_EXPORTED)
        cleanup += { c.unregisterReceiver(power) }

        // Calls: the audio mode needs no phone permission. Telecom sets RINGTONE while ringing and IN_CALL when
        // off-hook; VoIP apps set IN_COMMUNICATION.
        safe("audio mode") {
            val audio = c.getSystemService(AudioManager::class.java)
            val modes = AudioManager.OnModeChangedListener { mode -> main.post { safe("audio") { onAudioMode(mode) } } }
            audio.addOnModeChangedListener(c.mainExecutor, modes)
            cleanup += { audio.removeOnModeChangedListener(modes) }
            onAudioMode(audio.mode)
        }

        // Media: MEDIA_CONTENT_CONTROL (platform signature). Without it the music pill is simply off.
        runCatching {
            val msm = c.getSystemService(MediaSessionManager::class.java)
            val sessions = MediaSessionManager.OnActiveSessionsChangedListener { list -> safe("sessions") { onSessions(list.orEmpty()) } }
            msm.addOnActiveSessionsChangedListener(sessions, null, main)
            cleanup += { msm.removeOnActiveSessionsChangedListener(sessions) }
            onSessions(msm.getActiveSessions(null))
        }.onFailure { Log.w(TAG, "music pill off: ${it.message}") }

        // Demo trigger for testing and screenshots; only the shell and the system hold DUMP.
        val demoReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, i: Intent) = safe("demo") { onDemo(c, i.getStringExtra("kind")) }
        }
        safe("demo receiver") {
            c.registerReceiver(demoReceiver, IntentFilter(ACTION_DEMO), "android.permission.DUMP", main,
                Context.RECEIVER_EXPORTED)
            cleanup += { c.unregisterReceiver(demoReceiver) }
        }
    }

    private fun onAudioMode(mode: Int) {
        val nowRinging = mode == AudioManager.MODE_RINGTONE
        val inCall = mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION
        ringing = nowRinging
        callSince = when {
            inCall && callSince == 0L -> SystemClock.elapsedRealtime()
            inCall -> callSince
            else -> 0L
        }
        render()
    }

    private fun onSessions(list: List<MediaController>) {
        val tokens = list.map { it.sessionToken }.toSet()
        controllers.keys.filter { it.sessionToken !in tokens }.forEach { m ->
            controllers.remove(m)?.let { runCatching { m.unregisterCallback(it) } }
        }
        for (m in list) {
            if (controllers.keys.any { it.sessionToken == m.sessionToken }) continue
            val cb = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) = safe("media") { pickMedia() }
                override fun onMetadataChanged(metadata: MediaMetadata?) = safe("media") { pickMedia() }
                override fun onSessionDestroyed() = safe("media") { pickMedia() }
            }
            m.registerCallback(cb, main)
            controllers[m] = cb
        }
        pickMedia()
    }

    private fun playing(m: MediaController) = m.playbackState?.state == PlaybackState.STATE_PLAYING

    private fun pickMedia() {
        val next = controllers.keys.firstOrNull { playing(it) && it.packageName !in VIDEO_APPS }
        if (next == null) {
            // A pause between songs or a seek must not flicker the pill away.
            main.removeCallbacks(mediaStopped)
            if (media != null) main.postDelayed(mediaStopped, MEDIA_STOP_GRACE_MS)
            return
        }
        main.removeCallbacks(mediaStopped)
        media = next
        val title = titleOf(next)
        if (title != null && title != lastTitle) {
            lastTitle = title
            mediaHiddenTitle = null
            wc?.let { showTransient(mediaScene(it, next, expanded = true)) }
        }
        render()
    }

    private val mediaStopped = Runnable {
        media = null
        lastTitle = null
        render()
    }

    // ------------------------------------------------------------------ scenes

    private fun showTransient(scene: Scene) {
        val c = wc ?: return
        if (!c.getSystemService(PowerManager::class.java).isInteractive) return
        transient = scene
        main.removeCallbacks(transientEnd)
        main.postDelayed(transientEnd, TRANSIENT_MS)
        render()
    }

    private val transientEnd = Runnable {
        transient = null
        render()
    }

    private val tick = Runnable { render() }

    /** Picks what the island shows now: ringing > a 3 s card > call timer > music. */
    private fun render() {
        safe("render") { renderNow() }
    }

    private fun renderNow() {
        val c = wc ?: return
        val v = view ?: return
        main.removeCallbacks(tick)
        val m = media
        val scene = when {
            !enabled || landscape -> null
            demo != null -> demo
            ringing -> Scene("ringing", false, c.getDrawable(R.drawable.nx_island_call), GREEN,
                c.getString(R.string.island_incoming), pulse = true, onTap = { showInCall(c) })
            transient != null -> transient
            callSince != 0L -> {
                main.postDelayed(tick, 1000L - (SystemClock.elapsedRealtime() - callSince) % 1000L)
                val time = elapsed(c, (SystemClock.elapsedRealtime() - callSince) / 1000L)
                Scene("call", false, c.getDrawable(R.drawable.nx_island_call), GREEN, time, wing = time,
                    onTap = { showInCall(c) })
            }
            m != null && titleOf(m) != null && titleOf(m) != mediaHiddenTitle -> mediaScene(c, m, expanded = false)
            else -> null
        }
        v.show(scene)
    }

    /** Long-press: hide the card, or the music pill until the next song. */
    private fun dismiss(scene: Scene) {
        when (scene.key) {
            "music" -> mediaHiddenTitle = media?.let { titleOf(it) }
            "demo" -> demo = null
        }
        if (transient?.key == scene.key || scene.expanded) {
            transient = null
            main.removeCallbacks(transientEnd)
        }
        render()
    }

    private fun chargingScene(c: Context): Scene {
        val bm = c.getSystemService(BatteryManager::class.java)
        val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val left = bm.computeChargeTimeRemaining()
        val sub = if (left > 0) c.getString(R.string.island_full_in, duration(c, left)) else c.getString(R.string.island_plugged)
        // Small on purpose: the island only widens sideways, bolt in the left wing, level in the right.
        return Scene("charging", false, c.getDrawable(R.drawable.nx_island_bolt), GREEN,
            c.getString(R.string.island_charging), sub, wing = percent(c, level), wingTint = GREEN)
    }

    private fun batteryLowScene(c: Context): Scene {
        val level = c.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        return Scene("low", true, c.getDrawable(R.drawable.nx_island_battery_low), RED,
            c.getString(R.string.island_battery_low), c.getString(R.string.island_battery_saver),
            wing = percent(c, level), wingTint = RED,
            onTap = { start(c, Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) })
    }

    private fun mediaScene(c: Context, m: MediaController, expanded: Boolean): Scene {
        val md = m.metadata
        val title = titleOf(m) ?: c.getString(R.string.island_playing)
        val artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: runCatching {
                c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(m.packageName, 0)).toString()
            }.getOrNull()
        val art = md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val accent = c.getColor(android.R.color.system_accent1_200)
        return Scene("music", expanded, c.getDrawable(R.drawable.nx_island_music), accent, title, artist,
            art = art, bars = true, wingTint = accent, onTap = { openPlayer(c, m) })
    }

    private fun titleOf(m: MediaController): String? {
        val md = m.metadata ?: return null
        return (md.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE))?.takeIf { it.isNotBlank() }
    }

    /**
     * Numbers in the island's own locale (the window context's, like its strings and the status bar), not the
     * process default: NX Quickstep's per-app locale can be Burmese while the system is English.
     */
    private fun locale(c: Context) = c.resources.configuration.locales[0]

    private fun elapsed(c: Context, seconds: Long): String {
        val h = seconds / 3600
        val m = seconds / 60 % 60
        val s = seconds % 60
        return if (h > 0) String.format(locale(c), "%d:%02d:%02d", h, m, s) else String.format(locale(c), "%d:%02d", m, s)
    }

    private fun percent(c: Context, level: Int) = String.format(locale(c), "%d%%", level)

    private fun duration(c: Context, ms: Long): String {
        val minutes = max(1L, (ms + 59_999L) / 60_000L)
        val f = MeasureFormat.getInstance(locale(c), MeasureFormat.FormatWidth.SHORT)
        return if (minutes >= 60) f.formatMeasures(Measure(minutes / 60, MeasureUnit.HOUR), Measure(minutes % 60, MeasureUnit.MINUTE))
        else f.formatMeasures(Measure(minutes, MeasureUnit.MINUTE))
    }

    private val calibrateEnd = Runnable {
        if (demo?.calibrate == true) demo = null
        render()
    }

    private fun onDemo(c: Context, kind: String?) {
        demo = null
        when (kind) {
            "charging" -> showTransient(chargingScene(c))
            "low" -> showTransient(batteryLowScene(c))
            "ringing" -> demo = Scene("demo", false, c.getDrawable(R.drawable.nx_island_call), GREEN,
                c.getString(R.string.island_incoming), pulse = true)
            "call" -> demo = Scene("demo", false, c.getDrawable(R.drawable.nx_island_call), GREEN,
                elapsed(c, 42), wing = elapsed(c, 42))
            "calibrate" -> {
                demo = Scene("calibrate", false, null, Color.WHITE, "calibrate", calibrate = true)
                main.removeCallbacks(calibrateEnd)
                main.postDelayed(calibrateEnd, 120_000L)
            }
            "music" -> {
                val accent = c.getColor(android.R.color.system_accent1_200)
                showTransient(Scene("demo-music", true, c.getDrawable(R.drawable.nx_island_music), accent,
                    "Mingalaba", "NX Island", bars = true, wingTint = accent))
            }
            else -> { transient = null; main.removeCallbacks(transientEnd) }
        }
        Log.i(TAG, "demo $kind")
        render()
    }

    // ------------------------------------------------------------------ actions

    private fun showInCall(c: Context) {
        runCatching { c.getSystemService(TelecomManager::class.java).showInCallScreen(false) }
            .onFailure { Log.w(TAG, "showInCallScreen: ${it.message}") }
    }

    private fun openPlayer(c: Context, m: MediaController) {
        val opts = ActivityOptions.makeBasic()
            .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS)
            .toBundle()
        val pi: PendingIntent? = m.sessionActivity
        if (pi != null && runCatching { pi.send(c, 0, null, null, null, null, opts) }.isSuccess) return
        c.packageManager.getLaunchIntentForPackage(m.packageName)?.let { start(c, it) }
    }

    private fun start(c: Context, i: Intent) {
        runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { Log.w(TAG, "start $i: ${it.message}") }
    }

    private fun expandShade(c: Context) {
        runCatching {
            val sbm = c.getSystemService("statusbar")!!
            sbm.javaClass.getMethod("expandNotificationsPanel").invoke(sbm)
        }.onFailure { Log.w(TAG, "expandNotificationsPanel: ${it.message}") }
    }

    // ------------------------------------------------------------------ model

    /** What the pill shows. Same [key] and size = update in place (call timer); otherwise morph. */
    private class Scene(
        val key: String,
        val expanded: Boolean,
        val icon: Drawable?,
        val tint: Int,
        val title: String,
        val subtitle: String? = null,
        val wing: String? = null,
        val wingTint: Int = Color.WHITE,
        val art: Bitmap? = null,
        val pulse: Boolean = false,
        val bars: Boolean = false,
        val onTap: (() -> Unit)? = null,
        /** Draws the hole calibration overlay instead of a pill. */
        val calibrate: Boolean = false,
    )

    // ------------------------------------------------------------------ view

    /** A damped spring (px and px/s), stepped in 4 ms slices so it is stable at any frame rate. */
    private class Spring {
        var x = 0f
        var v = 0f
        var target = 0f

        fun snap(to: Float) {
            x = to; target = to; v = 0f
        }

        fun step(dt: Float, stiffness: Float, dampingRatio: Float) {
            val c = 2f * dampingRatio * sqrt(stiffness)
            var left = dt
            while (left > 0f) {
                val h = min(left, 0.004f)
                v += (-stiffness * (x - target) - c * v) * h
                x += v * h
                left -= h
            }
            if (abs(v) < 4f && abs(x - target) < 0.35f) snap(target)
        }

        val atRest get() = x == target && v == 0f
    }

    /**
     * The pill, drawn around the physical camera island ([hole]). Every shape is a stadium or card that contains the
     * hole with a 2 dp margin, centred on it, its top 2 dp above the hole; nothing is drawn inside the hole (no pixels).
     *
     * - Compact: the hole plus a 28 dp wing each side. Icon left, level/timer/bars/ring right,
     *   centred on the hole's middle, which is also the status bar clock's line.
     * - Card: screen width − 16 dp. Tile beside the camera on the left, value or bars on the right, title and
     *   subtitle under the hole.
     *
     * Width and height follow springs, so a new state mid-morph keeps the current speed: no jumps. Content is laid out
     * on the final shape and fades and scales in once the shape is half-way there, so it never slides.
     */
    private class IslandView(context: Context) : View(context), Choreographer.FrameCallback {
        private val density = resources.displayMetrics.density
        private fun dp(v: Float) = v * density
        private fun sp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

        /** The physical camera island (screen px; the window starts at the screen's top-left). */
        val hole = RectF()
        private val reported = RectF()
        /** The hole plus a 2 dp margin: where every shape starts and ends. */
        private val base = RectF()
        private var cardW = 0f
        private var cardH = 0f
        private var titleBase = 0f
        private var subBase = 0f
        var windowHeight = 0
            private set

        private val width = Spring()
        private val height = Spring()
        private var startDistance = 1f
        private var shrinking = false
        private var frameScheduled = false
        private var lastFrameNs = 0L

        private var shown: Scene? = null // what is (or is becoming) visible
        private val shownRect = RectF() // the final shape [shown] is laid out on
        private var shownAlpha = 0f
        private var leaving: Scene? = null // fading out
        private val leavingRect = RectF()
        private var leavingAlpha = 0f
        private var visible = false
        private var hiding = false

        private val cur = RectF()
        private val touchRect = Rect()

        private val pill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
        private val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = sp(14f); typeface = Typeface.create(Typeface.DEFAULT, 600, false)
            textAlign = Paint.Align.CENTER
        }
        private val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = sp(12f); typeface = Typeface.create(Typeface.DEFAULT, 400, false)
            textAlign = Paint.Align.CENTER
        }
        private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = sp(18f); typeface = Typeface.create(Typeface.DEFAULT, 700, false); textAlign = Paint.Align.CENTER
        }
        private val wingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = sp(12.5f); typeface = Typeface.create(Typeface.DEFAULT, 600, false); textAlign = Paint.Align.CENTER
            fontFeatureSettings = "tnum" // the call timer must not wobble as digits change
        }
        private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val artPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private var artFor: Bitmap? = null
        private var artShader: BitmapShader? = null
        private val calPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val calText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = sp(9f); typeface = Typeface.create(Typeface.DEFAULT, 600, false)
        }

        init {
            limitTouchToPill()
        }

        /** Shapes from the physical hole (see NxIsland.hole); [reported] is only drawn by the calibration overlay. */
        fun geometry(display: Display, physical: RectF, reportedCutout: RectF) {
            val w = resources.displayMetrics.widthPixels.toFloat().let { if (it > 0) it else display.mode.physicalWidth.toFloat() }
            if (!physical.isEmpty) hole.set(physical)
            else hole.set(w / 2 - dp(60f), dp(8f), w / 2 + dp(60f), dp(44f)) // no cutout: a virtual island
            reported.set(reportedCutout)
            val m = dp(2f)
            base.set(hole.left - m, hole.top - m, hole.right + m, hole.bottom + m)
            cardW = max(base.width() + dp(120f), w - 2 * dp(8f))
            val rowTop = base.bottom + dp(5f)
            titleBase = rowTop - titlePaint.ascent()
            subBase = titleBase + titlePaint.descent() + dp(1f) - subPaint.ascent()
            cardH = subBase + subPaint.descent() + dp(12f) - base.top
            windowHeight = (base.top + cardH * 1.06f + dp(6f)).toInt() // room for the spring's overshoot
            if (!visible) {
                width.snap(base.width()); height.snap(base.height())
            } else if (!hiding) retarget(shown)
            invalidate()
        }

        /**
         * Compact wing: 28 dp (47 px on the NX1), so the pill spans x 110–430: between the status bar clock (ends ≈ x 80)
         * and the right-hand icons (start ≈ x 435). "85%" and "0:42" fit at 12.5 sp; "100%" or a long timer shrinks its
         * text instead of widening the pill over them.
         */
        @Suppress("UNUSED_PARAMETER")
        private fun wingOf(s: Scene): Float = dp(28f)

        fun show(scene: Scene?) {
            val old = shown
            if (scene != null && old != null && visible && !hiding && old.key == scene.key && old.expanded == scene.expanded &&
                old.calibrate == scene.calibrate) {
                shown = scene // in place: call timer, new song metadata
                if (!scene.expanded && !scene.calibrate && wingOf(scene) != wingOf(old)) retarget(scene) // 9:59 → 10:00
                schedule()
                return
            }
            if (scene == null && (!visible || hiding)) return
            if (old != null && shownAlpha > 0.02f) {
                leaving = old; leavingRect.set(shownRect); leavingAlpha = shownAlpha
            }
            shown = scene
            shownAlpha = 0f
            hiding = scene == null
            visible = true
            retarget(scene)
            schedule()
        }

        private fun retarget(scene: Scene?) {
            val tw = when {
                scene == null || scene.calibrate -> base.width()
                scene.expanded -> cardW
                else -> base.width() + 2 * wingOf(scene)
            }
            val th = if (scene != null && scene.expanded && !scene.calibrate) cardH else base.height()
            shownRect.set(hole.centerX() - tw / 2, base.top, hole.centerX() + tw / 2, base.top + th)
            shrinking = tw * th < width.x * height.x
            width.target = tw
            height.target = th
            startDistance = max(1f, abs(width.x - tw) + abs(height.x - th))
            // The touch region is the final shape from the start, so it never lags behind the morph.
            if (scene == null || scene.calibrate) touchRect.setEmpty() else shownRect.roundOut(touchRect)
        }

        private fun schedule(delayMs: Long = 0L) {
            if (frameScheduled) return
            frameScheduled = true
            if (delayMs > 0) Choreographer.getInstance().postFrameCallbackDelayed(this, delayMs)
            else Choreographer.getInstance().postFrameCallback(this)
        }

        override fun onDetachedFromWindow() {
            Choreographer.getInstance().removeFrameCallback(this)
            frameScheduled = false
            super.onDetachedFromWindow()
        }

        override fun doFrame(frameTimeNanos: Long) {
            frameScheduled = false
            val dt = if (lastFrameNs == 0L) 1f / 60f else ((frameTimeNanos - lastFrameNs) / 1e9f).coerceIn(0f, 1f / 30f)
            lastFrameNs = frameTimeNanos
            val scale = ValueAnimator.getDurationScale()
            if (scale <= 0f) {
                width.snap(width.target); height.snap(height.target)
                leavingAlpha = 0f
                if (shown != null) shownAlpha = 1f
            } else {
                val t = dt / scale
                // Grows with a soft ~3 % overshoot; shrinks without one (it must never undershoot the hole).
                val ratio = if (shrinking) 1f else 0.74f
                width.step(t, STIFFNESS, ratio)
                height.step(t, STIFFNESS, ratio)
                val progress = 1f - (abs(width.x - width.target) + abs(height.x - height.target)) / startDistance
                leavingAlpha = max(0f, leavingAlpha - t / 0.12f)
                if (shown != null && progress > 0.5f) shownAlpha = min(1f, shownAlpha + t / 0.2f)
            }
            if (leavingAlpha <= 0f) leaving = null
            val settled = width.atRest && height.atRest && leaving == null && (shown == null || shownAlpha >= 1f)
            if (settled && hiding) {
                visible = false; hiding = false; shown = null
            }
            invalidate()
            val s = shown
            when {
                !settled -> schedule()
                s != null && (s.pulse || (s.bars && s.expanded)) -> schedule()
                s != null && s.bars -> schedule(40L) // the small bars in the lasting music pill: 25 fps is plenty
                else -> lastFrameNs = 0L
            }
        }

        override fun onDraw(canvas: Canvas) {
            if (!visible) return
            try {
                if (shown?.calibrate == true) drawCalibration(canvas) else drawFrame(canvas)
            } catch (t: Throwable) {
                Log.e(TAG, "NX Island draw failed", t)
                visible = false
                touchRect.setEmpty()
            }
        }

        private fun drawFrame(canvas: Canvas) {
            val w = max(width.x, base.width())
            val h = max(height.x, base.height())
            cur.set(hole.centerX() - w / 2, base.top, hole.centerX() + w / 2, base.top + h)
            // A stadium while it is one line tall (it contains the hole's round ends), a card's corners when taller.
            val radius = min(h / 2f, max(base.height() / 2f, dp(28f)))
            canvas.drawRoundRect(cur, radius, radius, pill)
            if (leaving == null && shown == null) return
            canvas.save()
            canvas.clipRect(cur)
            leaving?.let { drawContent(canvas, it, leavingRect, leavingAlpha) }
            shown?.let { drawContent(canvas, it, shownRect, shownAlpha) }
            canvas.restore()
        }

        /** Content fades in with a small scale-up from the centre of its own shape. */
        private fun drawContent(canvas: Canvas, s: Scene, r: RectF, alpha: Float) {
            if (alpha <= 0f || s.calibrate) return
            val e = alpha * alpha * (3f - 2f * alpha) // smoothstep
            val a = (e * 255).toInt()
            val k = 0.9f + 0.1f * e
            canvas.save()
            canvas.scale(k, k, r.centerX(), if (s.expanded) (r.top + r.bottom) / 2f else hole.centerY())
            if (s.expanded) drawCard(canvas, s, r, a) else drawCompact(canvas, s, r, a)
            canvas.restore()
        }

        /** Card: tile left of the camera, value or bars right of it, title and subtitle under the hole. */
        private fun drawCard(canvas: Canvas, s: Scene, r: RectF, a: Int) {
            val cy = hole.centerY()
            val leftX = (r.left + base.left) / 2f
            val rightX = (base.right + r.right) / 2f
            val tile = min(dp(34f), base.height() - dp(4f))
            val tileRect = RectF(leftX - tile / 2, cy - tile / 2, leftX + tile / 2, cy + tile / 2)
            val art = s.art
            if (art != null) drawArt(canvas, art, tileRect, dp(10f), a)
            else {
                tilePaint.color = s.tint
                tilePaint.alpha = (a * 0.2f).toInt()
                canvas.drawRoundRect(tileRect, dp(10f), dp(10f), tilePaint)
                drawIcon(canvas, s.icon, s.tint, leftX, cy, dp(19f), a, 0f)
            }
            if (s.bars) drawBars(canvas, rightX, cy, s.wingTint, a, dp(18f), dp(3.5f), dp(3f))
            else if (s.wing != null) {
                valuePaint.color = s.wingTint
                valuePaint.alpha = a
                val text = TextUtils.ellipsize(s.wing, TextPaint(valuePaint), r.right - base.right - dp(12f), TextUtils.TruncateAt.END)
                canvas.drawText(text.toString(), rightX, cy - (valuePaint.descent() + valuePaint.ascent()) / 2f, valuePaint)
            }

            val maxW = r.width() - dp(32f)
            titlePaint.alpha = a
            canvas.drawText(TextUtils.ellipsize(s.title, titlePaint, maxW, TextUtils.TruncateAt.END).toString(),
                r.centerX(), titleBase, titlePaint)
            s.subtitle?.let {
                subPaint.alpha = (a * 0.65f).toInt()
                canvas.drawText(TextUtils.ellipsize(it, subPaint, maxW, TextUtils.TruncateAt.END).toString(),
                    r.centerX(), subBase, subPaint)
            }
        }

        /** Compact: icon (or art) in the left wing, timer, bars or a ringing pulse in the right wing. */
        private fun drawCompact(canvas: Canvas, s: Scene, r: RectF, a: Int) {
            val cy = hole.centerY()
            val leftX = (r.left + base.left) / 2f + dp(1f)
            val rightX = (base.right + r.right) / 2f - dp(1f)
            val art = s.art
            if (art != null) {
                val sz = dp(18f)
                drawArt(canvas, art, RectF(leftX - sz / 2, cy - sz / 2, leftX + sz / 2, cy + sz / 2), dp(5f), a)
            } else drawIcon(canvas, s.icon, s.tint, leftX, cy, dp(15f), a, if (s.pulse) wiggle() else 0f)
            when {
                s.bars -> drawBars(canvas, rightX, cy, s.wingTint, a, dp(11f), dp(2.5f), dp(2f))
                s.wing != null -> drawWingText(canvas, s.wing, rightX, cy, r.right - base.right - dp(4f), s.wingTint, a)
                s.pulse -> drawPulse(canvas, rightX, cy, s.tint, a)
            }
        }

        /**
         * Right-wing text centred on [cx]: 12.5 sp, a trailing % at 70 % size (so "100%" keeps a readable number), and
         * the whole shrinks, down to 9.5 sp, to fit [room].
         */
        private fun drawWingText(canvas: Canvas, text: String, cx: Float, cy: Float, room: Float, tint: Int, a: Int) {
            val pct = text.length > 1 && text.endsWith("%")
            val main = if (pct) text.dropLast(1) else text
            fun widthAt(size: Float): Float {
                wingPaint.textSize = size
                val w = wingPaint.measureText(main)
                if (!pct) return w
                wingPaint.textSize = size * 0.7f
                return w + wingPaint.measureText("%")
            }
            var size = sp(12.5f)
            val w = widthAt(size)
            if (w > room) size = max(sp(9.5f), size * room / w)
            val total = widthAt(size)
            wingPaint.textSize = size
            wingPaint.color = tint
            wingPaint.alpha = a
            wingPaint.textAlign = Paint.Align.LEFT
            val baseline = cy - (wingPaint.descent() + wingPaint.ascent()) / 2f
            val x = cx - total / 2f
            canvas.drawText(main, x, baseline, wingPaint)
            if (pct) {
                val after = x + wingPaint.measureText(main)
                wingPaint.textSize = size * 0.7f
                canvas.drawText("%", after, baseline, wingPaint)
            }
            wingPaint.textAlign = Paint.Align.CENTER
        }

        /** The ringing handset: a short shake every 1.4 s. */
        private fun wiggle(): Float {
            val t = (SystemClock.uptimeMillis() % 1400L) / 1000f
            if (t > 0.5f) return 0f
            return 14f * sin(t * 2f * PI.toFloat() * 4f) * (1f - t / 0.5f)
        }

        /** Ringing: a dot with a ring that grows and fades, once per 1.4 s. */
        private fun drawPulse(canvas: Canvas, cx: Float, cy: Float, tint: Int, a: Int) {
            val t = (SystemClock.uptimeMillis() % 1400L) / 1400f
            tilePaint.color = tint
            tilePaint.alpha = a
            canvas.drawCircle(cx, cy, dp(3.5f), tilePaint)
            ringPaint.color = tint
            ringPaint.strokeWidth = dp(1.5f)
            ringPaint.alpha = (a * (1f - t)).toInt()
            canvas.drawCircle(cx, cy, dp(3.5f) + dp(6f) * t, ringPaint)
        }

        private fun drawIcon(canvas: Canvas, d: Drawable?, tint: Int, cx: Float, cy: Float, size: Float, a: Int, angle: Float) {
            d ?: return
            val h = size / 2f
            d.setBounds((cx - h).toInt(), (cy - h).toInt(), (cx + h).toInt(), (cy + h).toInt())
            d.setTint(tint)
            d.alpha = a.coerceIn(0, 255)
            if (angle != 0f) {
                canvas.save(); canvas.rotate(angle, cx, cy); d.draw(canvas); canvas.restore()
            } else d.draw(canvas)
        }

        private fun drawArt(canvas: Canvas, bmp: Bitmap, dst: RectF, corner: Float, a: Int) {
            if (artFor !== bmp) {
                artFor = bmp
                artShader = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            }
            val shader = artShader ?: return
            val m = Matrix()
            val scale = max(dst.width() / bmp.width, dst.height() / bmp.height)
            m.setScale(scale, scale)
            m.postTranslate(dst.centerX() - bmp.width * scale / 2f, dst.centerY() - bmp.height * scale / 2f)
            shader.setLocalMatrix(m)
            artPaint.shader = shader
            artPaint.alpha = a
            canvas.drawRoundRect(dst, corner, corner, artPaint)
        }

        /** Three bars that move while the song plays, centred on [cx]. */
        private fun drawBars(canvas: Canvas, cx: Float, cy: Float, tint: Int, a: Int, maxH: Float, w: Float, gap: Float) {
            barPaint.color = tint
            barPaint.alpha = a
            val total = 3 * w + 2 * gap
            val now = SystemClock.uptimeMillis() / 1000.0
            for (i in 0 until 3) {
                val wave = 0.5 + 0.5 * sin(now * (5.1 + i * 1.7) + i * 2.1) * sin(now * (1.3 + i * 0.4))
                val h = maxH * (0.3f + 0.7f * abs(wave).toFloat())
                val x = cx - total / 2f + i * (w + gap)
                canvas.drawRoundRect(x, cy - h / 2f, x + w, cy + h / 2f, w / 2f, w / 2f, barPaint)
            }
        }

        /**
         * Hole calibration (demo kind "calibrate"): a red ring 2.5 dp outside the hole the island assumes, the cutout
         * Android reports as a dashed cyan box, and px rulers under and beside the hole (tick every 5 px, long tick
         * and number every 10). On the phone, the black hole should sit evenly inside the red ring.
         */
        private fun drawCalibration(canvas: Canvas) {
            val ink = Color.parseColor("#FF2D55")
            val cyan = Color.parseColor("#00C8FF")
            // White backing so the rulers read over any status bar.
            calPaint.style = Paint.Style.FILL
            calPaint.color = Color.argb(225, 255, 255, 255)
            canvas.drawRect(0f, 0f, resources.displayMetrics.widthPixels.toFloat(), hole.bottom + dp(34f), calPaint)

            calPaint.style = Paint.Style.STROKE
            if (!reported.isEmpty) {
                calPaint.color = cyan
                calPaint.strokeWidth = dp(1f)
                calPaint.pathEffect = android.graphics.DashPathEffect(floatArrayOf(dp(3f), dp(3f)), 0f)
                canvas.drawRect(reported, calPaint)
                calPaint.pathEffect = null
            }
            calPaint.color = ink
            calPaint.strokeWidth = dp(1.2f)
            val ring = RectF(hole).apply { inset(-dp(2.5f), -dp(2.5f)) }
            canvas.drawRoundRect(ring, ring.height() / 2, ring.height() / 2, calPaint)
            // Centre cross: where the camera lens should be.
            canvas.drawLine(hole.centerX() - dp(4f), hole.centerY(), hole.centerX() + dp(4f), hole.centerY(), calPaint)
            canvas.drawLine(hole.centerX(), hole.centerY() - dp(4f), hole.centerX(), hole.centerY() + dp(4f), calPaint)

            calPaint.strokeWidth = 1f
            calText.color = Color.BLACK
            // Horizontal ruler under the hole: screen x in px.
            val ry = hole.bottom + dp(8f)
            var x = (Math.floor((hole.left - 20) / 5.0) * 5).toFloat()
            while (x <= hole.right + 20) {
                val long = x.toInt() % 10 == 0
                canvas.drawLine(x, ry, x, ry + if (long) dp(6f) else dp(3f), calPaint)
                if (x.toInt() % 40 == 0) canvas.drawText(x.toInt().toString(), x - calText.measureText(x.toInt().toString()) / 2, ry + dp(15f), calText)
                x += 5f
            }
            // Vertical rulers left and right of the hole: screen y in px.
            for (vx in floatArrayOf(hole.left - dp(14f), hole.right + dp(14f))) {
                var y = 0f
                while (y <= hole.bottom + 15) {
                    val long = y.toInt() % 10 == 0
                    val len = if (long) dp(6f) else dp(3f)
                    canvas.drawLine(vx - len / 2, y, vx + len / 2, y, calPaint)
                    if (long && vx < hole.centerX()) canvas.drawText(y.toInt().toString(), vx - dp(5f) - calText.measureText(y.toInt().toString()), y + dp(3f), calText)
                    y += 5f
                }
            }
            val label = "hole ${hole.left.toInt()},${hole.top.toInt()}–${hole.right.toInt()},${hole.bottom.toInt()}" +
                "  reported ${reported.left.toInt()},${reported.top.toInt()}–${reported.right.toInt()},${reported.bottom.toInt()}"
            canvas.drawText(label, hole.centerX() - calText.measureText(label) / 2, ry + dp(27f), calText)
        }

        // ---------------------------------------------------------- touch

        private var downX = 0f
        private var downY = 0f
        private var downScene: Scene? = null
        private var longPressed = false
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private val longPress = Runnable {
            longPressed = true
            downScene?.let { performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); safe("long-press") { dismiss(it) } }
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (!visible || hiding || !touchRect.contains(e.x.toInt(), e.y.toInt())) return false
                    downX = e.x; downY = e.y; downScene = shown; longPressed = false
                    postDelayed(longPress, ViewConfiguration.getLongPressTimeout().toLong())
                }
                MotionEvent.ACTION_MOVE -> {
                    if (downScene != null && e.y - downY > slop * 2) {
                        removeCallbacks(longPress)
                        downScene = null
                        safe("shade") { expandShade(context) }
                    } else if (abs(e.x - downX) > slop || abs(e.y - downY) > slop) removeCallbacks(longPress)
                }
                MotionEvent.ACTION_UP -> {
                    removeCallbacks(longPress)
                    val s = downScene
                    if (s != null && !longPressed && abs(e.x - downX) < slop && abs(e.y - downY) < slop) {
                        safe("tap") { s.onTap?.invoke() ?: dismiss(s) }
                    }
                    downScene = null
                }
                MotionEvent.ACTION_CANCEL -> { removeCallbacks(longPress); downScene = null }
            }
            return true
        }

        /**
         * Only the pill takes touches; the rest of the window (status bar, the shade's pull-down edge, apps) gets
         * them as before. Hidden ViewTreeObserver.OnComputeInternalInsetsListener with TOUCHABLE_INSETS_REGION,
         * the same way [NavBar] limits its window.
         */
        private fun limitTouchToPill() {
            runCatching {
                val listener = Class.forName("android.view.ViewTreeObserver\$OnComputeInternalInsetsListener")
                val info = Class.forName("android.view.ViewTreeObserver\$InternalInsetsInfo")
                val setTouchable = info.getMethod("setTouchableInsets", Integer.TYPE)
                val regionField = info.getField("touchableRegion")
                val regionMode = info.getField("TOUCHABLE_INSETS_REGION").getInt(null)
                lateinit var proxy: Any
                proxy = java.lang.reflect.Proxy.newProxyInstance(listener.classLoader, arrayOf(listener)) { _, m, args ->
                    when (m.name) {
                        "onComputeInternalInsets" -> {
                            val i = args!![0]
                            setTouchable.invoke(i, regionMode)
                            (regionField.get(i) as Region).set(touchRect)
                            null
                        }
                        "equals" -> proxy === args!![0]
                        "hashCode" -> System.identityHashCode(proxy)
                        "toString" -> "NxIslandTouchRegion"
                        else -> null
                    }
                }
                ViewTreeObserver::class.java.getMethod("addOnComputeInternalInsetsListener", listener)
                    .invoke(viewTreeObserver, proxy)
            }.onFailure { Log.e(TAG, "limitTouchToPill failed", it) }
        }

        companion object {
            /** Spring stiffness: ~0.3 s to settle, a calm iOS-like pace. */
            const val STIFFNESS = 380f
        }
    }
}
