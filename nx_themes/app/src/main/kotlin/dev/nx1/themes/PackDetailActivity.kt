package dev.nx1.themes

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import java.util.Date

/**
 * A theme pack's page in the NX Theme Store: swipe through Home, Lock screen, Icons and Font previews, choose which
 * parts to apply (all by default), then one Apply. After applying it shows what changed and offers Restore.
 */
class PackDetailActivity : NxPage() {
    companion object { const val EXTRA_ID = "id" }

    private var parts = ThemeStore.Parts()
    private var busy = false
    private var result: String? = null

    override fun render() {
        val pack = ThemeStore.find(this, intent.getStringExtra(EXTRA_ID) ?: "") ?: run { finish(); return }
        val applied = ThemeStore.current(this).id == pack.id
        header(pack.name, getString(R.string.detail_summary))

        // Previews: swipe sideways.
        list.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(8), 0, dp(4))
                fun panel(label: Int, v: View) = addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
                    addView(v, LinearLayout.LayoutParams(dp(168), dp(363)))
                    addView(text(getString(label), 13f, muted).apply { setPadding(0, dp(6), 0, 0) })
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(14) })
                panel(R.string.preview_home, ThemePreview(context).apply { spec = pack })
                panel(R.string.preview_lock, LockPreview(context, pack))
                panel(R.string.preview_icons, iconsPanel(pack))
                panel(R.string.preview_font, fontPanel(pack))
            })
        })
        list.addView(text(getString(R.string.detail_swipe), 12f, muted).apply { gravity = Gravity.CENTER; setPadding(0, dp(2), 0, 0) })

        // What's inside, each part with a switch.
        section(getString(R.string.detail_parts))
        list.addView(card(
            partRow(R.string.store_has_colours, getString(R.string.part_colours_summary), parts.colours) { parts = parts.copy(colours = it) },
            divider(),
            partRow(R.string.store_has_wallpaper, wallpaperLabel(pack), parts.wallpaper) { parts = parts.copy(wallpaper = it) },
            divider(),
            partRow(R.string.store_has_icons, IconPacks.label(this, pack.iconPack), parts.icons) { parts = parts.copy(icons = it) },
            divider(),
            partRow(R.string.store_has_font, FontStyles.label(this, pack.font), parts.font) { parts = parts.copy(font = it) },
        ))

        result?.let { list.addView(text(it, 14f, mint, true).apply { setPadding(dp(10), dp(14), dp(10), 0) }) }

        val nothing = !parts.colours && !parts.wallpaper && !parts.icons && !parts.font
        val label = when {
            busy -> getString(R.string.applying)
            applied && parts == ThemeStore.Parts() -> getString(R.string.store_applied)
            nothing -> getString(R.string.detail_choose)
            parts == ThemeStore.Parts() -> getString(R.string.store_apply)
            else -> getString(R.string.detail_apply_selected)
        }
        list.addView(pill(label, if (nothing) Color.parseColor("#C9D3CD") else pack.ink, Color.WHITE) {
            if (!busy && !nothing && !(applied && parts == ThemeStore.Parts())) apply(pack)
        }.apply { contentDescription = getString(R.string.store_apply_named, pack.name) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)).apply { topMargin = dp(18) })
        if (ThemeStore.previous(this) != null) list.addView(pill(getString(R.string.restore_title), Color.WHITE, ink) {
            if (!busy) work { if (ThemeStore.restorePrevious(this)) getString(R.string.restore_done) else getString(R.string.failed) }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)).apply { topMargin = dp(10) })
    }

    private fun wallpaperLabel(pack: NxThemeSpec) = getString(when (pack.wallpaper) {
        NxThemeSpec.WP_LIVE -> R.string.wp_live
        NxThemeSpec.WP_MASCOT -> R.string.wp_mascot
        NxThemeSpec.WP_HILLS -> R.string.wp_hills
        else -> R.string.part_wallpaper_art
    })

    private fun apply(pack: NxThemeSpec) = work {
        val r = ThemeStore.applyParts(this, pack, parts)
        val done = mutableListOf<String>()
        if (parts.colours) done += getString(R.string.store_has_colours)
        if (parts.wallpaper) done += getString(R.string.store_has_wallpaper)
        if (parts.icons && r.icons != null) done += getString(R.string.store_has_icons) + " ${r.icons.systemEnabled}/${r.icons.systemTargets}"
        if (parts.font) done += getString(R.string.store_has_font)
        r.message(this, pack.name) + "\n" + done.joinToString(" · ")
    }

    private fun work(job: () -> String) {
        busy = true; result = null
        render()
        Thread {
            val message = runCatching(job).getOrElse { getString(R.string.failed) }
            runOnUiThread { busy = false; result = message; render() }
        }.start()
    }

    private fun partRow(title: Int, summary: String, checked: Boolean, onChange: (Boolean) -> Unit): View {
        val sw = Switch(this).apply {
            isChecked = checked; isClickable = false; isFocusable = false
            thumbTintList = ColorStateList.valueOf(Color.WHITE)
            trackTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(mint, Color.parseColor("#C9D3CD")))
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(12), dp(14), dp(12))
            isClickable = true; background = selectable(false)
            contentDescription = getString(title)
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(text(getString(title), 16f, ink))
                addView(text(summary, 13f, muted).apply { setPadding(0, dp(2), dp(8), 0) })
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(sw)
            setOnClickListener { onChange(!sw.isChecked); render() }
        }
    }

    private fun iconsPanel(pack: NxThemeSpec) = LinearLayout(this).apply {
        gravity = Gravity.CENTER
        setPadding(dp(12), dp(12), dp(12), dp(12))
        background = GradientDrawable().apply { setColor(pack.card); cornerRadius = dpf(22) }
        addView(GridLayout(context).apply {
            columnCount = 2
            IconPacks.previewIcons(pack.iconPack).forEachIndexed { i, id ->
                addView(ImageView(context).apply { setImageResource(id) }, GridLayout.LayoutParams(GridLayout.spec(i / 2), GridLayout.spec(i % 2, 1f)).apply {
                    width = 0; height = dp(70); setMargins(dp(4), dp(14), dp(4), dp(14))
                })
            }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun fontPanel(pack: NxThemeSpec) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(28), dp(16), dp(16))
        background = GradientDrawable().apply { setColor(pack.card); cornerRadius = dpf(22) }
        val style = if (pack.font == FontStyles.KEEP) FontStyles.DEFAULT else pack.font
        addView(TextView(context).apply { text = "Aa"; textSize = 64f; setTextColor(pack.ink); typeface = FontStyles.headline(style) })
        addView(TextView(context).apply { text = FontStyles.label(context, style); textSize = 18f; setTextColor(ink); typeface = FontStyles.headline(style) })
        addView(TextView(context).apply {
            text = getString(R.string.font_sample_long); textSize = 14f; setTextColor(muted); typeface = FontStyles.body(style)
            setPadding(0, dp(10), 0, 0)
        })
    }

    /** The lock screen: the pack's lock wallpaper with a big clock in its font. */
    private class LockPreview(context: Context, val pack: NxThemeSpec) : View(context) {
        private val d = resources.displayMetrics.density
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private var art: Bitmap? = null

        override fun onDraw(cv: Canvas) {
            val w = width.toFloat(); val h = height.toFloat(); val r = 22 * d
            cv.save()
            cv.clipPath(Path().apply { addRoundRect(RectF(0f, 0f, w, h), r, r, Path.Direction.CW) })
            val pair = ThemeStore.illustratedPair(pack.wallpaper)
            if (pair != null) {
                val bmp = art ?: IllustratedWallpaperArt.load(context, pair.lock, sampleSize = 4).also { art = it }
                IllustratedWallpaperArt.draw(cv, bmp, w, h, p)
            } else {
                val kind = when (pack.wallpaper) {
                    NxThemeSpec.WP_MASCOT -> WallpaperArt.Kind.LOCK_MASCOT
                    NxThemeSpec.WP_MOWMOW -> WallpaperArt.Kind.LOCK_MOW
                    else -> WallpaperArt.Kind.LOCK_HILLS
                }
                WallpaperArt.draw(context, cv, pack, w, h, kind)
            }
            val style = if (pack.font == FontStyles.KEEP) FontStyles.DEFAULT else pack.font
            p.color = Color.WHITE; p.setShadowLayer(6 * d, 0f, 1 * d, Color.argb(110, 0, 0, 0))
            p.textAlign = Paint.Align.CENTER
            p.typeface = FontStyles.headline(style); p.textSize = 46 * d
            cv.drawText(DateFormat.format("HH:mm", Date()).toString(), w / 2, 92 * d, p)
            p.typeface = FontStyles.body(style); p.textSize = 13 * d
            cv.drawText(DateFormat.format("EEE, d MMM", Date()).toString(), w / 2, 114 * d, p)
            p.clearShadowLayer()
            cv.restore()
            p.style = Paint.Style.STROKE; p.strokeWidth = 4 * d; p.color = Color.parseColor("#1B2A22")
            cv.drawRoundRect(RectF(0f, 0f, w, h), r, r, p)
            p.style = Paint.Style.FILL
        }
    }
}
