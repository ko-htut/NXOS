package com.android.packageinstaller

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowInsets
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

/**
 * The NX bottom sheet every installer screen uses: cream card, mascot header,
 * big rounded app icon, title, details and mint pill buttons.
 *
 * Buttons ignore touches while another window covers them, so an overlay
 * cannot trick the user into tapping Install or Uninstall.
 */
class NxSheet(private val activity: Activity, private val onOutsideTap: () -> Unit) {
    enum class Tone { NORMAL, DANGER }

    data class Action(val label: CharSequence, val onClick: () -> Unit)

    private val cream = activity.getColor(R.color.nx_cream)
    private val mint = activity.getColor(R.color.nx_mint)
    private val mintSoft = activity.getColor(R.color.nx_mint_soft)
    private val ink = activity.getColor(R.color.nx_ink)
    private val muted = activity.getColor(R.color.nx_muted)
    private val pink = activity.getColor(R.color.nx_pink)

    private fun dp(value: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, activity.resources.displayMetrics)

    private fun dpi(value: Float) = dp(value).toInt()

    /** Whether tapping the dimmed area or Back may dismiss the sheet. */
    var cancellable = true

    private val root = FrameLayout(activity)
    private val card = LinearLayout(activity)
    private val icon = ImageView(activity)
    private val title = TextView(activity)
    private val subtitle = TextView(activity)
    private val message = TextView(activity)
    private val progress = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal)
    private val buttons = LinearLayout(activity)
    private val secondary = Button(activity)
    private val primary = Button(activity)
    private var entered = false

    init {
        activity.window.setDecorFitsSystemWindows(false)
        root.setOnClickListener { if (cancellable) onOutsideTap() }

        card.orientation = LinearLayout.VERTICAL
        card.isClickable = true // keep taps on the card from reaching the root
        card.background = GradientDrawable().apply {
            setColor(cream)
            cornerRadii = floatArrayOf(dp(28f), dp(28f), dp(28f), dp(28f), 0f, 0f, 0f, 0f)
        }
        card.setPadding(dpi(24f), dpi(14f), dpi(24f), dpi(20f))
        root.addView(
            card,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM),
        )
        root.setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(WindowInsets.Type.navigationBars())
            card.setPadding(dpi(24f), dpi(14f), dpi(24f), dpi(20f) + bars.bottom)
            insets
        }

        card.addView(View(activity).apply {
            background = GradientDrawable().apply {
                setColor(muted and 0x55FFFFFF)
                cornerRadius = dp(2f)
            }
        }, LinearLayout.LayoutParams(dpi(36f), dpi(4f)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = dpi(14f)
        })

        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(ImageView(activity).apply { setImageResource(R.drawable.nx_mascot) },
            LinearLayout.LayoutParams(dpi(30f), dpi(30f)))
        header.addView(TextView(activity).apply {
            setText(R.string.brand)
            setTextColor(muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.create(Typeface.DEFAULT, 600, false)
            setPadding(dpi(6f), 0, 0, 0)
        })
        card.addView(header)

        icon.scaleType = ImageView.ScaleType.FIT_CENTER
        icon.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, dp(18f))
            }
        }
        icon.clipToOutline = true
        card.addView(icon, LinearLayout.LayoutParams(dpi(68f), dpi(68f)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = dpi(18f)
        })

        title.setTextColor(ink)
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
        title.typeface = Typeface.create(Typeface.DEFAULT, 600, false)
        title.gravity = Gravity.CENTER_HORIZONTAL
        card.addView(title, wide().apply { topMargin = dpi(14f) })

        subtitle.setTextColor(muted)
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        subtitle.gravity = Gravity.CENTER_HORIZONTAL
        card.addView(subtitle, wide().apply { topMargin = dpi(4f) })

        message.setTextColor(ink)
        message.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        message.gravity = Gravity.CENTER_HORIZONTAL
        message.setLineSpacing(0f, 1.15f)
        card.addView(message, wide().apply { topMargin = dpi(14f) })

        progress.progressTintList = ColorStateList.valueOf(mint)
        progress.indeterminateTintList = ColorStateList.valueOf(mint)
        progress.progressBackgroundTintList = ColorStateList.valueOf(mintSoft)
        card.addView(progress, wide().apply { topMargin = dpi(18f) })

        buttons.orientation = LinearLayout.HORIZONTAL
        buttons.gravity = Gravity.END
        for (button in listOf(secondary, primary)) {
            button.isAllCaps = false
            button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            button.typeface = Typeface.create(Typeface.DEFAULT, 600, false)
            button.minHeight = dpi(48f)
            button.minimumHeight = dpi(48f)
            button.stateListAnimator = null
            button.filterTouchesWhenObscured = true
            buttons.addView(button, LinearLayout.LayoutParams(0, dpi(48f), 1f).apply {
                marginStart = dpi(6f)
                marginEnd = dpi(6f)
            })
        }
        card.addView(buttons, wide().apply { topMargin = dpi(22f) })
        activity.setContentView(root)
    }

    private fun wide() =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    private fun pill(button: Button, fill: Int, text: Int, stroke: Int?) {
        val shape = GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(24f)
            if (stroke != null) setStroke(dpi(1.5f), stroke)
        }
        button.background = RippleDrawable(ColorStateList.valueOf(text and 0x33FFFFFF), shape, null)
        button.setTextColor(text)
    }

    /**
     * Shows one state. [progress]: null hides the bar, -1 is indeterminate,
     * 0..100 is determinate.
     */
    fun show(
        iconDrawable: Drawable?,
        titleText: CharSequence,
        subtitleText: CharSequence? = null,
        messageText: CharSequence? = null,
        progressValue: Int? = null,
        primaryAction: Action? = null,
        secondaryAction: Action? = null,
        tone: Tone = Tone.NORMAL,
    ) {
        icon.setImageDrawable(iconDrawable ?: activity.getDrawable(R.drawable.nx_mascot))
        title.text = titleText
        subtitle.text = subtitleText
        subtitle.visibility = if (subtitleText.isNullOrEmpty()) View.GONE else View.VISIBLE
        message.text = messageText
        message.visibility = if (messageText.isNullOrEmpty()) View.GONE else View.VISIBLE
        setProgress(progressValue)

        val accent = if (tone == Tone.DANGER) pink else mint
        pill(primary, accent, 0xFFFFFFFF.toInt(), null)
        pill(secondary, cream, accent, accent)
        bind(primary, primaryAction)
        bind(secondary, secondaryAction)
        buttons.visibility = if (primaryAction == null && secondaryAction == null) View.GONE else View.VISIBLE
        enter()
    }

    fun setProgress(value: Int?) {
        progress.visibility = if (value == null) View.GONE else View.VISIBLE
        if (value != null) {
            progress.isIndeterminate = value < 0
            if (value >= 0) progress.setProgress(value, true)
        }
    }

    private fun bind(button: Button, action: Action?) {
        button.visibility = if (action == null) View.GONE else View.VISIBLE
        button.text = action?.label
        button.setOnClickListener(if (action == null) null else View.OnClickListener { action.onClick() })
    }

    private fun enter() {
        if (entered) return
        entered = true
        card.translationY = dp(420f)
        card.animate().translationY(0f).setDuration(260).setInterpolator(DecelerateInterpolator(2f)).start()
    }
}
