package dev.nx1.gallery

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.database.ContentObserver
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.text.format.DateUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * NX Gallery: Photos (grid grouped by day) and Albums (folders), NX look with Monet colours.
 * A photo opens [ViewerActivity] with the same list, so swiping walks through it.
 */
class GalleryActivity : Activity() {
    private var all: List<Media> = emptyList()
    private var albumsTab = false
    private var album: String? = null
    private lateinit var list: ListView
    private lateinit var title: TextView
    private lateinit var segment: LinearLayout
    private lateinit var body: FrameLayout
    private val handler = Handler(Looper.getMainLooper())
    private val observer = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) { handler.removeCallbacks(reload); handler.postDelayed(reload, 400) }
    }
    private val reload = Runnable { refresh() }

    private val dark get() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    private fun sys(id: Int) = getColor(id)
    private val surface get() = sys(if (dark) android.R.color.system_neutral1_900 else android.R.color.system_neutral1_10)
    private val pill get() = sys(if (dark) android.R.color.system_neutral1_800 else android.R.color.system_accent1_50)
    private val ink get() = sys(if (dark) android.R.color.system_neutral1_50 else android.R.color.system_neutral1_900)
    private val muted get() = sys(if (dark) android.R.color.system_neutral2_300 else android.R.color.system_neutral2_600)
    private val accent get() = sys(if (dark) android.R.color.system_accent1_200 else android.R.color.system_accent1_600)
    private val onAccent get() = sys(if (dark) android.R.color.system_accent1_900 else android.R.color.white)
    private val placeholder get() = sys(if (dark) android.R.color.system_neutral1_800 else android.R.color.system_accent1_100)

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setDecorFitsSystemWindows(false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        val light = if (dark) 0 else WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(light,
            WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS)

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(surface) }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(14), dp(16), dp(10))
        }
        title = TextView(this).apply { textSize = 28f; typeface = Typeface.DEFAULT_BOLD; setTextColor(ink) }
        header.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        segment = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; setPadding(dp(3), dp(3), dp(3), dp(3))
            background = GradientDrawable().apply { setColor(pill); cornerRadius = dp(20).toFloat() }
        }
        header.addView(segment)
        root.addView(header)
        body = FrameLayout(this)
        list = ListView(this).apply {
            divider = null; dividerHeight = 0; selector = GradientDrawable(); clipToPadding = false
            setPadding(dp(10), 0, dp(10), dp(24)); isVerticalScrollBarEnabled = false
        }
        body.addView(list)
        root.addView(body, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        root.setOnApplyWindowInsetsListener { v, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars())
            v.setPadding(0, bars.top, 0, 0)
            list.setPadding(dp(10), 0, dp(10), dp(24) + bars.bottom)
            insets
        }
        setContentView(root)
        contentResolver.registerContentObserver(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL), true, observer)
    }

    override fun onDestroy() {
        contentResolver.unregisterContentObserver(observer)
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        if (hasAccess()) refresh() else showAccess()
    }

    private fun hasAccess() = checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED

    private fun showAccess() {
        renderHeader()
        list.adapter = null
        body.removeAllViews()
        body.addView(empty(getString(R.string.need_access), true))
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, results: IntArray) {
        if (hasAccess()) { body.removeAllViews(); body.addView(list); refresh() }
    }

    @Deprecated("Back from an album returns to the album list")
    override fun onBackPressed() {
        if (album != null) { album = null; render() } else super.onBackPressed()
    }

    private fun refresh() {
        Thread {
            val media = runCatching { MediaRepo.load(this) }.getOrDefault(emptyList())
            runOnUiThread { all = media; render() }
        }.start()
    }

    private fun renderHeader() {
        title.text = album ?: getString(if (albumsTab) R.string.albums else R.string.photos)
        segment.removeAllViews()
        segment.visibility = if (album == null) View.VISIBLE else View.GONE
        for ((label, isAlbums) in listOf(getString(R.string.photos) to false, getString(R.string.albums) to true)) {
            val selected = isAlbums == albumsTab
            segment.addView(TextView(this).apply {
                text = label; textSize = 13f; gravity = Gravity.CENTER
                setTextColor(if (selected) onAccent else ink)
                if (selected) typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(14), dp(7), dp(14), dp(7))
                background = GradientDrawable().apply { setColor(if (selected) accent else Color.TRANSPARENT); cornerRadius = dp(17).toFloat() }
                setOnClickListener { if (!selected) { albumsTab = isAlbums; album = null; render() } }
            })
        }
    }

    private fun render() {
        renderHeader()
        if (body.indexOfChild(list) < 0) { body.removeAllViews(); body.addView(list) }
        val shown = album?.let { a -> all.filter { it.bucket == a } } ?: all
        if (all.isEmpty()) {
            list.adapter = null
            body.removeAllViews(); body.addView(empty(getString(R.string.empty), false))
            return
        }
        list.adapter = if (albumsTab && album == null) AlbumAdapter(all.groupBy { it.bucket }.toList()) else PhotoAdapter(shown)
    }

    private fun empty(message: String, askAccess: Boolean): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(40), 0, dp(40), dp(80))
        addView(ImageView(context).apply { setImageResource(R.drawable.nx_mascot) }, LinearLayout.LayoutParams(dp(96), dp(96)))
        addView(TextView(context).apply {
            text = message; textSize = 15f; setTextColor(muted); gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, dp(16)); setLineSpacing(0f, 1.2f)
        })
        if (askAccess) addView(TextView(context).apply {
            text = getString(R.string.allow); textSize = 15f; typeface = Typeface.DEFAULT_BOLD; setTextColor(onAccent)
            setPadding(dp(22), dp(11), dp(22), dp(11))
            background = GradientDrawable().apply { setColor(accent); cornerRadius = dp(22).toFloat() }
            setOnClickListener {
                requestPermissions(arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO), 1)
            }
        })
    }

    private fun open(items: List<Media>, index: Int) {
        ViewerActivity.pending = items
        // The viewer zooms in from the grid (scale 92% → 100% with a fade), not a plain cut.
        startActivity(Intent(this, ViewerActivity::class.java).putExtra(ViewerActivity.EXTRA_INDEX, index),
            android.app.ActivityOptions.makeCustomAnimation(this, R.anim.nx_zoom_in, R.anim.nx_hold).toBundle())
    }

    private fun rounded(v: View, radius: Int) {
        v.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) = outline.setRoundRect(0, 0, view.width, view.height, dp(radius).toFloat())
        }
        v.clipToOutline = true
    }

    // ------------------------------------------------------------------ Photos: day headers + rows of 3

    private sealed interface Row
    private class Header(val text: String) : Row
    private class Cells(val items: List<Media>, val start: Int) : Row

    private fun dayLabel(t: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = t }
        val now = Calendar.getInstance()
        return when {
            DateUtils.isToday(t) -> getString(R.string.today)
            DateUtils.isToday(t + DateUtils.DAY_IN_MILLIS) -> getString(R.string.yesterday)
            cal.get(Calendar.YEAR) == now.get(Calendar.YEAR) -> SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(Date(t))
            else -> SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(t))
        }
    }

    private inner class PhotoAdapter(val media: List<Media>) : BaseAdapter() {
        private val rows: List<Row> = buildList {
            var i = 0
            media.groupBy { dayLabel(it.taken) }.forEach { (day, items) ->
                add(Header(day))
                items.chunked(COLUMNS).forEach { add(Cells(it, i)); i += it.size }
            }
        }
        override fun getCount() = rows.size
        override fun getItem(p: Int) = rows[p]
        override fun getItemId(p: Int) = p.toLong()
        override fun getViewTypeCount() = 2
        override fun getItemViewType(p: Int) = if (rows[p] is Header) 0 else 1
        override fun isEnabled(position: Int) = false

        override fun getView(p: Int, convert: View?, parent: ViewGroup): View = when (val row = rows[p]) {
            is Header -> (convert as? TextView ?: TextView(this@GalleryActivity).apply {
                textSize = 14f; typeface = Typeface.DEFAULT_BOLD; setTextColor(ink); setPadding(dp(8), dp(18), 0, dp(8))
            }).apply { text = row.text }
            is Cells -> {
                val holder = convert as? LinearLayout ?: LinearLayout(this@GalleryActivity).apply { orientation = LinearLayout.HORIZONTAL }
                val size = (parent.width - parent.paddingLeft - parent.paddingRight) / COLUMNS
                if (holder.childCount != COLUMNS) {
                    holder.removeAllViews()
                    repeat(COLUMNS) {
                        holder.addView(FrameLayout(this@GalleryActivity).apply {
                            setPadding(dp(2), dp(2), dp(2), dp(2))
                            val img = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP; setBackgroundColor(placeholder) }
                            rounded(img, 10)
                            addView(img)
                            addView(TextView(context).apply {
                                textSize = 11f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
                                setShadowLayer(4f, 0f, 1f, Color.argb(160, 0, 0, 0)); setPadding(0, 0, dp(6), dp(4))
                            }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END or Gravity.BOTTOM))
                        }, LinearLayout.LayoutParams(size, size))
                    }
                }
                for (c in 0 until COLUMNS) {
                    val cell = holder.getChildAt(c) as FrameLayout
                    cell.layoutParams = (cell.layoutParams as LinearLayout.LayoutParams).apply { width = size; height = size }
                    val img = cell.getChildAt(0) as ImageView
                    val badge = cell.getChildAt(1) as TextView
                    val m = row.items.getOrNull(c)
                    cell.visibility = if (m == null) View.INVISIBLE else View.VISIBLE
                    if (m != null) {
                        Loader.thumb(this@GalleryActivity, m, img, size)
                        badge.text = if (m.video) "▶ " + DateUtils.formatElapsedTime(m.duration / 1000) else ""
                        val index = row.start + c
                        cell.setOnClickListener { open(media, index) }
                    }
                }
                holder
            }
        }
    }

    // ------------------------------------------------------------------ Albums: cards in rows of 2

    private inner class AlbumAdapter(albums: List<Pair<String, List<Media>>>) : BaseAdapter() {
        private val rows = albums.sortedByDescending { it.second.size }.chunked(2)
        override fun getCount() = rows.size
        override fun getItem(p: Int) = rows[p]
        override fun getItemId(p: Int) = p.toLong()
        override fun isEnabled(position: Int) = false

        override fun getView(p: Int, convert: View?, parent: ViewGroup): View {
            val holder = LinearLayout(this@GalleryActivity).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(6), 0, dp(6)) }
            val w = (parent.width - parent.paddingLeft - parent.paddingRight) / 2
            rows[p].forEach { (name, items) ->
                holder.addView(LinearLayout(this@GalleryActivity).apply {
                    orientation = LinearLayout.VERTICAL; setPadding(dp(4), 0, dp(4), 0)
                    val img = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP; setBackgroundColor(placeholder) }
                    rounded(img, 20)
                    addView(img, LinearLayout.LayoutParams(w - dp(8), w - dp(8)))
                    Loader.thumb(context, items.first(), img, w)
                    addView(TextView(context).apply {
                        text = name; textSize = 15f; setTextColor(ink); typeface = Typeface.DEFAULT_BOLD; maxLines = 1
                        setPadding(dp(4), dp(8), 0, 0)
                    })
                    addView(TextView(context).apply {
                        text = getString(R.string.items, items.size); textSize = 12f; setTextColor(muted); setPadding(dp(4), 0, 0, 0)
                    })
                    setOnClickListener { album = name; render() }
                }, LinearLayout.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT))
            }
            return holder
        }
    }

    companion object {
        private const val COLUMNS = 3
    }
}
