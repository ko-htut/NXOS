package dev.nx1.common

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.TextView

/**
 * Shared look of the NX core apps (work/nx-core-apps/PLAN.md): the Monet roles Settings, NX Themes and the NX1 hub use
 * (NX Settings S9/S11), so every app follows the theme pack's colour in light and dark.
 */
class NxColors(c: Context) {
    val dark = (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    private val pick = { light: Int, night: Int -> c.getColor(if (dark) night else light) }

    /** Page background. */
    val page = pick(android.R.color.system_surface_container_light, android.R.color.system_surface_container_dark)
    /** Cards and rows. */
    val card = pick(android.R.color.system_surface_bright_light, android.R.color.system_surface_bright_dark)
    val cardHigh = pick(android.R.color.system_surface_container_highest_light, android.R.color.system_surface_container_highest_dark)
    val ink = pick(android.R.color.system_on_surface_light, android.R.color.system_on_surface_dark)
    val muted = pick(android.R.color.system_on_surface_variant_light, android.R.color.system_on_surface_variant_dark)
    val line = pick(android.R.color.system_outline_variant_light, android.R.color.system_outline_variant_dark)
    val primary = pick(android.R.color.system_primary_light, android.R.color.system_primary_dark)
    val onPrimary = pick(android.R.color.system_on_primary_light, android.R.color.system_on_primary_dark)
    val primaryContainer = pick(android.R.color.system_primary_container_light, android.R.color.system_primary_container_dark)
    val onPrimaryContainer = pick(android.R.color.system_on_primary_container_light, android.R.color.system_on_primary_container_dark)
    val secondaryContainer = pick(android.R.color.system_secondary_container_light, android.R.color.system_secondary_container_dark)
    val onSecondaryContainer = pick(android.R.color.system_on_secondary_container_light, android.R.color.system_on_secondary_container_dark)
    val tertiaryContainer = pick(android.R.color.system_tertiary_container_light, android.R.color.system_tertiary_container_dark)
    val onTertiaryContainer = pick(android.R.color.system_on_tertiary_container_light, android.R.color.system_on_tertiary_container_dark)
    val error = pick(android.R.color.system_error_light, android.R.color.system_error_dark)
}

object NxKit {
    fun dp(c: Context, v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.resources.displayMetrics).toInt()

    /**
     * One sans family in every NX app: sans-serif medium for headings and keys, sans-serif for text. The same font as
     * the system's dialogs, pickers and buttons, NX Gallery and NX Browser. The theme pack's font (config_*FontFamily,
     * e.g. Classic serif) is deliberately not used: it made app text serif next to sans system parts.
     */
    @Suppress("UNUSED_PARAMETER")
    fun headline(c: Context): Typeface = HEADLINE

    @Suppress("UNUSED_PARAMETER")
    fun body(c: Context): Typeface = BODY

    private val HEADLINE: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val BODY: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)

    /**
     * Edge to edge with transparent bars; dark bar icons on light pages. No contrast scrim: Android otherwise lays a
     * 90 % white (or black) band under the NX nav bar, which showed as a white strip below every NX app's page. The
     * app themes turn it off too (enforceNavigationBarContrast), because installing the decor (insetsController
     * below, or setContentView) reads the theme again and would undo a flag set before it.
     */
    fun edgeToEdge(a: Activity, colors: NxColors) {
        a.window.setDecorFitsSystemWindows(false)
        @Suppress("DEPRECATION")
        run { a.window.statusBarColor = Color.TRANSPARENT; a.window.navigationBarColor = Color.TRANSPARENT }
        val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        a.window.insetsController?.setSystemBarsAppearance(if (colors.dark) 0 else light, light)
        a.window.isNavigationBarContrastEnforced = false
        a.window.isStatusBarContrastEnforced = false
    }

    /**
     * Pads [v] by the system bars (plus [extra] px each side) whenever insets change, and at the bottom by the
     * keyboard while it is up. Edge to edge, adjustResize no longer shrinks the window, so without the IME inset
     * the keyboard covered the message box and the lower fields of the edit screens.
     */
    fun padForBars(v: View, extra: Int = 0) {
        v.setOnApplyWindowInsetsListener { view, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            val ime = insets.getInsets(WindowInsets.Type.ime())
            view.setPadding(bars.left + extra, bars.top + extra, bars.right + extra, maxOf(bars.bottom, ime.bottom) + extra)
            insets
        }
    }

    fun rounded(color: Int, radius: Float, stroke: Int = 0, strokeColor: Int = 0) = GradientDrawable().apply {
        setColor(color); cornerRadius = radius
        if (stroke > 0) setStroke(stroke, strokeColor)
    }

    /** A rounded fill with a touch ripple in [ink]. */
    fun pressable(fill: Int, radius: Float, ink: Int): Drawable =
        RippleDrawable(ColorStateList.valueOf(Color.argb(40, Color.red(ink), Color.green(ink), Color.blue(ink))),
            rounded(fill, radius), rounded(Color.WHITE, radius))

    fun text(c: Context, s: CharSequence, sp: Float, color: Int, face: Typeface = body(c)) = TextView(c).apply {
        text = s; textSize = sp; setTextColor(color); typeface = face
    }

    /**
     * Asks once for POST_NOTIFICATIONS, which reminders, new messages and incoming calls need to show. Call it when
     * no other permission dialog is open (two requests at once cancel each other). The person answers on the phone.
     */
    fun askNotificationsOnce(a: Activity, requestCode: Int = 90) {
        if (a.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        val prefs = a.getSharedPreferences("nx_kit", Context.MODE_PRIVATE)
        if (prefs.getBoolean("asked_notifications", false)) return
        prefs.edit().putBoolean("asked_notifications", true).apply()
        a.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), requestCode)
    }
}
