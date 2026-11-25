package dev.nx1.themes

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * NX Theme Store: every theme pack (colours, style, wallpaper for home and lock, icon pack and font style) as one
 * card. One tap on "Apply" changes all of it; the card then shows what was applied. Fine control lives in
 * Customize (MainActivity) and your own packs in the editor.
 */
class StoreActivity : NxPage() {
    private var busy: String? = null
    private var lastResult: Pair<String, String>? = null

    override fun render() {
        val current = ThemeStore.current(this)
        header(getString(R.string.store_title), getString(R.string.store_summary))

        lastResult?.let { (id, message) ->
            if (id == current.id) list.addView(text(message, 14f, mint, true).apply { setPadding(dp(10), dp(8), dp(10), 0) })
        }

        // Character packs (own art and icon pack) first, then the NX colour packs.
        val packs = ThemeStore.all(this).filter { it.isPack() }
        listOf(R.string.store_packs to packs.filter { it.iconPack != IconPacks.NX },
            R.string.store_colour_packs to packs.filter { it.iconPack == IconPacks.NX }).forEach { (title, group) ->
            if (group.isEmpty()) return@forEach
            section(getString(title))
            group.forEach { pack ->
                list.addView(packCard(pack, pack.id == current.id), LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(16) })
            }
        }

        section(getString(R.string.store_more))
        list.addView(card(
            row(getString(R.string.store_customize), getString(R.string.store_customize_summary)) {
                startActivity(Intent(this, MainActivity::class.java))
            },
            divider(),
            row(getString(R.string.store_make), getString(R.string.store_make_summary)) {
                startActivity(Intent(this, EditorActivity::class.java))
            },
            divider(),
            row(getString(R.string.wallpapers_title), getString(R.string.wallpapers_summary)) {
                startActivity(Intent(this, WallpaperActivity::class.java))
            },
        ))
    }

    /** A pack changes every part of the look: an own wallpaper, icon pack and font. */
    private fun NxThemeSpec.isPack() = seed != null && iconPack != IconPacks.KEEP && wallpaper != NxThemeSpec.WP_KEEP

    private fun packCard(pack: NxThemeSpec, applied: Boolean): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            setColor(pack.card); cornerRadius = dpf(28)
            if (applied) setStroke(dp(3), pack.ink)
        }
        setPadding(dp(16), dp(16), dp(16), dp(16))

        // Preview: the phone with this pack's wallpaper and icons, next to its name, font and contents.
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(ThemePreview(context).apply { spec = pack }, LinearLayout.LayoutParams(dp(132), ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), 0, 0, 0)
                addView(TextView(context).apply {
                    text = pack.name; textSize = 24f; setTextColor(ink); typeface = FontStyles.headline(pack.font)
                })
                addView(TextView(context).apply {
                    text = getString(R.string.store_font_sample); textSize = 15f; setTextColor(muted)
                    typeface = FontStyles.body(pack.font); setPadding(0, dp(4), 0, dp(10))
                })
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    listOf(pack.ink, NxThemeSpec.blend(pack.ink, Color.WHITE, .45f), Color.WHITE).forEach { col ->
                        addView(View(context).apply {
                            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(col); setStroke(dp(1), muted) }
                        }, LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(6) })
                    }
                })
                listOf(
                    R.string.store_has_colours to "",
                    R.string.store_has_wallpaper to "",
                    R.string.store_has_icons to IconPacks.label(context, pack.iconPack),
                    R.string.store_has_font to FontStyles.label(context, pack.font),
                ).forEach { (label, value) ->
                    addView(text("• " + getString(label) + if (value.isEmpty()) "" else ": $value", 13f, ink).apply {
                        setPadding(0, dp(6), 0, 0)
                    })
                }
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        })

        // Icon strip from the pack.
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, dp(4))
            IconPacks.previewIcons(pack.iconPack).forEach { id ->
                addView(ImageView(context).apply { setImageResource(id) }, LinearLayout.LayoutParams(0, dp(54), 1f))
            }
        })

        val label = when {
            busy == pack.id -> getString(R.string.applying)
            applied -> getString(R.string.store_applied)
            else -> getString(R.string.store_apply)
        }
        addView(pill(label, if (applied) Color.WHITE else pack.ink, if (applied) pack.ink else Color.WHITE) {
            if (busy == null && !applied) applyPack(pack)
        }.apply { contentDescription = getString(R.string.store_apply_named, pack.name) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(10)
            })
    }

    /** One tap: colours, style, appearance, home + lock wallpaper, icon pack and font, then a short report. */
    private fun applyPack(pack: NxThemeSpec) {
        busy = pack.id
        render()
        Thread {
            val result = runCatching { ThemeStore.apply(this, pack) }.getOrNull()
            val message = result?.message(this, pack.name) ?: getString(R.string.failed)
            runOnUiThread {
                busy = null
                lastResult = pack.id to message
                render()
            }
        }.start()
    }
}
