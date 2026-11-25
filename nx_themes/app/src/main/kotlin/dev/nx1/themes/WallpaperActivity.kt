package dev.nx1.themes

import android.app.AlertDialog
import android.app.WallpaperManager
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast

/**
 * The NX wallpaper collection: NX default, the NX live wallpaper, and hills or mascot art in every theme's colours
 * (including your own themes). It also answers "Set wallpaper" (android.intent.action.SET_WALLPAPER), so the
 * system's wallpaper entry points offer the NX set first.
 */
class WallpaperActivity : NxPage() {
    private var art = 0  // 0 hills, 1 NX mascot, 2 Mow Mow
    private var busy = false

    override fun render() {
        header(getString(R.string.wallpapers_title), getString(R.string.wallpapers_page_summary))

        section(getString(R.string.section_live))
        list.addView(card(row(getString(R.string.live_title), getString(R.string.live_summary)) {
            if (!ThemeStore.canSetLive(this)) startActivity(ThemeStore.liveIntent(this)) else work(getString(R.string.live_done)) { ThemeStore.applyWallpaper(this, ThemeStore.current(this), NxThemeSpec.WP_LIVE) }
        }))

        section(getString(R.string.section_collection))
        list.addView(card(segments(getString(R.string.wallpaper_kind),
            listOf(getString(R.string.wp_hills), getString(R.string.wp_mascot), getString(R.string.wp_mowmow)), art) { i ->
            art = i; render()
        }))

        val items = mutableListOf<Pair<String, View>>()
        items += getString(R.string.wp_default) to ImageView(this).apply {
            setImageBitmap(BitmapFactory.decodeResource(resources, R.drawable.nx_default_wallpaper,
                BitmapFactory.Options().apply { inSampleSize = 4 }))
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            background = GradientDrawable().apply { cornerRadius = dpf(16) }
            setOnClickListener { chooseTarget(getString(R.string.wp_default)) { flags -> setDefault(flags) } }
        }
        ThemeStore.all(this).filter { it.seed != null }.forEach { t ->
            items += t.name to Thumb(this, t, homeKind()).apply {
                setOnClickListener { chooseTarget(t.name) { flags -> setArt(t, flags) } }
            }
        }
        list.addView(GridLayout(this).apply {
            columnCount = 3
            setPadding(0, dp(12), 0, 0)
            items.forEachIndexed { i, (label, view) ->
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
                    view.contentDescription = label
                    addView(view, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(200)))
                    addView(text(label, 13f, ink).apply { gravity = Gravity.CENTER; maxLines = 1; setPadding(0, dp(6), 0, 0) })
                }, GridLayout.LayoutParams(GridLayout.spec(i / 3), GridLayout.spec(i % 3, 1f)).apply {
                    width = 0; setMargins(dp(4), dp(6), dp(4), dp(6))
                })
            }
        })
    }

    /** Home, lock or both. */
    private fun chooseTarget(label: String, set: (Int) -> Boolean) {
        val options = arrayOf(getString(R.string.target_home), getString(R.string.target_lock), getString(R.string.target_both))
        AlertDialog.Builder(this).setTitle(label).setItems(options) { _, which ->
            val flags = when (which) {
                0 -> WallpaperManager.FLAG_SYSTEM
                1 -> WallpaperManager.FLAG_LOCK
                else -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
            }
            work(getString(R.string.wallpaper_done)) { set(flags) }
        }.show()
    }

    private fun size(): Pair<Int, Int> {
        val m = resources.displayMetrics
        return minOf(m.widthPixels, m.heightPixels) to maxOf(m.widthPixels, m.heightPixels)
    }

    private fun setArt(t: NxThemeSpec, flags: Int): Boolean {
        val (w, h) = size()
        val wm = WallpaperManager.getInstance(this)
        if (flags and WallpaperManager.FLAG_SYSTEM != 0)
            wm.setBitmap(WallpaperArt.render(this, t, w, h, homeKind()), null, true, WallpaperManager.FLAG_SYSTEM)
        if (flags and WallpaperManager.FLAG_LOCK != 0)
            wm.setBitmap(WallpaperArt.render(this, t, w, h, lockKind()), null, true, WallpaperManager.FLAG_LOCK)
        return true
    }

    private fun homeKind() = when (art) { 1 -> WallpaperArt.Kind.HOME_MASCOT; 2 -> WallpaperArt.Kind.HOME_MOW; else -> WallpaperArt.Kind.HOME_HILLS }
    private fun lockKind() = when (art) { 1 -> WallpaperArt.Kind.LOCK_MASCOT; 2 -> WallpaperArt.Kind.LOCK_MOW; else -> WallpaperArt.Kind.LOCK_HILLS }

    private fun setDefault(flags: Int): Boolean {
        val wm = WallpaperManager.getInstance(this)
        if (flags and WallpaperManager.FLAG_SYSTEM != 0)
            resources.openRawResource(R.drawable.nx_default_wallpaper).use { wm.setStream(it, null, true, WallpaperManager.FLAG_SYSTEM) }
        if (flags and WallpaperManager.FLAG_LOCK != 0)
            resources.openRawResource(R.drawable.nx_lock_wallpaper).use { wm.setStream(it, null, true, WallpaperManager.FLAG_LOCK) }
        return true
    }

    private fun work(done: String, job: () -> Boolean) {
        if (busy) return
        busy = true
        Toast.makeText(this, R.string.applying, Toast.LENGTH_SHORT).show()
        Thread {
            val ok = runCatching(job).getOrDefault(false)
            runOnUiThread {
                busy = false
                Toast.makeText(this, if (ok) done else getString(R.string.failed), Toast.LENGTH_SHORT).show()
                if (ok && intent.action == android.content.Intent.ACTION_SET_WALLPAPER) finish()
            }
        }.start()
    }

    /** A rounded thumbnail drawn straight from the wallpaper art. */
    private class Thumb(context: Context, val spec: NxThemeSpec, val kind: WallpaperArt.Kind) : View(context) {
        private val r = 16 * resources.displayMetrics.density
        override fun onDraw(cv: Canvas) {
            cv.save()
            cv.clipPath(Path().apply { addRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), r, r, Path.Direction.CW) })
            WallpaperArt.draw(context, cv, spec, width.toFloat(), height.toFloat(), kind)
            cv.restore()
        }
    }
}
