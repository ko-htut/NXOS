package dev.nx1.themes

import android.content.Context
import android.graphics.Typeface

/**
 * NX font styles: framework font overlays (category android.theme.customization.font, built by
 * work/nx-fonts/build_font_overlays.py) that point the system headline/body font families at fonts AOSP already
 * ships. SystemUI's theme engine enables the overlay named in the Monet JSON key "android.theme.customization.font",
 * so a style switches with the same settings write as the colours. No key = the stock font.
 */
object FontStyles {
    const val DEFAULT = "default"
    const val SOFT = "soft"
    const val CLASSIC = "classic"
    const val SCRIPT = "script"
    const val CLEAN = "clean"
    const val KEEP = "keep"
    val ALL = listOf(DEFAULT, SOFT, CLASSIC, SCRIPT, CLEAN)

    const val JSON_KEY = "android.theme.customization.font"

    /** Overlay package per style (null = remove the key, stock font). */
    fun overlay(style: String): String? = if (style == DEFAULT || style !in ALL) null else "dev.nx1.overlay.font.$style"

    fun label(c: Context, style: String) = c.getString(when (style) {
        SOFT -> R.string.font_soft
        CLASSIC -> R.string.font_classic
        SCRIPT -> R.string.font_script
        CLEAN -> R.string.font_clean
        else -> R.string.font_default
    })

    /** The headline family a style uses, for previews inside NX Themes. */
    fun headline(style: String): Typeface = when (style) {
        SOFT -> Typeface.create("casual", Typeface.BOLD)
        CLASSIC -> Typeface.create("serif", Typeface.BOLD)
        SCRIPT -> Typeface.create("cursive", Typeface.BOLD)
        CLEAN -> Typeface.create("source-sans-pro", Typeface.BOLD)
        else -> Typeface.create("sans-serif", Typeface.BOLD)
    }

    fun body(style: String): Typeface = when (style) {
        CLASSIC -> Typeface.create("serif", Typeface.NORMAL)
        CLEAN -> Typeface.create("source-sans-pro", Typeface.NORMAL)
        else -> Typeface.create("sans-serif", Typeface.NORMAL)
    }

    /** Reads the active style back from the Monet JSON. */
    fun current(json: org.json.JSONObject): String {
        val pkg = json.optString(JSON_KEY)
        return ALL.firstOrNull { overlay(it) == pkg } ?: DEFAULT
    }
}
