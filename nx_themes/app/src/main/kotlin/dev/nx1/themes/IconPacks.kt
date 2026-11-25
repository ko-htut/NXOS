package dev.nx1.themes

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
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
    const val KEEP = "keep"
    val ALL = listOf(NX, MOWMOW)

    private val PREFIX = mapOf(NX to "dev.nx1.overlay.icons", MOWMOW to "dev.nx1.overlay.iconpack.mowmow")

    /** Short names of the pack RROs (same list as TARGETS in build_icon_overlays.py). */
    private val APPS = listOf("calculator", "calendar", "camera", "clock", "compass", "contacts", "dialer", "files",
        "messaging", "miremote", "nxbrowser", "nxgallery", "nxhome", "search", "settings", "soundrecorder", "nxthemes",
        "nxrecents", "keyboard", "wallpapers", "livewallpapers", "simtoolkit", "gallery3d", "webviewshell", "camera2")

    private const val PREFS = "nx_icon_pack"
    private const val KEY = "pack"

    private fun prefs(c: Context) = c.createDeviceProtectedStorageContext().getSharedPreferences(PREFS, 0)

    fun current(c: Context): String = prefs(c).getString(KEY, NX) ?: NX

    fun canSwitch(c: Context) = c.checkSelfPermission("android.permission.CHANGE_OVERLAY_PACKAGES") ==
        android.content.pm.PackageManager.PERMISSION_GRANTED

    /** Returns how many apps switched; 0 without the permission (data install). */
    fun apply(c: Context, pack: String): Int {
        if (pack == KEEP || pack !in ALL) return 0
        prefs(c).edit().putString(KEY, pack).apply()
        var switched = 0
        if (canSwitch(c)) {
            val om = c.getSystemService(OverlayManager::class.java)
            val method = om.javaClass.getMethod("setEnabledExclusiveInCategory", String::class.java, UserHandle::class.java)
            val user = Process.myUserHandle()
            for (app in APPS) {
                runCatching { method.invoke(om, "${PREFIX.getValue(pack)}.$app", user); switched++ }
            }
        }
        c.contentResolver.notifyChange(StateProvider.URI, null)
        return switched
    }

    fun label(c: Context, pack: String) = c.getString(if (pack == MOWMOW) R.string.pack_mowmow else R.string.pack_nx)

    /** Preview drawables for a pack (dock order: phone, messages, camera, browser). */
    fun previewIcons(pack: String) = if (pack == MOWMOW)
        listOf(R.drawable.nx_icon_mow_phone, R.drawable.nx_icon_mow_messaging, R.drawable.nx_icon_mow_camera, R.drawable.nx_icon_mow_browser)
    else listOf(R.drawable.nx_icon_phone, R.drawable.nx_icon_messaging, R.drawable.nx_icon_camera, R.drawable.nx_icon_browser)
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
        return MatrixCursor(arrayOf("iconPack", "themeId")).apply {
            addRow(arrayOf(IconPacks.current(c), ThemeStore.current(c).id))
        }
    }

    override fun getType(uri: Uri) = "vnd.android.cursor.item/vnd.dev.nx1.themes.state"
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0
}
