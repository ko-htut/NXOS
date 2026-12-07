package dev.nx1.quickstep

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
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
 * What's new in NX OS: release notes per version, newest first, in the NX1 hub's card style.
 * Each item is a pastel tile with a short title and one line of detail (English and Myanmar).
 */
class NxWhatsNewActivity : Activity() {
    private class Release(val version: String, val items: List<Pair<Int, Int>>)

    private val releases = listOf(
        Release("1.2", listOf(
            R.string.wn_themepro_t to R.string.wn_themepro_d,
            R.string.wn_icons_t to R.string.wn_icons_d,
            R.string.wn_gestures_t to R.string.wn_gestures_d,
            R.string.wn_screentime_t to R.string.wn_screentime_d,
            R.string.wn_motion_t to R.string.wn_motion_d,
            R.string.wn_flashlight_t to R.string.wn_flashlight_d,
            R.string.wn_qs_t to R.string.wn_qs_d,
            R.string.wn_charging_t to R.string.wn_charging_d,
        )),
        Release("1.1", listOf(
            R.string.wn_status_t to R.string.wn_status_d,
            R.string.wn_themes_t to R.string.wn_themes_d,
            R.string.wn_volume_t to R.string.wn_volume_d,
            R.string.wn_browser_t to R.string.wn_browser_d,
            R.string.wn_gallery_t to R.string.wn_gallery_d,
            R.string.wn_lock_t to R.string.wn_lock_d,
            R.string.wn_sounds_t to R.string.wn_sounds_d,
            R.string.wn_apps_t to R.string.wn_apps_d,
        )),
        Release("1.0", listOf(
            R.string.wn_home_t to R.string.wn_home_d,
            R.string.wn_recents_t to R.string.wn_recents_d,
            R.string.wn_settings_t to R.string.wn_settings_d,
            R.string.wn_setup_t to R.string.wn_setup_d,
            R.string.wn_shade_t to R.string.wn_shade_d,
        )),
    )

    private val pal by lazy { NxPalette(this) }
    private val ink by lazy { pal.ink }
    private val muted by lazy { pal.muted }
    private val mint by lazy { pal.mint }
    private val paper by lazy { pal.paper }
    // The pack's Monet pastels in turn (S11; before, the six fixed NX pastels).
    private val tiles by lazy { with(pal) { listOf(accent1Tile, accent3Tile, accent2Tile).let { it + it }.map { tile(it) } } }

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setDecorFitsSystemWindows(false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(if (pal.dark) 0 else light, light)

        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), 0, dp(16), dp(28)) }
        list.addView(FrameLayout(this).apply {
            setPadding(0, dp(4), 0, 0)
            addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_nx_back); imageTintList = ColorStateList.valueOf(ink)
                contentDescription = getString(R.string.back); scaleType = ImageView.ScaleType.CENTER
                setOnClickListener { finish() }
            }, FrameLayout.LayoutParams(dp(48), dp(48)))
        })
        // Hero: mascot + "What's new in NX OS".
        list.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(20), dp(22), dp(20), dp(22))
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(pal.heroTop, pal.mintPaper)).apply { cornerRadius = dp(28).toFloat() }
            addView(ImageView(context).apply { setImageResource(R.drawable.nx_mascot) }, LinearLayout.LayoutParams(dp(72), dp(72)))
            addView(text(getString(R.string.whats_new), 26f, ink, true).apply { gravity = Gravity.CENTER; setPadding(0, dp(12), 0, dp(4)) })
            addView(text(getString(R.string.whats_new_sub), 14f, muted).apply { gravity = Gravity.CENTER })
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })

        releases.forEachIndexed { r, release ->
            list.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(24), 0, dp(8))
                addView(text("NX OS ${release.version}", 15f, mint, true))
                if (r == 0) addView(text(getString(R.string.whats_new_current), 12f, pal.onFill(mint), true).apply {
                    setPadding(dp(10), dp(3), dp(10), dp(3))
                    background = GradientDrawable().apply { setColor(mint); cornerRadius = dp(12).toFloat() }
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(10) })
            })
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; setPadding(0, dp(6), 0, dp(6))
                background = GradientDrawable().apply { setColor(pal.surface); cornerRadius = dp(24).toFloat() }
            }
            release.items.forEachIndexed { i, (title, detail) ->
                card.addView(LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.TOP
                    setPadding(dp(16), dp(12), dp(16), dp(12))
                    addView(View(context).apply {
                        background = GradientDrawable().apply { setColor(tiles[i % tiles.size]); cornerRadius = dp(10).toFloat() }
                    }, LinearLayout.LayoutParams(dp(28), dp(28)).apply { topMargin = dp(2) })
                    addView(LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, 0, 0)
                        addView(text(getString(title), 16f, ink, true))
                        addView(text(getString(detail), 14f, muted).apply { setPadding(0, dp(2), 0, 0) })
                    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                })
            }
            list.addView(card)
        }

        setContentView(ScrollView(this).apply {
            setBackgroundColor(paper); isVerticalScrollBarEnabled = false; addView(list)
            setOnApplyWindowInsetsListener { v, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars()); v.setPadding(0, bars.top, 0, bars.bottom); insets
            }
        })
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color); setLineSpacing(0f, 1.2f)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }
}
