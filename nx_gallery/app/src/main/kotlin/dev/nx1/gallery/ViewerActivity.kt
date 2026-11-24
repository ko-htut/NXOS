package dev.nx1.gallery

import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.text.format.Formatter
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.MediaController
import android.widget.TextView
import android.widget.VideoView
import java.text.DateFormat
import java.util.Date
import kotlin.math.abs

/**
 * Full-screen viewer: swipe between items, pinch / double-tap zoom, play videos, and share / delete / details /
 * set as wallpaper. Opened from the grid (whole list) or by any app's VIEW intent for one image or video.
 */
class ViewerActivity : Activity() {
    private var items: MutableList<Media> = mutableListOf()
    private var index = 0
    private lateinit var pager: Pager
    private lateinit var top: LinearLayout
    private lateinit var bottom: LinearLayout
    private lateinit var titleView: TextView
    private var barsShown = true
    private var video: VideoView? = null

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setDecorFitsSystemWindows(false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT

        val fromApp = pending
        pending = null
        if (fromApp != null) {
            items = fromApp.toMutableList()
            index = intent.getIntExtra(EXTRA_INDEX, 0).coerceIn(0, maxOf(0, items.lastIndex))
        } else {
            val uri = intent.data ?: run { finish(); return }
            val type = intent.type ?: contentResolver.getType(uri) ?: ""
            items = mutableListOf(Media(-1, uri, type.startsWith("video"), System.currentTimeMillis(),
                "", uri.lastPathSegment ?: "", -1, 0, 0, 0))
        }
        if (items.isEmpty()) { finish(); return }

        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        pager = Pager(this)
        root.addView(pager)

        val scrimTop = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.argb(150, 0, 0, 0), Color.TRANSPARENT))
        val scrimBottom = GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, intArrayOf(Color.argb(150, 0, 0, 0), Color.TRANSPARENT))
        top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = scrimTop
            setPadding(dp(6), 0, dp(16), dp(18))
            addView(button(R.drawable.ic_back, R.string.back) { finish() })
            titleView = TextView(context).apply { setTextColor(Color.WHITE); textSize = 15f; setPadding(dp(6), 0, 0, 0) }
            addView(titleView)
        }
        root.addView(top, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP))
        bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; background = scrimBottom
            setPadding(0, dp(24), 0, dp(8))
        }
        root.addView(bottom, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        root.setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars())
            top.setPadding(dp(6), bars.top + dp(4), dp(16), dp(18))
            bottom.setPadding(0, dp(24), 0, bars.bottom + dp(8))
            insets
        }
        setContentView(root)
        bind()
    }

    override fun finish() {
        super.finish()
        // Zoom back out to the grid.
        overridePendingTransition(R.anim.nx_hold, R.anim.nx_zoom_out)
    }

    override fun onPause() {
        video?.pause()
        super.onPause()
    }

    @Deprecated("Close the video first")
    override fun onBackPressed() {
        if (video != null) stopVideo() else super.onBackPressed()
    }

    private val current get() = items[index]

    private fun bind() {
        val m = current
        titleView.text = if (m.id >= 0) DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(m.taken)) else m.name
        bottom.removeAllViews()
        bottom.addView(button(R.drawable.ic_share, R.string.share) { share() }, LinearLayout.LayoutParams(0, dp(52), 1f))
        if (m.id >= 0) bottom.addView(button(R.drawable.ic_delete, R.string.delete) { delete() }, LinearLayout.LayoutParams(0, dp(52), 1f))
        bottom.addView(button(R.drawable.ic_info, R.string.info) { info() }, LinearLayout.LayoutParams(0, dp(52), 1f))
        if (!m.video) bottom.addView(button(R.drawable.ic_wallpaper, R.string.set_wallpaper) { wallpaper() }, LinearLayout.LayoutParams(0, dp(52), 1f))
        pager.rebuild()
    }

    private fun button(icon: Int, label: Int, onClick: () -> Unit) = ImageView(this).apply {
        setImageResource(icon); setColorFilter(Color.WHITE); contentDescription = getString(label)
        scaleType = ImageView.ScaleType.CENTER
        background = obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackgroundBorderless)).let { a -> a.getDrawable(0).also { a.recycle() } }
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
    }

    private fun toggleBars() {
        barsShown = !barsShown
        listOf(top, bottom).forEach { it.animate().alpha(if (barsShown) 1f else 0f).setDuration(150).start() }
        if (barsShown) window.insetsController?.show(WindowInsets.Type.systemBars())
        else window.insetsController?.hide(WindowInsets.Type.systemBars())
    }

    // ------------------------------------------------------------------ actions

    private fun share() {
        val m = current
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(if (m.video) "video/*" else "image/*")
            .putExtra(Intent.EXTRA_STREAM, m.uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
    }

    private fun delete() {
        val req = runCatching { MediaStore.createDeleteRequest(contentResolver, listOf(current.uri)) }.getOrNull() ?: return
        startIntentSenderForResult(req.intentSender, DELETE_REQUEST, null, 0, 0, 0)
    }

    @Deprecated("Result of the system delete confirmation")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == DELETE_REQUEST && resultCode == RESULT_OK) {
            items.removeAt(index)
            if (items.isEmpty()) { finish(); return }
            index = index.coerceAtMost(items.lastIndex)
            bind()
        } else super.onActivityResult(requestCode, resultCode, data)
    }

    private fun info() {
        val m = current
        val size = if (m.size >= 0) Formatter.formatShortFileSize(this, m.size) else "—"
        val res = if (m.width > 0) "${m.width} × ${m.height}" else "—"
        val date = if (m.id >= 0) DateFormat.getDateTimeInstance().format(Date(m.taken)) else "—"
        AlertDialog.Builder(this).setTitle(R.string.info)
            .setMessage(getString(R.string.info_text, m.name, date, res, size))
            .setPositiveButton(android.R.string.ok, null).show()
    }

    private fun wallpaper() {
        val uri = current.uri
        val crop = runCatching { WallpaperManager.getInstance(this).getCropAndSetWallpaperIntent(uri) }.getOrNull()
        val intent = crop ?: Intent(Intent.ACTION_ATTACH_DATA).setDataAndType(uri, "image/*").putExtra("mimeType", "image/*")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).let { Intent.createChooser(it, getString(R.string.set_wallpaper)) }
        runCatching { startActivity(intent) }
    }

    private fun playVideo(uri: Uri) {
        val v = VideoView(this)
        val holder = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        holder.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        (window.decorView as FrameLayout).addView(holder)
        val controller = MediaController(this)
        controller.setAnchorView(v)
        v.setMediaController(controller)
        v.setVideoURI(uri)
        v.setOnPreparedListener { it.start(); controller.show(3000) }
        v.setOnCompletionListener { controller.show(0) }
        video = v
    }

    private fun stopVideo() {
        val v = video ?: return
        v.stopPlayback()
        (window.decorView as FrameLayout).removeView(v.parent as View)
        video = null
    }

    // ------------------------------------------------------------------ pager

    /** Three pages (previous, current, next) side by side; horizontal drags page unless the photo is zoomed in. */
    private inner class Pager(context: Context) : FrameLayout(context) {
        private val pages = arrayOfNulls<View>(3)
        private var offset = 0f
        private var downX = 0f
        private var downY = 0f
        private var dragging = false
        private val slop = ViewConfiguration.get(context).scaledTouchSlop

        fun rebuild() {
            removeAllViews()
            for (k in 0..2) {
                val i = index + k - 1
                pages[k] = if (i in items.indices) page(items[i], isCurrent = k == 1).also { addView(it) } else null
            }
            offset = 0f
            layoutPages()
        }

        private fun page(m: Media, isCurrent: Boolean): View {
            if (m.video) return FrameLayout(context).apply {
                val thumb = ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
                addView(thumb)
                Loader.thumb(context, m, thumb, resources.displayMetrics.widthPixels)
                addView(ImageView(context).apply {
                    setImageResource(R.drawable.ic_play); setColorFilter(Color.WHITE); scaleType = ImageView.ScaleType.CENTER
                    background = GradientDrawable().apply { setColor(Color.argb(120, 0, 0, 0)); shape = GradientDrawable.OVAL }
                    setOnClickListener { playVideo(m.uri) }
                }, LayoutParams(dp(72), dp(72), Gravity.CENTER))
                setOnClickListener { toggleBars() }
            }
            val z = ZoomImageView(context) { toggleBars() }
            val longSide = maxOf(resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels) * 2
            if (isCurrent) Loader.full(context, m.uri, longSide) { b -> if (b != null) z.setBitmap(b) }
            else Loader.thumb(context, m, z, resources.displayMetrics.widthPixels / 2).also { z.post { z.fit() } }
            return z
        }

        private fun layoutPages() {
            for (k in 0..2) pages[k]?.translationX = (k - 1) * width + offset
        }

        override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { super.onSizeChanged(w, h, ow, oh); layoutPages() }

        private val zoomed get() = (pages[1] as? ZoomImageView)?.zoomed == true

        override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.x; downY = e.y; dragging = false }
                MotionEvent.ACTION_MOVE -> if (!zoomed && e.pointerCount == 1 && abs(e.x - downX) > slop && abs(e.x - downX) > abs(e.y - downY)) {
                    dragging = true; downX = e.x; return true
                }
            }
            return false
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_MOVE -> if (dragging) {
                    offset += e.x - downX; downX = e.x
                    if ((offset > 0 && pages[0] == null) || (offset < 0 && pages[2] == null)) offset *= 0.4f
                    layoutPages()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (dragging) {
                    dragging = false
                    val dir = when {
                        offset < -width / 4f && pages[2] != null -> 1
                        offset > width / 4f && pages[0] != null -> -1
                        else -> 0
                    }
                    ValueAnimator.ofFloat(offset, -dir * width.toFloat()).setDuration(200).apply {
                        interpolator = DecelerateInterpolator()
                        addUpdateListener { offset = it.animatedValue as Float; layoutPages() }
                        doOnEnd { if (dir != 0) { index += dir; bind() } }
                        start()
                    }
                }
            }
            return true
        }

        private fun ValueAnimator.doOnEnd(block: () -> Unit) = addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) = block()
        })
    }

    // ------------------------------------------------------------------ zoomable photo

    private class ZoomImageView(context: Context, val onTap: () -> Unit) : ImageView(context) {
        private val m = Matrix()
        private var base = 1f
        private var scale = 1f
        val zoomed get() = scale > 1.02f

        init { scaleType = ScaleType.MATRIX }

        fun setBitmap(b: android.graphics.Bitmap) { setImageBitmap(b); fit() }

        fun fit() {
            val d = drawable ?: return
            if (width == 0) { post { fit() }; return }
            base = minOf(width.toFloat() / d.intrinsicWidth, height.toFloat() / d.intrinsicHeight)
            scale = 1f
            m.reset(); m.postScale(base, base)
            m.postTranslate((width - d.intrinsicWidth * base) / 2, (height - d.intrinsicHeight * base) / 2)
            imageMatrix = m
        }

        override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { super.onSizeChanged(w, h, ow, oh); fit() }

        private fun clamp() {
            val d = drawable ?: return
            val r = RectF(0f, 0f, d.intrinsicWidth.toFloat(), d.intrinsicHeight.toFloat()).also { m.mapRect(it) }
            val dx = when { r.width() <= width -> (width - r.width()) / 2 - r.left; r.left > 0 -> -r.left; r.right < width -> width - r.right; else -> 0f }
            val dy = when { r.height() <= height -> (height - r.height()) / 2 - r.top; r.top > 0 -> -r.top; r.bottom < height -> height - r.bottom; else -> 0f }
            m.postTranslate(dx, dy)
            imageMatrix = m
        }

        private fun zoomBy(f: Float, fx: Float, fy: Float) {
            val target = (scale * f).coerceIn(1f, 5f)
            val k = target / scale
            scale = target
            m.postScale(k, k, fx, fy)
            clamp()
        }

        private val scaler = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(d: ScaleGestureDetector): Boolean { zoomBy(d.scaleFactor, d.focusX, d.focusY); return true }
        })

        private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean { onTap(); return true }
            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (zoomed) fit() else zoomBy(2.5f, e.x, e.y)
                return true
            }
            override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
                if (!zoomed) return false
                m.postTranslate(-dx, -dy); clamp(); return true
            }
        })

        override fun onTouchEvent(e: MotionEvent): Boolean {
            scaler.onTouchEvent(e)
            gestures.onTouchEvent(e)
            if (zoomed || e.pointerCount > 1) parent?.requestDisallowInterceptTouchEvent(true)
            return true
        }
    }

    companion object {
        const val EXTRA_INDEX = "index"
        private const val DELETE_REQUEST = 3
        /** The grid's list, handed over in memory (it can be thousands of items). */
        var pending: List<Media>? = null
    }
}
