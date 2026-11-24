package dev.nx1.gallery

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import android.widget.ImageView
import java.util.concurrent.Executors

data class Media(
    val id: Long,
    val uri: Uri,
    val video: Boolean,
    val taken: Long,
    val bucket: String,
    val name: String,
    val size: Long,
    val width: Int,
    val height: Int,
    val duration: Long,
)

/** MediaStore access: all images and videos on shared storage, newest first. */
object MediaRepo {
    fun load(context: Context): List<Media> {
        val files = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID, MediaStore.Files.FileColumns.MEDIA_TYPE,
            MediaStore.MediaColumns.DATE_TAKEN, MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.BUCKET_DISPLAY_NAME, MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.WIDTH, MediaStore.MediaColumns.HEIGHT,
            MediaStore.MediaColumns.DURATION,
        )
        val selection = "${MediaStore.Files.FileColumns.MEDIA_TYPE} IN (?, ?)"
        val args = arrayOf(MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString(), MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString())
        val out = ArrayList<Media>()
        context.contentResolver.query(files, projection, selection, args, "${MediaStore.MediaColumns.DATE_MODIFIED} DESC")?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val video = c.getInt(1) == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                val taken = c.getLong(2).takeIf { it > 0 } ?: (c.getLong(3) * 1000)
                out += Media(id, ContentUris.withAppendedId(base, id), video, taken, c.getString(4) ?: "—",
                    c.getString(5) ?: "", c.getLong(6), c.getInt(7), c.getInt(8), c.getLong(9))
            }
        }
        return out.sortedByDescending { it.taken }
    }
}

/** Small async thumbnail / full-image loader with a memory cache. */
object Loader {
    private val pool = Executors.newFixedThreadPool(3)
    private val main = Handler(Looper.getMainLooper())
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    fun thumb(context: Context, m: Media, target: ImageView, px: Int) {
        val key = "t${m.id}"
        target.tag = key
        cache.get(key)?.let { target.setImageBitmap(it); return }
        target.setImageDrawable(null)
        pool.execute {
            val bmp = runCatching { context.contentResolver.loadThumbnail(m.uri, Size(px, px), null) }.getOrNull()
            if (bmp != null) cache.put(key, bmp)
            main.post { if (target.tag == key && bmp != null) target.setImageBitmap(bmp) }
        }
    }

    /** Decodes a photo down to about [maxPx] on its long side (enough for 2x zoom on the NX1 screen). */
    fun full(context: Context, uri: Uri, maxPx: Int, done: (Bitmap?) -> Unit) {
        val key = "f$uri"
        cache.get(key)?.let { done(it); return }
        pool.execute {
            val bmp = runCatching {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                    val long = maxOf(info.size.width, info.size.height)
                    if (long > maxPx) {
                        val s = maxPx.toFloat() / long
                        decoder.setTargetSize((info.size.width * s).toInt().coerceAtLeast(1), (info.size.height * s).toInt().coerceAtLeast(1))
                    }
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            }.getOrNull()
            if (bmp != null) cache.put(key, bmp)
            main.post { done(bmp) }
        }
    }
}
