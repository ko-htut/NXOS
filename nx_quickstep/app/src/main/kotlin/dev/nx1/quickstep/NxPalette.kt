package dev.nx1.quickstep

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color

/**
 * NX page colours: the Monet surfaces Settings uses (surface container page, surface bright cards, primary accent),
 * so the NX1 hub and its pages look like part of Settings and follow the theme pack's colour in both themes
 * (dark since NX Settings S9, light since S11; before S11 light was the fixed NX greens).
 */
class NxPalette(c: Context) {
    val dark = (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    private val sys = { id: Int -> c.getColor(id) }

    val ink = sys(if (dark) android.R.color.system_on_surface_dark else android.R.color.system_on_surface_light)
    val muted = sys(if (dark) android.R.color.system_on_surface_variant_dark else android.R.color.system_on_surface_variant_light)
    val mint = sys(if (dark) android.R.color.system_primary_dark else android.R.color.system_primary_light)
    val paper = sys(if (dark) android.R.color.system_surface_container_dark else android.R.color.system_surface_container_light)
    /** Card fill. */
    val surface = sys(if (dark) android.R.color.system_surface_bright_dark else android.R.color.system_surface_bright_light)
    /** Hairlines and idle switch tracks. */
    val line = sys(if (dark) android.R.color.system_outline_variant_dark else android.R.color.system_outline_variant_light)
    /** Hero gradient (top, bottom). */
    val heroTop = sys(if (dark) android.R.color.system_surface_container_high_dark else android.R.color.system_surface_container_high_light)
    val mintPaper = sys(if (dark) android.R.color.system_secondary_container_dark else android.R.color.system_secondary_container_light)
    val mintSoft = sys(if (dark) android.R.color.system_primary_container_dark else android.R.color.system_primary_container_light)

    /** The pack's three Monet palettes at tone 90 (primary, secondary, tertiary), for pastel tiles (S11). */
    val accent1Tile = sys(android.R.color.system_accent1_100)
    val accent2Tile = sys(android.R.color.system_accent2_100)
    val accent3Tile = sys(android.R.color.system_accent3_100)

    /** A pastel tile colour, toned down onto the card colour in the dark theme. */
    fun tile(pastel: Int) = if (dark) blend(pastel, surface, .82f) else pastel

    /** Text on a [fill]: dark on light fills (the dark theme's pale primary), white on dark ones. */
    fun onFill(fill: Int) = if (Color.luminance(fill) > .45f) Color.parseColor("#18251E") else Color.WHITE

    private fun blend(a: Int, b: Int, t: Float) = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt(),
    )
}
