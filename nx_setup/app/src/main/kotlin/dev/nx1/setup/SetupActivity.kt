package dev.nx1.setup

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Bundle
import android.os.Handler
import android.os.LocaleList
import android.os.Process
import android.os.UserManager
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import org.json.JSONObject
import java.util.Locale

/**
 * NX first-boot setup: Welcome + language → Wi‑Fi → navigation → colour → done.
 *
 * It is the highest-priority HOME (+SETUP_WIZARD) while the device is unprovisioned. "Start using NX1" sets
 * device_provisioned / user_setup_complete, disables this activity and hands over to Home (NX Home holds the role;
 * AOSP Provision, priority 3, may run once afterwards and only sets the same flags).
 */
open class SetupActivity : Activity() {
    /** Preview (PreviewActivity): every page with real effects, but no setup flags and no self-disable. */
    protected open val preview = false

    private val ink = Color.parseColor("#18251E")
    private val muted = Color.parseColor("#5B6B62")
    private val mint = Color.parseColor("#216B48")
    private val mintPaper = Color.parseColor("#DCEFE4")
    private val paper = Color.parseColor("#F4F6F5")

    private enum class Page { WELCOME, WIFI, NAVIGATION, COLOUR, DONE }

    private var page = Page.WELCOME
    private lateinit var root: LinearLayout
    private lateinit var content: LinearLayout
    private lateinit var bar: LinearLayout
    private val backCallback = OnBackInvokedCallback { previousPage() }
    private val connectivity by lazy { getSystemService(ConnectivityManager::class.java) }
    private val wifiNetworks = mutableSetOf<Network>()
    private var watchingWifi = false
    private val wifiCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            if (wifiNetworks.add(network) && page == Page.WIFI) render()
        }

        override fun onLost(network: Network) {
            if (wifiNetworks.remove(network) && page == Page.WIFI) render()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val complete = !preview && isSetupComplete()
        if (complete) {
            if (!intent.hasCategory(Intent.CATEGORY_HOME)) {
                finish()
                return
            }
            if (handoffToHome()) return
        }
        page = if (complete) Page.DONE else {
            savedInstanceState?.getString(KEY_PAGE)?.let { Page.valueOf(it) } ?: Page.WELCOME
        }
        window.setDecorFitsSystemWindows(false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(light, light)

        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(16), dp(24), dp(16))
        }
        bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(24), dp(8), dp(24), dp(16))
        }
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(paper)
            addView(ScrollView(context).apply {
                isVerticalScrollBarEnabled = false
                addView(content)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(this@SetupActivity.bar)
            setOnApplyWindowInsetsListener { v, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                v.setPadding(0, bars.top, 0, bars.bottom)
                insets
            }
        }
        setContentView(root)
        onBackInvokedDispatcher.registerOnBackInvokedCallback(
            OnBackInvokedDispatcher.PRIORITY_DEFAULT, backCallback
        )
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_PAGE, page.name)
    }

    override fun onStart() {
        super.onStart()
        if (!::content.isInitialized) return
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
        runCatching {
            connectivity.registerNetworkCallback(request, wifiCallback, Handler(mainLooper))
        }.onSuccess { watchingWifi = true }
            .onFailure { Log.w(TAG, "Wi-Fi observer unavailable", it) }
    }

    override fun onStop() {
        if (watchingWifi) {
            connectivity.unregisterNetworkCallback(wifiCallback)
            watchingWifi = false
        }
        wifiNetworks.clear()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        if (::content.isInitialized) render()
    }

    /** Language changes arrive here (configChanges="locale"): redraw in the new language. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (::content.isInitialized) render()
    }

    override fun onDestroy() {
        if (::root.isInitialized) onBackInvokedDispatcher.unregisterOnBackInvokedCallback(backCallback)
        super.onDestroy()
    }

    private fun previousPage() {
        if (page.ordinal > 0) go(Page.entries[page.ordinal - 1])
    }

    private fun go(next: Page) {
        page = next
        render()
    }

    // ------------------------------------------------------------------ pages

    private fun render() {
        content.removeAllViews()
        bar.removeAllViews()
        content.addView(progress())
        when (page) {
            Page.WELCOME -> welcome()
            Page.WIFI -> wifi()
            Page.NAVIGATION -> navigation()
            Page.COLOUR -> colour()
            Page.DONE -> done()
        }
    }

    private fun welcome() {
        content.addView(ImageView(this).apply { setImageResource(R.drawable.nx_mascot) },
            LinearLayout.LayoutParams(dp(112), dp(112)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(28) })
        title(getString(R.string.welcome_title), center = true)
        body(getString(R.string.welcome_body), center = true)
        label(getString(R.string.language))
        val current = resources.configuration.locales[0].language
        content.addView(option("English", "English (United States)", current != "my") { setLanguage(Locale.US) })
        content.addView(option("မြန်မာ", "Myanmar (Burmese)", current == "my") { setLanguage(Locale.forLanguageTag("my-MM")) })
        nextButton { go(Page.WIFI) }
    }

    private fun wifi() {
        title(getString(R.string.wifi_title))
        body(getString(R.string.wifi_body))
        val online = isOnWifi()
        content.addView(option(getString(R.string.wifi_button),
            getString(if (online) R.string.wifi_connected else R.string.wifi_not_connected), online) {
            startActivity(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))
        })
        backButton()
        if (online) nextButton { go(Page.NAVIGATION) } else textButton(getString(R.string.skip)) { go(Page.NAVIGATION) }
    }

    private fun navigation() {
        title(getString(R.string.nav_title))
        val gestures = Settings.Secure.getInt(contentResolver, "navigation_mode", 2) == 2
        content.addView(option(getString(R.string.nav_gestures), getString(R.string.nav_gestures_body), gestures) {
            setNavigation(GESTURAL); render()
        })
        content.addView(option(getString(R.string.nav_buttons), getString(R.string.nav_buttons_body), !gestures) {
            setNavigation(THREE_BUTTON); render()
        })
        backButton()
        nextButton { go(Page.COLOUR) }
    }

    private fun colour() {
        title(getString(R.string.color_title))
        val nx = isNxGreen()
        content.addView(option(getString(R.string.color_nx), getString(R.string.color_nx_body), nx) {
            setNxGreen(true); render()
        })
        content.addView(option(getString(R.string.color_wall), getString(R.string.color_wall_body), !nx) {
            setNxGreen(false); render()
        })
        backButton()
        nextButton { go(Page.DONE) }
    }

    private fun done() {
        content.addView(ImageView(this).apply { setImageResource(R.drawable.nx_mascot) },
            LinearLayout.LayoutParams(dp(128), dp(128)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(48) })
        title(getString(R.string.done_title), center = true)
        body(getString(R.string.done_body), center = true)
        backButton()
        nextButton(getString(R.string.start)) { finishSetup() }
    }

    // ------------------------------------------------------------------ actions

    private fun setLanguage(locale: Locale) {
        runCatching {
            Class.forName("com.android.internal.app.LocalePicker")
                .getMethod("updateLocales", LocaleList::class.java)
                .invoke(null, LocaleList(locale))
        }.onFailure { Log.w(TAG, "system language change failed", it) }
        render()
    }

    private fun setNavigation(overlay: String) = runCatching {
        val manager = getSystemService("overlay")!!
        manager.javaClass.getMethod("setEnabledExclusiveInCategory", String::class.java, android.os.UserHandle::class.java)
            .invoke(manager, overlay, Process.myUserHandle())
    }.onFailure { Log.w(TAG, "navigation change failed", it) }

    private fun isNxGreen(): Boolean = runCatching {
        val json = JSONObject(Settings.Secure.getString(contentResolver, THEME_KEY) ?: "{}")
        json.optString("android.theme.customization.color_source") == "preset"
    }.getOrDefault(false)

    private fun setNxGreen(on: Boolean) = runCatching {
        val json = JSONObject()
        if (on) {
            json.put("android.theme.customization.color_source", "preset")
            json.put("android.theme.customization.system_palette", NX_GREEN)
            json.put("android.theme.customization.accent_color", NX_GREEN)
        } else {
            json.put("android.theme.customization.color_source", "home_wallpaper")
        }
        json.put("android.theme.customization.theme_style", "TONAL_SPOT")
        Settings.Secure.putString(contentResolver, THEME_KEY, json.toString())
    }.onFailure { Log.w(TAG, "colour change failed", it) }

    private fun isOnWifi(): Boolean = wifiNetworks.isNotEmpty() || runCatching {
        connectivity.getNetworkCapabilities(connectivity.activeNetwork)
            ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }.getOrDefault(false)

    private val isSystemUser: Boolean
        get() = getSystemService(UserManager::class.java).isSystemUser

    private fun isDeviceProvisioned() =
        Settings.Global.getInt(contentResolver, Settings.Global.DEVICE_PROVISIONED, 0) == 1

    private fun isUserSetupComplete() = Settings.Secure.getInt(contentResolver, USER_SETUP_COMPLETE, 0) == 1

    private fun isSetupComplete() = isUserSetupComplete() && (!isSystemUser || isDeviceProvisioned())

    private fun finishSetup() {
        if (preview) {
            startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            finish()
            return
        }
        runCatching {
            if (isSystemUser && !isDeviceProvisioned()) {
                check(Settings.Global.putInt(contentResolver, Settings.Global.DEVICE_PROVISIONED, 1))
                check(isDeviceProvisioned())
            }
            if (!isUserSetupComplete()) {
                check(Settings.Secure.putInt(contentResolver, USER_SETUP_COMPLETE, 1))
            }
            check(isSetupComplete())
        }.onSuccess { handoffToHome() }
            .onFailure { showFinishError(it) }
    }

    private fun handoffToHome(): Boolean = runCatching {
        val component = ComponentName(this, SetupActivity::class.java)
        val previous = packageManager.getComponentEnabledSetting(component)
        packageManager.setComponentEnabledSetting(
            component, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP
        )
        try {
            startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (failure: RuntimeException) {
            packageManager.setComponentEnabledSetting(component, previous, PackageManager.DONT_KILL_APP)
            throw failure
        }
        finish()
    }.onFailure { showFinishError(it) }.isSuccess

    private fun showFinishError(error: Throwable) {
        Log.w(TAG, "Setup completion failed", error)
        Toast.makeText(this, R.string.setup_finish_error, Toast.LENGTH_LONG).show()
    }

    // ------------------------------------------------------------------ views

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun progress(): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(0, dp(8), 0, dp(4))
        Page.entries.forEach { p ->
            addView(View(context).apply {
                background = GradientDrawable().apply {
                    setColor(if (p.ordinal <= page.ordinal) mint else mintPaper); cornerRadius = dp(4).toFloat()
                }
            }, LinearLayout.LayoutParams(if (p == page) dp(24) else dp(8), dp(8)).apply { marginStart = dp(3); marginEnd = dp(3) })
        }
        contentDescription = getString(R.string.step, page.ordinal + 1, Page.entries.size)
    }

    private fun title(value: String, center: Boolean = false) = content.addView(text(value, 30f, ink, bold = true).apply {
        if (center) gravity = Gravity.CENTER_HORIZONTAL
        setPadding(0, dp(28), 0, dp(10))
    })

    private fun body(value: String, center: Boolean = false) = content.addView(text(value, 16f, muted).apply {
        if (center) gravity = Gravity.CENTER_HORIZONTAL
        setPadding(0, 0, 0, dp(12))
    })

    private fun label(value: String) = content.addView(text(value, 14f, mint, bold = true).apply {
        setPadding(dp(6), dp(20), 0, dp(8))
    })

    private fun option(title: String, summary: String, selected: Boolean, onClick: () -> Unit): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(16))
            background = GradientDrawable().apply {
                setColor(if (selected) mintPaper else Color.WHITE)
                cornerRadius = dp(24).toFloat()
                setStroke(dp(2), if (selected) mint else Color.TRANSPARENT)
            }
            isClickable = true
            setOnClickListener { onClick() }
            addView(text(title, 18f, ink, bold = selected))
            addView(text(summary, 14f, muted).apply { setPadding(0, dp(2), 0, 0) })
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(10) }
        }

    private fun backButton() {
        textButton(getString(R.string.back), ::previousPage)
        bar.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
    }

    private fun textButton(label: String, onClick: () -> Unit) {
        if (bar.childCount == 0 && label != getString(R.string.back)) {
            bar.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        }
        bar.addView(text(label, 16f, mint, bold = true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(12), dp(16), dp(12))
            isClickable = true
            setOnClickListener { onClick() }
        })
    }

    private fun nextButton(label: String = getString(R.string.next), onClick: () -> Unit) {
        if (bar.childCount == 0) bar.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        bar.addView(text(label, 16f, Color.WHITE, bold = true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(14), dp(28), dp(14))
            background = GradientDrawable().apply { setColor(mint); cornerRadius = dp(28).toFloat() }
            isClickable = true
            setOnClickListener { onClick() }
        })
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value
        // Myanmar text in an English UI otherwise falls back to a font without its pre-base vowel signs.
        if (value.any { it in '\u1000'..'\u109F' }) textLocales = LocaleList(Locale.forLanguageTag("my-MM"))
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        setLineSpacing(0f, 1.2f)
    }

    private companion object {
        const val USER_SETUP_COMPLETE = "user_setup_complete"
        const val TAG = "NxSetup"
        const val KEY_PAGE = "page"
        const val THEME_KEY = "theme_customization_overlay_packages"
        const val NX_GREEN = "FF216B48"
        const val GESTURAL = "com.android.internal.systemui.navbar.gestural"
        const val THREE_BUTTON = "com.android.internal.systemui.navbar.threebutton"
    }
}

/** The wizard on an already set-up phone (testing, or re-running language/navigation/colour). */
class PreviewActivity : SetupActivity() {
    override val preview = true
}
