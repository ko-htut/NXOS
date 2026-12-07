package dev.nx1.themes

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * NX page shell: paper background, back button, big title, rounded cards (same look as NX Settings).
 * Colours are the Monet surfaces Settings uses (surface container page, surface bright cards, primary accent), so a
 * page opened from Settings looks like part of it and follows the theme pack's colour (light theme since NX Settings
 * S11; before it light was the fixed NX greens).
 */
abstract class NxPage : Activity() {
    protected val nightUi by lazy {
        (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
    }
    /** Text on a pack's own light art (preview panels), which stays light in the dark theme. */
    protected val inkLight = Color.parseColor("#18251E")
    protected val mutedLight = Color.parseColor("#5B6B62")
    protected val ink by lazy { getColor(if (nightUi) android.R.color.system_on_surface_dark else android.R.color.system_on_surface_light) }
    protected val muted by lazy { getColor(if (nightUi) android.R.color.system_on_surface_variant_dark else android.R.color.system_on_surface_variant_light) }
    protected val mint by lazy { getColor(if (nightUi) android.R.color.system_primary_dark else android.R.color.system_primary_light) }
    protected val paper by lazy { getColor(if (nightUi) android.R.color.system_surface_container_dark else android.R.color.system_surface_container_light) }
    /** Card fill. */
    protected val surface by lazy { getColor(if (nightUi) android.R.color.system_surface_bright_dark else android.R.color.system_surface_bright_light) }
    /** Hairlines, dashed outlines and idle dots. */
    protected val line by lazy { getColor(if (nightUi) android.R.color.system_outline_variant_dark else android.R.color.system_outline_variant_light) }

    /** A pale tint of [accent] on the card colour. */
    protected fun soft(accent: Int, t: Float) = NxThemeSpec.blend(accent, surface, if (nightUi) minOf(t, .72f) else t)

    /** Text on a [fill]: dark on light fills (the dark theme's pale primary), white on dark ones. */
    protected fun onFill(fill: Int) = if (Color.luminance(fill) > .45f) inkLight else Color.WHITE

    /** [accent] as text or a stroke on a card: lighter in the dark theme so dark pack colours stay readable. */
    protected fun onCard(accent: Int) = if (nightUi) NxThemeSpec.blend(accent, Color.WHITE, .55f) else accent
    protected lateinit var list: LinearLayout

    protected fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()
    protected fun dpf(v: Int) = dp(v).toFloat()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setDecorFitsSystemWindows(false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), 0, dp(16), dp(32)) }
        setContentView(ScrollView(this).apply {
            setBackgroundColor(paper); isVerticalScrollBarEnabled = false; addView(list)
            setOnApplyWindowInsetsListener { v, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
                v.setPadding(0, bars.top, 0, bars.bottom); insets
            }
        })
        val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(if (nightUi) 0 else light, light)
    }

    override fun onResume() { super.onResume(); render() }

    protected abstract fun render()

    protected fun header(title: String, subtitle: String? = null, back: Boolean = true) {
        list.removeAllViews()
        list.addView(FrameLayout(this).apply {
            setPadding(0, dp(4), 0, 0)
            if (back) addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_nx_back); imageTintList = ColorStateList.valueOf(ink)
                contentDescription = getString(R.string.back); scaleType = ImageView.ScaleType.CENTER
                background = selectable(true)
                setOnClickListener { finish() }
            }, FrameLayout.LayoutParams(dp(48), dp(48)))
            else addView(View(context), FrameLayout.LayoutParams(dp(48), dp(48)))
        })
        list.addView(text(title, 30f, ink, true).apply { setPadding(dp(8), dp(8), 0, dp(4)) })
        if (subtitle != null) list.addView(text(subtitle, 14f, muted).apply { setPadding(dp(8), 0, dp(8), dp(4)) })
    }

    protected fun section(title: String) {
        list.addView(text(title, 14f, mint, true).apply { setPadding(dp(10), dp(22), 0, dp(8)) })
    }

    protected fun card(vararg rows: View) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply { setColor(surface); cornerRadius = dpf(24) }
        clipToOutline = true
        rows.forEach { addView(it) }
    }

    protected fun divider() = View(this).apply {
        setBackgroundColor(paper)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply { marginStart = dp(18); marginEnd = dp(18) }
    }

    protected fun row(title: String, summary: String?, onClick: () -> Unit): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(18), dp(14), dp(14), dp(14))
        isClickable = true; background = selectable(false)
        setOnClickListener { onClick() }
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(text(title, 16f, ink))
            if (summary != null) addView(text(summary, 13f, muted).apply { setPadding(0, dp(2), dp(8), 0) })
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(text("›", 22f, muted).apply { setPadding(dp(8), 0, 0, 0) })
    }

    protected fun optionRow(title: Int, options: List<String>, selected: Int, onPick: (Int) -> Unit) =
        row(getString(title), options.getOrNull(selected)) {
            AlertDialog.Builder(this).setTitle(title)
                .setSingleChoiceItems(options.toTypedArray(), selected) { dialog, which ->
                    dialog.dismiss()
                    onPick(which)
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }

    /** A titled segmented control; [selected] may be -1 (none). */
    protected fun segments(title: String, options: List<String>, selected: Int, accent: Int = mint, onPick: (Int) -> Unit) =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(16))
            addView(text(title, 16f, ink))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(4), dp(4), dp(4), dp(4))
                background = GradientDrawable().apply { setColor(paper); cornerRadius = dpf(24) }
                options.forEachIndexed { i, label ->
                    val on = i == selected
                    addView(text(label, 13.5f, if (on) onFill(accent) else ink, on).apply {
                        gravity = Gravity.CENTER; maxLines = 1
                        background = GradientDrawable().apply { setColor(if (on) accent else Color.TRANSPARENT); cornerRadius = dpf(20) }
                        isClickable = true; contentDescription = label
                        setOnClickListener { if (!on) onPick(i) }
                    }, LinearLayout.LayoutParams(0, dp(40), 1f))
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })
        }

    protected fun pill(label: String, fill: Int, fg: Int, onClick: () -> Unit) = text(label, 15f, fg, true).apply {
        gravity = Gravity.CENTER
        setPadding(dp(20), dp(12), dp(20), dp(12))
        background = GradientDrawable().apply { setColor(fill); cornerRadius = dpf(24) }
        isClickable = true
        setOnClickListener { onClick() }
    }

    protected fun selectable(round: Boolean) = obtainStyledAttributes(intArrayOf(
        if (round) android.R.attr.selectableItemBackgroundBorderless else android.R.attr.selectableItemBackground,
    )).let { a -> a.getDrawable(0).also { a.recycle() } }

    protected fun text(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color); setLineSpacing(0f, 1.2f)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }
}

/**
 * A small phone showing a theme: its wallpaper art, the clock, a quick-settings pill in the accent, and a dock of
 * NX icons. Illustrated backdrops are sampled and cached for the editor.
 */
class ThemePreview(context: Context) : View(context) {
    var spec: NxThemeSpec? = null
        set(value) { field = value; invalidate() }
    var dark = false
        set(value) { field = value; invalidate() }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val backdropPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val backdrops = mutableMapOf<ThemeStore.IllustratedPair, Bitmap>()
    private val packIcons = IconPacks.ALL.associateWith { pack -> IconPacks.previewIcons(pack).map { context.getDrawable(it)!! } }

    override fun onMeasure(w: Int, h: Int) {
        val width = MeasureSpec.getSize(w)
        val phoneW = minOf(width.toFloat(), resources.displayMetrics.density * 168)
        setMeasuredDimension(width, (phoneW * 2.16f).toInt())
    }

    override fun onDraw(cv: Canvas) {
        val s = spec ?: return
        val d = resources.displayMetrics.density
        val pw = minOf(width.toFloat(), d * 168)
        val ph = height.toFloat()
        val left = (width - pw) / 2
        val rect = RectF(left, 0f, left + pw, ph)
        val r = 22 * d
        cv.save()
        cv.clipPath(Path().apply { addRoundRect(rect, r, r, Path.Direction.CW) })
        cv.translate(left, 0f)
        val kind = when (s.wallpaper) {
            NxThemeSpec.WP_MASCOT -> WallpaperArt.Kind.HOME_MASCOT
            NxThemeSpec.WP_MOWMOW -> WallpaperArt.Kind.HOME_MOW
            else -> WallpaperArt.Kind.HOME_HILLS
        }
        val icons = packIcons.getValue(if (s.iconPack in IconPacks.ALL) s.iconPack else IconPacks.current(context))
        val illustrated = ThemeStore.illustratedPair(s.wallpaper)
        val packArt = ThemeStore.wallpaperPack(s)?.let { DataPacks.wallpaperPreview(context, it, lock = false) }
        if (packArt != null) {
            IllustratedWallpaperArt.draw(cv, packArt, pw, ph, backdropPaint)
        } else if (illustrated != null) {
            val bitmap = backdrops.getOrPut(illustrated) {
                IllustratedWallpaperArt.load(context, illustrated.home, sampleSize = 4)
            }
            IllustratedWallpaperArt.draw(cv, bitmap, pw, ph, backdropPaint)
        } else {
            WallpaperArt.draw(context, cv, s, pw, ph, kind)
        }
        if (dark) { p.color = Color.argb(110, 10, 20, 14); cv.drawRect(0f, 0f, pw, ph, p) }
        // Clock.
        p.color = if (dark || illustrated == ThemeStore.IllustratedPair.ROUGE) Color.WHITE else Color.parseColor("#18251E")
        p.textSize = 30 * d; p.typeface = Typeface.DEFAULT_BOLD
        cv.drawText("12:30", 14 * d, 52 * d, p)
        // Quick-settings pill in the accent.
        p.color = s.ink
        val tile = RectF(14 * d, 66 * d, pw - 14 * d, 92 * d)
        cv.drawRoundRect(tile, 13 * d, 13 * d, p)
        p.color = NxThemeSpec.blend(s.ink, Color.WHITE, .8f)
        cv.drawRoundRect(RectF(tile.left + 4 * d, tile.top + 4 * d, tile.left + 40 * d, tile.bottom - 4 * d), 10 * d, 10 * d, p)
        p.color = Color.WHITE; p.textSize = 11 * d
        cv.drawText("Wi-Fi", tile.left + 48 * d, tile.centerY() + 4 * d, p)
        // Dock.
        val size = 30 * d
        val gap = (pw - size * 4) / 5
        icons.forEachIndexed { i, ic ->
            val x = gap + i * (size + gap)
            val y = ph - size - 18 * d
            ic.setBounds(x.toInt(), y.toInt(), (x + size).toInt(), (y + size).toInt())
            ic.draw(cv)
        }
        cv.restore()
        p.style = Paint.Style.STROKE; p.strokeWidth = 4 * d; p.color = Color.parseColor("#1B2A22")
        cv.drawRoundRect(rect, r, r, p)
        p.style = Paint.Style.FILL
    }
}
