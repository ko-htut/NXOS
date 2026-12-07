package dev.nx1.themes

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.graphics.Color
import android.provider.Settings
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lock screen clock per pack.
 *
 * SystemUI's ClockRegistry reads Settings.Secure "lock_screen_custom_clock_face" (ClockSettings JSON:
 * clockId, seedColor, axes [{key, value}], metadata) and switches the clock at once. This build ships the
 * DIGITAL_CLOCK_FLEX clock, drawn in Google Sans Flex, so each pack gets its own weight, width, roundness and slant,
 * coloured from the pack's seed. Axis ranges (GSFAxes): wght 1-1000, wdth 25-151, ROND 0-100, slnt -10-0.
 */
object LockClocks {
    const val KEEP = "keep"
    const val ROUND = "round"
    const val CHUBBY = "chubby"
    const val DASH = "dash"
    const val LIGHT = "light"
    const val ELEGANT = "elegant"
    const val ROYAL = "royal"
    const val CALM = "calm"
    const val TECH = "tech"
    val ALL = listOf(ROUND, CHUBBY, DASH, LIGHT, ELEGANT, ROYAL, CALM, TECH)

    private const val KEY = "lock_screen_custom_clock_face"
    private const val FLEX = "DIGITAL_CLOCK_FLEX"

    /** wght, wdth, ROND, slnt */
    private fun axes(style: String) = when (style) {
        CHUBBY -> floatArrayOf(700f, 120f, 100f, 0f)
        DASH -> floatArrayOf(800f, 100f, 0f, -10f)
        LIGHT -> floatArrayOf(300f, 116f, 100f, 0f)
        ELEGANT -> floatArrayOf(700f, 55f, 0f, 0f)
        ROYAL -> floatArrayOf(600f, 100f, 0f, 0f)
        CALM -> floatArrayOf(400f, 108f, 50f, 0f)
        TECH -> floatArrayOf(650f, 151f, 0f, 0f)
        else -> floatArrayOf(500f, 110f, 100f, 0f)
    }

    fun label(c: Context, style: String) = c.getString(when (style) {
        ROUND -> R.string.clock_round
        CHUBBY -> R.string.clock_chubby
        DASH -> R.string.clock_dash
        LIGHT -> R.string.clock_light
        ELEGANT -> R.string.clock_elegant
        ROYAL -> R.string.clock_royal
        CALM -> R.string.clock_calm
        TECH -> R.string.clock_tech
        else -> R.string.sound_keep
    })

    /** The clock a built-in pack uses (packs the user makes keep the current clock unless they pick one). */
    fun forPack(id: String) = when (id) {
        "mowmow", "panda", "luffy" -> CHUBBY
        "naruto" -> DASH
        "erosensi" -> LIGHT
        "rouge" -> ELEGANT
        "mandalay" -> ROYAL
        "bagan" -> CALM
        "cypher" -> TECH
        "wallpaper" -> KEEP
        else -> ROUND
    }

    fun json(style: String, seed: Int?): String {
        val (wght, wdth, rond, slnt) = axes(style).toList()
        return JSONObject().put("clockId", FLEX)
            .put("seedColor", seed ?: JSONObject.NULL)
            .put("axes", JSONArray().apply {
                listOf("wght" to wght, "wdth" to wdth, "ROND" to rond, "slnt" to slnt).forEach { (k, v) ->
                    put(JSONObject().put("key", k).put("value", v.toDouble()))
                }
            })
            .put("metadata", JSONObject()).toString()
    }

    /**
     * The clock colour from the pack seed, readable on the lock wallpaper: lightened on a dark wallpaper (the
     * illustrated packs' lock art is dark around the clock), darkened when the seed is too light for a light one.
     */
    fun tone(seed: Int, darkLock: Boolean): Int = when {
        darkLock -> NxThemeSpec.blend(seed, Color.WHITE, .5f)
        luminance(seed) > .6f -> NxThemeSpec.blend(seed, Color.BLACK, .35f)
        else -> seed
    }

    /** Whether the current lock wallpaper is dark (no dark-text hint), for packs applied without their wallpaper. */
    fun lockIsDark(c: Context): Boolean = runCatching {
        val wm = WallpaperManager.getInstance(c)
        val colors = wm.getWallpaperColors(WallpaperManager.FLAG_LOCK) ?: wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
        colors == null || colors.colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT == 0
    }.getOrDefault(true)

    private fun luminance(c: Int) = (0.2126f * Color.red(c) + 0.7152f * Color.green(c) + 0.0722f * Color.blue(c)) / 255f

    /** Sets the pack's clock. Returns false when the setting could not be written. */
    fun apply(c: Context, style: String, seed: Int?): Boolean {
        if (style == KEEP) return true
        return runCatching { Settings.Secure.putString(c.contentResolver, KEY, json(style, seed)) }.getOrDefault(false)
    }

    /** The raw setting, for "Restore previous look" (null means the system default clock). */
    fun current(c: Context): String? = Settings.Secure.getString(c.contentResolver, KEY)

    fun restore(c: Context, value: String?) {
        runCatching { Settings.Secure.putString(c.contentResolver, KEY, value) }
    }

    /** The style the current setting uses, matched by its axes (KEEP when it is not one of ours). */
    fun currentStyle(c: Context): String {
        val o = current(c)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return KEEP
        if (o.optString("clockId") != FLEX) return KEEP
        val a = o.optJSONArray("axes") ?: return KEEP
        val values = (0 until a.length()).associate { a.getJSONObject(it).let { j -> j.optString("key") to j.optDouble("value").toFloat() } }
        return ALL.firstOrNull { s ->
            val (w, d, r, l) = axes(s).toList()
            values["wght"] == w && values["wdth"] == d && values["ROND"] == r && (values["slnt"] ?: 0f) == l
        } ?: KEEP
    }
}
