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
    val font: String = FontStyles.KEEP,     // system font style (FontStyles) or keep the current one
    val sounds: String = SoundPacks.KEEP,   // ringtone, notification, alarm and UI sounds (SoundPacks) or keep
    val clock: String = LockClocks.KEEP,    // lock screen clock style (LockClocks) or keep
) {
    /** Light pastel tone used for cards and the wallpaper sky. */
    val card: Int get() = seed?.let { blend(it, Color.WHITE, .84f) } ?: Color.parseColor("#EEF0EE")

    /** Readable accent: the seed itself, darkened when it is too light to read on white. */
    val ink: Int get() = seed?.let { if (luminance(it) > .72f) blend(it, Color.BLACK, .45f) else it }
        ?: Color.parseColor("#5B6B62")

    fun toJson(): JSONObject = JSONObject().put("v", 1).put("id", id).put("name", name)
        .put("seed", seed?.let { hex(it) } ?: JSONObject.NULL).put("style", style)
        .put("dark", dark ?: JSONObject.NULL).put("wallpaper", wallpaper).put("iconPack", iconPack)
        .put("font", font).put("sounds", sounds).put("clock", clock)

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
        const val WP_EROSENSI = "erosensi"
        const val WP_ROUGE = "rouge"
        const val WP_PANDA = "panda"
        const val WP_NARUTO = "naruto"
        const val WP_MANDALAY = "mandalay"
        const val WP_BAGAN = "bagan"
        const val WP_LUFFY = "luffy"
        const val WP_CYPHER = "cypher"
        const val WP_PACK = "pack"     // a data pack's own wallpaper files (DataPacks); not offered for custom themes
        val WALLPAPERS = listOf(WP_HILLS, WP_MASCOT, WP_MOWMOW, WP_EROSENSI, WP_ROUGE, WP_PANDA, WP_NARUTO,
            WP_MANDALAY, WP_BAGAN, WP_LUFFY, WP_CYPHER, WP_LIVE, WP_KEEP)

        fun fromJson(o: JSONObject, builtIn: Boolean = false) = NxThemeSpec(
            id = o.optString("id").ifEmpty { "custom-" + System.currentTimeMillis() },
            name = o.optString("name").ifEmpty { "NX" }.take(40),
            seed = o.optString("seed").takeIf { it.isNotEmpty() && it != "null" }?.let { parseHex(it) },
            style = o.optString("style").takeIf { it in STYLES } ?: STYLE_SOFT,
            dark = if (o.isNull("dark") || !o.has("dark")) null else o.optBoolean("dark"),
            wallpaper = o.optString("wallpaper").takeIf { it in WALLPAPERS } ?: WP_HILLS,
            builtIn = builtIn,
            iconPack = o.optString("iconPack").takeIf { it in IconPacks.ALL } ?: IconPacks.KEEP,
            font = o.optString("font").takeIf { it in FontStyles.ALL } ?: FontStyles.KEEP,
            sounds = o.optString("sounds").takeIf { it in SoundPacks.ALL } ?: SoundPacks.KEEP,
            clock = o.optString("clock").takeIf { it in LockClocks.ALL } ?: LockClocks.KEEP,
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
    private const val KEY_BAGAN_LOCK_ID = "bagan_lock_wallpaper_id"
    const val MONET_KEY = "theme_customization_overlay_packages"
    const val ACTION_CHANGED = "dev.nx1.themes.CHANGED"
    val HOME_AND_LOCK = WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK

    /** The NX palettes (same seeds as NX OS 1.1/1.2, so the current Monet setting is recognised). */
    fun builtIns(c: Context) = builtInSpecs(c).map {
        it.copy(sounds = if (it.iconPack == IconPacks.KEEP) it.sounds else it.iconPack, clock = LockClocks.forPack(it.id))
    }

    private fun builtInSpecs(c: Context) = listOf(
        NxThemeSpec("nx", c.getString(R.string.theme_nx), Color.parseColor("#216B48"), builtIn = true, iconPack = IconPacks.NX,
            font = FontStyles.DEFAULT),
        // Mow Mow: the peach tabby kitten's caramel, her wallpaper and her icon pack.
        NxThemeSpec("mowmow", c.getString(R.string.theme_mowmow), Color.parseColor("#C9824C"),
            wallpaper = NxThemeSpec.WP_MOWMOW, builtIn = true, iconPack = IconPacks.MOWMOW, font = FontStyles.SOFT),
        NxThemeSpec("naruto", c.getString(R.string.pack_naruto), Color.parseColor("#D9692B"),
            wallpaper = NxThemeSpec.WP_NARUTO, builtIn = true, iconPack = IconPacks.NARUTO, font = FontStyles.CLEAN),
        NxThemeSpec("erosensi", c.getString(R.string.theme_erosensi), Color.parseColor("#66518F"),
            wallpaper = NxThemeSpec.WP_EROSENSI, builtIn = true, iconPack = IconPacks.EROSENSI, font = FontStyles.CLASSIC),
        NxThemeSpec("rouge", c.getString(R.string.theme_rouge), Color.parseColor("#8B315A"),
            wallpaper = NxThemeSpec.WP_ROUGE, builtIn = true, iconPack = IconPacks.ROUGE, font = FontStyles.SCRIPT),
        NxThemeSpec("panda", c.getString(R.string.theme_panda), Color.parseColor("#346D59"),
            wallpaper = NxThemeSpec.WP_PANDA, builtIn = true, iconPack = IconPacks.PANDA, font = FontStyles.CLEAN),
        NxThemeSpec("mandalay", c.getString(R.string.theme_mandalay), Color.parseColor("#8B332B"),
            wallpaper = NxThemeSpec.WP_MANDALAY, builtIn = true, iconPack = IconPacks.MANDALAY),
        NxThemeSpec("bagan", c.getString(R.string.theme_bagan), Color.parseColor("#A64C34"),
            wallpaper = NxThemeSpec.WP_BAGAN, builtIn = true, iconPack = IconPacks.BAGAN),
        // Luffy: straw-hat red, the open sea, a ship's wheel clock and sea-shanty sounds.
        NxThemeSpec("luffy", c.getString(R.string.theme_luffy), Color.parseColor("#C8362C"),
            style = NxThemeSpec.STYLE_VIVID, wallpaper = NxThemeSpec.WP_LUFFY, builtIn = true, iconPack = IconPacks.LUFFY,
            font = FontStyles.SOFT),
        // Nuclear Cypher: a hacker terminal in phosphor green on black glass; always dark.
        NxThemeSpec("cypher", c.getString(R.string.theme_cypher), Color.parseColor("#1FA866"),
            style = NxThemeSpec.STYLE_VIVID, dark = true, wallpaper = NxThemeSpec.WP_CYPHER, builtIn = true,
            iconPack = IconPacks.CYPHER, font = FontStyles.CLEAN),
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

    fun all(c: Context) = builtIns(c) + DataPacks.all(c) + custom(c)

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

    enum class IllustratedPair(val home: Int, val lock: Int) {
        EROSENSI(R.drawable.nx_erosensi_home, R.drawable.nx_erosensi_lock),
        NARUTO(R.drawable.nx_naruto_home, R.drawable.nx_naruto_lock),
        ROUGE(R.drawable.nx_rouge_home, R.drawable.nx_rouge_lock),
        PANDA(R.drawable.nx_panda_home, R.drawable.nx_panda_lock),
        MANDALAY(R.drawable.nx_mandalay_home, R.drawable.nx_mandalay_lock),
        BAGAN(R.drawable.nx_bagan_home, R.drawable.nx_bagan_lock),
        LUFFY(R.drawable.nx_luffy_home, R.drawable.nx_luffy_lock),
        CYPHER(R.drawable.nx_cypher_home, R.drawable.nx_cypher_lock),
    }

    fun illustratedPair(kind: String): IllustratedPair? = when (kind) {
        NxThemeSpec.WP_EROSENSI -> IllustratedPair.EROSENSI
        NxThemeSpec.WP_ROUGE -> IllustratedPair.ROUGE
        NxThemeSpec.WP_PANDA -> IllustratedPair.PANDA
        NxThemeSpec.WP_NARUTO -> IllustratedPair.NARUTO
        NxThemeSpec.WP_MANDALAY -> IllustratedPair.MANDALAY
        NxThemeSpec.WP_BAGAN -> IllustratedPair.BAGAN
        NxThemeSpec.WP_LUFFY -> IllustratedPair.LUFFY
        NxThemeSpec.WP_CYPHER -> IllustratedPair.CYPHER
        else -> null
    }

    data class WallpaperResult(val requested: Int, val applied: Int) {
        val complete: Boolean get() = requested != 0 && requested == applied

        val message: Int get() = when {
            complete -> R.string.wallpaper_done
            applied == WallpaperManager.FLAG_SYSTEM -> R.string.wallpaper_home_only
            applied == WallpaperManager.FLAG_LOCK -> R.string.wallpaper_lock_only
            else -> R.string.wallpaper_failed
        }
    }

    data class ApplyResult(
        val localComplete: Boolean,
        val illustratedWallpaper: WallpaperResult?,
        val icons: IconPacks.ApplyResult?,
        val sounds: SoundPacks.ApplyResult? = null,
        val clock: Boolean? = null,
    ) {
        fun message(c: Context, name: String): String {
            if (!localComplete) {
                if (illustratedWallpaper?.complete == false) {
                    return c.getString(R.string.theme_wallpaper_partial, name, c.getString(illustratedWallpaper.message))
                }
                return c.getString(R.string.theme_partial, name)
            }
            if (icons != null && icons.systemEnabled < icons.systemTargets) {
                return c.getString(R.string.theme_icons_partial, name, icons.systemEnabled, icons.systemTargets)
            }
            return c.getString(R.string.applied, name)
        }
    }

    /** Colours (Monet), style, appearance and wallpaper. Wallpaper work runs on the caller's thread. */
    @Synchronized
    fun apply(c: Context, spec: NxThemeSpec, wallpaper: Boolean = true, icons: Boolean = wallpaper,
              sounds: Boolean = wallpaper, clock: Boolean = wallpaper): ApplyResult {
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
        if (spec.font != FontStyles.KEEP) {
            val overlay = FontStyles.overlay(spec.font)
            if (overlay == null || !overlayInstalled(c, overlay)) json.remove(FontStyles.JSON_KEY)
            else json.put(FontStyles.JSON_KEY, overlay)
        }
        json.put("_applied_timestamp", System.currentTimeMillis())
        val paletteOk = runCatching {
            Settings.Secure.putString(c.contentResolver, MONET_KEY, json.toString())
        }.getOrDefault(false)
        val appearanceOk = spec.dark?.let { setDark(c, it) } ?: true
        val illustrated = if (!wallpaper) null
            else if (spec.wallpaper == NxThemeSpec.WP_PACK) DataPacks.applyWallpapers(c, spec.id)
            else applyIllustratedTheme(c, spec.wallpaper)
        val wallpaperOk = !wallpaper || (illustrated?.complete ?: applyWallpaper(c, spec, spec.wallpaper))
        if (paletteOk) prefs(c).edit().putString(KEY_APPLIED, spec.id).apply()
        val iconResult = if (icons && spec.iconPack != IconPacks.KEEP) IconPacks.apply(c, spec.iconPack) else null
        // A data pack's own PNGs go on NX Home (system icons stay with the library pack above).
        if (icons && DataPacks.hasIcons(c, spec.id)) IconPacks.setHomePack(c, spec.id)
        // An image without the pack's sound files keeps the current sounds.
        val soundResult = if (sounds && SoundPacks.available(c, spec.sounds)) SoundPacks.apply(c, spec.sounds) else null
        val clockResult = if (clock && spec.clock != LockClocks.KEEP) {
            // The pack's own lock art is known; otherwise ask the lock wallpaper itself.
            val darkLock = if (wallpaper && spec.wallpaper == NxThemeSpec.WP_PACK) DataPacks.lockIsDark(c, spec.id)
                else if (wallpaper && spec.wallpaper != NxThemeSpec.WP_KEEP) illustratedPair(spec.wallpaper) != null
                else LockClocks.lockIsDark(c)
            LockClocks.apply(c, spec.clock, spec.seed?.let { LockClocks.tone(it, darkLock) })
        } else null
        c.contentResolver.notifyChange(StateProvider.URI, null)
        c.sendBroadcast(android.content.Intent(ACTION_CHANGED).setPackage(c.packageName))
        return ApplyResult(paletteOk && appearanceOk && wallpaperOk, illustrated, iconResult, soundResult, clockResult)
    }

    /** Which parts of a pack to apply (the store's mix and match). */
    data class Parts(val colours: Boolean = true, val wallpaper: Boolean = true, val icons: Boolean = true,
                     val font: Boolean = true, val sounds: Boolean = true, val clock: Boolean = true)

    /** Applies the chosen parts of a pack, after saving the current look so it can be restored. */
    fun applyParts(c: Context, pack: NxThemeSpec, parts: Parts): ApplyResult {
        val now = current(c)
        val repairingBagan = parts.wallpaper && pack.wallpaper == NxThemeSpec.WP_BAGAN &&
            now.id == pack.id && !isBaganWallpaperApplied(c)
        if (!repairingBagan) snapshot(c)
        var spec = pack
        if (!parts.colours) spec = spec.copy(seed = now.seed, style = now.style, dark = null)
        if (!parts.icons) spec = spec.copy(iconPack = IconPacks.KEEP)
        if (!parts.font) spec = spec.copy(font = FontStyles.KEEP)
        return apply(c, spec, wallpaper = parts.wallpaper, icons = parts.icons, sounds = parts.sounds, clock = parts.clock)
    }

    private const val KEY_PREVIOUS = "previous"

    /** The look before the last store apply: Monet settings (colours, style, font), icon pack, sounds and theme. */
    fun snapshot(c: Context) {
        val o = JSONObject().put("monet", Settings.Secure.getString(c.contentResolver, MONET_KEY) ?: "{}")
            .put("iconPack", IconPacks.current(c)).put("themeId", current(c).id).put("at", System.currentTimeMillis())
            .put("homeIcons", IconPacks.homePack(c) ?: JSONObject.NULL)
            .put("sounds", SoundPacks.snapshot(c))
            .put("clock", LockClocks.current(c) ?: JSONObject.NULL)
        prefs(c).edit().putString(KEY_PREVIOUS, o.toString()).apply()
    }

    fun previous(c: Context): JSONObject? = prefs(c).getString(KEY_PREVIOUS, null)?.let { runCatching { JSONObject(it) }.getOrNull() }

    /** Puts the snapshot back: colours, style and font, the icon pack, and that theme's wallpaper. */
    fun restorePrevious(c: Context): Boolean {
        val prev = previous(c) ?: return false
        val theme = find(c, prev.optString("themeId"))
        snapshot(c)  // so Restore can be undone too
        val ok = runCatching { Settings.Secure.putString(c.contentResolver, MONET_KEY, prev.optString("monet")) }.getOrDefault(false)
        prev.optString("iconPack").takeIf { it in IconPacks.ALL }?.let { IconPacks.apply(c, it) }
        if (prev.has("homeIcons")) IconPacks.setHomePack(c, if (prev.isNull("homeIcons")) null else prev.optString("homeIcons"))
        prev.optJSONObject("sounds")?.let { SoundPacks.restore(c, it) }
        if (prev.has("clock")) LockClocks.restore(c, if (prev.isNull("clock")) null else prev.optString("clock"))
        val wallpaperOk = if (theme != null) {
            val applied = applyWallpaper(c, theme, theme.wallpaper)
            prefs(c).edit().putString(KEY_APPLIED, theme.id).apply()
            applied
        } else true
        c.contentResolver.notifyChange(StateProvider.URI, null)
        c.sendBroadcast(android.content.Intent(ACTION_CHANGED).setPackage(c.packageName))
        return ok && wallpaperOk
    }

    /** Font overlays ship in the system image; on an older image the key would point at nothing. */
    fun overlayInstalled(c: Context, pkg: String) = runCatching {
        c.packageManager.getPackageInfo(pkg, 0); true
    }.getOrDefault(false)

    fun currentFont(c: Context) = FontStyles.current(monet(c))

    fun setFont(c: Context, font: String) = apply(c, current(c).copy(font = font), wallpaper = false)

    fun setStyle(c: Context, style: String) = apply(c, current(c).copy(style = style), wallpaper = false)

    fun setDark(c: Context, on: Boolean) = runCatching {
        c.getSystemService(UiModeManager::class.java)
            .setNightMode(if (on) UiModeManager.MODE_NIGHT_YES else UiModeManager.MODE_NIGHT_NO)
    }.isSuccess

    private fun applyIllustratedTheme(c: Context, kind: String): WallpaperResult? = when (kind) {
        NxThemeSpec.WP_BAGAN -> applyBaganWallpapers(c)
        else -> illustratedPair(kind)?.let { applyStaticWallpapers(c, it, HOME_AND_LOCK) }
    }

    private fun baganHomeComponent(c: Context) = ComponentName(c, BaganLiveWallpaper::class.java)

    fun isBaganHomeLive(c: Context): Boolean = runCatching {
        WallpaperManager.getInstance(c).getWallpaperInfo(WallpaperManager.FLAG_SYSTEM)?.component == baganHomeComponent(c)
    }.getOrDefault(false)

    private fun isBaganLockApplied(c: Context): Boolean {
        val id = prefs(c).getInt(KEY_BAGAN_LOCK_ID, 0)
        return id > 0 && runCatching {
            WallpaperManager.getInstance(c).getWallpaperId(WallpaperManager.FLAG_LOCK) == id
        }.getOrDefault(false)
    }

    fun isBaganWallpaperApplied(c: Context) = isBaganHomeLive(c) && isBaganLockApplied(c)

    /** Put a distinct lock image in place before switching just the Home live component. */
    fun applyBaganWallpapers(c: Context): WallpaperResult {
        if (!isBaganLockApplied(c)) applyStaticWallpapers(c, IllustratedPair.BAGAN, WallpaperManager.FLAG_LOCK)
        val home = isBaganHomeLive(c) || setLive(c, baganHomeComponent(c))
        val lock = isBaganLockApplied(c)
        return WallpaperResult(HOME_AND_LOCK, (if (home) WallpaperManager.FLAG_SYSTEM else 0) or
            (if (lock) WallpaperManager.FLAG_LOCK else 0))
    }

    /** Updates and verifies each requested destination independently. */
    fun applyStaticWallpapers(c: Context, art: IllustratedPair, flags: Int): WallpaperResult {
        val wm = WallpaperManager.getInstance(c)
        val requested = flags and HOME_AND_LOCK
        var applied = 0
        fun set(drawable: Int, target: Int) {
            if (requested and target == 0) return
            val active = runCatching {
                val id = c.resources.openRawResource(drawable).use { wm.setStream(it, null, true, target) }
                val confirmed = id > 0 && wm.getWallpaperId(target) == id
                if (confirmed && art == IllustratedPair.BAGAN && target == WallpaperManager.FLAG_LOCK) {
                    prefs(c).edit().putInt(KEY_BAGAN_LOCK_ID, id).apply()
                }
                confirmed
            }.getOrDefault(false)
            if (active) applied = applied or target
        }
        set(art.home, WallpaperManager.FLAG_SYSTEM)
        set(art.lock, WallpaperManager.FLAG_LOCK)
        return WallpaperResult(requested, applied)
    }

    /** Home and lock follow the theme's existing gallery art or wallpaper service. */
    fun applyWallpaper(c: Context, spec: NxThemeSpec, kind: String): Boolean = runCatching {
        if (kind == NxThemeSpec.WP_PACK) return DataPacks.applyWallpapers(c, spec.id).complete
        applyIllustratedTheme(c, kind)?.let { return it.complete }
        val wm = WallpaperManager.getInstance(c)
        val m = c.resources.displayMetrics
        val w = minOf(m.widthPixels, m.heightPixels)
        val h = maxOf(m.widthPixels, m.heightPixels)
        when (kind) {
            NxThemeSpec.WP_KEEP -> Unit
            NxThemeSpec.WP_LIVE -> {
                if (!canSetLive(c)) return applyWallpaper(c, spec, NxThemeSpec.WP_HILLS)
                if (!setLive(c, ComponentName(c, NxLiveWallpaper::class.java))) return false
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

    /** Android exposes this setter to its platform-signed wallpaper clients. */
    private fun setLive(c: Context, component: ComponentName): Boolean = runCatching {
        if (!canSetLive(c)) return false
        val wm = WallpaperManager.getInstance(c)
        val changed = wm.javaClass.getMethod("setWallpaperComponentWithFlags", ComponentName::class.java, Int::class.javaPrimitiveType)
            .invoke(wm, component, WallpaperManager.FLAG_SYSTEM)
        changed == true && wm.getWallpaperInfo(WallpaperManager.FLAG_SYSTEM)?.component == component
    }.getOrDefault(false)
}
