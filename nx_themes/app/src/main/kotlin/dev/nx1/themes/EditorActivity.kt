package dev.nx1.themes

import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputFilter
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Toast

/**
 * Make or change a theme: name, seed colour (NX swatches, hue / softness / depth sliders, or a hex code),
 * palette style, appearance and wallpaper. The preview follows every change.
 */
class EditorActivity : NxPage() {
    companion object {
        const val EXTRA_ID = "id"
        const val EXTRA_COPY = "copy"

        /** NX pastel-friendly seeds: the 7 NX palettes plus 9 more. */
        val SWATCHES = listOf("#216B48", "#2F9E7A", "#6E5BB8", "#D9774A", "#C9587F", "#3E84C0", "#B88A12",
            "#4F7A3A", "#1F7F86", "#8A5BB0", "#B5523B", "#A2456E", "#3B5FA8", "#6B6F2A", "#7A5C46", "#4C5D57")
            .map { Color.parseColor(it) }
    }

    private var id: String? = null
    private var isNew = true
    private lateinit var name: String
    private var seed = SWATCHES[0]
    private var style = NxThemeSpec.STYLE_SOFT
    private var dark: Boolean? = null
    private var wallpaper = NxThemeSpec.WP_HILLS
    private var iconPack = IconPacks.KEEP
    private var font = FontStyles.KEEP
    // Not edited on this page, but kept when a saved theme (a mix, plan A5) is edited: sounds, lock clock, pack Home icons.
    private var sounds = SoundPacks.KEEP
    private var clock = LockClocks.KEEP
    private var homeIcons: String? = null
    private var loaded = false

    private lateinit var preview: ThemePreview
    private lateinit var hexField: EditText
    private val hsv = FloatArray(3)
    private var syncing = false
    private val bars = mutableListOf<SeekBar>()

    private fun spec() = NxThemeSpec(id ?: ("custom-" + System.currentTimeMillis()), name.ifBlank { getString(R.string.theme_custom) },
        seed, style, dark, wallpaper, iconPack = iconPack, font = font, sounds = sounds, clock = clock, homeIcons = homeIcons)

    private fun load() {
        if (loaded) return
        loaded = true
        name = getString(R.string.theme_custom)
        val source = intent.getStringExtra(EXTRA_ID)?.let { ThemeStore.find(this, it) }
        if (source != null) {
            val copy = intent.getBooleanExtra(EXTRA_COPY, false) || source.builtIn
            id = if (copy) null else source.id
            isNew = copy
            name = if (copy) getString(R.string.copy_of, source.name) else source.name
            seed = source.seed ?: ThemeStore.current(this).seed ?: SWATCHES[0]
            style = source.style; dark = source.dark; iconPack = source.iconPack; font = source.font
            sounds = source.sounds; clock = source.clock; homeIcons = source.homeIcons
            wallpaper = if (source.wallpaper == NxThemeSpec.WP_KEEP && source.seed == null) NxThemeSpec.WP_HILLS else source.wallpaper
        } else {
            seed = SWATCHES[(System.currentTimeMillis() % SWATCHES.size).toInt()]
        }
        Color.colorToHSV(seed, hsv)
    }

    override fun render() {
        load()
        header(getString(if (isNew) R.string.editor_new else R.string.editor_edit))

        preview = ThemePreview(this).apply { spec = spec(); this.dark = dark == true }
        list.addView(preview, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = dp(8) })

        section(getString(R.string.section_name))
        list.addView(card(EditText(this).apply {
            setText(name); textSize = 17f; setTextColor(ink); background = null
            filters = arrayOf(InputFilter.LengthFilter(40))
            setPadding(dp(18), dp(16), dp(18), dp(16))
            contentDescription = getString(R.string.section_name)
            addTextChangedListener(watch { name = it; preview.spec = spec() })
        }))

        section(getString(R.string.section_colour))
        list.addView(card(swatchGrid(), divider(), sliders(), divider(), hexRow()))

        section(getString(R.string.section_style))
        list.addView(card(segments(getString(R.string.style_title), listOf(getString(R.string.style_soft),
            getString(R.string.style_vivid), getString(R.string.style_playful), getString(R.string.style_calm)),
            NxThemeSpec.STYLES.indexOf(style), mint) { i -> style = NxThemeSpec.STYLES[i]; rerender() }))

        section(getString(R.string.section_appearance))
        list.addView(card(segments(getString(R.string.appearance_title), listOf(getString(R.string.appearance_keep),
            getString(R.string.appearance_light), getString(R.string.appearance_dark)),
            when (dark) { null -> 0; false -> 1; true -> 2 }, mint) { i ->
            dark = when (i) { 0 -> null; 1 -> false; else -> true }; rerender()
        }))

        section(getString(R.string.section_wallpaper))
        val wallpaperOptions = listOf(R.string.wp_hills, R.string.wp_mascot, R.string.wp_mowmow,
            R.string.theme_erosensi, R.string.theme_rouge, R.string.theme_panda, R.string.pack_naruto, R.string.theme_mandalay,
            R.string.theme_bagan, R.string.theme_luffy, R.string.theme_cypher, R.string.wp_live, R.string.wp_keep)
            .map { getString(it) }
        list.addView(card(optionRow(R.string.wallpaper_kind, wallpaperOptions, NxThemeSpec.WALLPAPERS.indexOf(wallpaper)) { i ->
            wallpaper = NxThemeSpec.WALLPAPERS[i]; rerender()
        }))

        section(getString(R.string.section_font))
        val fonts = listOf(FontStyles.KEEP) + FontStyles.ALL
        list.addView(card(optionRow(R.string.font_title, listOf(getString(R.string.wp_keep)) +
            FontStyles.ALL.map { FontStyles.label(this, it) }, fonts.indexOf(font)) { i -> font = fonts[i]; rerender() }))

        section(getString(R.string.section_icons))
        val packs = listOf(IconPacks.KEEP) + IconPacks.ALL
        val packOptions = listOf(getString(R.string.wp_keep)) + IconPacks.ALL.map { IconPacks.label(this, it) }
        list.addView(card(optionRow(R.string.icons_title, packOptions, packs.indexOf(iconPack)) { i ->
            iconPack = packs[i]; rerender()
        }))

        list.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(24), 0, 0)
            addView(pill(getString(R.string.save_apply), mint, onFill(mint)) { save(apply = true) })
            addView(pill(getString(R.string.save), surface, ink) { save(apply = false) },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })
            addView(pill(getString(R.string.copy_code), surface, ink) { copyCode() },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })
            if (!isNew) addView(pill(getString(R.string.delete), Color.parseColor("#FBE3D6"), Color.parseColor("#A2451E")) {
                ThemeStore.delete(this@EditorActivity, this@EditorActivity.id!!); finish()
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })
        })
    }

    private fun rerender() {
        val scroll = list.parent as View
        val y = scroll.scrollY
        render()
        scroll.post { scroll.scrollTo(0, y) }
    }

    private fun swatchGrid() = GridLayout(this).apply {
        columnCount = 8
        setPadding(dp(14), dp(14), dp(14), dp(10))
        SWATCHES.forEachIndexed { i, c ->
            addView(android.widget.FrameLayout(context).apply {
                contentDescription = NxThemeSpec.hex(c)
                isClickable = true
                setOnClickListener { setSeed(c, fromSlider = false); rerender() }
                addView(View(context).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL; setColor(c)
                        if (c == seed) setStroke(dp(3), ink)
                    }
                }, android.widget.FrameLayout.LayoutParams(dp(32), dp(32), Gravity.CENTER))
            }, GridLayout.LayoutParams(GridLayout.spec(i / 8), GridLayout.spec(i % 8, 1f)).apply {
                width = 0; height = dp(40); setMargins(0, dp(2), 0, dp(2))
            })
        }
    }

    private fun sliders(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(10), dp(18), dp(6))
        bars.clear()
        fun bar(label: String, max: Int, value: Int, onMove: (Int) -> Unit) {
            addView(text(label, 13f, muted))
            addView(SeekBar(context).apply {
                this.max = max; progress = value; contentDescription = label
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) { if (fromUser) onMove(p) }
                    override fun onStartTrackingTouch(s: SeekBar) {}
                    override fun onStopTrackingTouch(s: SeekBar) {}
                })
                bars += this
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40)))
        }
        bar(getString(R.string.slider_hue), 359, hsv[0].toInt()) { hsv[0] = it.toFloat(); setSeed(Color.HSVToColor(hsv), true) }
        bar(getString(R.string.slider_softness), 100, (hsv[1] * 100).toInt()) { hsv[1] = it / 100f; setSeed(Color.HSVToColor(hsv), true) }
        bar(getString(R.string.slider_depth), 100, (hsv[2] * 100).toInt()) {
            hsv[2] = (it / 100f).coerceIn(.2f, 1f); setSeed(Color.HSVToColor(hsv), true)
        }
    }

    private fun hexRow(): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(18), dp(6), dp(18), dp(10))
        addView(text(getString(R.string.hex_label), 15f, ink), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        hexField = EditText(context).apply {
            setText(NxThemeSpec.hex(seed)); textSize = 16f; setTextColor(ink); typeface = android.graphics.Typeface.MONOSPACE
            filters = arrayOf(InputFilter.LengthFilter(7)); contentDescription = getString(R.string.hex_label)
            addTextChangedListener(watch { t -> if (!syncing) NxThemeSpec.parseHex(t)?.takeIf { t.length >= 6 }?.let { setSeed(it, false, fromHex = true) } })
        }
        addView(hexField)
    }

    private fun setSeed(c: Int, fromSlider: Boolean, fromHex: Boolean = false) {
        seed = c
        if (!fromSlider) {
            Color.colorToHSV(c, hsv)
            bars.getOrNull(0)?.progress = hsv[0].toInt()
            bars.getOrNull(1)?.progress = (hsv[1] * 100).toInt()
            bars.getOrNull(2)?.progress = (hsv[2] * 100).toInt()
        }
        if (!fromHex && ::hexField.isInitialized) { syncing = true; hexField.setText(NxThemeSpec.hex(c)); syncing = false }
        preview.spec = spec()
    }

    private fun save(apply: Boolean) {
        val s = spec()
        id = s.id
        ThemeStore.save(this, s)
        if (!apply) { Toast.makeText(this, getString(R.string.saved, s.name), Toast.LENGTH_SHORT).show(); finish(); return }
        Toast.makeText(this, R.string.applying, Toast.LENGTH_SHORT).show()
        Thread {
            val message = runCatching { ThemeStore.apply(this, s).message(this, s.name) }
                .getOrElse { getString(R.string.failed) }
            runOnUiThread {
                Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
                finish()
            }
        }.start()
    }

    private fun copyCode() {
        val code = ThemeCode.encode(spec())
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("NX theme", code))
        Toast.makeText(this, R.string.code_copied, Toast.LENGTH_SHORT).show()
    }

    private fun watch(onText: (String) -> Unit) = object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun afterTextChanged(s: Editable?) = onText(s?.toString().orEmpty())
    }
}
