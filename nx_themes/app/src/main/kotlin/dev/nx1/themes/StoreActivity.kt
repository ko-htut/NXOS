package dev.nx1.themes

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.format.DateUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * NX Theme Store (see work/nx-theme-pro/theme-store-ux.md): tabs for Themes, Icons, Fonts and Mine, as in other
 * phones' theme stores. Themes opens with a featured row and a two-column grid; a pack opens its detail page
 * (PackDetailActivity) with previews, the parts to apply and one Apply button. Every apply can be undone with
 * "Restore previous look".
 */
class StoreActivity : NxPage() {
    private var tab = 0
    private var busy = false
    private var note: String? = null

    override fun render() {
        header(getString(R.string.store_title), null)
        list.addView(segments("", listOf(getString(R.string.tab_themes), getString(R.string.tab_icons),
            getString(R.string.tab_fonts), getString(R.string.tab_mine)), tab) { i -> tab = i; note = null; render() }
            .apply { setPadding(0, dp(4), 0, dp(4)) })
        note?.let { list.addView(text(it, 14f, mint, true).apply { setPadding(dp(10), dp(4), dp(10), dp(4)) }) }
        when (tab) {
            0 -> themesTab()
            1 -> iconsTab()
            2 -> fontsTab()
            else -> mineTab()
        }
    }

    // -- Themes -------------------------------------------------------------------------------------------------

    private fun packs() = ThemeStore.all(this).filter { it.seed != null && it.iconPack != IconPacks.KEEP && it.wallpaper != NxThemeSpec.WP_KEEP }

    private fun themesTab() {
        val current = ThemeStore.current(this)
        val packs = packs()
        val featured = packs.filter { it.iconPack != IconPacks.NX }
        section(getString(R.string.store_featured))
        list.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                featured.forEach { addView(featuredCard(it, it.id == current.id), LinearLayout.LayoutParams(dp(180), ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(12) }) }
            })
        })
        section(getString(R.string.store_all_packs))
        list.addView(grid(packs.map { tile(it, it.id == current.id) }))
        val custom = ThemeStore.custom(this)
        if (custom.isNotEmpty()) {
            section(getString(R.string.store_your_packs))
            list.addView(grid(custom.map { tile(it, it.id == current.id) }))
        }
    }

    private fun open(pack: NxThemeSpec) =
        startActivity(Intent(this, PackDetailActivity::class.java).putExtra(PackDetailActivity.EXTRA_ID, pack.id))

    private fun featuredCard(pack: NxThemeSpec, applied: Boolean) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(14), dp(14), dp(14))
        background = GradientDrawable().apply { setColor(pack.card); cornerRadius = dpf(26) }
        isClickable = true
        setOnClickListener { open(pack) }
        contentDescription = pack.name
        addView(ThemePreview(context).apply { spec = pack }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(250)))
        addView(nameLine(context, pack, 18f, applied))
        addView(text(FontStyles.label(context, pack.font) + " · " + IconPacks.label(context, pack.iconPack), 12f, muted))
    }

    private fun tile(pack: NxThemeSpec, applied: Boolean) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(10), dp(10), dp(10), dp(12))
        background = GradientDrawable().apply {
            setColor(pack.card); cornerRadius = dpf(22)
            if (applied) setStroke(dp(3), pack.ink)
        }
        isClickable = true
        contentDescription = pack.name
        setOnClickListener { open(pack) }
        addView(ThemePreview(context).apply { spec = pack }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(210)))
        addView(nameLine(context, pack, 15f, applied))
        addView(dots(pack))
    }

    private fun nameLine(c: Context, pack: NxThemeSpec, size: Float, applied: Boolean) = LinearLayout(c).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(10), 0, dp(2))
        addView(TextView(c).apply {
            text = pack.name; textSize = size; setTextColor(ink); maxLines = 1
            typeface = FontStyles.headline(if (pack.font == FontStyles.KEEP) FontStyles.DEFAULT else pack.font)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (applied) addView(text("✓", size, pack.ink, true))
    }

    private fun dots(pack: NxThemeSpec) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        setPadding(0, dp(4), 0, 0)
        listOf(pack.ink, NxThemeSpec.blend(pack.ink, Color.WHITE, .45f), Color.WHITE).forEach { col ->
            addView(View(context).apply {
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(col); setStroke(dp(1), muted) }
            }, LinearLayout.LayoutParams(dp(16), dp(16)).apply { marginEnd = dp(5) })
        }
    }

    private fun grid(items: List<View>) = GridLayout(this).apply {
        columnCount = 2
        items.forEachIndexed { i, v ->
            addView(v, GridLayout.LayoutParams(GridLayout.spec(i / 2), GridLayout.spec(i % 2, 1f)).apply {
                width = 0
                setMargins(if (i % 2 == 0) 0 else dp(6), if (i < 2) 0 else dp(12), if (i % 2 == 0) dp(6) else 0, 0)
            })
        }
    }

    // -- Icons and fonts ----------------------------------------------------------------------------------------

    private fun iconsTab() {
        val current = IconPacks.current(this)
        section(getString(R.string.tab_icons))
        IconPacks.ALL.forEach { pack ->
            val applied = pack == current
            list.addView(card(
                LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(18), dp(14), dp(18), 0)
                    addView(text(IconPacks.label(context, pack), 17f, ink, true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    if (applied) addView(text(getString(R.string.store_applied), 13f, mint, true))
                },
                LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                    IconPacks.previewIcons(pack).forEach { id ->
                        addView(ImageView(context).apply { setImageResource(id) }, LinearLayout.LayoutParams(0, dp(58), 1f))
                    }
                },
                actionRow(if (applied) null else getString(R.string.store_apply_icons)) {
                    work { ThemeStore.snapshot(this); val r = IconPacks.apply(this, pack)
                        getString(R.string.icons_system_selected, IconPacks.label(this, pack), r.systemEnabled, r.systemTargets) }
                },
            ), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })
        }
        if (!IconPacks.canSwitch(this)) list.addView(text(getString(R.string.icons_note), 13f, muted).apply { setPadding(dp(10), 0, dp(10), 0) })
    }

    private fun fontsTab() {
        val current = ThemeStore.currentFont(this)
        section(getString(R.string.tab_fonts))
        FontStyles.ALL.forEach { style ->
            val applied = style == current
            list.addView(card(
                LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(18), dp(16), dp(18), dp(6))
                    addView(LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                        addView(TextView(context).apply { text = FontStyles.label(context, style); textSize = 22f; setTextColor(ink); typeface = FontStyles.headline(style) },
                            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                        if (applied) addView(text(getString(R.string.store_applied), 13f, mint, true))
                    })
                    addView(TextView(context).apply {
                        text = getString(R.string.font_sample_long); textSize = 15f; setTextColor(muted); typeface = FontStyles.body(style)
                        setPadding(0, dp(6), 0, 0)
                    })
                },
                actionRow(if (applied) null else getString(R.string.store_apply_font)) {
                    work { ThemeStore.snapshot(this); ThemeStore.setFont(this, style).message(this, FontStyles.label(this, style)) }
                },
            ), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })
        }
        list.addView(text(getString(R.string.font_note), 13f, muted).apply { setPadding(dp(10), 0, dp(10), 0) })
    }

    // -- Mine ---------------------------------------------------------------------------------------------------

    private fun mineTab() {
        val current = ThemeStore.current(this)
        section(getString(R.string.mine_now))
        list.addView(card(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            addView(ThemePreview(context).apply { spec = current }, LinearLayout.LayoutParams(dp(110), ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(16), 0, 0, 0)
                addView(text(current.name, 20f, ink, true))
                listOf(R.string.store_has_icons to IconPacks.label(context, IconPacks.current(context)),
                    R.string.store_has_font to FontStyles.label(context, ThemeStore.currentFont(context)),
                    R.string.appearance_title to getString(if (ThemeStore.isDark(context)) R.string.appearance_dark else R.string.appearance_light),
                ).forEach { (k, v) -> addView(text(getString(k) + ": " + v, 14f, muted).apply { setPadding(0, dp(6), 0, 0) }) }
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }))

        val prev = ThemeStore.previous(this)
        section(getString(R.string.mine_history))
        list.addView(card(
            if (prev == null) text(getString(R.string.restore_none), 14f, muted).apply { setPadding(dp(18), dp(16), dp(18), dp(16)) }
            else row(getString(R.string.restore_title), getString(R.string.restore_summary,
                ThemeStore.find(this, prev.optString("themeId"))?.name ?: "—",
                DateUtils.getRelativeTimeSpanString(prev.optLong("at"), System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS))) {
                work { if (ThemeStore.restorePrevious(this)) getString(R.string.restore_done) else getString(R.string.failed) }
            },
        ))

        section(getString(R.string.store_more))
        list.addView(card(
            row(getString(R.string.store_make), getString(R.string.store_make_summary)) {
                startActivity(Intent(this, EditorActivity::class.java))
            },
            divider(),
            row(getString(R.string.store_customize), getString(R.string.store_customize_summary)) {
                startActivity(Intent(this, MainActivity::class.java))
            },
            divider(),
            row(getString(R.string.wallpapers_title), getString(R.string.wallpapers_summary)) {
                startActivity(Intent(this, WallpaperActivity::class.java))
            },
            divider(),
            row(getString(R.string.import_title), getString(R.string.import_summary)) {
                startActivity(Intent(this, MainActivity::class.java).putExtra("import", true))
            },
        ))
    }

    // -- helpers --------------------------------------------------------------------------------------------------

    private fun actionRow(label: String?, onClick: () -> Unit): View = LinearLayout(this).apply {
        setPadding(dp(14), dp(4), dp(14), dp(14))
        if (label != null) addView(pill(if (busy) getString(R.string.applying) else label, mint, Color.WHITE) { if (!busy) onClick() },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun work(job: () -> String) {
        busy = true
        render()
        Thread {
            val message = runCatching(job).getOrElse { getString(R.string.failed) }
            runOnUiThread { busy = false; note = message; render() }
        }.start()
    }
}
