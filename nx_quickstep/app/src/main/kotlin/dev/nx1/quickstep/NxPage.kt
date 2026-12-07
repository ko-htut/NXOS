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
import android.widget.Switch
import android.widget.TextView

/** Shared NX page shell (paper background, back button, large title, white rounded cards, NX switches). */
abstract class NxPage : Activity() {
    protected val pal by lazy { NxPalette(this) }
    protected val ink by lazy { pal.ink }
    protected val muted by lazy { pal.muted }
    protected val mint by lazy { pal.mint }
    protected val mintSoft by lazy { pal.mintSoft }
    protected val paper by lazy { pal.paper }
    protected lateinit var list: LinearLayout

    protected fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setDecorFitsSystemWindows(false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(if (pal.dark) 0 else light, light)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), 0, dp(16), dp(28)) }
        setContentView(ScrollView(this).apply {
            setBackgroundColor(paper); isVerticalScrollBarEnabled = false; addView(list)
            setOnApplyWindowInsetsListener { v, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars()); v.setPadding(0, bars.top, 0, bars.bottom); insets
            }
        })
    }

    override fun onResume() { super.onResume(); render() }

    protected abstract fun render()

    protected fun header(title: String, subtitle: String? = null) {
        list.removeAllViews()
        list.addView(FrameLayout(this).apply {
            setPadding(0, dp(4), 0, 0)
            addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_nx_back); imageTintList = ColorStateList.valueOf(ink)
                contentDescription = getString(R.string.back); scaleType = ImageView.ScaleType.CENTER
                setOnClickListener { finish() }
            }, FrameLayout.LayoutParams(dp(48), dp(48)))
        })
        list.addView(text(title, 30f, ink, true).apply { setPadding(dp(8), dp(12), 0, dp(4)) })
        if (subtitle != null) list.addView(text(subtitle, 14f, muted).apply { setPadding(dp(8), 0, dp(8), dp(4)) })
    }

    protected fun section(title: String) {
        list.addView(text(title, 14f, mint, true).apply { setPadding(dp(10), dp(22), 0, dp(8)) })
    }

    protected fun card(vararg rows: View) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply { setColor(pal.surface); cornerRadius = dp(24).toFloat() }
        rows.forEach { addView(it) }
    }

    protected fun divider() = View(this).apply {
        setBackgroundColor(paper)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply { marginStart = dp(18); marginEnd = dp(18) }
    }

    /** Title, summary and an NX-tinted switch; the whole row toggles. */
    protected fun toggle(title: String, summary: String, checked: Boolean, onChange: (Boolean) -> Unit): View {
        val sw = Switch(this).apply {
            isChecked = checked; isClickable = false; isFocusable = false
            thumbTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(Color.WHITE, Color.WHITE))
            trackTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(mint, pal.line))
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(14), dp(14), dp(14))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(text(title, 16f, ink))
                addView(text(summary, 13f, muted).apply { setPadding(0, dp(2), dp(8), 0) })
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(sw)
            isClickable = true
            background = obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground)).run { getDrawable(0).also { recycle() } }
            setOnClickListener { sw.isChecked = !sw.isChecked; onChange(sw.isChecked) }
        }
    }

    protected fun note(value: String) = text(value, 13f, muted).apply { setPadding(dp(10), dp(10), dp(10), 0) }

    protected fun text(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color); setLineSpacing(0f, 1.2f)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }
}
