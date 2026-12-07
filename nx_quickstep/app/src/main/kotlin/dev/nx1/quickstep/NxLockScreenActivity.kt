package dev.nx1.quickstep

import android.app.Activity
import android.content.ContentValues
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * NX Lock screen (P3): the two lock-screen shortcuts and the NX charging clock.
 *
 * Shortcuts go through SystemUI's customization provider (KeyguardQuickAffordanceProviderContract), which needs
 * CUSTOMIZE_SYSTEM_UI from the system image. The charging clock is the NxClockDream screensaver, set through
 * the screensaver secure settings (WRITE_SECURE_SETTINGS).
 */
class NxLockScreenActivity : Activity() {
    private data class Affordance(val id: String, val name: String)

    private val pal by lazy { NxPalette(this) }
    private val ink by lazy { pal.ink }
    private val muted by lazy { pal.muted }
    private val mint by lazy { pal.mint }
    private val paper by lazy { pal.paper }
    private lateinit var list: LinearLayout

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setDecorFitsSystemWindows(false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(if (pal.dark) 0 else light, light)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), 0, dp(16), dp(28)) }
        setContentView(ScrollView(this).apply {
            setBackgroundColor(paper); addView(list)
            setOnApplyWindowInsetsListener { v, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars()); v.setPadding(0, bars.top, 0, bars.bottom); insets
            }
        })
    }

    override fun onResume() { super.onResume(); render() }

    private fun render() {
        list.removeAllViews()
        list.addView(FrameLayout(this).apply {
            setPadding(0, dp(4), 0, 0)
            addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_nx_back); imageTintList = ColorStateList.valueOf(ink)
                contentDescription = getString(R.string.back); scaleType = ImageView.ScaleType.CENTER
                setOnClickListener { finish() }
            }, FrameLayout.LayoutParams(dp(48), dp(48)))
        })
        list.addView(text(getString(R.string.lock_title), 30f, ink, true).apply { setPadding(dp(8), dp(12), 0, dp(4)) })

        section(getString(R.string.lock_shortcuts))
        val affordances = affordances()
        val selected = selections()
        val card = card()
        if (affordances == null) {
            card.addView(text(getString(R.string.lock_unavailable), 14f, muted).apply { setPadding(dp(18), dp(16), dp(18), dp(16)) })
        } else {
            for ((slot, label) in listOf(SLOT_START to R.string.lock_left, SLOT_END to R.string.lock_right)) {
                card.addView(text(getString(label), 16f, ink).apply { setPadding(dp(18), dp(14), dp(18), dp(8)) })
                val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(14), 0, dp(14), dp(14)) }
                val current = selected[slot]
                chips.addView(chip(getString(R.string.lock_none), current == null) { select(slot, current, null) })
                affordances.forEach { a -> chips.addView(chip(a.name, current == a.id) { select(slot, current, a.id) }) }
                card.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(chips) })
            }
        }
        list.addView(card)

        section(getString(R.string.lock_charging))
        val on = Settings.Secure.getInt(contentResolver, "screensaver_enabled", 0) == 1 &&
            Settings.Secure.getString(contentResolver, "screensaver_components")?.contains(DREAM) == true
        list.addView(card().apply {
            addView(text(getString(R.string.lock_charging_summary), 14f, muted).apply { setPadding(dp(18), dp(14), dp(18), dp(8)) })
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL; setPadding(dp(14), 0, dp(14), dp(14))
                addView(chip(getString(R.string.on), on) { setChargingClock(true) })
                addView(chip(getString(R.string.off), !on) { setChargingClock(false) })
            })
        })
    }

    // ------------------------------------------------------------------ data

    private fun affordances(): List<Affordance>? = try {
        contentResolver.query(Uri.parse("$BASE/affordances"), null, null, null, null)?.use { c ->
            val id = c.getColumnIndex("id"); val name = c.getColumnIndex("name"); val enabled = c.getColumnIndex("is_enabled")
            buildList {
                while (c.moveToNext()) if (enabled < 0 || c.getInt(enabled) == 1) add(Affordance(c.getString(id), c.getString(name)))
            }
        }
    } catch (e: SecurityException) {
        Log.w(TAG, "no CUSTOMIZE_SYSTEM_UI yet", e); null
    }

    private fun selections(): Map<String, String> = runCatching {
        contentResolver.query(Uri.parse("$BASE/selections"), null, null, null, null)?.use { c ->
            val slot = c.getColumnIndex("slot_id"); val aff = c.getColumnIndex("affordance_id")
            buildMap { while (c.moveToNext()) put(c.getString(slot), c.getString(aff)) }
        }
    }.getOrNull() ?: emptyMap()

    private fun select(slot: String, old: String?, new: String?) {
        runCatching {
            val uri = Uri.parse("$BASE/selections")
            if (old != null) contentResolver.delete(uri, "slot_id = ? AND affordance_id = ?", arrayOf(slot, old))
            if (new != null) contentResolver.insert(uri, ContentValues().apply { put("slot_id", slot); put("affordance_id", new) })
        }.onFailure { Log.w(TAG, "select", it) }
        render()
    }

    private fun setChargingClock(on: Boolean) {
        val r = contentResolver
        if (on) {
            Settings.Secure.putString(r, "screensaver_components", DREAM)
            Settings.Secure.putInt(r, "screensaver_activate_on_sleep", 1)
            Settings.Secure.putInt(r, "screensaver_activate_on_dock", 1)
        }
        Settings.Secure.putInt(r, "screensaver_enabled", if (on) 1 else 0)
        render()
    }

    // ------------------------------------------------------------------ views

    private fun section(title: String) {
        list.addView(text(title, 14f, mint, true).apply { setPadding(dp(10), dp(22), 0, dp(8)) })
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply { setColor(pal.surface); cornerRadius = dp(24).toFloat() }
    }

    private fun chip(label: String, selected: Boolean, onClick: () -> Unit) = text(label, 14f, if (selected) pal.onFill(mint) else ink, selected).apply {
        setPadding(dp(14), dp(8), dp(14), dp(8)); gravity = Gravity.CENTER
        background = GradientDrawable().apply {
            setColor(if (selected) mint else paper); cornerRadius = dp(18).toFloat()
        }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) }
        isClickable = true
        setOnClickListener { if (!selected) onClick() }
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color); setLineSpacing(0f, 1.2f)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    companion object {
        private const val TAG = "NXLock"
        private const val BASE = "content://com.android.systemui.customization/lockscreen_quickaffordance"
        private const val SLOT_START = "bottom_start"
        private const val SLOT_END = "bottom_end"
        const val DREAM = "dev.nx1.quickstep/dev.nx1.quickstep.NxClockDream"
    }
}
