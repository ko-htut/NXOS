package dev.nx1.themes

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.om.OverlayInfo
import android.content.om.OverlayManager
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Process
import android.os.UserHandle

/**
 * NX icon packs: one RRO per app per pack, all in the overlay category "dev.nx1.iconpack"
 * (work/nx-home-icons/build_icon_overlays.py). Switching a pack enables its overlay for every app with
 * OverlayManager.setEnabledExclusiveInCategory, which turns the other packs' overlays for that app off.
 * Needs CHANGE_OVERLAY_PACKAGES, which the preinstalled, platform-signed NX Themes holds.
 */
object IconPacks {
    const val NX = "nx"
    const val MOWMOW = "mowmow"
    const val NARUTO = "naruto"
    const val EROSENSI = "erosensi"
    const val ROUGE = "rouge"
    const val PANDA = "panda"
    const val MANDALAY = "mandalay"
    const val BAGAN = "bagan"
    const val LUFFY = "luffy"
    const val CYPHER = "cypher"
    const val KEEP = "keep"
    val ALL = listOf(NX, MOWMOW, NARUTO, EROSENSI, ROUGE, PANDA, MANDALAY, BAGAN, LUFFY, CYPHER)

    private val PREFIX = mapOf(
        NX to "dev.nx1.overlay.icons",
        MOWMOW to "dev.nx1.overlay.iconpack.mowmow",
        NARUTO to "dev.nx1.overlay.iconpack.naruto",
        EROSENSI to "dev.nx1.overlay.iconpack.erosensi",
        ROUGE to "dev.nx1.overlay.iconpack.rouge",
        PANDA to "dev.nx1.overlay.iconpack.panda",
        MANDALAY to "dev.nx1.overlay.iconpack.mandalay",
        BAGAN to "dev.nx1.overlay.iconpack.bagan",
        LUFFY to "dev.nx1.overlay.iconpack.luffy",
        CYPHER to "dev.nx1.overlay.iconpack.cypher",
    )

    /** Short names of the pack RROs (same list as TARGETS in build_icon_overlays.py). */
    private val APPS = listOf("calculator", "calendar", "camera", "clock", "compass", "contacts", "dialer", "files",
        "messaging", "miremote", "nxbrowser", "nxgallery", "nxhome", "search", "settings", "soundrecorder", "nxthemes",
        "nxrecents", "keyboard", "wallpapers", "livewallpapers", "simtoolkit", "gallery3d", "webviewshell", "camera2")

    /** How many system apps a library pack themes (its RROs). */
    val systemAppCount: Int get() = APPS.size

    private const val PREFS = "nx_icon_pack"
    private const val KEY = "pack"

    private fun prefs(c: Context) = c.createDeviceProtectedStorageContext().getSharedPreferences(PREFS, 0)

    fun current(c: Context): String = prefs(c).getString(KEY, NX)?.takeIf { it in ALL } ?: NX

    private const val KEY_HOME = "home_pack"

    /** A data pack whose own PNG icons NX Home draws (over the library pack), or null. */
    fun homePack(c: Context): String? = prefs(c).getString(KEY_HOME, null)?.takeIf { DataPacks.hasIcons(c, it) }

    fun setHomePack(c: Context, themeId: String?) {
        prefs(c).edit().apply { if (themeId == null) remove(KEY_HOME) else putString(KEY_HOME, themeId) }.apply()
        c.contentResolver.notifyChange(StateProvider.URI, null)
    }

    fun canSwitch(c: Context) = c.checkSelfPermission("android.permission.CHANGE_OVERLAY_PACKAGES") ==
        android.content.pm.PackageManager.PERMISSION_GRANTED

    data class ApplyResult(val systemEnabled: Int, val systemTargets: Int)

    /** Publishes the launcher selection and reports the system overlays confirmed active for it. */
    @Synchronized
    fun apply(c: Context, pack: String): ApplyResult {
        val prefix = PREFIX[pack] ?: return ApplyResult(0, APPS.size)
        val enabled = if (canSwitch(c)) enableSystemIcons(c, prefix) else 0
        prefs(c).edit().putString(KEY, pack).remove(KEY_HOME).apply()  // a library pack replaces a data pack's icons
        c.contentResolver.notifyChange(StateProvider.URI, null)
        return ApplyResult(enabled, APPS.size)
    }

    private fun enableSystemIcons(c: Context, prefix: String): Int = runCatching {
        val manager = c.getSystemService(OverlayManager::class.java)
        val enable = manager.javaClass.getMethod("setEnabledExclusiveInCategory", String::class.java, UserHandle::class.java)
        val info = manager.javaClass.getMethod("getOverlayInfo", String::class.java, UserHandle::class.java)
        val isEnabled = OverlayInfo::class.java.getMethod("isEnabled")
        val user = Process.myUserHandle()
        APPS.count { app ->
            val packageName = "$prefix.$app"
            runCatching {
                enable.invoke(manager, packageName, user)
                val overlay = info.invoke(manager, packageName, user)
                overlay != null && isEnabled.invoke(overlay) == true
            }.getOrDefault(false)
        }
    }.getOrDefault(0)

    fun label(c: Context, pack: String) = c.getString(when (pack) {
        MOWMOW -> R.string.pack_mowmow
        NARUTO -> R.string.pack_naruto
        EROSENSI -> R.string.theme_erosensi
        ROUGE -> R.string.theme_rouge
        PANDA -> R.string.theme_panda
        MANDALAY -> R.string.theme_mandalay
        BAGAN -> R.string.theme_bagan
        LUFFY -> R.string.theme_luffy
        CYPHER -> R.string.theme_cypher
        else -> R.string.pack_nx
    })

    /** Preview drawables for a pack (dock order: phone, messages, camera, browser). */
    fun previewIcons(pack: String) = when (pack) {
        MOWMOW -> listOf(R.drawable.nx_icon_mow_phone, R.drawable.nx_icon_mow_messaging,
            R.drawable.nx_icon_mow_camera, R.drawable.nx_icon_mow_browser)
        NARUTO -> listOf(R.drawable.nx_icon_naruto_phone_fg, R.drawable.nx_icon_naruto_messaging_fg,
            R.drawable.nx_icon_naruto_camera_fg, R.drawable.nx_icon_naruto_browser_fg)
        EROSENSI -> listOf(R.drawable.nx_icon_erosensi_phone_fg, R.drawable.nx_icon_erosensi_messaging_fg,
            R.drawable.nx_icon_erosensi_camera_fg, R.drawable.nx_icon_erosensi_browser_fg)
        ROUGE -> listOf(R.drawable.nx_icon_rouge_phone_fg, R.drawable.nx_icon_rouge_messaging_fg,
            R.drawable.nx_icon_rouge_camera_fg, R.drawable.nx_icon_rouge_browser_fg)
        PANDA -> listOf(R.drawable.nx_icon_panda_phone_fg, R.drawable.nx_icon_panda_messaging_fg,
            R.drawable.nx_icon_panda_camera_fg, R.drawable.nx_icon_panda_browser_fg)
        MANDALAY -> listOf(R.drawable.nx_icon_mandalay_phone_fg, R.drawable.nx_icon_mandalay_messaging_fg,
            R.drawable.nx_icon_mandalay_camera_fg, R.drawable.nx_icon_mandalay_browser_fg)
        BAGAN -> listOf(R.drawable.nx_icon_bagan_phone_fg, R.drawable.nx_icon_bagan_messaging_fg,
            R.drawable.nx_icon_bagan_camera_fg, R.drawable.nx_icon_bagan_browser_fg)
        LUFFY -> listOf(R.drawable.nx_icon_luffy_phone_fg, R.drawable.nx_icon_luffy_messaging_fg,
            R.drawable.nx_icon_luffy_camera_fg, R.drawable.nx_icon_luffy_browser_fg)
        CYPHER -> listOf(R.drawable.nx_icon_cypher_phone_fg, R.drawable.nx_icon_cypher_messaging_fg,
            R.drawable.nx_icon_cypher_camera_fg, R.drawable.nx_icon_cypher_browser_fg)
        else -> listOf(R.drawable.nx_icon_phone, R.drawable.nx_icon_messaging,
            R.drawable.nx_icon_camera, R.drawable.nx_icon_browser)
    }
}

/**
 * content://dev.nx1.themes.state — the active icon pack and theme, read by NX Home so the launcher draws the same
 * pack the rest of the system shows. Read-only; it notifies observers when the pack or theme changes.
 */
class StateProvider : ContentProvider() {
    companion object {
        val URI: Uri = Uri.parse("content://dev.nx1.themes.state")
    }

    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor {
        val c = context!!
        val home = IconPacks.homePack(c)
        return MatrixCursor(arrayOf("iconPack", "themeId", "homeIcons", "homeIconsStamp")).apply {
            addRow(arrayOf(IconPacks.current(c), ThemeStore.current(c).id, home, home?.let { DataPacks.stamp(c, it) } ?: 0L))
        }
    }

    /** content://dev.nx1.themes.state/icon/<kind>: the applied data pack's NX Home icon (read only). */
    override fun openFile(uri: Uri, mode: String): android.os.ParcelFileDescriptor {
        val c = context!!
        val segments = uri.pathSegments
        val kind = segments.getOrNull(1)
        if (mode != "r" || segments.size != 2 || segments[0] != "icon" || kind !in DataPacks.ICON_KINDS) {
            throw java.io.FileNotFoundException(uri.toString())
        }
        val pack = IconPacks.homePack(c) ?: throw java.io.FileNotFoundException("no pack icons")
        val f = DataPacks.iconFile(c, pack, kind!!)
        if (!f.exists()) throw java.io.FileNotFoundException(uri.toString())
        return android.os.ParcelFileDescriptor.open(f, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri) = "vnd.android.cursor.item/vnd.dev.nx1.themes.state"
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0
}
