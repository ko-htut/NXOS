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
        header(getString(R.string.app_name), getString(R.string.main_summary))

        list.addView(ThemePreview(this).apply { spec = current; this.dark = dark },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(12)
            })
        list.addView(text(current.name, 16f, ink, true).apply { gravity = Gravity.CENTER; setPadding(0, dp(10), 0, 0) })

        section(getString(R.string.section_themes))
        val themes = ThemeStore.all(this)
        list.addView(GridLayout(this).apply {
            columnCount = 2
            (themes.map { it as NxThemeSpec? } + null).forEachIndexed { i, t ->
                val v = if (t == null) newCard() else themeCard(t, t.id == current.id)
                addView(v, GridLayout.LayoutParams(GridLayout.spec(i / 2), GridLayout.spec(i % 2, 1f)).apply {
                    width = 0
                    setMargins(if (i % 2 == 0) 0 else dp(6), if (i < 2) 0 else dp(12), if (i % 2 == 0) dp(6) else 0, 0)
                })
            }
        })
        list.addView(text(getString(R.string.themes_hint), 13f, muted).apply { setPadding(dp(10), dp(10), dp(10), 0) })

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
        }, iconRow(pack)))
        if (!IconPacks.canSwitch(this)) list.addView(text(getString(R.string.icons_note), 13f, muted).apply {
            setPadding(dp(10), dp(8), dp(10), 0)
        })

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
            row(getString(R.string.wallpapers_title), getString(R.string.wallpapers_summary)) {
                startActivity(Intent(this, WallpaperActivity::class.java))
            },
            divider(),
            row(getString(R.string.wallpaper_match), getString(R.string.wallpaper_match_summary, current.name)) {
                work(getString(R.string.wallpaper_done)) { ThemeStore.applyWallpaper(this, current,
                    if (current.wallpaper == NxThemeSpec.WP_KEEP) NxThemeSpec.WP_HILLS else current.wallpaper) }
            },
            divider(),
            row(getString(R.string.live_title), getString(R.string.live_summary)) {
                if (!ThemeStore.canSetLive(this)) startActivity(ThemeStore.liveIntent(this)) else work(getString(R.string.live_done)) { ThemeStore.applyWallpaper(this, current, NxThemeSpec.WP_LIVE) }
            },
        ))

        section(getString(R.string.section_share))
        list.addView(card(
            row(getString(R.string.import_title), getString(R.string.import_summary)) { importDialog() },
        ))
    }

    private fun iconRow(pack: String) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
        setPadding(dp(12), 0, dp(12), dp(16))
        IconPacks.previewIcons(pack).forEach { id ->
            addView(android.widget.ImageView(context).apply { setImageResource(id) },
                LinearLayout.LayoutParams(0, dp(56), 1f))
        }
    }

    private fun styleLabels() = listOf(getString(R.string.style_soft), getString(R.string.style_vivid),
        getString(R.string.style_playful), getString(R.string.style_calm))

    private fun themeCard(t: NxThemeSpec, selected: Boolean): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(14), dp(14), dp(14))
        background = GradientDrawable().apply {
            setColor(t.card); cornerRadius = dpf(22)
            if (selected) setStroke(dp(3), t.ink)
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
                    LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(6) })
            }
        })
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(14), 0, 0)
            addView(text(t.name, 15f, ink, selected).apply { maxLines = 1 },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (selected) addView(text("✓", 16f, t.ink, true))
        })
        addView(text(if (t.builtIn) getString(R.string.tag_builtin) else getString(R.string.tag_custom), 12f, muted))
    }

    private fun newCard(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
        setPadding(dp(14), dp(14), dp(14), dp(14))
        minimumHeight = dp(112)
        background = GradientDrawable().apply {
            setColor(Color.WHITE); cornerRadius = dpf(22)
            setStroke(dp(2), Color.parseColor("#C9D3CD"), dpf(6), dpf(5))
        }
        isClickable = true
        contentDescription = getString(R.string.new_theme)
        setOnClickListener { startActivity(Intent(this@MainActivity, EditorActivity::class.java)) }
        addView(text("+", 28f, mint, true).apply { gravity = Gravity.CENTER })
        addView(text(getString(R.string.new_theme), 15f, ink, true).apply { gravity = Gravity.CENTER })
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
