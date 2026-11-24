package dev.nx1.quickstep

import android.animation.LayoutTransition
import android.app.Activity
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.util.Log
import java.lang.ref.WeakReference
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Opens, closes and toggles NX Recents for SystemUI's calls. */
object NxRecents {
    private var current = WeakReference<RecentsActivity>(null)

    /** Set by a swipe to Home: the recents transition ends on NX Recents, which hands straight to Home. */
    @Volatile var goHomeOnNextOpen = false

    /** Set by a cancelled swipe: NX Recents must not stay above the app it was opened over. */
    @Volatile var dismissOnNextOpen = false

    fun attach(activity: RecentsActivity?) {
        current = WeakReference(activity)
    }

    fun show(context: Context) {
        Log.i(NxQuickstepService.TAG, "show recents")
        dismissOnNextOpen = false
        context.startActivity(
            Intent(context, RecentsActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        )
    }

    /** 3-button Recents key: open Recents, or, when it is already open, switch to the last app. */
    fun toggle(context: Context) {
        val activity = current.get()
        if (activity != null && activity.isOpen) activity.openFirstOrHome() else show(context)
    }

    fun hide() {
        current.get()?.finish()
    }

    val isShowing: Boolean get() = current.get()?.isOpen == true

    fun reveal() {
        current.get()?.revealContent()
    }
}

class RecentsActivity : Activity() {
    var isOpen = false
        private set

    private lateinit var row: LinearLayout
    private lateinit var scroller: HorizontalScrollView
    private lateinit var empty: TextView
    private lateinit var clearAll: TextView
    private val cards = mutableListOf<Pair<RecentTask, View>>()

    private val ink = Color.parseColor("#18251E")
    private val mint = Color.parseColor("#216B48")
    private val scrim = Color.parseColor("#F2F4F6F5")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setDecorFitsSystemWindows(false)
        content = buildLayout()
        // Hidden while only transiently launched behind a swipe from an app; shown when NX Recents opens.
        content.alpha = if (SwipeGesture.running) 0f else 1f
        // During a swipe this window sits between the app card and the wallpaper. WM keeps NX Home hidden there
        // (the app task still occludes it) and keeps no snapshot of the Home task, so draw NX Home's own last
        // screenshot instead: the card shrinks over, and flies into, a real-looking Home, which takes over when
        // the swipe ends.
        val backdrop = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_XY }
        if (SwipeGesture.running) HomeBackdrop.whenReady { bitmap -> backdrop.setImageBitmap(bitmap) }
        setContentView(FrameLayout(this).apply {
            addView(backdrop, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        })
    }

    private lateinit var content: View

    fun revealContent() {
        if (content.alpha < 1f) content.animate().alpha(1f).setDuration(150).start()
    }

    override fun onResume() {
        super.onResume()
        if (NxRecents.dismissOnNextOpen) {
            NxRecents.dismissOnNextOpen = false
            moveTaskToBack(true)
            finish()
            overridePendingTransition(0, 0)
            return
        }
        if (NxRecents.goHomeOnNextOpen) {
            NxRecents.goHomeOnNextOpen = false
            row.removeAllViews()
            SystemTasks.goHome(this)
            finish()
            overridePendingTransition(0, 0)
            return
        }
        isOpen = true
        if (!SwipeGesture.running) revealContent()
        NxRecents.attach(this)
        reload()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        reload()
    }

    override fun onPause() {
        super.onPause()
        isOpen = false
    }

    override fun onStop() {
        super.onStop()
        // Recents never lingers behind an app or Home.
        finish()
    }

    override fun onDestroy() {
        NxRecents.attach(null)
        super.onDestroy()
    }

    @Deprecated("Back returns to the last app, like Launcher3 Quickstep.")
    override fun onBackPressed() {
        openFirstOrHome()
    }

    fun openFirstOrHome() {
        val first = cards.firstOrNull()
        if (first != null) open(first.first, first.second) else {
            SystemTasks.goHome(this)
            finish()
        }
    }

    // ---------------------------------------------------------------- layout

    private fun dp(value: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)
    private fun dp(value: Int) = dp(value.toFloat()).toInt()

    private fun buildLayout(): View {
        val root = FrameLayout(this).apply { setBackgroundColor(scrim) }
        root.setOnClickListener { openFirstOrHome() }

        row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutTransition = LayoutTransition().apply { enableTransitionType(LayoutTransition.CHANGING) }
        }
        scroller = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            isFillViewport = true
            addView(row, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        root.addView(scroller, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        empty = TextView(this).apply {
            text = getString(R.string.no_recents)
            setTextColor(ink)
            textSize = 17f
            gravity = Gravity.CENTER
            visibility = View.GONE
        }
        root.addView(empty, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        clearAll = TextView(this).apply {
            text = getString(R.string.clear_all)
            setTextColor(Color.WHITE)
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(24), 0, dp(24), 0)
            background = GradientDrawable().apply { setColor(mint); cornerRadius = dp(24f) }
            setOnClickListener { clearAll() }
        }
        root.addView(clearAll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48),
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))

        root.setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars())
            (clearAll.layoutParams as FrameLayout.LayoutParams).bottomMargin = bars.bottom + dp(20)
            scroller.setPadding(0, bars.top, 0, bars.bottom + dp(80))
            clearAll.requestLayout()
            insets
        }
        return root
    }

    private fun reload() {
        cards.clear()
        row.removeAllViews()
        val tasks = SystemTasks.recents(this)
        val metrics = resources.displayMetrics
        val cardWidth = (metrics.widthPixels * 0.64f).toInt()
        val aspect = metrics.heightPixels.toFloat() / metrics.widthPixels
        val side = (metrics.widthPixels - cardWidth) / 2
        row.setPadding(side, 0, side - dp(16), 0)
        tasks.forEach { task ->
            val card = buildCard(task, cardWidth, (cardWidth * aspect).toInt())
            row.addView(card, LinearLayout.LayoutParams(cardWidth, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(16)
            })
            cards += task to card
        }
        empty.visibility = if (tasks.isEmpty()) View.VISIBLE else View.GONE
        clearAll.visibility = if (tasks.isEmpty()) View.GONE else View.VISIBLE
        scroller.post { scroller.scrollTo(0, 0) }
    }

    private fun buildCard(task: RecentTask, width: Int, height: Int): View {
        val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), 0, dp(4), dp(10))
        }
        header.addView(ImageView(this).apply { setImageDrawable(task.icon) }, LinearLayout.LayoutParams(dp(28), dp(28)))
        header.addView(TextView(this).apply {
            text = task.label
            setTextColor(ink)
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(dp(10), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(header)

        val corner = dp(22f)
        val shot = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = corner }
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) =
                    outline.setRoundRect(0, 0, view.width, view.height, corner)
            }
            clipToOutline = true
            elevation = dp(6f)
            SystemTasks.snapshot(task.taskId)?.let { setImageBitmap(it) }
        }
        card.addView(shot, LinearLayout.LayoutParams(width, height))

        attachGestures(card, task)
        return card
    }

    // ---------------------------------------------------------------- gestures

    private fun attachGestures(card: View, task: RecentTask) {
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        val flingVelocity = dp(1200f)
        var downX = 0f
        var downY = 0f
        var dragging = false
        var tracker: VelocityTracker? = null
        card.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX; downY = event.rawY; dragging = false
                    tracker = VelocityTracker.obtain().also { it.addMovement(event) }
                    view.animate().cancel()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    tracker?.addMovement(event)
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (!dragging && abs(dy) > slop && abs(dy) > abs(dx)) {
                        dragging = true
                        view.parent.requestDisallowInterceptTouchEvent(true)
                    }
                    if (dragging) {
                        val y = if (dy < 0) dy else dy / 4f
                        view.translationY = y
                        view.alpha = 1f - min(1f, max(0f, -y) / (view.height * 0.9f))
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    tracker?.addMovement(event)
                    tracker?.computeCurrentVelocity(1000)
                    val vy = tracker?.yVelocity ?: 0f
                    tracker?.recycle(); tracker = null
                    val moved = abs(event.rawX - downX) > slop || abs(event.rawY - downY) > slop
                    when {
                        dragging && (view.translationY < -view.height * 0.3f || vy < -flingVelocity) -> dismiss(task, view)
                        dragging -> view.animate().translationY(0f).alpha(1f).setDuration(220).start()
                        event.actionMasked == MotionEvent.ACTION_UP && !moved -> open(task, view)
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun open(task: RecentTask, view: View) {
        val options = ActivityOptions.makeScaleUpAnimation(view, 0, 0, view.width, view.height).toBundle()
        if (!SystemTasks.launch(this, task.taskId, options)) {
            packageManager.getLaunchIntentForPackage(task.component.packageName)?.let { startActivity(it) }
        }
    }

    private fun dismiss(task: RecentTask, view: View) {
        view.performHapticFeedback(HapticFeedbackConstants.GESTURE_END)
        view.animate().translationY(-view.height.toFloat() * 1.2f).alpha(0f).setDuration(180).withEndAction {
            SystemTasks.remove(task.taskId)
            cards.removeAll { it.second === view }
            row.removeView(view)
            if (cards.isEmpty()) {
                SystemTasks.goHome(this)
                finish()
            }
        }.start()
    }

    private fun clearAll() {
        val all = cards.toList()
        all.forEachIndexed { index, (_, view) ->
            view.animate().translationY(-view.height.toFloat()).alpha(0f).setStartDelay(index * 30L).setDuration(200).start()
        }
        clearAll.isEnabled = false
        row.postDelayed({
            all.forEach { SystemTasks.remove(it.first.taskId) }
            SystemTasks.goHome(this)
            finish()
        }, 260L + all.size * 30L)
    }
}

/**
 * NX Home's last screenshot (content://dev.nx1.home.iconbounds/home, written by NX Home on pause), decoded
 * off the main thread when a swipe starts so NX Recents can show it behind the shrinking app.
 */
object HomeBackdrop {
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    @Volatile private var bitmap: android.graphics.Bitmap? = null
    private var waiter: ((android.graphics.Bitmap) -> Unit)? = null

    fun load(context: Context) {
        bitmap = null
        Thread {
            val b = runCatching {
                context.contentResolver.openFileDescriptor(android.net.Uri.parse("content://dev.nx1.home.iconbounds/home"), "r")
                    ?.use { android.graphics.BitmapFactory.decodeFileDescriptor(it.fileDescriptor) }
            }.onFailure { Log.w(NxQuickstepService.TAG, "home backdrop unavailable", it) }.getOrNull()
            main.post {
                bitmap = b
                if (b != null) waiter?.let { it(b); waiter = null }
            }
        }.start()
    }

    /** Calls [use] with the screenshot now, or as soon as it is decoded. */
    fun whenReady(use: (android.graphics.Bitmap) -> Unit) {
        val b = bitmap
        if (b != null) use(b) else waiter = use
    }
}
