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
        ThemeStore.wallpaperPack(spec)?.let { packId ->
            DataPacks.wallpaperPreview(c, packId, lock)?.let {
                IllustratedWallpaperArt.draw(cv, it, w, h, Paint(Paint.FILTER_BITMAP_FLAG)); return
            }
        }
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

    /** The four dock icons a pack shows in the store: a data pack's own PNGs (or a saved mix's), else its library pack's. */
    fun previewIcons(c: Context, spec: NxThemeSpec): List<android.graphics.drawable.Drawable> =
        DataPacks.previewIcons(c, spec.homeIcons ?: spec.id)
            ?: IconPacks.previewIcons(if (spec.iconPack == IconPacks.KEEP) IconPacks.current(c) else spec.iconPack).map { c.getDrawable(it)!! }

    fun headlineStyle(spec: NxThemeSpec) = if (spec.font == FontStyles.KEEP) FontStyles.DEFAULT else spec.font

    /**
     * Store banners (1080 x 675, made by work/nx-theme-pro/make_banners.py). Every built-in pack has one; a pack
     * without one (a pack the user made) falls back to its wallpaper art cropped to 16:10.
     */
    private val BANNERS = mapOf(
        "nx" to R.drawable.nx_banner_nx, "naruto" to R.drawable.nx_banner_naruto, "mowmow" to R.drawable.nx_banner_mowmow,
        "erosensi" to R.drawable.nx_banner_erosensi, "rouge" to R.drawable.nx_banner_rouge, "panda" to R.drawable.nx_banner_panda,
        "mandalay" to R.drawable.nx_banner_mandalay, "bagan" to R.drawable.nx_banner_bagan,
        "luffy" to R.drawable.nx_banner_luffy, "cypher" to R.drawable.nx_banner_cypher,
        "mint" to R.drawable.nx_banner_mint, "lavender" to R.drawable.nx_banner_lavender, "peach" to R.drawable.nx_banner_peach,
        "pink" to R.drawable.nx_banner_pink, "sky" to R.drawable.nx_banner_sky, "butter" to R.drawable.nx_banner_butter,
    )

    fun banner(c: Context, spec: NxThemeSpec): Bitmap? {
        if (DataPacks.isData(spec.id)) return DataPacks.banner(c, spec.id)
        val res = BANNERS[spec.id] ?: return null
        cache.get(res)?.let { return it }
        // Banners are 1080 px wide; decode them no wider than the screen (half size on the 540 px NX1).
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeResource(c.resources, res, bounds)
        val options = android.graphics.BitmapFactory.Options().apply {
            inSampleSize = DataPacks.sampleFor(bounds.outWidth, c.resources.displayMetrics.widthPixels)
        }
        return android.graphics.BitmapFactory.decodeResource(c.resources, res, options)?.also { cache.put(res, it) }
    }
}

/**
 * A pack thumbnail: its wallpaper art (9:16, rounded), its four icons sitting on the art like a dock, and an
 * "In use" badge with an accent ring when the pack is active.
 */
class PackThumb(context: Context, private val spec: NxThemeSpec, private val inUse: Boolean) : View(context) {
    private val d = resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val icons = StoreArt.previewIcons(context, spec)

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

/**
 * A wide banner (16:10): the pack's store banner (or its art cropped to fill), a scrim, and the pack name in its own
 * font with what it holds, drawn in the banner's text area (left, bottom).
 */
class PackBanner(context: Context, private val spec: NxThemeSpec, private val subtitle: String,
                 private val showText: Boolean = true) : View(context) {
    private val d = resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    /** Ellipsizes text to the banner's text area (left 55%, outside the icon pill). */
    private fun fit(text: String, width: Float): String =
        android.text.TextUtils.ellipsize(text, android.text.TextPaint(p), width - 20 * d, android.text.TextUtils.TruncateAt.END).toString()

    override fun onMeasure(w: Int, h: Int) {
        val width = MeasureSpec.getSize(w)
        setMeasuredDimension(width, (width * 10f / 16f).toInt())
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val r = (if (showText) 26 else 14) * d
        cv.save()
        cv.clipPath(Path().apply { addRoundRect(RectF(0f, 0f, w, h), r, r, Path.Direction.CW) })
        val banner = StoreArt.banner(context, spec)
        if (banner != null) {
            // Banners are 16:10 like the view; scale to cover in case the view rounds to a slightly different shape.
            val scale = maxOf(w / banner.width, h / banner.height)
            val bw = banner.width * scale; val bh = banner.height * scale
            p.isFilterBitmap = true
            cv.drawBitmap(banner, null, RectF((w - bw) / 2, (h - bh) / 2, (w + bw) / 2, (h + bh) / 2), p)
        } else {
            // No banner (a pack the user made): crop the portrait art around its upper middle.
            val artH = w * 2.05f
            cv.save()
            cv.translate(0f, -(artH - h) * .42f)
            StoreArt.drawWallpaper(context, cv, spec, w, artH)
            cv.restore()
        }
        if (!showText) { cv.restore(); return }  // a small thumbnail: the art alone
        p.shader = LinearGradient(0f, h * .38f, 0f, h, Color.TRANSPARENT, Color.argb(190, 0, 0, 0), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w, h, p)
        p.shader = null
        p.color = Color.WHITE
        p.typeface = FontStyles.headline(StoreArt.headlineStyle(spec)); p.textSize = 28 * d
        val textW = w * .55f
        // Without a subtitle the name sits on the bottom line by itself.
        cv.drawText(fit(spec.name, textW), 20 * d, h - (if (subtitle.isEmpty()) 22 else 40) * d, p)
        if (subtitle.isNotEmpty()) {
            p.typeface = FontStyles.body(StoreArt.headlineStyle(spec)); p.textSize = 13 * d
            p.color = Color.argb(225, 255, 255, 255)
            cv.drawText(fit(subtitle, textW), 20 * d, h - 18 * d, p)
        }
        cv.restore()
    }
}
