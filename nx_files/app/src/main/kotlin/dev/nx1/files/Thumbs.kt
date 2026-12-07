package dev.nx1.files

import android.graphics.Bitmap
import android.media.ThumbnailUtils
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.util.Size
import android.widget.ImageView
import java.io.File
import java.util.concurrent.Executors

/** Image and video thumbnails for list rows, made off the main thread and kept in a small memory cache. */
object Thumbs {
    private val cache = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val pool = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())

    /** Shows [f]'s thumbnail in [view] when it is ready; [fallback] runs now (and stays if there is none). */
    fun load(view: ImageView, f: File, kind: Kind, px: Int, fallback: () -> Unit) {
        val key = f.path + ":" + f.lastModified()
        view.tag = key
        cache.get(key)?.let { view.setImageBitmap(it); view.setPadding(0, 0, 0, 0); return }
        fallback()
        pool.execute {
            val bmp = runCatching {
                when (kind) {
                    Kind.IMAGE -> ThumbnailUtils.createImageThumbnail(f, Size(px, px), null)
                    Kind.VIDEO -> ThumbnailUtils.createVideoThumbnail(f, Size(px, px), null)
                    else -> null
                }
            }.getOrNull() ?: return@execute
            cache.put(key, bmp)
            main.post { if (view.tag == key) { view.setImageBitmap(bmp); view.setPadding(0, 0, 0, 0) } }
        }
    }
}
