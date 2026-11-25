package dev.nx1.themes

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.util.LruCache
import android.view.View

/** Artwork for the Theme Store: the pack's own wallpaper art, never a mock phone UI. */
object StoreArt {
    private val cache = object : LruCache<Int, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: Int, value: Bitmap) = value.byteCount
    }

    private fun illustrated(c: Context, res: Int): Bitmap =
        cache.get(res) ?: IllustratedWallpaperArt.load(c, res, sampleSize = 4).also { cache.put(res, it) }

    /** Draws the pack's home (or lock) wallpaper to cover w x h. */
    fun drawWallpaper(c: Context, cv: Canvas, spec: NxThemeSpec, w: Float, h: Float, lock: Boolean = false) {
        val pair = ThemeStore.illustratedPair(spec.wallpaper)
        if (pair != null) {
            IllustratedWallpaperArt.draw(cv, illustrated(c, if (lock) pair.lock else pair.home), w, h, Paint(Paint.FILTER_BITMAP_FLAG))
            return
        }
        val kind = when (spec.wallpaper) {
            NxThemeSpec.WP_MASCOT -> if (lock) WallpaperArt.Kind.LOCK_MASCOT else WallpaperArt.Kind.HOME_MASCOT
            NxThemeSpec.WP_MOWMOW -> if (lock) WallpaperArt.Kind.LOCK_MOW else WallpaperArt.Kind.HOME_MOW
            else -> if (lock) WallpaperArt.Kind.LOCK_HILLS else WallpaperArt.Kind.HOME_HILLS
        }
        // Generated art is laid out for a phone; draw it at phone proportions and crop to the frame.
        val ph = maxOf(h, w * 2.1f)
        cv.save()
        cv.translate(0f, (h - ph) * .35f)
        WallpaperArt.draw(c, cv, spec, w, ph, kind)
        cv.restore()
    }

    fun headlineStyle(spec: NxThemeSpec) = if (spec.font == FontStyles.KEEP) FontStyles.DEFAULT else spec.font
}

/**
 * A pack thumbnail: its wallpaper art (9:16, rounded), its four icons sitting on the art like a dock, and an
 * "In use" badge with an accent ring when the pack is active.
 */
class PackThumb(context: Context, private val spec: NxThemeSpec, private val inUse: Boolean) : View(context) {
    private val d = resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val icons = IconPacks.previewIcons(spec.iconPack).map { context.getDrawable(it)!! }

    override fun onMeasure(w: Int, h: Int) {
        val width = MeasureSpec.getSize(w)
        setMeasuredDimension(width, (width * 16f / 9f).toInt())
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val r = 20 * d
        val frame = RectF(0f, 0f, w, h)
        cv.save()
        cv.clipPath(Path().apply { addRoundRect(frame, r, r, Path.Direction.CW) })
        StoreArt.drawWallpaper(context, cv, spec, w, h)
        // Dock: a soft frosted strip with the pack's icons.
        val size = (w - 20 * d) / 4.6f
        val top = h - size - 16 * d
        p.color = Color.argb(70, 255, 255, 255)
        cv.drawRoundRect(RectF(6 * d, top - 6 * d, w - 6 * d, h - 6 * d), 16 * d, 16 * d, p)
        val gap = (w - 12 * d - size * 4) / 5
        icons.forEachIndexed { i, ic ->
            val x = 6 * d + gap + i * (size + gap)
            ic.setBounds(x.toInt(), top.toInt(), (x + size).toInt(), (top + size).toInt())
            ic.draw(cv)
        }
        cv.restore()
        if (inUse) {
            p.style = Paint.Style.STROKE; p.strokeWidth = 3 * d; p.color = spec.ink
            cv.drawRoundRect(RectF(1.5f * d, 1.5f * d, w - 1.5f * d, h - 1.5f * d), r, r, p)
            p.style = Paint.Style.FILL
            val label = context.getString(R.string.store_in_use)
            p.textSize = 11 * d; p.typeface = android.graphics.Typeface.DEFAULT_BOLD
            val tw = p.measureText(label)
            p.color = spec.ink
            cv.drawRoundRect(RectF(8 * d, 8 * d, 8 * d + tw + 16 * d, 30 * d), 11 * d, 11 * d, p)
            p.color = Color.WHITE
            cv.drawText(label, 16 * d, 23.5f * d, p)
        }
    }
}

/** A wide banner (16:10): art cropped to fill, a bottom scrim, the pack name in its own font and what it holds. */
class PackBanner(context: Context, private val spec: NxThemeSpec, private val subtitle: String) : View(context) {
    private val d = resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onMeasure(w: Int, h: Int) {
        val width = MeasureSpec.getSize(w)
        setMeasuredDimension(width, (width * 10f / 16f).toInt())
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val r = 26 * d
        cv.save()
        cv.clipPath(Path().apply { addRoundRect(RectF(0f, 0f, w, h), r, r, Path.Direction.CW) })
        // Crop the portrait art around its upper middle, where the characters usually are.
        val artH = w * 2.05f
        cv.save()
        cv.translate(0f, -(artH - h) * .42f)
        StoreArt.drawWallpaper(context, cv, spec, w, artH)
        cv.restore()
        p.shader = LinearGradient(0f, h * .38f, 0f, h, Color.TRANSPARENT, Color.argb(190, 0, 0, 0), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w, h, p)
        p.shader = null
        p.color = Color.WHITE
        p.typeface = FontStyles.headline(StoreArt.headlineStyle(spec)); p.textSize = 28 * d
        cv.drawText(spec.name, 20 * d, h - 40 * d, p)
        p.typeface = FontStyles.body(StoreArt.headlineStyle(spec)); p.textSize = 13 * d
        p.color = Color.argb(225, 255, 255, 255)
        cv.drawText(subtitle, 20 * d, h - 18 * d, p)
        cv.restore()
    }
}
