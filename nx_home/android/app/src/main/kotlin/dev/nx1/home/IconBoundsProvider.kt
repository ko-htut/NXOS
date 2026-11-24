package dev.nx1.home

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle

/**
 * Serves the on-screen bounds of the Home icons that NX Home last reported (physical pixels), so NX Quickstep
 * can shrink a closing app into its icon. Only NX Quickstep may ask.
 *
 *   call(authority "dev.nx1.home.iconbounds", method "bounds", arg = packageName) → Bundle { "rect": IntArray(4) }
 */
class IconBoundsProvider : ContentProvider() {
    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (callingPackage != QUICKSTEP) return null
        if (method != "bounds" || arg == null) return null
        val rect = IconBounds.get(arg) ?: return Bundle.EMPTY
        return Bundle().apply { putIntArray("rect", rect) }
    }

    /**
     * content://dev.nx1.home.iconbounds/home → NX Home's last screenshot (WebP), taken when Home went to the
     * background. NX Quickstep draws it behind the shrinking app during a swipe, because WindowManager keeps no
     * task snapshot for the Home task.
     */
    override fun openFile(uri: Uri, mode: String): android.os.ParcelFileDescriptor? {
        if (callingPackage != QUICKSTEP || uri.path != "/home") return null
        val file = HomeSnapshot.file(context ?: return null)
        if (!file.exists()) return null
        return android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0

    private companion object {
        const val QUICKSTEP = "dev.nx1.quickstep"
    }
}

/** Latest icon bounds from Flutter (reportIconBounds). */
object IconBounds {
    @Volatile private var bounds: Map<String, IntArray> = emptyMap()

    fun set(raw: Map<*, *>?) {
        bounds = raw.orEmpty().mapNotNull { (key, value) ->
            val list = (value as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }
            if (key is String && list != null && list.size == 4) key to list.toIntArray() else null
        }.toMap()
    }

    fun get(packageName: String): IntArray? = bounds[packageName]
}

/** Captures NX Home's window (PixelCopy) into a small WebP for NX Quickstep's swipe backdrop. */
object HomeSnapshot {
    fun file(context: android.content.Context) = java.io.File(context.cacheDir, "home_snapshot.webp")

    fun capture(activity: android.app.Activity, worker: java.util.concurrent.Executor) {
        val window = activity.window ?: return
        val view = window.decorView
        if (view.width == 0 || view.height == 0 || !view.isAttachedToWindow) return
        val bitmap = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        runCatching {
            android.view.PixelCopy.request(window, bitmap, { result ->
                if (result != android.view.PixelCopy.SUCCESS) return@request
                // A theme change recreates Home: onDestroy shuts the worker down before this callback arrives.
                // Skip the snapshot then instead of crashing on a rejected task.
                runCatching {
                    worker.execute {
                        runCatching {
                            val tmp = java.io.File(activity.cacheDir, "home_snapshot.tmp")
                            tmp.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.WEBP_LOSSY, 85, it) }
                            tmp.renameTo(file(activity))
                        }
                    }
                }
            }, android.os.Handler(android.os.Looper.getMainLooper()))
        }
    }
}
