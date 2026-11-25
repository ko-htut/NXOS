package dev.nx1.themes

import android.app.AlertDialog
import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast

/**
 * The NX wallpaper collection: illustrated packs, NX default, live wallpapers, and hills or mascot art in
 * each theme's colours. The system can also open this gallery through ACTION_SET_WALLPAPER.
 */
class WallpaperActivity : NxPage() {
    private var art = 0  // 0 hills, 1 NX mascot, 2 Mow Mow
    private var busy = false
    private val thumbnails = mutableMapOf<Int, Bitmap>()
    private data class WallpaperImage(val drawable: Int, val title: Int)

    override fun render() {
        header(getString(R.string.wallpapers_title))

        illustratedSection(R.string.theme_cypher, ThemeStore.IllustratedPair.CYPHER,
            R.string.cypher_home_name, R.string.cypher_lock_name,
            livePreviewRow(R.string.cypher_live_name, R.string.cypher_live_description) {
                CypherLiveWallpaper.previewIntent(this)
            })
        illustratedSection(R.string.theme_luffy, ThemeStore.IllustratedPair.LUFFY,
            R.string.luffy_home_name, R.string.luffy_lock_name,
            livePreviewRow(R.string.luffy_live_name, R.string.luffy_live_description) {
                LuffyLiveWallpaper.previewIntent(this)
            })
        illustratedSection(R.string.theme_bagan, ThemeStore.IllustratedPair.BAGAN,
            R.string.target_home, R.string.target_lock,
            livePreviewRow(R.string.bagan_live_name, R.string.bagan_live_description) {
                BaganLiveWallpaper.previewIntent(this)
            })
        illustratedSection(R.string.theme_mandalay, ThemeStore.IllustratedPair.MANDALAY,
            R.string.target_home, R.string.target_lock)
        illustratedSection(R.string.theme_panda, ThemeStore.IllustratedPair.PANDA,
            R.string.target_home, R.string.target_lock,
            livePreviewRow(R.string.panda_live_name, R.string.panda_live_description) {
                PandaLiveWallpaper.previewIntent(this)
            })
        illustratedSection(R.string.theme_rouge, ThemeStore.IllustratedPair.ROUGE,
            R.string.target_home, R.string.target_lock,
            livePreviewRow(R.string.rouge_live_name, R.string.rouge_live_description) {
                RougeLiveWallpaper.previewIntent(this)
            })
        illustratedSection(R.string.theme_erosensi, ThemeStore.IllustratedPair.EROSENSI,
            R.string.erosensi_home_name, R.string.erosensi_lock_name,
            livePreviewRow(R.string.erosensi_live_name, R.string.erosensi_live_description) {
                ErosensiLiveWallpaper.previewIntent(this)
            })
        illustratedSection(R.string.pack_naruto, ThemeStore.IllustratedPair.NARUTO,
            R.string.naruto_home_name, R.string.naruto_lock_name,
            livePreviewRow(R.string.naruto_live_name, R.string.naruto_live_description) {
                NarutoLiveWallpaper.previewIntent(this)
            })

        section(getString(R.string.section_live))
        list.addView(card(row(getString(R.string.live_title), null) {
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

    private fun illustratedSection(title: Int, pair: ThemeStore.IllustratedPair, homeTitle: Int, lockTitle: Int,
                                   live: View? = null) {
        section(getString(title))
        val tiles = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(12), dp(12), dp(12), dp(10))
            listOf(WallpaperImage(pair.home, homeTitle), WallpaperImage(pair.lock, lockTitle)).forEach { art ->
                addView(illustratedTile(art) { previewIllustrated(title, art, pair) },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginStart = dp(4); marginEnd = dp(4)
                    })
            }
        }
        list.addView(if (live == null) card(tiles) else card(tiles, divider(), live))
    }

    private fun livePreviewRow(title: Int, description: Int, preview: () -> Intent) =
        row(getString(title), null) {
            runCatching { startActivity(preview()) }.onFailure {
                Toast.makeText(this, R.string.live_preview_unavailable, Toast.LENGTH_SHORT).show()
            }
        }

    private fun illustratedTile(art: WallpaperImage, onOpen: () -> Unit) = LinearLayout(this).apply {
        val label = getString(art.title)
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(4), dp(4), dp(4), dp(6))
        background = selectable(false)
        contentDescription = label
        addView(ImageView(context).apply {
            setImageBitmap(thumbnails.getOrPut(art.drawable) {
                IllustratedWallpaperArt.load(context, art.drawable, sampleSize = 4)
            })
            scaleType = ImageView.ScaleType.FIT_CENTER
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(216)))
        addView(text(label, 14f, ink, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, 0)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        })
        setOnClickListener { onOpen() }
    }

    private fun previewIllustrated(title: Int, art: WallpaperImage, pair: ThemeStore.IllustratedPair) {
        val label = getString(art.title)
        val imageHeight = minOf(dp(480), (resources.displayMetrics.heightPixels * .58f).toInt())
        val preview = FrameLayout(this).apply {
            setPadding(dp(16), dp(8), dp(16), dp(8))
            addView(ImageView(context).apply {
                setImageBitmap(IllustratedWallpaperArt.load(context, art.drawable, sampleSize = 2))
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = label
            }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, imageHeight))
        }
        AlertDialog.Builder(this).setTitle(label).setView(preview)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.wallpaper_choose_target) { _, _ ->
                chooseDestination(getString(title)) { flags ->
                    work {
                        val result = ThemeStore.applyStaticWallpapers(this, pair, flags)
                        getString(result.message) to result.complete
                    }
                }
            }.show()
    }

    private fun chooseTarget(label: String, set: (Int) -> Boolean) = chooseDestination(label) { flags ->
        work(getString(R.string.wallpaper_done)) { set(flags) }
    }

    /** Home, lock or both. */
    private fun chooseDestination(label: String, onChoose: (Int) -> Unit) {
        val options = arrayOf(getString(R.string.target_home), getString(R.string.target_lock), getString(R.string.target_both))
        AlertDialog.Builder(this).setTitle(label).setItems(options) { _, which ->
            val flags = when (which) {
                0 -> WallpaperManager.FLAG_SYSTEM
                1 -> WallpaperManager.FLAG_LOCK
                else -> ThemeStore.HOME_AND_LOCK
            }
            onChoose(flags)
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

    private fun work(done: String, job: () -> Boolean) = work {
        if (job()) done to true else getString(R.string.failed) to false
    }

    private fun work(job: () -> Pair<String, Boolean>) {
        if (busy) return
        busy = true
        Toast.makeText(this, R.string.applying, Toast.LENGTH_SHORT).show()
        Thread {
            val (message, ok) = runCatching(job).getOrElse { getString(R.string.failed) to false }
            runOnUiThread {
                busy = false
                Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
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
