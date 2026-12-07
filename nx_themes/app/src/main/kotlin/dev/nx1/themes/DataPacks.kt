package dev.nx1.themes

import android.app.Activity
import android.app.WallpaperManager
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.util.Log
import android.util.LruCache
import android.widget.Toast
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipInputStream

/**
 * Theme packs as data (.nxtheme, format v1): a zip that adds a theme to the store with no APK or super update.
 *
 *   manifest.json         {"format":"nxtheme","v":1,"id":"sakura","version":1,"name":{"en":"Sakura","my":"…"},
 *                          "author":"…","seed":"#C95A7A","style":"TONAL_SPOT","dark":null,
 *                          "iconPack":"<IconPacks id>|keep","font":"<FontStyles id>|keep","clock":"<LockClocks id>|keep",
 *                          "uiSounds":"<SoundPacks id>|keep","haptics":"<pattern id>|keep",
 *                          "tags":["anime","dark"], "description":{"en":"…","my":"…"}}   ← last two optional (2.15)
 *   banner.webp           store banner, 1080 x 675 (required, white paper rule N6)
 *   wallpaper/home.webp   home wallpaper (required)
 *   wallpaper/lock.webp   lock wallpaper (required)
 *   wallpaper/live.json   effects over home.webp (optional, v1.2): home becomes PackLiveWallpaper (see there)
 *   sounds/ring.ogg, sounds/notify.ogg, sounds/alarm.ogg   (optional; imported into MediaStore, see ImportedSounds)
 *   icons/<kind>.png      NX Home icons (optional, v1.1): square PNGs, one per ICON_KINDS entry; kinds a pack leaves out
 *                         fall back to its iconPack library. NX Home reads them through StateProvider.
 *
 * What a pack cannot carry in v1, and takes from the image's libraries by id instead: system app icons (an FRRO needs
 * the PNG inside an APK, see E1), lock/charging UI sounds and ringtone haptics (read by path by SystemUI and
 * system_server), fonts. A pack holds no code: only these names are read, everything else in the zip is ignored.
 *
 * Packs live in device-protected storage (files/packs/<id>/), so the lock screen and live wallpaper can read them
 * before the first unlock. In the store a pack's theme id is "pack-<id>", so it never clashes with a built-in.
 */
object DataPacks {
    private const val TAG = "NxPacks"
    const val PREFIX = "pack-"
    private val ID = Regex("[a-z0-9_]{2,24}")
    private const val MAX_IMAGE = 8L shl 20
    private const val MAX_SOUND = 4L shl 20
    private const val MAX_TOTAL = 32L shl 20
    private const val MAX_SIDE = 4096
    private const val MAX_ICON = 512L * 1024
    private const val MAX_ICON_SIDE = 1024

    /** NX Home icon kinds (NxIconKind and the overlay kinds in nx_icons.dart). */
    val ICON_KINDS = listOf("phone", "messaging", "camera", "settings", "files", "gallery", "clock", "calendar", "contacts",
        "search", "browser", "calculator", "recorder", "compass", "remote", "themes", "generic", "keyboard", "wallpaper",
        "live_wallpaper", "sim")

    private val FILES = mapOf(
        "manifest.json" to 64L * 1024, "banner.webp" to MAX_IMAGE,
        "wallpaper/home.webp" to MAX_IMAGE, "wallpaper/lock.webp" to MAX_IMAGE, "wallpaper/live.json" to 32L * 1024,
        "sounds/ring.ogg" to MAX_SOUND, "sounds/notify.ogg" to MAX_SOUND, "sounds/alarm.ogg" to MAX_SOUND,
    ) + ICON_KINDS.associate { "icons/$it.png" to MAX_ICON }
    private val SOUNDS = mapOf(SoundPacks.Kind.RINGTONE to "sounds/ring.ogg",
        SoundPacks.Kind.NOTIFICATION to "sounds/notify.ogg", SoundPacks.Kind.ALARM to "sounds/alarm.ogg")

    class PackException(message: String) : Exception(message)

    fun isData(themeId: String) = themeId.startsWith(PREFIX)
    fun rawId(themeId: String) = themeId.removePrefix(PREFIX)

    private fun root(c: Context) = File(c.createDeviceProtectedStorageContext().filesDir, "packs")
    private fun dir(c: Context, themeId: String) = File(root(c), rawId(themeId))
    fun file(c: Context, themeId: String, name: String) = File(dir(c, themeId), name)

    // -- Reading ------------------------------------------------------------------------------------------------------

    private fun manifest(c: Context, themeId: String): JSONObject? =
        runCatching { JSONObject(file(c, themeId, "manifest.json").readText()) }.getOrNull()

    /** Installed packs as store themes. */
    fun all(c: Context): List<NxThemeSpec> =
        (root(c).listFiles()?.filter { it.isDirectory && ID.matches(it.name) } ?: emptyList()).sortedBy { it.name }
            .mapNotNull { d -> manifest(c, PREFIX + d.name)?.let { runCatching { spec(c, it) }.getOrNull() } }

    private fun localName(o: JSONObject): String {
        val n = o.opt("name")
        if (n is JSONObject) {
            val lang = Locale.getDefault().language
            return (n.optString(lang).ifEmpty { n.optString("en") }).ifEmpty { o.optString("id") }
        }
        return o.optString("name").ifEmpty { o.optString("id") }
    }

    /** Both names of a pack (English and Burmese), for search. */
    fun names(c: Context, themeId: String): List<String> {
        val o = manifest(c, themeId) ?: return emptyList()
        val n = o.opt("name")
        return if (n is JSONObject) n.keys().asSequence().map { n.optString(it) }.filter { it.isNotEmpty() }.toList()
            else listOfNotNull(o.optString("name").ifEmpty { null })
    }

    private val TAG_ID = Regex("[a-z0-9_-]{1,24}")

    /** Optional manifest "tags" (v1, 2.15): lower-case ids such as "anime", "myanmar", "cute", "dark"; at most 8. */
    private fun tags(o: JSONObject): List<String> {
        val a = o.optJSONArray("tags") ?: return emptyList()
        return (0 until a.length()).map { a.optString(it).trim().lowercase(Locale.ROOT) }
            .filter { TAG_ID.matches(it) }.distinct().take(8)
    }

    /** What the store shows about a pack file: version, author, size on the phone, its own description. */
    data class Info(val version: Int, val author: String?, val bytes: Long, val description: String?, val iconCount: Int)

    fun info(c: Context, themeId: String): Info? {
        val o = manifest(c, themeId) ?: return null
        val d = o.opt("description")
        val description = when (d) {
            is JSONObject -> d.optString(Locale.getDefault().language).ifEmpty { d.optString("en") }
            is String -> d
            else -> ""
        }.trim().take(400).ifEmpty { null }
        return Info(o.optInt("version", 1), o.optString("author").trim().take(40).ifEmpty { null },
            dir(c, themeId).walkTopDown().filter { it.isFile }.sumOf { it.length() }, description,
            ICON_KINDS.count { iconFile(c, themeId, it).exists() })
    }

    private fun spec(c: Context, o: JSONObject): NxThemeSpec {
        val id = o.getString("id")
        fun pick(key: String, all: List<String>, keep: String) = o.optString(key).takeIf { it in all } ?: keep
        return NxThemeSpec(
            tags = tags(o),
            id = PREFIX + id,
            name = localName(o).take(40),
            seed = NxThemeSpec.parseHex(o.optString("seed")) ?: throw PackException("seed"),
            style = o.optString("style").takeIf { it in NxThemeSpec.STYLES } ?: NxThemeSpec.STYLE_SOFT,
            dark = if (!o.has("dark") || o.isNull("dark")) null else o.optBoolean("dark"),
            wallpaper = NxThemeSpec.WP_PACK,
            iconPack = pick("iconPack", IconPacks.ALL, IconPacks.KEEP),
            font = pick("font", FontStyles.ALL, FontStyles.KEEP),
            sounds = if (SOUNDS.values.any { file(c, PREFIX + id, it).exists() } ||
                o.optString("uiSounds") in SoundPacks.ALL) PREFIX + id else SoundPacks.KEEP,
            clock = pick("clock", LockClocks.ALL, LockClocks.KEEP),
        )
    }

    /** The library pack whose lock, charging and battery sounds the pack uses (or null to keep the current ones). */
    fun uiSounds(c: Context, themeId: String) = manifest(c, themeId)?.optString("uiSounds")?.takeIf { it in SoundPacks.ALL }

    /** The ringtone haptic pattern id (defaults to the UI sound pack's). */
    fun haptics(c: Context, themeId: String) = manifest(c, themeId)?.let { o ->
        o.optString("haptics").takeIf { it.isNotEmpty() && it != "keep" } ?: o.optString("uiSounds").takeIf { it in SoundPacks.ALL }
    }

    /** Whether the pack carries its own NX Home icons. */
    fun hasIcons(c: Context, themeId: String) = isData(themeId) && ICON_KINDS.any { iconFile(c, themeId, it).exists() }

    fun iconFile(c: Context, themeId: String, kind: String) = file(c, themeId, "icons/$kind.png")

    /** Changes whenever the pack is imported again, so NX Home reloads its icons. */
    fun stamp(c: Context, themeId: String) = file(c, themeId, "manifest.json").lastModified()

    /** Four icons for store previews (phone, messages, camera, browser), or null to use the library pack's. */
    fun previewIcons(c: Context, themeId: String): List<android.graphics.drawable.Drawable>? {
        if (!hasIcons(c, themeId)) return null
        // Previews draw icons at 44-84 dp; a 1024 px PNG decoded whole would take 4 MB each.
        val target = (96 * c.resources.displayMetrics.density).toInt()
        return listOf("phone", "messaging", "camera", "browser").map { kind ->
            bitmap(c, themeId, "icons/$kind.png", target)?.let { android.graphics.drawable.BitmapDrawable(c.resources, it) }
                ?: c.getDrawable(R.drawable.nx_icon_phone)!!
        }
    }

    /** Whether the lock wallpaper is dark (measured at import), for the lock clock's colour. */
    fun lockIsDark(c: Context, themeId: String) = manifest(c, themeId)?.optBoolean("_lockDark", false) ?: false

    private val bitmaps = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** The largest power-of-two sample that keeps the decoded width at or above [targetWidth]. */
    fun sampleFor(srcWidth: Int, targetWidth: Int): Int {
        var s = 1
        while (targetWidth > 0 && srcWidth / (s * 2) >= targetWidth) s *= 2
        return s
    }

    /** Decodes a pack image no wider than needed for [targetWidth] (plan A6), cached by file, date and width. */
    private fun bitmap(c: Context, themeId: String, name: String, targetWidth: Int): Bitmap? {
        val f = file(c, themeId, name)
        if (!f.exists()) return null
        val key = "${f.path}@${f.lastModified()}/$targetWidth"
        bitmaps.get(key)?.let { return it }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        val sample = sampleFor(bounds.outWidth, targetWidth)
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?.also { it.density = Bitmap.DENSITY_NONE; bitmaps.put(key, it) }
    }

    /** Banners fill the screen width at most (1080 px art on the 540 px NX1 decodes at half size). */
    fun banner(c: Context, themeId: String) = bitmap(c, themeId, "banner.webp", c.resources.displayMetrics.widthPixels)

    /** Thumbnails and preview panels are a third to a half of the screen wide. */
    fun wallpaperPreview(c: Context, themeId: String, lock: Boolean) =
        bitmap(c, themeId, if (lock) "wallpaper/lock.webp" else "wallpaper/home.webp", c.resources.displayMetrics.widthPixels / 3)

    // -- Applying -----------------------------------------------------------------------------------------------------

    fun liveJson(c: Context, themeId: String): String? =
        file(c, themeId, "wallpaper/live.json").takeIf { it.exists() }?.readText()

    fun hasLive(c: Context, themeId: String) = isData(themeId) && file(c, themeId, "wallpaper/live.json").exists()

    private const val KEY_LIVE = "live_pack"
    private fun prefs(c: Context) = c.createDeviceProtectedStorageContext().getSharedPreferences("nx_data_packs", 0)

    /** The pack PackLiveWallpaper shows. */
    fun livePack(c: Context): String? = prefs(c).getString(KEY_LIVE, null)?.takeIf { hasLive(c, it) }

    /**
     * Lock: the pack's lock image. Home: its live wallpaper when the pack has live.json and NX Themes may set a
     * wallpaper component (system image copy), else its home image.
     */
    fun applyWallpapers(c: Context, themeId: String): ThemeStore.WallpaperResult {
        val wm = WallpaperManager.getInstance(c)
        fun static(name: String, flag: Int) = runCatching {
            val id = file(c, themeId, name).inputStream().use { wm.setStream(it, null, true, flag) }
            id > 0 && wm.getWallpaperId(flag) == id
        }.getOrDefault(false)
        val lock = static("wallpaper/lock.webp", WallpaperManager.FLAG_LOCK)
        val home = if (hasLive(c, themeId) && ThemeStore.canSetLive(c)) {
            prefs(c).edit().putString(KEY_LIVE, themeId).commit()
            val component = android.content.ComponentName(c, PackLiveWallpaper::class.java)
            val already = runCatching { wm.getWallpaperInfo(WallpaperManager.FLAG_SYSTEM)?.component == component }.getOrDefault(false)
            // Already showing (another data pack): the engine picks the new pack up when it is next shown.
            already || ThemeStore.setLive(c, component)
        } else static("wallpaper/home.webp", WallpaperManager.FLAG_SYSTEM)
        return ThemeStore.WallpaperResult(ThemeStore.HOME_AND_LOCK,
            (if (home) WallpaperManager.FLAG_SYSTEM else 0) or (if (lock) WallpaperManager.FLAG_LOCK else 0))
    }

    // -- Import and removal -------------------------------------------------------------------------------------------

    /** Reads a .nxtheme zip, checks it and installs it (replacing an older copy of the same id). Returns the theme. */
    fun import(c: Context, input: InputStream): NxThemeSpec {
        val staging = File(root(c), ".import-" + System.nanoTime())
        staging.mkdirs()
        try {
            var total = 0L
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    val limit = FILES[e.name]
                    if (e.isDirectory || limit == null) continue   // only known names; no paths of our own making
                    val out = File(staging, e.name).apply { parentFile?.mkdirs() }
                    var n = 0L
                    out.outputStream().use { o ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val r = zip.read(buf)
                            if (r < 0) break
                            n += r; total += r
                            if (n > limit || total > MAX_TOTAL) throw PackException("${e.name} is too large")
                            o.write(buf, 0, r)
                        }
                    }
                }
            }
            val o = runCatching { JSONObject(File(staging, "manifest.json").readText()) }.getOrNull()
                ?: throw PackException("no manifest.json")
            if (o.optString("format") != "nxtheme") throw PackException("not an .nxtheme pack")
            if (o.optInt("v") != 1) throw PackException("format v${o.optInt("v")} needs a newer NX Themes")
            val id = o.optString("id")
            if (!ID.matches(id)) throw PackException("bad id \"$id\"")
            listOf("banner.webp", "wallpaper/home.webp", "wallpaper/lock.webp").forEach { name ->
                val f = File(staging, name)
                if (!f.exists()) throw PackException("$name is missing")
                val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(f.path, b)
                if (b.outWidth <= 0 || b.outHeight <= 0) throw PackException("$name is not an image")
                if (b.outWidth > MAX_SIDE || b.outHeight > MAX_SIDE) throw PackException("$name is larger than $MAX_SIDE px")
            }
            ICON_KINDS.forEach { kind ->
                val f = File(staging, "icons/$kind.png")
                if (!f.exists()) return@forEach
                val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(f.path, b)
                if (b.outWidth <= 0 || b.outMimeType != "image/png") throw PackException("icons/$kind.png is not a PNG")
                if (b.outWidth != b.outHeight || b.outWidth > MAX_ICON_SIDE) {
                    throw PackException("icons/$kind.png must be square, at most $MAX_ICON_SIDE px")
                }
            }
            SOUNDS.values.forEach { name ->
                val f = File(staging, name)
                if (f.exists() && f.inputStream().use { s -> ByteArray(4).also { s.read(it) } }.decodeToString() != "OggS") {
                    throw PackException("$name is not an Ogg file")
                }
            }
            File(staging, "wallpaper/live.json").takeIf { it.exists() }?.let { f ->
                runCatching { JSONObject(f.readText()).getJSONArray("effects") }.getOrNull()
                    ?: throw PackException("wallpaper/live.json has no effects list")
            }
            o.put("_lockDark", averageLuminance(File(staging, "wallpaper/lock.webp")) < .5f)
            File(staging, "manifest.json").writeText(o.toString())
            spec(c, o)  // validates the seed and the rest before anything is replaced

            val themeId = PREFIX + id
            val target = dir(c, themeId)
            target.deleteRecursively()
            if (!staging.renameTo(target)) throw PackException("could not store the pack")
            SOUNDS.forEach { (kind, name) ->
                val f = File(target, name)
                if (f.exists()) f.inputStream().use { ImportedSounds.import(c, themeId, kind, localName(o), it) }
                else ImportedSounds.find(c, themeId, kind)?.let { c.contentResolver.delete(it, null, null) }
            }
            bitmaps.evictAll()
            Log.i(TAG, "imported $themeId v${o.optInt("version", 1)}")
            notifyChanged(c)
            return spec(c, JSONObject(File(target, "manifest.json").readText()))
        } finally {
            staging.deleteRecursively()
        }
    }

    /** Deletes a pack, its imported sounds and its files. Settings that pointed at it fall back to the system default. */
    fun remove(c: Context, themeId: String): Boolean {
        if (!isData(themeId)) return false
        ImportedSounds.remove(c, themeId)
        val ok = dir(c, themeId).deleteRecursively()
        bitmaps.evictAll()
        notifyChanged(c)
        return ok
    }

    private fun notifyChanged(c: Context) {
        c.contentResolver.notifyChange(StateProvider.URI, null)
        c.sendBroadcast(Intent(ThemeStore.ACTION_CHANGED).setPackage(c.packageName))
    }

    private fun averageLuminance(f: File): Float {
        val b = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = 16 }) ?: return 1f
        val small = Bitmap.createScaledBitmap(b, 16, 32, true)
        var sum = 0f
        for (y in 0 until small.height) for (x in 0 until small.width) sum += NxThemeSpec.luminance(small.getPixel(x, y))
        return sum / (small.width * small.height)
    }
}

/**
 * Opens a .nxtheme from Files, a share, or the store's "Add a theme pack" picker, installs it and opens its page.
 */
class PackImportActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        val uri = intent.data ?: intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
        if (uri == null) { finish(); return }
        Thread {
            val result = runCatching { contentResolver.openInputStream(uri)!!.use { DataPacks.import(this, it) } }
            runOnUiThread {
                result.onSuccess { spec ->
                    Toast.makeText(this, getString(R.string.pack_imported, spec.name), Toast.LENGTH_SHORT).show()
                    startActivity(Intent(this, PackDetailActivity::class.java).putExtra(PackDetailActivity.EXTRA_ID, spec.id))
                }.onFailure { e ->
                    Log.w("NxPacks", "import failed", e)
                    Toast.makeText(this, getString(R.string.pack_import_failed,
                        (e as? DataPacks.PackException)?.message ?: e.javaClass.simpleName), Toast.LENGTH_LONG).show()
                }
                finish()
            }
        }.start()
    }
}

/**
 * Lab and tooling hook: `adb shell content write --uri content://dev.nx1.themes.packs/import < pack.nxtheme`.
 * Writing needs android.permission.DUMP (adb shell and the system only); the result goes to logcat (tag NxPacks).
 */
class PackImportProvider : ContentProvider() {
    override fun onCreate() = true
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (!mode.contains('w')) throw java.io.FileNotFoundException("write only")
        val (read, write) = ParcelFileDescriptor.createPipe()
        val c = context!!
        Thread {
            ParcelFileDescriptor.AutoCloseInputStream(read).use { input ->
                runCatching { DataPacks.import(c, input) }
                    .onSuccess { Log.i("NxPacks", "lab import ok: ${it.id} \"${it.name}\"") }
                    .onFailure { Log.e("NxPacks", "lab import failed: ${it.message}", it) }
            }
        }.start()
        return write
    }
    override fun query(u: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?) = null
    override fun getType(uri: Uri) = null
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun update(uri: Uri, values: ContentValues?, s: String?, a: Array<String>?) = 0
    override fun delete(uri: Uri, s: String?, a: Array<String>?): Int {
        val id = uri.lastPathSegment ?: return 0
        return if (DataPacks.remove(context!!, DataPacks.PREFIX + id)) 1 else 0
    }
}
