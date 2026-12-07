package dev.nx1.themes

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.Toast
import org.json.JSONObject

/** NX Themes home: the current look, every theme (built-in and your own), style, appearance and wallpapers. */
class MainActivity : NxPage() {
    private var busy = false

    private var importAsked = false

    override fun render() {
        if (!importAsked && intent.getBooleanExtra("import", false)) { importAsked = true; list.post { importDialog() } }
        val current = ThemeStore.current(this)
        val dark = ThemeStore.isDark(this)
        header(getString(R.string.store_customize))

        section(getString(R.string.section_themes))
        val themes = ThemeStore.all(this)
        // Three compact columns: colour dots and the name; touch and hold a theme to edit it.
        val cols = 3
        val gap = dp(8)
        val cellW = (resources.displayMetrics.widthPixels - dp(32) - gap * (cols - 1)) / cols
        list.addView(GridLayout(this).apply {
            columnCount = cols
            (themes.map { it as NxThemeSpec? } + null).forEachIndexed { i, t ->
                val v = if (t == null) newCard() else themeCard(t, t.id == current.id)
                addView(v, GridLayout.LayoutParams(GridLayout.spec(i / cols), GridLayout.spec(i % cols)).apply {
                    width = cellW
                    if (i % cols != 0) marginStart = gap
                    if (i >= cols) topMargin = gap
                })
            }
        })

        section(getString(R.string.section_style))
        val styleIndex = NxThemeSpec.STYLES.indexOf(current.style)
        list.addView(card(segments(getString(R.string.style_title), styleLabels(), styleIndex, current.ink) { i ->
            work { ThemeStore.setStyle(this, NxThemeSpec.STYLES[i]).message(this, current.name) }
        }))

        section(getString(R.string.section_icons))
        val pack = IconPacks.current(this)
        list.addView(card(optionRow(R.string.icons_title, IconPacks.ALL.map { IconPacks.label(this, it) },
            IconPacks.ALL.indexOf(pack)) { i ->
            val chosen = IconPacks.ALL[i]
            work {
                val result = IconPacks.apply(this, chosen)
                val name = IconPacks.label(this, chosen)
                if (result.systemEnabled == 0) getString(R.string.icons_home_selected, name)
                else getString(R.string.icons_system_selected, name, result.systemEnabled, result.systemTargets)
            }
        }))

        section(getString(R.string.section_font))
        val font = ThemeStore.currentFont(this)
        list.addView(card(optionRow(R.string.font_title, FontStyles.ALL.map { FontStyles.label(this, it) },
            FontStyles.ALL.indexOf(font)) { i ->
            val chosen = FontStyles.ALL[i]
            work { ThemeStore.setFont(this, chosen).message(this, FontStyles.label(this, chosen)) }
        }))

        section(getString(R.string.section_appearance))
        list.addView(card(segments(getString(R.string.appearance_title),
            listOf(getString(R.string.appearance_light), getString(R.string.appearance_dark)), if (dark) 1 else 0, current.ink) { i ->
            if (!ThemeStore.setDark(this, i == 1)) startActivity(Intent("android.settings.DARK_THEME_SETTINGS"))
            render()
        }))

        section(getString(R.string.section_wallpaper))
        list.addView(card(
            row(getString(R.string.wallpapers_title), null) {
                startActivity(Intent(this, WallpaperActivity::class.java))
            },
            divider(),
            row(getString(R.string.wallpaper_match), null) {
                work(getString(R.string.wallpaper_done)) { ThemeStore.applyWallpaper(this, current,
                    if (current.wallpaper == NxThemeSpec.WP_KEEP) NxThemeSpec.WP_HILLS else current.wallpaper) }
            },
            divider(),
            row(getString(R.string.live_title), null) {
                if (!ThemeStore.canSetLive(this)) startActivity(ThemeStore.liveIntent(this)) else work(getString(R.string.live_done)) { ThemeStore.applyWallpaper(this, current, NxThemeSpec.WP_LIVE) }
            },
        ))

        section(getString(R.string.section_share))
        list.addView(card(
            row(getString(R.string.import_title), null) { importDialog() },
        ))
    }

    private fun styleLabels() = listOf(getString(R.string.style_soft), getString(R.string.style_vivid),
        getString(R.string.style_playful), getString(R.string.style_calm))

    private fun themeCard(t: NxThemeSpec, selected: Boolean): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(10), dp(10), dp(10), dp(10))
        background = GradientDrawable().apply {
            setColor(t.card); cornerRadius = dpf(18)
            if (selected) setStroke(dp(2), t.ink)
        }
        isClickable = true
        contentDescription = t.name
        setOnClickListener { if (!selected || ThemeStore.illustratedPair(t.wallpaper) != null) applyTheme(t) }
        setOnLongClickListener {
            startActivity(Intent(this@MainActivity, EditorActivity::class.java).putExtra(EditorActivity.EXTRA_ID, t.id)
                .putExtra(EditorActivity.EXTRA_COPY, t.builtIn))
            true
        }
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            val tones = if (t.seed == null) listOf(Color.parseColor("#9CC9B1"), Color.parseColor("#C9B8EA"), Color.parseColor("#F2C3A8"))
            else listOf(t.ink, NxThemeSpec.blend(t.ink, Color.WHITE, .45f), Color.WHITE)
            tones.forEach { col ->
                addView(View(context).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(col) } },
                    LinearLayout.LayoutParams(dp(16), dp(16)).apply { marginEnd = dp(4) })
            }
        })
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, 0)
            // The tile is the theme's own light card colour, in both light and dark.
            addView(text(t.name, 13f, inkLight, selected).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (selected) addView(text("✓", 14f, t.ink, true))
        })
    }

    private fun newCard(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
        setPadding(dp(10), dp(10), dp(10), dp(10))
        minimumHeight = dp(70)
        background = GradientDrawable().apply {
            setColor(surface); cornerRadius = dpf(18)
            setStroke(dp(2), line, dpf(6), dpf(5))
        }
        isClickable = true
        contentDescription = getString(R.string.new_theme)
        setOnClickListener { startActivity(Intent(this@MainActivity, EditorActivity::class.java)) }
        addView(text("+", 20f, mint, true).apply { gravity = Gravity.CENTER })
        addView(text(getString(R.string.new_theme), 13f, ink, true).apply { gravity = Gravity.CENTER; maxLines = 1 })
    }

    private fun applyTheme(t: NxThemeSpec) = work { ThemeStore.apply(this, t).message(this, t.name) }

    private fun work(done: String, job: () -> Boolean) = work { if (job()) done else getString(R.string.failed) }

    /** Runs theme updates off the main thread, then refreshes the page. */
    private fun work(job: () -> String) {
        if (busy) return
        busy = true
        Toast.makeText(this, R.string.applying, Toast.LENGTH_SHORT).show()
        Thread {
            val message = runCatching(job).getOrElse { getString(R.string.failed) }
            runOnUiThread {
                busy = false
                Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
                render()
            }
        }.start()
    }

    private fun importDialog() {
        val input = EditText(this).apply { hint = getString(R.string.import_hint); minLines = 3 }
        AlertDialog.Builder(this)
            .setTitle(R.string.import_title)
            .setView(LinearLayout(this).apply { setPadding(dp(20), dp(8), dp(20), 0); addView(input) })
            .setPositiveButton(R.string.import_action) { _, _ ->
                val spec = ThemeCode.decode(input.text.toString())
                if (spec == null) Toast.makeText(this, R.string.import_bad, Toast.LENGTH_LONG).show()
                else {
                    ThemeStore.save(this, spec.copy(id = "custom-" + System.currentTimeMillis()))
                    Toast.makeText(this, getString(R.string.import_done, spec.name), Toast.LENGTH_SHORT).show()
                    render()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}

/** A theme as shareable text: "NXTHEME1:" + its JSON. */
object ThemeCode {
    private const val PREFIX = "NXTHEME1:"
    fun encode(spec: NxThemeSpec) = PREFIX + spec.toJson().apply { remove("id") }.toString()
    fun decode(text: String): NxThemeSpec? = runCatching {
        val body = text.trim().let { if (it.startsWith(PREFIX)) it.removePrefix(PREFIX) else it }
        NxThemeSpec.fromJson(JSONObject(body))
    }.getOrNull()
}
