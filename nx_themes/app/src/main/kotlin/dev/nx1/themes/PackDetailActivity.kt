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
    private var busy = false
    private var result: String? = null
    private var baganPickerPending = false
    private var page = 0
    private lateinit var bar: LinearLayout

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        val scroll = list.parent as ScrollView
        (scroll.parent as ViewGroup).removeView(scroll)
        list.setPadding(dp(16), 0, dp(16), dp(150))
        bar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.WHITE); cornerRadii = floatArrayOf(dpf(26), dpf(26), dpf(26), dpf(26), 0f, 0f, 0f, 0f)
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
        val pack = ThemeStore.find(this, intent.getStringExtra(EXTRA_ID) ?: "") ?: run { finish(); return }
        val inUse = ThemeStore.current(this).id == pack.id &&
            (pack.wallpaper != NxThemeSpec.WP_BAGAN || ThemeStore.isBaganWallpaperApplied(this))
        list.removeAllViews()
        list.addView(FrameLayout(this).apply {
            setPadding(0, dp(4), 0, 0)
            addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_nx_back); imageTintList = ColorStateList.valueOf(ink)
                contentDescription = getString(R.string.back); scaleType = ImageView.ScaleType.CENTER
                background = selectable(true); setOnClickListener { finish() }
            }, FrameLayout.LayoutParams(dp(48), dp(48)))
        })

        // Preview pager.
        val panelW = (resources.displayMetrics.widthPixels * .64f).toInt()
        val panelH = (panelW * 2.05f).toInt()
        val step = panelW + dp(14)
        val dots = LinearLayout(this).apply { gravity = Gravity.CENTER; setPadding(0, dp(12), 0, 0) }
        val labels = listOf(R.string.preview_home, R.string.preview_lock, R.string.preview_icons, R.string.preview_font,
            R.string.preview_sounds)
        val last = labels.size - 1
        fun paintDots() {
            dots.removeAllViews()
            labels.indices.forEach { i ->
                dots.addView(View(this).apply {
                    background = GradientDrawable().apply { setColor(if (i == page) pack.ink else Color.parseColor("#C9D3CD")); cornerRadius = dpf(4) }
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
                        addView(text(getString(labels[i]), 13f, muted).apply { setPadding(0, dp(8), 0, 0) })
                    }, LinearLayout.LayoutParams(panelW, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = if (i < last) dp(14) else 0 })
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

        // Name, badge and summary.
        list.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(22), dp(4), 0)
            addView(TextView(context).apply {
                text = pack.name; textSize = 30f; setTextColor(ink); typeface = FontStyles.headline(StoreArt.headlineStyle(pack))
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (inUse) addView(text(getString(R.string.store_in_use), 12f, Color.WHITE, true).apply {
                setPadding(dp(10), dp(4), dp(10), dp(4))
                background = GradientDrawable().apply { setColor(pack.ink); cornerRadius = dpf(12) }
            })
        })

        // What to apply: toggle chips.
        list.addView(text(getString(R.string.detail_parts), 15f, ink, true).apply { setPadding(dp(4), dp(18), 0, dp(10)) })
        list.addView(GridLayout(this).apply {
            columnCount = 2
            listOf(
                Triple(R.string.store_has_colours, parts.colours) { v: Boolean -> parts = parts.copy(colours = v) },
                Triple(R.string.store_has_wallpaper_short, parts.wallpaper) { v: Boolean -> parts = parts.copy(wallpaper = v) },
                Triple(R.string.store_has_icons, parts.icons) { v: Boolean -> parts = parts.copy(icons = v) },
                Triple(R.string.store_has_font, parts.font) { v: Boolean -> parts = parts.copy(font = v) },
                Triple(R.string.store_has_sounds, parts.sounds) { v: Boolean -> parts = parts.copy(sounds = v) },
                Triple(R.string.store_has_clock, parts.clock) { v: Boolean -> parts = parts.copy(clock = v) },
            ).forEachIndexed { i, (label, on, set) ->
                addView(chip(getString(label), on, pack) { set(!on); render() }, GridLayout.LayoutParams(GridLayout.spec(i / 2), GridLayout.spec(i % 2, 1f)).apply {
                    width = 0; setMargins(if (i % 2 == 0) 0 else dp(5), if (i < 2) 0 else dp(10), if (i % 2 == 0) dp(5) else 0, 0)
                })
            }
        })
        result?.let { list.addView(text(it, 14f, pack.ink, true).apply { setPadding(dp(4), dp(16), dp(4), 0) }) }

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
        bar.addView(pill(label, if (enabled || busy) pack.ink else Color.parseColor("#C9D3CD"), Color.WHITE) {
            if (enabled) apply(pack)
        }.apply { contentDescription = getString(R.string.store_apply_named, pack.name) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)))
        if (ThemeStore.previous(this) != null) bar.addView(text(getString(R.string.restore_title), 14f, ink, true).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(10), 0, dp(2))
            isClickable = true; background = selectable(false)
            setOnClickListener { if (!busy) work { if (ThemeStore.restorePrevious(this@PackDetailActivity)) getString(R.string.restore_done) else getString(R.string.failed) } }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun chip(label: String, on: Boolean, pack: NxThemeSpec, onClick: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(14), dp(12), dp(14), dp(12))
        background = GradientDrawable().apply {
            setColor(if (on) NxThemeSpec.blend(pack.ink, Color.WHITE, .85f) else Color.WHITE); cornerRadius = dpf(18)
            setStroke(dp(if (on) 2 else 1), if (on) pack.ink else Color.parseColor("#D5DDD8"))
        }
        isClickable = true
        contentDescription = label
        setOnClickListener { onClick() }
        addView(text(if (on) "✓" else "+", 16f, if (on) pack.ink else muted, true).apply { setPadding(0, 0, dp(10), 0) })
        addView(text(label, 14f, ink, on))
    }

    private fun apply(pack: NxThemeSpec) {
        val chosen = parts
        var openBaganPicker = false
        work(after = { if (openBaganPicker) showBaganHomePicker() }) {
            val r = ThemeStore.applyParts(this, pack, chosen)
            val wallpaper = r.illustratedWallpaper
            openBaganPicker = chosen.wallpaper && pack.wallpaper == NxThemeSpec.WP_BAGAN &&
                wallpaper != null && wallpaper.applied and WallpaperManager.FLAG_SYSTEM == 0
            val done = mutableListOf<String>()
            if (chosen.colours) done += getString(R.string.store_has_colours)
            if (chosen.wallpaper && wallpaper?.complete != false) done += getString(R.string.store_has_wallpaper_short)
            if (chosen.icons && r.icons != null) {
                done += getString(R.string.store_has_icons) + " ${r.icons.systemEnabled}/${r.icons.systemTargets}"
            }
            if (chosen.font) done += getString(R.string.store_has_font)
            if (chosen.sounds && r.sounds != null) done += getString(R.string.store_has_sounds) + " ${r.sounds.applied}/${r.sounds.total}"
            if (chosen.clock && r.clock == true) done += getString(R.string.store_has_clock)
            r.message(this, pack.name) + "\n" + done.joinToString(" · ")
        }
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
        if (!baganPickerPending) return
        baganPickerPending = false
        if (ThemeStore.isBaganHomeLive(this)) {
            work { getString(ThemeStore.applyBaganWallpapers(this).message) }
        }
    }

    private fun work(after: () -> Unit = {}, job: () -> String) {
        busy = true; result = null
        render()
        Thread {
            val message = runCatching(job).getOrElse { getString(R.string.failed) }
            runOnUiThread {
                busy = false
                result = message
                render()
                after()
            }
        }.start()
    }

    private fun iconsPanel(pack: NxThemeSpec) = FrameLayout(this).apply {
        background = GradientDrawable().apply { setColor(pack.card); cornerRadius = dpf(24) }
        addView(GridLayout(context).apply {
            columnCount = 2
            IconPacks.previewIcons(pack.iconPack).forEachIndexed { i, id ->
                addView(ImageView(context).apply { setImageResource(id) }, GridLayout.LayoutParams(GridLayout.spec(i / 2), GridLayout.spec(i % 2)).apply {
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
            addView(text(getString(if (sounds == SoundPacks.KEEP) R.string.sound_keep_long else R.string.sound_missing), 14f, muted).apply {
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
                addView(text(label, 15f, ink, true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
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
    }

    private fun fontPanel(pack: NxThemeSpec) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(20), dp(20), dp(20), dp(20))
        background = GradientDrawable().apply { setColor(pack.card); cornerRadius = dpf(24) }
        val style = StoreArt.headlineStyle(pack)
        addView(TextView(context).apply { text = "Aa"; textSize = 72f; setTextColor(pack.ink); typeface = FontStyles.headline(style) })
        addView(TextView(context).apply { text = FontStyles.label(context, style); textSize = 20f; setTextColor(ink); typeface = FontStyles.headline(style) })
        addView(TextView(context).apply {
            text = getString(R.string.font_sample_long); textSize = 15f; setTextColor(muted); typeface = FontStyles.body(style)
            setPadding(0, dp(12), 0, 0)
        })
    }

    /** Home: the pack's wallpaper with a clock in its font and its icons on a dock. */
    private class HomePreview(context: Context, val pack: NxThemeSpec) : View(context) {
        private val d = resources.displayMetrics.density
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val icons = IconPacks.previewIcons(pack.iconPack).map { context.getDrawable(it)!! }

        override fun onDraw(cv: Canvas) {
            val w = width.toFloat(); val h = height.toFloat(); val r = 24 * d
            cv.save()
            cv.clipPath(Path().apply { addRoundRect(RectF(0f, 0f, w, h), r, r, Path.Direction.CW) })
            StoreArt.drawWallpaper(context, cv, pack, w, h)
            val style = StoreArt.headlineStyle(pack)
            p.color = Color.WHITE; p.setShadowLayer(5 * d, 0f, 1 * d, Color.argb(120, 0, 0, 0))
            p.typeface = FontStyles.headline(style); p.textSize = 40 * d
            cv.drawText(DateFormat.format("HH:mm", Date()).toString(), 18 * d, 66 * d, p)
            p.typeface = FontStyles.body(style); p.textSize = 12 * d
            cv.drawText(DateFormat.format("EEEE, d MMMM", Date()).toString(), 20 * d, 86 * d, p)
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
            p.typeface = FontStyles.headline(style); p.textSize = 56 * d
            cv.drawText(DateFormat.format("HH:mm", Date()).toString(), w / 2, 104 * d, p)
            p.typeface = FontStyles.body(style); p.textSize = 13 * d
            cv.drawText(DateFormat.format("EEE, d MMM", Date()).toString(), w / 2, 128 * d, p)
            p.clearShadowLayer()
            cv.restore()
        }
    }
}
