package dev.nx1.quickstep

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONObject

/**
 * "NX" in Settings (injected on the Settings home page through com.android.settings.action.EXTRA_SETTINGS):
 * NX OS identity, the system colour (NX green or from wallpaper), system navigation, and NX component versions.
 */
class NxSettingsActivity : Activity() {
    private val ink = Color.parseColor("#18251E")
    private val muted = Color.parseColor("#526A5E")
    private val mint = Color.parseColor("#216B48")
    private val paper = Color.parseColor("#F4F6F5")
    private val card = Color.WHITE

    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setDecorFitsSystemWindows(false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        // Light page: dark status and navigation icons.
        window.insetsController?.setSystemBarsAppearance(
            android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
            android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
        )
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), 0, dp(16), dp(24))
        }
        val scroll = ScrollView(this).apply {
            setBackgroundColor(paper)
            addView(list)
            setOnApplyWindowInsetsListener { v, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                v.setPadding(0, bars.top, 0, bars.bottom)
                insets
            }
        }
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun render() {
        list.removeAllViews()
        list.addView(header())

        section(getString(R.string.section_look))
        val nxGreen = isNxGreen()
        list.addView(card(
            choice(getString(R.string.color_nx), getString(R.string.color_nx_summary), nxGreen) { setNxGreen(true) },
            choice(getString(R.string.color_wallpaper), getString(R.string.color_wallpaper_summary), !nxGreen) { setNxGreen(false) },
        ))

        section(getString(R.string.section_navigation))
        val gestures = Settings.Secure.getInt(contentResolver, "navigation_mode", 2) == 2
        list.addView(card(
            row(getString(R.string.nav_mode), getString(if (gestures) R.string.nav_gesture else R.string.nav_buttons)) {
                startActivity(Intent().setComponent(
                    ComponentName("com.android.settings", "com.android.settings.Settings\$NavigationModeSettingsActivity")))
            },
        ))

        section(getString(R.string.section_components))
        val components = listOf(
            "NX Home" to "dev.nx1.home",
            "NX Recents" to packageName,
            "NX Installer" to "com.android.packageinstaller",
        )
        list.addView(card(*components.map { (name, pkg) ->
            row(name, getString(R.string.component_line, versionOf(pkg), pkg), null)
        }.toTypedArray()))
    }

    // ------------------------------------------------------------------ data

    private fun versionOf(pkg: String) = runCatching {
        packageManager.getPackageInfo(pkg, 0).versionName ?: "?"
    }.getOrDefault(getString(R.string.not_installed))

    private val themeKey = "theme_customization_overlay_packages"

    private fun isNxGreen(): Boolean = runCatching {
        val json = JSONObject(Settings.Secure.getString(contentResolver, themeKey) ?: "{}")
        json.optString("android.theme.customization.color_source") == "preset" &&
            json.optString("android.theme.customization.system_palette").equals(NX_GREEN, ignoreCase = true)
    }.getOrDefault(false)

    /** Monet: the NX preset (TONAL_SPOT on #216B48) or colours from the home wallpaper. Needs WRITE_SECURE_SETTINGS. */
    private fun setNxGreen(on: Boolean) {
        val json = JSONObject()
        if (on) {
            json.put("android.theme.customization.color_source", "preset")
            json.put("android.theme.customization.system_palette", NX_GREEN)
            json.put("android.theme.customization.accent_color", NX_GREEN)
        } else {
            json.put("android.theme.customization.color_source", "home_wallpaper")
        }
        json.put("android.theme.customization.theme_style", "TONAL_SPOT")
        Settings.Secure.putString(contentResolver, themeKey, json.toString())
        render()
    }

    // ------------------------------------------------------------------ views

    private fun header(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(0, dp(28), 0, dp(20))
        addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_nx_settings)
            background = GradientDrawable().apply { setColor(Color.parseColor("#E4F1E7")); cornerRadius = dp(32).toFloat() }
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }, LinearLayout.LayoutParams(dp(96), dp(96)))
        addView(text(getString(R.string.nx_os), 28f, ink, bold = true).apply {
            setPadding(0, dp(14), 0, 0); gravity = Gravity.CENTER_HORIZONTAL
        })
        val nx = Build.DISPLAY.removePrefix("NX OS ").substringBefore(" ")
        addView(text(getString(R.string.nx_os_line, nx, Build.MODEL), 15f, muted).apply { gravity = Gravity.CENTER_HORIZONTAL })
        addView(text(getString(R.string.nx_build, Build.VERSION.RELEASE, Build.ID), 13f, muted).apply { gravity = Gravity.CENTER_HORIZONTAL })
    }

    private fun section(title: String) {
        list.addView(text(title, 14f, mint, bold = true).apply { setPadding(dp(8), dp(18), 0, dp(8)) })
    }

    private fun card(vararg rows: View): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply { setColor(card); cornerRadius = dp(22).toFloat() }
        clipToOutline = true
        rows.forEach { addView(it) }
    }

    private fun row(title: String, summary: String, onClick: (() -> Unit)?): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(14), dp(18), dp(14))
        addView(text(title, 16f, ink))
        addView(text(summary, 13f, muted))
        if (onClick != null) {
            isClickable = true
            background = selectable()
            setOnClickListener { onClick() }
        }
    }

    private fun choice(title: String, summary: String, checked: Boolean, onClick: () -> Unit): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(12), dp(12), dp(12))
            isClickable = true
            background = selectable()
            setOnClickListener { onClick() }
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(text(title, 16f, ink))
                addView(text(summary, 13f, muted))
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(RadioButton(context).apply {
                isChecked = checked
                isClickable = false
                buttonTintList = android.content.res.ColorStateList.valueOf(mint)
            })
        }

    private fun selectable() = obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground))
        .let { a -> a.getDrawable(0).also { a.recycle() } }

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        setLineSpacing(0f, 1.15f)
    }

    private companion object {
        const val NX_GREEN = "FF216B48"
    }
}
