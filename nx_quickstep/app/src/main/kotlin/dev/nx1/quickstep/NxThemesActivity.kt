package dev.nx1.quickstep

import android.app.Activity
import android.app.UiModeManager
import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject

/**
 * NX Themes: one page for the system look.
 *
 *   theme cards (7 NX palettes + "From wallpaper") → style (Soft = TONAL_SPOT, Vivid = VIBRANT)
 *   → appearance (Light / Dark) → matching wallpaper (generated NX hills in the theme's pastel).
 *
 * Colours go through Monet's `theme_customization_overlay_packages` (WRITE_SECURE_SETTINGS).
 * Dark mode needs MODIFY_DAY_NIGHT_MODE; without it the row opens the stock Dark theme page.
 */
class NxThemesActivity : Activity() {
    data class NxTheme(val id: String, val seed: String?, val card: Int, val ink: Int, val name: Int)

    private val pal by lazy { NxPalette(this) }
    private val ink by lazy { pal.ink }
    private val muted by lazy { pal.muted }
    private val mint by lazy { pal.mint }
    private val paper by lazy { pal.paper }

    private val themes = listOf(
        NxTheme("nx", "FF216B48", c("#DCEFE4"), c("#216B48"), R.string.theme_nx),
        NxTheme("mint", "FF2F9E7A", c("#D8F1E6"), c("#2F9E7A"), R.string.theme_mint),
        NxTheme("lavender", "FF6E5BB8", c("#E8E2F7"), c("#6E5BB8"), R.string.theme_lavender),
        NxTheme("peach", "FFD9774A", c("#FBE3D6"), c("#D9774A"), R.string.theme_peach),
        NxTheme("pink", "FFC9587F", c("#F7DEE8"), c("#C9587F"), R.string.theme_pink),
        NxTheme("sky", "FF3E84C0", c("#DDEBF4"), c("#3E84C0"), R.string.theme_sky),
        NxTheme("butter", "FFB88A12", c("#F7EDC6"), c("#B88A12"), R.string.theme_butter),
        NxTheme("wallpaper", null, c("#EEF0EE"), c("#5B6B62"), R.string.theme_wallpaper),
    )

    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setDecorFitsSystemWindows(false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(if (pal.dark) 0 else light, light)
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), 0, dp(16), dp(28))
        }
        setContentView(ScrollView(this).apply {
            setBackgroundColor(paper)
            isVerticalScrollBarEnabled = false
            addView(list)
            setOnApplyWindowInsetsListener { v, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                v.setPadding(0, bars.top, 0, bars.bottom)
                insets
            }
        })
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        list.removeAllViews()
        list.addView(topBar())
        list.addView(text(getString(R.string.themes_title), 30f, ink, bold = true).apply {
            setPadding(dp(8), dp(12), 0, dp(4))
        })
        list.addView(text(getString(R.string.themes_summary), 14f, muted).apply { setPadding(dp(8), 0, 0, dp(8)) })

        val current = currentTheme(this)
        list.addView(GridLayout(this).apply {
            columnCount = 2
            setPadding(0, dp(8), 0, 0)
            themes.forEachIndexed { i, t ->
                addView(themeCard(t, t.id == current.id),
                    GridLayout.LayoutParams(GridLayout.spec(i / 2), GridLayout.spec(i % 2, 1f)).apply {
                        width = 0
                        setMargins(if (i % 2 == 0) 0 else dp(6), if (i < 2) 0 else dp(12), if (i % 2 == 0) dp(6) else 0, 0)
                    })
            }
        })

        section(getString(R.string.section_style))
        val vivid = currentStyle() == "VIBRANT"
        list.addView(card(segmentRow(getString(R.string.style_title),
            getString(R.string.style_soft) to !vivid, getString(R.string.style_vivid) to vivid) { second ->
            apply(current, if (second) "VIBRANT" else "TONAL_SPOT")
        }))

        section(getString(R.string.section_appearance))
        val dark = getSystemService(UiModeManager::class.java).nightMode == UiModeManager.MODE_NIGHT_YES
        list.addView(card(
            segmentRow(getString(R.string.appearance_title),
                getString(R.string.appearance_light) to !dark, getString(R.string.appearance_dark) to dark) { second ->
                setDark(second)
            },
            divider(),
            row(getString(R.string.wallpaper_match), getString(R.string.wallpaper_match_summary,
                getString(current.name))) { applyWallpaper(current) },
        ))
    }

    // ------------------------------------------------------------------ actions

    private fun apply(theme: NxTheme, style: String = currentStyle()) {
        val json = JSONObject()
        if (theme.seed != null) {
            json.put("android.theme.customization.color_source", "preset")
            json.put("android.theme.customization.system_palette", theme.seed)
            json.put("android.theme.customization.accent_color", theme.seed)
        } else {
            json.put("android.theme.customization.color_source", "home_wallpaper")
        }
        json.put("android.theme.customization.theme_style", style)
        Settings.Secure.putString(contentResolver, THEME_KEY, json.toString())
        render()
    }

    private fun setDark(on: Boolean) {
        try {
            getSystemService(UiModeManager::class.java)
                .setNightMode(if (on) UiModeManager.MODE_NIGHT_YES else UiModeManager.MODE_NIGHT_NO)
            render()
        } catch (e: SecurityException) {
            // MODIFY_DAY_NIGHT_MODE arrives with the next system image; until then use the stock page.
            startActivity(Intent("android.settings.DARK_THEME_SETTINGS"))
        }
    }

    private fun applyWallpaper(theme: NxTheme) {
        Thread {
            val m = resources.displayMetrics
            val bitmap = nxWallpaper(theme, m.widthPixels, m.heightPixels)
            val ok = runCatching {
                WallpaperManager.getInstance(this).setBitmap(bitmap, null, true, WallpaperManager.FLAG_SYSTEM)
            }.isSuccess
            runOnUiThread {
                Toast.makeText(this, if (ok) R.string.wallpaper_done else R.string.wallpaper_failed, Toast.LENGTH_SHORT).show()
            }
        }.start()
    }

    /** Soft NX hills (like the NX default wallpaper) in the theme's pastel, with a few sparkles. */
    private fun nxWallpaper(theme: NxTheme, w: Int, h: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val base = theme.card
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), blend(base, Color.WHITE, .55f), base, Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = null
        fun hill(top: Float, lift: Float, color: Int) {
            p.color = color
            cv.drawPath(Path().apply {
                moveTo(0f, h * top)
                cubicTo(w * .3f, h * (top - lift), w * .65f, h * (top + lift), w.toFloat(), h * (top - lift * .4f))
                lineTo(w.toFloat(), h.toFloat()); lineTo(0f, h.toFloat()); close()
            }, p)
        }
        hill(.78f, .05f, blend(base, theme.ink, .18f))
        hill(.86f, .04f, blend(base, theme.ink, .32f))
        p.color = blend(Color.WHITE, theme.ink, .25f)
        listOf(.18f to .22f, .82f to .30f, .70f to .12f, .30f to .48f).forEachIndexed { i, (x, y) ->
            val r = w * (if (i % 2 == 0) .012f else .008f)
            cv.drawPath(Path().apply {
                moveTo(w * x, h * y - r * 2); quadTo(w * x, h * y, w * x + r * 2, h * y)
                quadTo(w * x, h * y, w * x, h * y + r * 2); quadTo(w * x, h * y, w * x - r * 2, h * y)
                quadTo(w * x, h * y, w * x, h * y - r * 2); close()
            }, p)
        }
        return bmp
    }

    // ------------------------------------------------------------------ state

    private fun currentStyle(): String = runCatching {
        JSONObject(Settings.Secure.getString(contentResolver, THEME_KEY) ?: "{}")
            .optString("android.theme.customization.theme_style", "TONAL_SPOT")
    }.getOrDefault("TONAL_SPOT")

    // ------------------------------------------------------------------ views

    private fun themeCard(t: NxTheme, selected: Boolean): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(14), dp(14), dp(14))
        background = GradientDrawable().apply {
            setColor(t.card); cornerRadius = dpf(22)
            if (selected) setStroke(dp(3), t.ink)
        }
        isClickable = true
        contentDescription = getString(t.name)
        setOnClickListener { if (!selected) apply(t) }
        // Three tone dots: accent, a lighter tone, the card itself.
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            listOf(t.ink, blend(t.ink, Color.WHITE, .45f), Color.WHITE).forEach { col ->
                addView(View(context).apply {
                    background = if (t.seed == null) GradientDrawable(GradientDrawable.Orientation.TL_BR,
                        intArrayOf(c("#9CC9B1"), c("#C9B8EA"), c("#F2C3A8"))).apply { shape = GradientDrawable.OVAL }
                    else GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(col) }
                }, LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(6) })
            }
        })
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(14), 0, 0)
            // The card is the theme's own light colour in both light and dark.
            addView(text(getString(t.name), 15f, Color.parseColor("#18251E"), bold = selected),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (selected) addView(text("✓", 16f, t.ink, bold = true))
        })
    }

    private fun segmentRow(title: String, a: Pair<String, Boolean>, b: Pair<String, Boolean>, onPick: (Boolean) -> Unit) =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(16))
            addView(text(title, 16f, ink))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(4), dp(4), dp(4), dp(4))
                background = GradientDrawable().apply { setColor(paper); cornerRadius = dpf(24) }
                addView(segment(a.first, a.second) { onPick(false) }, LinearLayout.LayoutParams(0, dp(40), 1f))
                addView(segment(b.first, b.second) { onPick(true) }, LinearLayout.LayoutParams(0, dp(40), 1f))
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(10)
            })
        }

    private fun segment(label: String, selected: Boolean, onClick: () -> Unit) = text(
        label, 14f, if (selected) pal.onFill(mint) else ink, bold = selected,
    ).apply {
        gravity = Gravity.CENTER
        background = GradientDrawable().apply { setColor(if (selected) mint else Color.TRANSPARENT); cornerRadius = dpf(20) }
        isClickable = true
        setOnClickListener { if (!selected) onClick() }
    }

    private fun topBar(): View = FrameLayout(this).apply {
        setPadding(0, dp(4), 0, 0)
        addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_nx_back)
            imageTintList = ColorStateList.valueOf(ink)
            contentDescription = getString(R.string.back)
            scaleType = ImageView.ScaleType.CENTER
            background = selectable(round = true)
            setOnClickListener { finish() }
        }, FrameLayout.LayoutParams(dp(48), dp(48)))
    }

    private fun section(title: String) {
        list.addView(text(title, 14f, mint, bold = true).apply { setPadding(dp(10), dp(22), 0, dp(8)) })
    }

    private fun card(vararg rows: View): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply { setColor(pal.surface); cornerRadius = dpf(24) }
        clipToOutline = true
        rows.forEach { addView(it) }
    }

    private fun divider(): View = View(this).apply {
        setBackgroundColor(paper)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply {
            marginStart = dp(18); marginEnd = dp(18)
        }
    }

    private fun row(title: String, summary: String, onClick: () -> Unit): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(18), dp(14), dp(14), dp(14))
        isClickable = true
        background = selectable(round = false)
        setOnClickListener { onClick() }
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(text(title, 16f, ink))
            addView(text(summary, 13f, muted).apply { setPadding(0, dp(2), 0, 0) })
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(text("›", 22f, muted).apply { setPadding(dp(8), 0, 0, 0) })
    }

    private fun selectable(round: Boolean) = obtainStyledAttributes(intArrayOf(
        if (round) android.R.attr.selectableItemBackgroundBorderless else android.R.attr.selectableItemBackground,
    )).let { a -> a.getDrawable(0).also { a.recycle() } }

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        setLineSpacing(0f, 1.2f)
    }

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()
    private fun dpf(v: Int) = dp(v).toFloat()

    companion object {
        const val THEME_KEY = "theme_customization_overlay_packages"

        private fun c(hex: String) = Color.parseColor(hex)

        private fun blend(a: Int, b: Int, t: Float) = Color.rgb(
            (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
            (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
            (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt(),
        )

        /** The theme matching the current Monet setting (unknown presets fall back to "From wallpaper"). */
        fun currentThemeId(context: Context): String = runCatching {
            val json = JSONObject(Settings.Secure.getString(context.contentResolver, THEME_KEY) ?: "{}")
            if (json.optString("android.theme.customization.color_source") != "preset") return@runCatching "wallpaper"
            val seed = json.optString("android.theme.customization.system_palette").uppercase()
            SEEDS[seed] ?: "wallpaper"
        }.getOrDefault("wallpaper")

        private val SEEDS = mapOf(
            "FF216B48" to "nx", "FF2F9E7A" to "mint", "FF6E5BB8" to "lavender", "FFD9774A" to "peach",
            "FFC9587F" to "pink", "FF3E84C0" to "sky", "FFB88A12" to "butter",
        )

        fun themeNameRes(id: String) = when (id) {
            "nx" -> R.string.theme_nx; "mint" -> R.string.theme_mint; "lavender" -> R.string.theme_lavender
            "peach" -> R.string.theme_peach; "pink" -> R.string.theme_pink; "sky" -> R.string.theme_sky
            "butter" -> R.string.theme_butter; else -> R.string.theme_wallpaper
        }
    }

    private fun currentTheme(context: Context) = currentThemeId(context).let { id -> themes.first { it.id == id } }
}
