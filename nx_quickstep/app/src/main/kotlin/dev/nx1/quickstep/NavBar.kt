package dev.nx1.quickstep

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Resources
import android.database.ContentObserver
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.LinearLayout
import kotlin.math.abs
import kotlin.math.min

/**
 * The NX navigation bar. On this Android 17 SystemUI, NavigationBarControllerImpl.supportsTaskbar() is
 * hard-wired to true, so SystemUI never draws a phone navigation bar: the recents provider must. This is a
 * TYPE_NAVIGATION_BAR window (needs STATUS_BAR_SERVICE) that provides the navigationBars, tappableElement
 * and mandatorySystemGestures insets, exactly like Launcher3's Taskbar window.
 *
 * 3-button mode: Back (ISystemUiProxy.onBackEvent), Home, Recents (NX Recents).
 * Gesture mode: an NX handle; swipe up from it → Home, swipe up and hold → Recents.
 */
@SuppressLint("ViewConstructor")
object NavBar {
    private const val TAG = NxQuickstepService.TAG
    private const val TYPE_NAVIGATION_BAR = 2019
    private const val NAV_MODE_3BUTTON = 0
    private const val NAV_MODE_GESTURAL = 2

    // StatusBarManager.DISABLE_* (state1 of CommandQueue.disable)
    private const val DISABLE_HOME = 0x00200000
    private const val DISABLE_BACK = 0x00400000
    private const val DISABLE_RECENT = 0x01000000

    // WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
    private const val APPEARANCE_LIGHT_NAVIGATION_BARS = 1 shl 4

    private val main = Handler(Looper.getMainLooper())
    private var windowContext: Context? = null
    private var root: BarView? = null
    private var observer: ContentObserver? = null

    @Volatile private var disabled = 0
    @Volatile private var lightBackground = true

    fun attach(context: Context) = main.post {
        if (root != null) return@post
        val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        val wc = context.createWindowContext(display, TYPE_NAVIGATION_BAR, null)
        windowContext = wc
        addWindow(wc)
        observer = object : ContentObserver(main) {
            override fun onChange(selfChange: Boolean) = rebuild()
        }.also {
            wc.contentResolver.registerContentObserver(Settings.Secure.getUriFor("navigation_mode"), false, it)
        }
    }

    fun detach() = main.post {
        observer?.let { windowContext?.contentResolver?.unregisterContentObserver(it) }
        observer = null
        removeWindow()
        windowContext = null
    }

    /** CommandQueue.disable → hide buttons the system turned off (e.g. on the lock screen). */
    fun onDisable(state1: Int) = main.post {
        disabled = state1
        root?.refresh()
    }

    /** onSystemBarAttributesChanged → light or dark icons over the app behind. */
    fun onAppearance(appearance: Int) = main.post {
        val light = appearance and APPEARANCE_LIGHT_NAVIGATION_BARS != 0
        if (light != lightBackground) {
            lightBackground = light
            root?.refresh()
        }
    }

    private fun rebuild() {
        val wc = windowContext ?: return
        removeWindow()
        addWindow(wc)
    }

    private fun navMode(context: Context) =
        Settings.Secure.getInt(context.contentResolver, "navigation_mode", NAV_MODE_GESTURAL)

    private fun systemDimen(name: String, fallbackDp: Int, context: Context): Int {
        val res = Resources.getSystem()
        val id = res.getIdentifier(name, "dimen", "android")
        return if (id != 0) res.getDimensionPixelSize(id)
        else (fallbackDp * context.resources.displayMetrics.density).toInt()
    }

    private fun addWindow(wc: Context) {
        val mode = navMode(wc)
        val height = if (mode == NAV_MODE_3BUTTON) systemDimen("navigation_bar_height", 48, wc)
        else systemDimen("navigation_bar_frame_height", 24, wc)
        val view = BarView(wc, mode)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, height, TYPE_NAVIGATION_BAR,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_SPLIT_TOUCH,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM
            title = "NXNavigationBar"
            setFitInsetsTypes(0)
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        setProvidedInsets(lp)
        runCatching { wc.getSystemService(WindowManager::class.java).addView(view, lp) }
            .onSuccess { root = view; Log.i(TAG, "NX navigation bar added, mode=$mode height=$height") }
            .onFailure { Log.e(TAG, "NX navigation bar could not be added", it) }
    }

    private fun removeWindow() {
        val view = root ?: return
        root = null
        runCatching { view.context.getSystemService(WindowManager::class.java).removeViewImmediate(view) }
    }

    /** lp.providedInsets = [navigationBars, tappableElement, mandatorySystemGestures] (hidden API). */
    private fun setProvidedInsets(lp: WindowManager.LayoutParams) {
        runCatching {
            val provider = Class.forName("android.view.InsetsFrameProvider")
            val ctor = provider.getConstructor(Any::class.java, Integer.TYPE, Integer.TYPE)
            val owner = Any()
            val types = intArrayOf(
                WindowInsets.Type.navigationBars(),
                WindowInsets.Type.tappableElement(),
                WindowInsets.Type.mandatorySystemGestures(),
            )
            val array = java.lang.reflect.Array.newInstance(provider, types.size)
            types.forEachIndexed { index, type ->
                java.lang.reflect.Array.set(array, index, ctor.newInstance(owner, 0, type))
            }
            WindowManager.LayoutParams::class.java.getField("providedInsets").set(lp, array)
        }.onFailure { Log.e(TAG, "providedInsets failed", it) }
    }

    // ------------------------------------------------------------------ actions

    fun back() {
        val proxy = SystemUi.binders["com.android.systemui.shared.recents.ISystemUiProxy"]
        if (proxy == null) {
            Log.w(TAG, "back: no ISystemUiProxy yet")
            return
        }
        val now = SystemClock.uptimeMillis()
        for (action in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            val event = KeyEvent(now, now, action, KeyEvent.KEYCODE_BACK, 0, 0,
                KeyCharacterMap.VIRTUAL_KEYBOARD, 0,
                KeyEvent.FLAG_FROM_SYSTEM or KeyEvent.FLAG_VIRTUAL_HARD_KEY, InputDevice.SOURCE_KEYBOARD)
            sendToSystemUi(proxy, SYSUI_ON_BACK_EVENT) { event.writeToParcel(it, 0) }
        }
    }

    fun home(context: Context) {
        NxRecents.hide()
        SystemTasks.goHome(context)
    }

    fun recents(context: Context) = NxRecents.toggle(context)

    /** ISystemUiProxy.onBackEvent(in KeyEvent) is transaction 45 in this SystemUI (AOSP main says 44). */
    private const val SYSUI_ON_BACK_EVENT = 45

    private fun sendToSystemUi(proxy: IBinder, code: Int, write: (Parcel) -> Unit) {
        val data = Parcel.obtain()
        try {
            data.writeInterfaceToken("com.android.systemui.shared.recents.ISystemUiProxy")
            data.writeInt(1)
            write(data)
            proxy.transact(code, data, null, IBinder.FLAG_ONEWAY)
        } catch (e: Exception) {
            Log.w(TAG, "ISystemUiProxy call $code failed", e)
        } finally {
            data.recycle()
        }
    }

    // ------------------------------------------------------------------ views

    private class BarView(context: Context, private val mode: Int) : LinearLayout(context) {
        private val density = resources.displayMetrics.density
        private val buttons = mutableListOf<NavButton>()
        private var handle: Handle? = null

        init {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            if (mode == NAV_MODE_3BUTTON) {
                listOf(NavButton.Kind.BACK, NavButton.Kind.HOME, NavButton.Kind.RECENTS).forEach { kind ->
                    val button = NavButton(context, kind)
                    buttons += button
                    addView(button, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
                }
                setPadding((40 * density).toInt(), 0, (40 * density).toInt(), 0)
            } else {
                handle = Handle(context).also { addView(it, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)) }
            }
            refresh()
        }

        fun refresh() {
            val ink = if (lightBackground) Color.parseColor("#E018251E") else Color.parseColor("#F2FFFCF1")
            buttons.forEach { button ->
                button.ink = ink
                button.visibility = when (button.kind) {
                    NavButton.Kind.BACK -> if (disabled and DISABLE_BACK != 0) INVISIBLE else VISIBLE
                    NavButton.Kind.HOME -> if (disabled and DISABLE_HOME != 0) INVISIBLE else VISIBLE
                    NavButton.Kind.RECENTS -> if (disabled and DISABLE_RECENT != 0) INVISIBLE else VISIBLE
                }
                button.invalidate()
            }
            handle?.let {
                it.ink = ink
                it.visibility = if (disabled and DISABLE_HOME != 0) INVISIBLE else VISIBLE
                it.invalidate()
            }
        }
    }

    /** NX glyphs: soft chevron (Back), ring (Home), NX squircle (Recents). */
    private class NavButton(context: Context, val kind: Kind) : View(context) {
        enum class Kind { BACK, HOME, RECENTS }

        var ink = Color.BLACK
        private val density = resources.displayMetrics.density
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.2f * density
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val rect = RectF()

        init {
            isClickable = true
            isHapticFeedbackEnabled = true
            background = android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(Color.parseColor("#33216B48")), null, null
            ).apply { radius = (22 * density).toInt() }
            contentDescription = kind.name.lowercase()
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                when (kind) {
                    Kind.BACK -> back()
                    Kind.HOME -> home(context)
                    Kind.RECENTS -> recents(context)
                }
            }
        }

        override fun onDraw(canvas: Canvas) {
            paint.color = ink
            val cx = width / 2f
            val cy = height / 2f
            val s = 9f * density
            when (kind) {
                Kind.BACK -> {
                    val path = android.graphics.Path().apply {
                        moveTo(cx + s * 0.55f, cy - s)
                        lineTo(cx - s * 0.55f, cy)
                        lineTo(cx + s * 0.55f, cy + s)
                    }
                    canvas.drawPath(path, paint)
                }
                Kind.HOME -> canvas.drawCircle(cx, cy, s, paint)
                Kind.RECENTS -> {
                    rect.set(cx - s * 0.9f, cy - s * 0.9f, cx + s * 0.9f, cy + s * 0.9f)
                    canvas.drawRoundRect(rect, s * 0.55f, s * 0.55f, paint)
                }
            }
        }
    }

    /** Gesture handle. Swipe up → Home; swipe up and pause → Recents. Back stays SystemUI's edge gesture. */
    private class Handle(context: Context) : View(context) {
        var ink = Color.BLACK
        private val density = resources.displayMetrics.density
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private var downY = 0f
        private var lastMoveTime = 0L
        private var lastY = 0f
        private var lift = 0f
        private val pauseCheck = Runnable {
            if (-lift > 48 * density) {
                performHapticFeedback(HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE)
                recents(context)
                tracking = false
            }
        }
        private var tracking = false

        override fun onDraw(canvas: Canvas) {
            paint.color = ink
            val w = 108 * density
            val h = 4.5f * density
            val cy = height / 2f + min(0f, lift) * 0.15f
            rect.set(width / 2f - w / 2, cy - h / 2, width / 2f + w / 2, cy + h / 2)
            canvas.drawRoundRect(rect, h, h, paint)
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downY = event.rawY; lastY = downY; lift = 0f; tracking = true
                }
                MotionEvent.ACTION_MOVE -> if (tracking) {
                    lift = event.rawY - downY
                    if (abs(event.rawY - lastY) > slop / 2f) {
                        lastY = event.rawY
                        removeCallbacks(pauseCheck)
                        postDelayed(pauseCheck, 260)
                    }
                    invalidate()
                }
                MotionEvent.ACTION_UP -> {
                    removeCallbacks(pauseCheck)
                    if (tracking && -lift > 64 * density) {
                        performHapticFeedback(HapticFeedbackConstants.GESTURE_END)
                        home(context)
                    }
                    tracking = false; lift = 0f; invalidate()
                }
                MotionEvent.ACTION_CANCEL -> {
                    removeCallbacks(pauseCheck); tracking = false; lift = 0f; invalidate()
                }
            }
            return true
        }
    }
}
