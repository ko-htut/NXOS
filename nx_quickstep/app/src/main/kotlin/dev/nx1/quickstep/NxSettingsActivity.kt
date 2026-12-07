package dev.nx1.quickstep

import android.app.Activity
import android.app.ActivityManager
import android.app.usage.StorageStatsManager
import android.content.ComponentName
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.storage.StorageManager
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONObject

/**
 * The NX1 hub: the single top entry of Settings, merging "NX" and "About phone" (HyperOS "My device" pattern).
 *
 *   hero (mascot, device name, NX OS · Android) → 2×2 spec tiles (storage, memory, battery, display)
 *   → NX (system colour switch, navigation) → Device (name, All specs & legal → stock About page)
 *   → NX component versions as a footer.
 *
 * IMEI, SIM status, legal and the build-number tap (developer options) stay on the stock About page.
 */
class NxSettingsActivity : Activity() {
    private val pal by lazy { NxPalette(this) }
    private val ink by lazy { pal.ink }
    private val muted by lazy { pal.muted }
    private val mint by lazy { pal.mint }
    private val mintPaper by lazy { pal.mintPaper }
    private val paper by lazy { pal.paper }
    // Storage, memory, battery, screen: the pack's Monet pastels (S11; before, the fixed NX butter, lavender, pink, sky).
    private val tilePalette by lazy { with(pal) { listOf(accent2Tile, accent3Tile, accent1Tile, accent2Tile).map { tile(it) } } }

    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setDecorFitsSystemWindows(false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(if (pal.dark) 0 else light, light)
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), 0, dp(16), dp(28))
        }
        val scroll = ScrollView(this).apply {
            setBackgroundColor(paper)
            isVerticalScrollBarEnabled = false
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
    private fun dpf(v: Int) = dp(v).toFloat()

    // ------------------------------------------------------------------ page

    private fun render() {
        list.removeAllViews()
        list.addView(topBar())
        list.addView(hero())
        list.addView(specGrid())
        list.addView(card(row(getString(R.string.whats_new),
            getString(R.string.whats_new_summary, Build.DISPLAY.removePrefix("NX OS ").substringBefore(" "))) {
            startActivity(Intent(this, NxWhatsNewActivity::class.java))
        }).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) }
        })

        section(getString(R.string.section_nx))
        list.addView(card(themesRow(), divider(), lockRow(), divider(), navigationRow()))
        list.addView(card(
            row(getString(R.string.gestures_title), getString(R.string.gestures_summary)) {
                startActivity(Intent(this, NxGesturesActivity::class.java))
            },
            divider(),
            row(getString(R.string.screen_time_title), getString(R.string.screen_time_summary_short)) {
                startActivity(Intent(this, NxScreenTimeActivity::class.java))
            },
        ).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) }
        })

        section(getString(R.string.section_device))
        val name = Settings.Global.getString(contentResolver, "device_name") ?: Build.MODEL
        list.addView(card(
            row(getString(R.string.device_name), name) { openAbout() },
            divider(),
            row(getString(R.string.all_specs), getString(R.string.all_specs_summary)) { openAbout() },
        ))

        list.addView(text(
            listOf("NX Home" to "dev.nx1.home", "NX Recents" to packageName, "NX Installer" to "com.android.packageinstaller")
                .joinToString("  ·  ") { (label, pkg) -> "$label ${versionOf(pkg)}" },
            12f, muted,
        ).apply { gravity = Gravity.CENTER_HORIZONTAL; setPadding(dp(8), dp(22), dp(8), 0) })
    }

    private fun topBar(): View = FrameLayout(this).apply {
        setPadding(0, dp(4), 0, 0)
        addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_nx_back)
            imageTintList = ColorStateList.valueOf(ink)
            contentDescription = getString(R.string.back)
            scaleType = ImageView.ScaleType.CENTER
            background = selectable(round = true)
            setOnClickListener { finish() }
        }, FrameLayout.LayoutParams(dp(48), dp(48)))
    }

    private fun hero(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(20), dp(26), dp(20), dp(24))
        background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(pal.heroTop, mintPaper)).apply { cornerRadius = dpf(28) }
        addView(ImageView(context).apply {
            setImageResource(R.drawable.nx_mascot)
            elevation = dpf(3)
            outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
            background = GradientDrawable().apply { setColor(Color.TRANSPARENT); cornerRadius = dpf(34) }
        }, LinearLayout.LayoutParams(dp(96), dp(96)))
        val name = Settings.Global.getString(contentResolver, "device_name") ?: Build.MODEL
        addView(text(name, 30f, ink, bold = true).apply {
            gravity = Gravity.CENTER_HORIZONTAL; setPadding(0, dp(14), 0, dp(6))
        })
        val nx = Build.DISPLAY.removePrefix("NX OS ").substringBefore(" ")
        addView(text(getString(R.string.hub_chip, nx, Build.VERSION.RELEASE), 13f, mint, bold = true).apply {
            setPadding(dp(14), dp(6), dp(14), dp(6))
            background = GradientDrawable().apply { setColor(pal.surface); cornerRadius = dpf(16) }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun specGrid(): View {
        val specs = listOf(
            getString(R.string.spec_storage) to storage(),
            getString(R.string.spec_ram) to memory(),
            getString(R.string.spec_battery) to battery(),
            getString(R.string.spec_display) to display(),
        )
        return GridLayout(this).apply {
            columnCount = 2
            setPadding(0, dp(12), 0, 0)
            specs.forEachIndexed { i, (label, value) ->
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(16), dp(14), dp(16), dp(14))
                    background = GradientDrawable().apply { setColor(tilePalette[i]); cornerRadius = dpf(22) }
                    addView(text(label, 13f, muted))
                    addView(text(value, 16f, ink, bold = true).apply { setPadding(0, dp(4), 0, 0) })
                }, GridLayout.LayoutParams(GridLayout.spec(i / 2), GridLayout.spec(i % 2, 1f)).apply {
                    width = 0
                    setMargins(if (i % 2 == 0) 0 else dp(6), if (i < 2) 0 else dp(12), if (i % 2 == 0) dp(6) else 0, 0)
                })
            }
        }
    }

    private fun themesRow(): View = row(getString(R.string.themes_title),
        getString(NxThemesActivity.themeNameRes(NxThemesActivity.currentThemeId(this)))) {
        // 1.2: the NX Themes app (custom themes, NX wallpapers, live wallpaper); the built-in page is the fallback.
        runCatching { startActivity(Intent("dev.nx1.action.THEMES").setPackage("dev.nx1.themes")) }
            .onFailure { startActivity(Intent(this, NxThemesActivity::class.java)) }
    }

    private fun lockRow(): View = row(getString(R.string.lock_title), getString(R.string.lock_summary)) {
        startActivity(Intent(this, NxLockScreenActivity::class.java))
    }

    private fun colourRow(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(14), dp(18), dp(16))
        addView(text(getString(R.string.color_title), 16f, ink))
        val nxGreen = isNxGreen()
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
            background = GradientDrawable().apply { setColor(paper); cornerRadius = dpf(24) }
            addView(segment(getString(R.string.color_nx_short), nxGreen) { setNxGreen(true) },
                LinearLayout.LayoutParams(0, dp(40), 1f))
            addView(segment(getString(R.string.color_wallpaper_short), !nxGreen) { setNxGreen(false) },
                LinearLayout.LayoutParams(0, dp(40), 1f))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(10)
        })
    }

    private fun segment(label: String, selected: Boolean, onClick: () -> Unit) = text(
        label, 14f, if (selected) pal.onFill(mint) else ink, bold = selected,
    ).apply {
        gravity = Gravity.CENTER
        background = GradientDrawable().apply {
            setColor(if (selected) mint else Color.TRANSPARENT); cornerRadius = dpf(20)
        }
        isClickable = true
        setOnClickListener { if (!selected) onClick() }
    }

    private fun navigationRow(): View {
        val gestures = Settings.Secure.getInt(contentResolver, "navigation_mode", 2) == 2
        return row(getString(R.string.nav_mode), getString(if (gestures) R.string.nav_gesture else R.string.nav_buttons)) {
            startActivity(Intent().setComponent(
                ComponentName("com.android.settings", "com.android.settings.Settings\$NavigationModeSettingsActivity")))
        }
    }

    private fun openAbout() = startActivity(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS))

    // ------------------------------------------------------------------ data

    private fun storage(): String = runCatching {
        val stats = getSystemService(StorageStatsManager::class.java)
        val total = stats.getTotalBytes(StorageManager.UUID_DEFAULT)
        val free = stats.getFreeBytes(StorageManager.UUID_DEFAULT)
        // "14 / 64 GB": one short line in both languages (locale digits come from String.format).
        val gb = 1_000_000_000.0
        getString(R.string.spec_storage_value, String.format("%d", Math.round((total - free) / gb)),
            String.format("%d", Math.round(total / gb)))
    }.getOrDefault("—")

    private fun memory(): String = runCatching {
        val info = ActivityManager.MemoryInfo()
        getSystemService(ActivityManager::class.java).getMemoryInfo(info)
        // Bootloader's size first (ro.boot.RAM = 4 on NX1); else round the usable GiB up (3.7 → 4).
        val boot = runCatching {
            Class.forName("android.os.SystemProperties").getMethod("get", String::class.java)
                .invoke(null, "ro.boot.RAM") as String
        }.getOrNull()?.toIntOrNull()
        val gb = boot ?: Math.ceil(info.totalMem / (1L shl 30).toDouble()).toInt()
        "${String.format("%d", gb)} GB"
    }.getOrDefault("—")

    private fun battery(): String = runCatching {
        "${getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)}%"
    }.getOrDefault("—")

    private fun display(): String {
        val m = resources.displayMetrics
        return "${minOf(m.widthPixels, m.heightPixels)} × ${maxOf(m.widthPixels, m.heightPixels)}"
    }

    private fun versionOf(pkg: String) = runCatching {
        packageManager.getPackageInfo(pkg, 0).versionName ?: "?"
    }.getOrDefault("—")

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

    private fun section(title: String) {
        list.addView(text(title, 14f, mint, bold = true).apply { setPadding(dp(10), dp(22), 0, dp(8)) })
    }

    private fun card(vararg rows: View): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply { setColor(pal.surface); cornerRadius = dpf(24) }
        clipToOutline = true
        rows.forEach { addView(it) }
    }

    private fun divider(): View = View(this).apply {
        setBackgroundColor(paper)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply {
            marginStart = dp(18); marginEnd = dp(18)
        }
    }

    private fun row(title: String, summary: String, onClick: () -> Unit): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(18), dp(14), dp(14), dp(14))
        isClickable = true
        background = selectable(round = false)
        setOnClickListener { onClick() }
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(text(title, 16f, ink))
            addView(text(summary, 13f, muted).apply { setPadding(0, dp(2), 0, 0) })
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(text("›", 22f, muted).apply { setPadding(dp(8), 0, 0, 0) })
    }

    private fun selectable(round: Boolean) = obtainStyledAttributes(intArrayOf(
        if (round) android.R.attr.selectableItemBackgroundBorderless else android.R.attr.selectableItemBackground,
    )).let { a -> a.getDrawable(0).also { a.recycle() } }

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        // Myanmar stacks above and below the line; give it room.
        setLineSpacing(0f, 1.2f)
    }

    private companion object {
        const val NX_GREEN = "FF216B48"
    }
}
