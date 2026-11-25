package dev.nx1.themes

import android.app.UiModeManager
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Color
import android.provider.Settings
import org.json.JSONArray
import org.json.JSONObject

/**
 * One NX theme: a Monet seed colour, a palette style, an appearance and a wallpaper choice.
 * The 7 NX palettes are built in; people can make their own, edit, duplicate, delete, and share them as a code.
 */
data class NxThemeSpec(
    val id: String,
    val name: String,
    val seed: Int?,              // null = colours from the wallpaper (Monet "home_wallpaper")
    val style: String = STYLE_SOFT,
    val dark: Boolean? = null,   // null = leave the appearance as it is
    val wallpaper: String = WP_HILLS,
    val builtIn: Boolean = false,
    val iconPack: String = IconPacks.KEEP,  // icon pack to switch to with this theme (or keep the current one)
) {
    /** Light pastel tone used for cards and the wallpaper sky. */
    val card: Int get() = seed?.let { blend(it, Color.WHITE, .84f) } ?: Color.parseColor("#EEF0EE")

    /** Readable accent: the seed itself, darkened when it is too light to read on white. */
    val ink: Int get() = seed?.let { if (luminance(it) > .72f) blend(it, Color.BLACK, .45f) else it }
        ?: Color.parseColor("#5B6B62")

    fun toJson(): JSONObject = JSONObject().put("v", 1).put("id", id).put("name", name)
        .put("seed", seed?.let { hex(it) } ?: JSONObject.NULL).put("style", style)
        .put("dark", dark ?: JSONObject.NULL).put("wallpaper", wallpaper).put("iconPack", iconPack)

    companion object {
        const val STYLE_SOFT = "TONAL_SPOT"
        const val STYLE_VIVID = "VIBRANT"
        const val STYLE_PLAYFUL = "EXPRESSIVE"
        const val STYLE_CALM = "SPRITZ"
        val STYLES = listOf(STYLE_SOFT, STYLE_VIVID, STYLE_PLAYFUL, STYLE_CALM)

        const val WP_HILLS = "hills"
        const val WP_MASCOT = "mascot"
        const val WP_LIVE = "live"
        const val WP_KEEP = "keep"
        const val WP_MOWMOW = "mowmow"
        val WALLPAPERS = listOf(WP_HILLS, WP_MASCOT, WP_MOWMOW, WP_LIVE, WP_KEEP)

        fun fromJson(o: JSONObject, builtIn: Boolean = false) = NxThemeSpec(
            id = o.optString("id").ifEmpty { "custom-" + System.currentTimeMillis() },
            name = o.optString("name").ifEmpty { "NX" }.take(40),
            seed = o.optString("seed").takeIf { it.isNotEmpty() && it != "null" }?.let { parseHex(it) },
            style = o.optString("style").takeIf { it in STYLES } ?: STYLE_SOFT,
            dark = if (o.isNull("dark") || !o.has("dark")) null else o.optBoolean("dark"),
            wallpaper = o.optString("wallpaper").takeIf { it in WALLPAPERS } ?: WP_HILLS,
            builtIn = builtIn,
            iconPack = o.optString("iconPack").takeIf { it in IconPacks.ALL } ?: IconPacks.KEEP,
        )

        fun hex(c: Int) = String.format("#%06X", c and 0xFFFFFF)
        fun parseHex(s: String): Int? = runCatching {
            val t = s.trim().removePrefix("#")
            Color.parseColor("#" + if (t.length == 8) t.substring(2) else t)
        }.getOrNull()

        fun blend(a: Int, b: Int, t: Float) = Color.rgb(
            (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
            (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
            (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt(),
        )

        fun luminance(c: Int) = (0.2126f * Color.red(c) + 0.7152f * Color.green(c) + 0.0722f * Color.blue(c)) / 255f
    }
}

object ThemeStore {
    private const val PREFS = "nx_themes"
    private const val KEY_CUSTOM = "custom"
    private const val KEY_APPLIED = "applied"
    const val MONET_KEY = "theme_customization_overlay_packages"
    const val ACTION_CHANGED = "dev.nx1.themes.CHANGED"

    /** The NX palettes (same seeds as NX OS 1.1/1.2, so the current Monet setting is recognised). */
    fun builtIns(c: Context) = listOf(
        NxThemeSpec("nx", c.getString(R.string.theme_nx), Color.parseColor("#216B48"), builtIn = true, iconPack = IconPacks.NX),
        // Mow Mow: the peach tabby kitten's caramel, her wallpaper and her icon pack.
        NxThemeSpec("mowmow", c.getString(R.string.theme_mowmow), Color.parseColor("#C9824C"),
            wallpaper = NxThemeSpec.WP_MOWMOW, builtIn = true, iconPack = IconPacks.MOWMOW),
        NxThemeSpec("mint", c.getString(R.string.theme_mint), Color.parseColor("#2F9E7A"), builtIn = true, iconPack = IconPacks.NX),
        NxThemeSpec("lavender", c.getString(R.string.theme_lavender), Color.parseColor("#6E5BB8"), builtIn = true, iconPack = IconPacks.NX),
        NxThemeSpec("peach", c.getString(R.string.theme_peach), Color.parseColor("#D9774A"), builtIn = true, iconPack = IconPacks.NX),
        NxThemeSpec("pink", c.getString(R.string.theme_pink), Color.parseColor("#C9587F"), builtIn = true, iconPack = IconPacks.NX),
        NxThemeSpec("sky", c.getString(R.string.theme_sky), Color.parseColor("#3E84C0"), builtIn = true, iconPack = IconPacks.NX),
        NxThemeSpec("butter", c.getString(R.string.theme_butter), Color.parseColor("#B88A12"), builtIn = true, iconPack = IconPacks.NX),
        NxThemeSpec("wallpaper", c.getString(R.string.theme_wallpaper), null, wallpaper = NxThemeSpec.WP_KEEP,
            builtIn = true),
    )

    /** Device-protected, so the live wallpaper can read the theme before the first unlock. */
    private fun prefs(c: Context) = c.createDeviceProtectedStorageContext().getSharedPreferences(PREFS, 0)

    fun custom(c: Context): List<NxThemeSpec> = runCatching {
        val a = JSONArray(prefs(c).getString(KEY_CUSTOM, "[]"))
        (0 until a.length()).map { NxThemeSpec.fromJson(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    fun all(c: Context) = builtIns(c) + custom(c)

    fun find(c: Context, id: String) = all(c).firstOrNull { it.id == id }

    fun save(c: Context, spec: NxThemeSpec) {
        val list = custom(c).filter { it.id != spec.id } + spec.copy(builtIn = false)
        prefs(c).edit().putString(KEY_CUSTOM, JSONArray(list.map { it.toJson() }).toString()).apply()
    }

    fun delete(c: Context, id: String) {
        val list = custom(c).filter { it.id != id }
        prefs(c).edit().putString(KEY_CUSTOM, JSONArray(list.map { it.toJson() }).toString()).apply()
    }

    /** The applied theme: the one NX Themes last applied if Monet still matches it, else matched by seed. */
    fun current(c: Context): NxThemeSpec {
        val monet = monet(c)
        val source = monet.optString("android.theme.customization.color_source")
        val seed = monet.optString("android.theme.customization.system_palette").let { NxThemeSpec.parseHex(it) }
        val style = monet.optString("android.theme.customization.theme_style").ifEmpty { NxThemeSpec.STYLE_SOFT }
        val applied = prefs(c).getString(KEY_APPLIED, null)?.let { find(c, it) }
        if (source != "preset") {
            return (applied?.takeIf { it.seed == null } ?: builtIns(c).last()).copy(style = style)
        }
        if (applied != null && applied.seed == seed) return applied.copy(style = style)
        return (all(c).firstOrNull { it.seed == seed } ?: NxThemeSpec("custom-monet", c.getString(R.string.theme_custom),
            seed)).copy(style = style)
    }

    private fun monet(c: Context) = runCatching {
        JSONObject(Settings.Secure.getString(c.contentResolver, MONET_KEY) ?: "{}")
    }.getOrDefault(JSONObject())

    fun isDark(c: Context) = c.getSystemService(UiModeManager::class.java).nightMode == UiModeManager.MODE_NIGHT_YES

    /** Colours (Monet), style, appearance and wallpaper. Wallpaper work runs on the caller's thread. */
    fun apply(c: Context, spec: NxThemeSpec, wallpaper: Boolean = true): Boolean {
        val json = monet(c)
        listOf("android.theme.customization.color_source", "android.theme.customization.system_palette",
            "android.theme.customization.accent_color", "android.theme.customization.color_index").forEach { json.remove(it) }
        if (spec.seed != null) {
            val seed = "FF" + NxThemeSpec.hex(spec.seed).removePrefix("#")
            json.put("android.theme.customization.color_source", "preset")
            json.put("android.theme.customization.system_palette", seed)
            json.put("android.theme.customization.accent_color", seed)
        } else {
            json.put("android.theme.customization.color_source", "home_wallpaper")
        }
        json.put("android.theme.customization.theme_style", spec.style)
        json.put("_applied_timestamp", System.currentTimeMillis())
        val ok = runCatching { Settings.Secure.putString(c.contentResolver, MONET_KEY, json.toString()) }.isSuccess
        spec.dark?.let { setDark(c, it) }
        prefs(c).edit().putString(KEY_APPLIED, spec.id).apply()
        if (wallpaper) applyWallpaper(c, spec, spec.wallpaper)
        if (wallpaper) IconPacks.apply(c, spec.iconPack)
        c.contentResolver.notifyChange(StateProvider.URI, null)
        c.sendBroadcast(android.content.Intent(ACTION_CHANGED).setPackage(c.packageName))
        return ok
    }

    fun setStyle(c: Context, style: String) = apply(c, current(c).copy(style = style), wallpaper = false)

    fun setDark(c: Context, on: Boolean) = runCatching {
        c.getSystemService(UiModeManager::class.java)
            .setNightMode(if (on) UiModeManager.MODE_NIGHT_YES else UiModeManager.MODE_NIGHT_NO)
    }.isSuccess

    /** Home and lock follow the theme: hills or mascot art for both, or the NX live wallpaper. */
    fun applyWallpaper(c: Context, spec: NxThemeSpec, kind: String): Boolean = runCatching {
        val wm = WallpaperManager.getInstance(c)
        val m = c.resources.displayMetrics
        val w = minOf(m.widthPixels, m.heightPixels)
        val h = maxOf(m.widthPixels, m.heightPixels)
        when (kind) {
            NxThemeSpec.WP_KEEP -> Unit
            NxThemeSpec.WP_LIVE -> {
                if (!canSetLive(c)) return applyWallpaper(c, spec, NxThemeSpec.WP_HILLS)
                setLive(c)
                wm.setBitmap(WallpaperArt.render(c, spec, w, h, WallpaperArt.Kind.LOCK_HILLS), null, true,
                    WallpaperManager.FLAG_LOCK)
            }
            else -> {
                val (home, lock) = when (kind) {
                    NxThemeSpec.WP_MASCOT -> WallpaperArt.Kind.HOME_MASCOT to WallpaperArt.Kind.LOCK_MASCOT
                    NxThemeSpec.WP_MOWMOW -> WallpaperArt.Kind.HOME_MOW to WallpaperArt.Kind.LOCK_MOW
                    else -> WallpaperArt.Kind.HOME_HILLS to WallpaperArt.Kind.LOCK_HILLS
                }
                wm.setBitmap(WallpaperArt.render(c, spec, w, h, home), null, true, WallpaperManager.FLAG_SYSTEM)
                wm.setBitmap(WallpaperArt.render(c, spec, w, h, lock), null, true, WallpaperManager.FLAG_LOCK)
            }
        }
        true
    }.getOrDefault(false)

    /** Needs SET_WALLPAPER_COMPONENT, which only the preinstalled (system image) NX Themes holds. */
    fun canSetLive(c: Context) =
        c.checkSelfPermission("android.permission.SET_WALLPAPER_COMPONENT") == android.content.pm.PackageManager.PERMISSION_GRANTED

    /** Without the permission: the system's live-wallpaper preview, where the person taps Set. */
    fun liveIntent(c: Context) = android.content.Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
        .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(c, NxLiveWallpaper::class.java))

    /** WallpaperManager.setWallpaperComponent is a system API; NX Themes is platform-signed. */
    fun setLive(c: Context) {
        val wm = WallpaperManager.getInstance(c)
        val component = ComponentName(c, NxLiveWallpaper::class.java)
        wm.javaClass.getMethod("setWallpaperComponentWithFlags", ComponentName::class.java, Int::class.javaPrimitiveType)
            .invoke(wm, component, WallpaperManager.FLAG_SYSTEM)
    }
}
