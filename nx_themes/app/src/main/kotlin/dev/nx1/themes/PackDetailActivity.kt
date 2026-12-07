package dev.nx1.themes

import android.app.WallpaperManager
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.format.DateFormat
import android.text.format.Formatter
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Date

/**
 * A pack's page in the NX Theme Store: a large snapping preview pager (Home, Lock screen, Icons, Font) with dots,
 * the name and what's inside as toggle chips, and a sticky bottom bar with Apply (or "In use") and Restore.
 */
class PackDetailActivity : NxPage() {
    companion object { const val EXTRA_ID = "id" }

    private var parts = ThemeStore.Parts()
    /** Apply work lives in ApplyState, so it survives the activity restart a palette or font change causes. */
    private val busy get() = ApplyState.busy
    private var baganPickerPending = false
    private val packId get() = intent.getStringExtra(EXTRA_ID) ?: ""
    private var page = 0
    private lateinit var bar: LinearLayout

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        val scroll = list.parent as ScrollView
        (scroll.parent as ViewGroup).removeView(scroll)
        list.setPadding(dp(16), 0, dp(16), dp(110))
        bar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(surface); cornerRadii = floatArrayOf(dpf(26), dpf(26), dpf(26), dpf(26), 0f, 0f, 0f, 0f)
            }
            elevation = dpf(12)
            setOnApplyWindowInsetsListener { v, insets ->
                v.setPadding(dp(16), dp(12), dp(16), insets.getInsets(WindowInsets.Type.systemBars()).bottom + dp(10)); insets
            }
        }
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(paper)
            addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(bar, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        })
    }

    override fun render() {
        val pack = ThemeStore.find(this, packId) ?: run { finish(); return }
        val inUse = ThemeStore.current(this).id == pack.id &&
            (pack.wallpaper != NxThemeSpec.WP_BAGAN || ThemeStore.isBaganWallpaperApplied(this))
        list.removeAllViews()
        // Header: back, the pack name in its own font and the "In use" badge, on one line.
        list.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), dp(4), dp(6))
            addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_nx_back); imageTintList = ColorStateList.valueOf(ink)
                contentDescription = getString(R.string.back); scaleType = ImageView.ScaleType.CENTER
                background = selectable(true); setOnClickListener { finish() }
            }, LinearLayout.LayoutParams(dp(48), dp(48)))
            addView(TextView(context).apply {
                text = pack.name; textSize = 22f; setTextColor(ink); maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                typeface = FontStyles.headline(StoreArt.headlineStyle(pack)); setPadding(dp(4), 0, dp(8), 0)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (inUse) addView(text(getString(R.string.store_in_use), 12f, Color.WHITE, true).apply {
                setPadding(dp(10), dp(4), dp(10), dp(4))
                background = GradientDrawable().apply { setColor(pack.ink); cornerRadius = dpf(12) }
            })
        })

        // Preview pager.
        val panelW = (resources.displayMetrics.widthPixels * .5f).toInt()
        val panelH = (panelW * 2.0f).toInt()
        val step = panelW + dp(12)
        val dots = LinearLayout(this).apply { gravity = Gravity.CENTER; setPadding(0, dp(12), 0, 0) }
        val labels = listOf(R.string.preview_home, R.string.preview_lock, R.string.preview_icons, R.string.preview_font,
            R.string.preview_sounds)
        val last = labels.size - 1
        fun paintDots() {
            dots.removeAllViews()
            labels.indices.forEach { i ->
                dots.addView(View(this).apply {
                    background = GradientDrawable().apply { setColor(if (i == page) onCard(pack.ink) else line); cornerRadius = dpf(4) }
                }, LinearLayout.LayoutParams(if (i == page) dp(18) else dp(7), dp(7)).apply { marginStart = dp(3); marginEnd = dp(3) })
            }
        }
        val side = (resources.displayMetrics.widthPixels - panelW) / 2 - dp(16)
        list.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            setPadding(side, 0, side, 0)
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                listOf<View>(HomePreview(context, pack), LockPreview(context, pack), iconsPanel(pack), fontPanel(pack),
                    soundsPanel(pack)).forEachIndexed { i, v ->
                    addView(LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
                        addView(v, LinearLayout.LayoutParams(panelW, panelH))
                        addView(text(getString(labels[i]), 12f, muted).apply { setPadding(0, dp(6), 0, 0) })
                    }, LinearLayout.LayoutParams(panelW, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = if (i < last) dp(12) else 0 })
                }
            })
            setOnTouchListener { v, e ->
                if (e.action == MotionEvent.ACTION_UP || e.action == MotionEvent.ACTION_CANCEL) v.post {
                    page = ((v.scrollX + step / 2) / step).coerceIn(0, last)
                    (v as HorizontalScrollView).smoothScrollTo(page * step, 0)
                    paintDots()
                }
                false
            }
            post { scrollTo(page * step, 0) }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) })
        paintDots()
        list.addView(dots)

        // The last apply of this pack, part by part (it survives the restart a colour change causes).
        ApplyState.reportFor(pack.id)?.let { r ->
            list.addView(reportCard(pack, r), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(14) })
        }

        // What to apply: toggle chips.
        list.addView(text(getString(R.string.detail_parts), 14f, ink, true).apply { setPadding(dp(4), dp(14), 0, dp(8)) })
        val cols = 3
        val chipGap = dp(8)
        val chipW = (resources.displayMetrics.widthPixels - dp(32) - chipGap * (cols - 1)) / cols
        list.addView(GridLayout(this).apply {
            columnCount = cols
            listOf(
                Triple(R.string.store_has_colours, parts.colours) { v: Boolean -> parts = parts.copy(colours = v) },
                Triple(R.string.store_has_wallpaper_short, parts.wallpaper) { v: Boolean -> parts = parts.copy(wallpaper = v) },
                Triple(R.string.store_has_icons, parts.icons) { v: Boolean -> parts = parts.copy(icons = v) },
                Triple(R.string.store_has_font, parts.font) { v: Boolean -> parts = parts.copy(font = v) },
                Triple(R.string.store_has_sounds, parts.sounds) { v: Boolean -> parts = parts.copy(sounds = v) },
                Triple(R.string.store_has_clock, parts.clock) { v: Boolean -> parts = parts.copy(clock = v) },
            ).forEachIndexed { i, (label, on, set) ->
                addView(chip(getString(label), on, pack) { set(!on); render() }, GridLayout.LayoutParams(GridLayout.spec(i / cols), GridLayout.spec(i % cols)).apply {
                    width = chipW
                    if (i % cols != 0) marginStart = chipGap
                    if (i >= cols) topMargin = chipGap
                })
            }
        })
        aboutPack(pack)

        // An imported pack (.nxtheme) can be removed; the look stays until another one is applied.
        if (DataPacks.isData(pack.id)) {
            list.addView(text(getString(R.string.pack_remove), 14f, if (nightUi) Color.parseColor("#F2B8B5") else Color.parseColor("#B3261E"), true).apply {
                setPadding(dp(4), dp(18), dp(4), dp(6)); isClickable = true; background = selectable(false)
                setOnClickListener {
                    android.app.AlertDialog.Builder(this@PackDetailActivity)
                        .setMessage(getString(R.string.pack_remove_confirm, pack.name))
                        .setPositiveButton(R.string.pack_remove) { _, _ ->
                            DataPacks.remove(this@PackDetailActivity, pack.id)
                            Toast.makeText(this@PackDetailActivity, getString(R.string.pack_removed, pack.name), Toast.LENGTH_SHORT).show()
                            finish()
                        }
                        .setNegativeButton(android.R.string.cancel, null).show()
                }
            })
        }

        renderBar(pack, inUse)
    }

    private fun renderBar(pack: NxThemeSpec, inUse: Boolean) {
        bar.removeAllViews()
        val all = parts == ThemeStore.Parts()
        val nothing = !parts.colours && !parts.wallpaper && !parts.icons && !parts.font && !parts.sounds && !parts.clock
        val label = when {
            busy -> getString(R.string.applying)
            inUse && all -> getString(R.string.store_in_use)
            nothing -> getString(R.string.detail_choose)
            all -> getString(R.string.store_apply)
            else -> getString(R.string.detail_apply_selected)
        }
        val enabled = !busy && !nothing && !(inUse && all)
        bar.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            if (ThemeStore.previous(this@PackDetailActivity) != null) addView(FrameLayout(context).apply {
                background = GradientDrawable().apply { setColor(soft(pack.ink, .86f)); shape = GradientDrawable.OVAL }
                isClickable = true; contentDescription = getString(R.string.restore_title)
                foreground = selectable(true)
                setOnClickListener { if (!busy) restore() }
                addView(ImageView(context).apply { setImageResource(R.drawable.ic_nx_history); imageTintList = ColorStateList.valueOf(pack.ink) },
                    FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER))
            }, LinearLayout.LayoutParams(dp(50), dp(50)).apply { marginEnd = dp(10) })
            addView(pill(label, if (enabled || busy) pack.ink else line, Color.WHITE) {
                if (enabled) apply(pack)
            }.apply { contentDescription = getString(R.string.store_apply_named, pack.name) },
                LinearLayout.LayoutParams(0, dp(50), 1f))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun chip(label: String, on: Boolean, pack: NxThemeSpec, onClick: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(10), dp(9), dp(8), dp(9))
        background = GradientDrawable().apply {
            setColor(if (on) soft(pack.ink, .85f) else surface); cornerRadius = dpf(14)
            setStroke(dp(if (on) 2 else 1), if (on) onCard(pack.ink) else line)
        }
        isClickable = true
        contentDescription = label
        setOnClickListener { onClick() }
        addView(text(if (on) "✓" else "+", 14f, if (on) onCard(pack.ink) else muted, true).apply { setPadding(0, 0, dp(6), 0) })
        addView(text(label, 13f, ink, on).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
    }

    /** Applies [chosen] parts of [pack] (a retry passes only the parts that failed and keeps the history as it is). */
    private fun apply(pack: NxThemeSpec, chosen: ThemeStore.Parts = parts, retry: Boolean = false) {
        val app = applicationContext
        ApplyState.run(pack.id, getString(R.string.failed)) {
            report(app, pack, chosen, ThemeStore.applyParts(app, pack, chosen, snapshot = !retry))
        }
        render()
    }

    private fun restore() {
        val app = applicationContext
        val key = packId
        ApplyState.run(key, getString(R.string.failed)) {
            ApplyReport(key, app.getString(if (ThemeStore.restorePrevious(app)) R.string.restore_done else R.string.failed))
        }
        render()
    }

    /** What one apply did, part by part (plan A1). Parts that failed outright can be tried again. */
    private fun report(c: Context, pack: NxThemeSpec, chosen: ThemeStore.Parts, r: ThemeStore.ApplyResult): ApplyReport {
        val out = mutableListOf<ApplyReport.Part>()
        val notInPack = c.getString(R.string.report_not_in_pack)
        fun add(label: Int, state: ApplyReport.State, detail: String? = null) {
            out += ApplyReport.Part(c.getString(label), state, detail)
        }
        var retry = ThemeStore.Parts(false, false, false, false, false, false)
        if (chosen.colours) {
            add(R.string.store_has_colours, if (r.palette) ApplyReport.State.OK else ApplyReport.State.FAILED)
            if (!r.palette) retry = retry.copy(colours = true)
        }
        val wallpaper = r.illustratedWallpaper
        val baganPicker = chosen.wallpaper && pack.wallpaper == NxThemeSpec.WP_BAGAN &&
            wallpaper != null && wallpaper.applied and WallpaperManager.FLAG_SYSTEM == 0
        if (chosen.wallpaper) when {
            pack.wallpaper == NxThemeSpec.WP_KEEP -> add(R.string.store_has_wallpaper_short, ApplyReport.State.SKIPPED, notInPack)
            r.wallpaperOk -> add(R.string.store_has_wallpaper_short, ApplyReport.State.OK)
            // Bagan's home is a live wallpaper the person sets in the system picker, which opens next.
            baganPicker -> add(R.string.store_has_wallpaper_short, ApplyReport.State.PARTIAL, c.getString(R.string.bagan_live_choose_home))
            else -> {
                add(R.string.store_has_wallpaper_short, ApplyReport.State.FAILED, wallpaper?.let { c.getString(it.message) })
                retry = retry.copy(wallpaper = true)
            }
        }
        if (chosen.icons) {
            val icons = r.icons
            val home = if (r.homeIcons) c.getString(R.string.report_home_icons) else null
            when {
                icons != null -> {
                    val state = when {
                        icons.systemEnabled >= icons.systemTargets -> ApplyReport.State.OK
                        icons.systemEnabled > 0 || r.homeIcons -> ApplyReport.State.PARTIAL
                        else -> ApplyReport.State.FAILED
                    }
                    add(R.string.store_has_icons, state,
                        listOfNotNull(c.getString(R.string.report_icons, icons.systemEnabled, icons.systemTargets), home).joinToString(" · "))
                    if (state == ApplyReport.State.FAILED) retry = retry.copy(icons = true)
                }
                r.homeIcons -> add(R.string.store_has_icons, ApplyReport.State.OK, home)
                else -> add(R.string.store_has_icons, ApplyReport.State.SKIPPED, notInPack)
            }
        }
        if (chosen.font) when {
            pack.font == FontStyles.KEEP -> add(R.string.store_has_font, ApplyReport.State.SKIPPED, notInPack)
            r.palette -> add(R.string.store_has_font, ApplyReport.State.OK, FontStyles.label(c, pack.font))
            else -> { add(R.string.store_has_font, ApplyReport.State.FAILED); retry = retry.copy(font = true) }
        }
        if (chosen.sounds) {
            val s = r.sounds
            when {
                s != null -> {
                    val state = when {
                        s.applied >= s.total -> ApplyReport.State.OK
                        s.applied > 0 -> ApplyReport.State.PARTIAL
                        else -> ApplyReport.State.FAILED
                    }
                    add(R.string.store_has_sounds, state, c.getString(R.string.report_count, s.applied, s.total))
                    if (state == ApplyReport.State.FAILED) retry = retry.copy(sounds = true)
                }
                pack.sounds == SoundPacks.KEEP -> add(R.string.store_has_sounds, ApplyReport.State.SKIPPED, notInPack)
                else -> add(R.string.store_has_sounds, ApplyReport.State.SKIPPED, c.getString(R.string.report_not_on_phone))
            }
        }
        if (chosen.clock) when {
            pack.clock == LockClocks.KEEP -> add(R.string.store_has_clock, ApplyReport.State.SKIPPED, notInPack)
            r.clock == true -> add(R.string.store_has_clock, ApplyReport.State.OK, LockClocks.label(c, pack.clock))
            else -> { add(R.string.store_has_clock, ApplyReport.State.FAILED); retry = retry.copy(clock = true) }
        }
        val anyRetry = retry != ThemeStore.Parts(false, false, false, false, false, false)
        return ApplyReport(pack.id, r.message(c, pack.name), out, retry.takeIf { anyRetry },
            if (baganPicker) ApplyReport.ACTION_BAGAN_PICKER else null)
    }

    /** The apply result sheet: a line per part (✓ done, ◐ partly, ✕ failed, – not in the pack) and a retry. */
    private fun reportCard(pack: NxThemeSpec, r: ApplyReport): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(12), dp(8), dp(14))
        background = GradientDrawable().apply { setColor(soft(pack.ink, .88f)); cornerRadius = dpf(20) }
        val red = if (nightUi) Color.parseColor("#F2B8B5") else Color.parseColor("#B3261E")
        val amber = if (nightUi) Color.parseColor("#FFB95C") else Color.parseColor("#9A5B00")
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(text(r.title, 15f, ink, true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(text("✕", 16f, muted).apply {
                gravity = Gravity.CENTER; isClickable = true; background = selectable(true)
                contentDescription = getString(R.string.report_hide)
                setOnClickListener { ApplyState.dismiss(r.key); render() }
            }, LinearLayout.LayoutParams(dp(40), dp(40)))
        })
        r.parts.forEach { part ->
            val (symbol, color) = when (part.state) {
                ApplyReport.State.OK -> "✓" to onCard(pack.ink)
                ApplyReport.State.PARTIAL -> "◐" to amber
                ApplyReport.State.FAILED -> "✕" to red
                ApplyReport.State.SKIPPED -> "–" to muted
            }
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(4), dp(8), dp(2))
                addView(text(symbol, 15f, color, true).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(dp(24), ViewGroup.LayoutParams.WRAP_CONTENT))
                addView(text(part.label, 14f, ink).apply { setPadding(dp(4), 0, dp(10), 0) })
                part.detail?.let { addView(text(it, 12.5f, muted).apply { maxLines = 2 }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)) }
            })
        }
        r.retry?.let { retry ->
            addView(pill(getString(R.string.report_retry), pack.ink, Color.WHITE) { if (!busy) apply(pack, retry, retry = true) },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)).apply { topMargin = dp(10); marginEnd = dp(8) })
        }
    }

    // -- What this pack changes, and where each part comes from (plan A2) ----------------------------------------------

    private fun styleLabel(style: String) = getString(when (style) {
        NxThemeSpec.STYLE_VIVID -> R.string.style_vivid
        NxThemeSpec.STYLE_PLAYFUL -> R.string.style_playful
        NxThemeSpec.STYLE_CALM -> R.string.style_calm
        else -> R.string.style_soft
    })

    private fun packName(themeId: String) = ThemeStore.find(this, themeId)?.name ?: DataPacks.rawId(themeId)

    private fun changes(pack: NxThemeSpec, info: DataPacks.Info?): List<Pair<String, String>> {
        val keep = getString(R.string.src_keep)
        val out = mutableListOf<Pair<String, String>>()
        out += getString(R.string.store_has_colours) to (pack.seed?.let { seed ->
            listOfNotNull(NxThemeSpec.hex(seed), styleLabel(pack.style), when (pack.dark) {
                true -> getString(R.string.change_always_dark)
                false -> getString(R.string.change_always_light)
                null -> null
            }).joinToString(" · ")
        } ?: getString(R.string.change_colours_wallpaper))
        val wallpaperPack = ThemeStore.wallpaperPack(pack)
        out += getString(R.string.store_has_wallpaper_short) to when {
            pack.wallpaper == NxThemeSpec.WP_KEEP -> keep
            wallpaperPack == pack.id -> getString(if (DataPacks.hasLive(this, pack.id)) R.string.change_wallpaper_live else R.string.change_wallpaper_own)
            wallpaperPack != null -> getString(R.string.change_from, packName(wallpaperPack))
            pack.wallpaper == NxThemeSpec.WP_BAGAN || pack.wallpaper == NxThemeSpec.WP_LIVE -> getString(R.string.change_wallpaper_live)
            ThemeStore.illustratedPair(pack.wallpaper) != null -> getString(R.string.change_wallpaper_own)
            else -> getString(R.string.change_wallpaper_drawn)
        }
        val library = if (pack.iconPack == IconPacks.KEEP) null else IconPacks.label(this, pack.iconPack)
        val homeFrom = (pack.homeIcons ?: pack.id).takeIf { DataPacks.hasIcons(this, it) }
        out += getString(R.string.change_home_icons) to when {
            homeFrom == pack.id -> getString(R.string.change_home_own, info?.iconCount ?: 0, DataPacks.ICON_KINDS.size,
                library?.let { getString(R.string.change_set, it) } ?: keep)
            homeFrom != null -> getString(R.string.change_from, packName(homeFrom))
            library != null -> getString(R.string.change_set, library)
            else -> keep
        }
        out += getString(R.string.change_system_icons) to
            (library?.let { getString(R.string.change_system_set, it, IconPacks.systemAppCount) } ?: keep)
        out += getString(R.string.store_has_font) to (if (pack.font == FontStyles.KEEP) keep else FontStyles.label(this, pack.font))
        val sounds = pack.sounds
        val ownSounds = DataPacks.isData(sounds) && SoundPacks.Kind.values().any { SoundPacks.uri(this, sounds, it) != null }
        out += getString(R.string.change_ringtones) to when {
            sounds == SoundPacks.KEEP -> keep
            DataPacks.isData(sounds) && !ownSounds -> keep
            !SoundPacks.available(this, sounds) -> getString(R.string.report_not_on_phone)
            sounds == pack.id -> getString(R.string.change_own)
            DataPacks.isData(sounds) -> getString(R.string.change_from, packName(sounds))
            else -> getString(R.string.change_set, SoundPacks.label(this, sounds))
        }
        // Lock, charging and battery sounds and the ring vibration come from the image's library sets.
        val ui = if (DataPacks.isData(sounds)) DataPacks.uiSounds(this, sounds) else sounds.takeIf { it != SoundPacks.KEEP }
        out += getString(R.string.change_ui_sounds) to (ui?.let { getString(R.string.change_set, IconPacks.label(this, it)) } ?: keep)
        out += getString(R.string.change_clock) to (if (pack.clock == LockClocks.KEEP) keep else LockClocks.label(this, pack.clock))
        return out
    }

    private fun aboutPack(pack: NxThemeSpec) {
        val info = if (DataPacks.isData(pack.id)) DataPacks.info(this, pack.id) else null
        info?.description?.let { list.addView(text(it, 14f, ink).apply { setPadding(dp(4), dp(18), dp(4), 0) }) }
        list.addView(text(getString(R.string.detail_changes), 14f, ink, true).apply { setPadding(dp(4), dp(18), 0, dp(8)) })
        val rows = changes(pack, info).flatMapIndexed { i, (label, value) ->
            listOfNotNull(if (i > 0) divider() else null, LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(18), dp(10), dp(16), dp(10))
                addView(text(label, 13f, muted))
                addView(text(value, 14.5f, ink).apply { setPadding(0, dp(2), 0, 0) })
            })
        }
        list.addView(card(*rows.toTypedArray()))
        // A pack file's version, author and size; built-in packs and your own themes need no line.
        if (info != null) list.addView(text(listOfNotNull(getString(R.string.info_version, info.version),
            info.author?.let { getString(R.string.info_by, it) }, Formatter.formatShortFileSize(this, info.bytes)).joinToString(" · "),
            12.5f, muted).apply { setPadding(dp(8), dp(10), dp(8), 0) })
    }

    private fun showBaganHomePicker() {
        baganPickerPending = true
        runCatching {
            startActivity(BaganLiveWallpaper.previewIntent(this))
            Toast.makeText(this, R.string.bagan_live_choose_home, Toast.LENGTH_LONG).show()
        }.onFailure {
            baganPickerPending = false
            Toast.makeText(this, R.string.live_preview_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onResume() {
        super.onResume()
        ApplyState.listen(this) { render(); takeAction() }
        takeAction()
        if (!baganPickerPending) return
        baganPickerPending = false
        if (ThemeStore.isBaganHomeLive(this)) {
            val app = applicationContext
            val key = packId
            ApplyState.run(key, getString(R.string.failed)) { ApplyReport(key, app.getString(ThemeStore.applyBaganWallpapers(app).message)) }
            render()
        }
    }

    /** A follow-up the finished apply asked for (the page showing now runs it, even if another page started the apply). */
    private fun takeAction() {
        if (ApplyState.takeAction(packId) == ApplyReport.ACTION_BAGAN_PICKER) showBaganHomePicker()
    }

    private fun iconsPanel(pack: NxThemeSpec) = FrameLayout(this).apply {
        background = GradientDrawable().apply { setColor(pack.card); cornerRadius = dpf(24) }
        addView(GridLayout(context).apply {
            columnCount = 2
            StoreArt.previewIcons(context, pack).forEachIndexed { i, icon ->
                addView(ImageView(context).apply { setImageDrawable(icon) }, GridLayout.LayoutParams(GridLayout.spec(i / 2), GridLayout.spec(i % 2)).apply {
                    width = dp(84); height = dp(84); setMargins(dp(8), dp(12), dp(8), dp(12))
                })
            }
        }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
    }

    /** Sounds: play the pack's ringtone, notification and alarm; lock and charging sounds come with them. */
    private fun soundsPanel(pack: NxThemeSpec) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(16), dp(18), dp(16), dp(18))
        background = GradientDrawable().apply { setColor(pack.card); cornerRadius = dpf(24) }
        val sounds = pack.sounds
        addView(TextView(context).apply {
            text = "♪"; textSize = 56f; setTextColor(pack.ink); gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        if (sounds == SoundPacks.KEEP || !SoundPacks.available(context, sounds)) {
            addView(text(getString(if (sounds == SoundPacks.KEEP) R.string.src_keep else R.string.report_not_on_phone), 14f, mutedLight).apply {
                gravity = Gravity.CENTER; setPadding(0, dp(12), 0, 0)
            })
            return@apply
        }
        SoundPacks.Kind.values().forEach { kind ->
            val label = getString(kind.label)
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(10), dp(10), dp(10))
                background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dpf(18) }
                isClickable = true; contentDescription = getString(R.string.sound_play, label)
                setOnClickListener {
                    if (!SoundPacks.play(context, sounds, kind)) Toast.makeText(context, R.string.failed, Toast.LENGTH_SHORT).show()
                }
                addView(text(label, 15f, inkLight, true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(text("▶", 14f, Color.WHITE, true).apply {
                    gravity = Gravity.CENTER
                    background = GradientDrawable().apply { setColor(pack.ink); shape = GradientDrawable.OVAL }
                }, LinearLayout.LayoutParams(dp(36), dp(36)))
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })
        }
    }

    override fun onPause() {
        super.onPause()
        SoundPacks.stop()
        ApplyState.unlisten(this)
    }

    private fun fontPanel(pack: NxThemeSpec) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(20), dp(20), dp(20), dp(20))
        background = GradientDrawable().apply { setColor(pack.card); cornerRadius = dpf(24) }
        val style = StoreArt.headlineStyle(pack)
        addView(TextView(context).apply { text = "Aa"; textSize = 72f; setTextColor(pack.ink); typeface = FontStyles.headline(style) })
        addView(TextView(context).apply { text = FontStyles.label(context, style); textSize = 20f; setTextColor(inkLight); typeface = FontStyles.headline(style) })
        addView(TextView(context).apply {
            text = getString(R.string.font_sample_long); textSize = 15f; setTextColor(mutedLight); typeface = FontStyles.body(style)
            setPadding(0, dp(12), 0, 0)
        })
    }

    /** Home: the pack's wallpaper with a clock in its font and its icons on a dock. */
    private class HomePreview(context: Context, val pack: NxThemeSpec) : View(context) {
        private val d = resources.displayMetrics.density
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val icons = StoreArt.previewIcons(context, pack)

        override fun onDraw(cv: Canvas) {
            val w = width.toFloat(); val h = height.toFloat(); val r = 24 * d
            cv.save()
            cv.clipPath(Path().apply { addRoundRect(RectF(0f, 0f, w, h), r, r, Path.Direction.CW) })
            StoreArt.drawWallpaper(context, cv, pack, w, h)
            val style = StoreArt.headlineStyle(pack)
            p.color = Color.WHITE; p.setShadowLayer(5 * d, 0f, 1 * d, Color.argb(120, 0, 0, 0))
            val k = (w / (230 * d)).coerceAtMost(1f)  // text was laid out for a 230 dp panel
            p.typeface = FontStyles.headline(style); p.textSize = 40 * d * k
            cv.drawText(DateFormat.format("HH:mm", Date()).toString(), 18 * d * k, 66 * d * k, p)
            p.typeface = FontStyles.body(style); p.textSize = 12 * d * k
            cv.drawText(DateFormat.format("EEEE, d MMMM", Date()).toString(), 20 * d * k, 86 * d * k, p)
            p.clearShadowLayer()
            val size = (w - 24 * d) / 4.8f
            val top = h - size - 22 * d
            p.color = Color.argb(70, 255, 255, 255)
            cv.drawRoundRect(RectF(8 * d, top - 8 * d, w - 8 * d, h - 10 * d), 20 * d, 20 * d, p)
            val gap = (w - 16 * d - size * 4) / 5
            icons.forEachIndexed { i, ic ->
                val x = 8 * d + gap + i * (size + gap)
                ic.setBounds(x.toInt(), top.toInt(), (x + size).toInt(), (top + size).toInt()); ic.draw(cv)
            }
            cv.restore()
        }
    }

    /** Lock screen: the pack's lock wallpaper with a big centred clock in its font. */
    private class LockPreview(context: Context, val pack: NxThemeSpec) : View(context) {
        private val d = resources.displayMetrics.density
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onDraw(cv: Canvas) {
            val w = width.toFloat(); val h = height.toFloat(); val r = 24 * d
            cv.save()
            cv.clipPath(Path().apply { addRoundRect(RectF(0f, 0f, w, h), r, r, Path.Direction.CW) })
            StoreArt.drawWallpaper(context, cv, pack, w, h, lock = true)
            val style = StoreArt.headlineStyle(pack)
            p.color = Color.WHITE; p.setShadowLayer(6 * d, 0f, 1 * d, Color.argb(120, 0, 0, 0))
            p.textAlign = Paint.Align.CENTER
            val k = (w / (230 * d)).coerceAtMost(1f)
            p.typeface = FontStyles.headline(style); p.textSize = 56 * d * k
            cv.drawText(DateFormat.format("HH:mm", Date()).toString(), w / 2, 104 * d * k, p)
            p.typeface = FontStyles.body(style); p.textSize = 13 * d * k
            cv.drawText(DateFormat.format("EEE, d MMM", Date()).toString(), w / 2, 128 * d * k, p)
            p.clearShadowLayer()
            cv.restore()
        }
    }
}
