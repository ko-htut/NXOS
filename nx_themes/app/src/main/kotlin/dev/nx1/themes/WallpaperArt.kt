package dev.nx1.themes

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import kotlin.math.sin

/**
 * NX wallpaper art: a soft sky in the theme's pastel, two hills and four sparkles (the NX default wallpaper's
 * language), optionally with the NX mascot. Shared by the static wallpapers, the previews and the live wallpaper.
 */
object WallpaperArt {
    enum class Kind { HOME_HILLS, LOCK_HILLS, HOME_MASCOT, LOCK_MASCOT, HOME_MOW, LOCK_MOW }

    private val SPARKS = listOf(.18f to .22f, .82f to .30f, .70f to .12f, .30f to .48f)

    fun render(c: Context, spec: NxThemeSpec, w: Int, h: Int, kind: Kind): Bitmap =
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { draw(c, Canvas(it), spec, w.toFloat(), h.toFloat(), kind) }

    /**
     * @param time seconds, for the live wallpaper's twinkle (0 = still)
     * @param offset home-screen page offset 0..1, for the live wallpaper's parallax
     */
    fun draw(c: Context, cv: Canvas, spec: NxThemeSpec, w: Float, h: Float, kind: Kind, time: Float = 0f,
             offset: Float = .5f) {
        val base = spec.card
        val ink = spec.ink
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, h, NxThemeSpec.blend(base, Color.WHITE, .55f), base, Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w, h, p)
        p.shader = null

        val lock = kind == Kind.LOCK_HILLS || kind == Kind.LOCK_MASCOT || kind == Kind.LOCK_MOW
        val mow = kind == Kind.HOME_MOW || kind == Kind.LOCK_MOW
        val shift = (offset - .5f) * w
        fun hill(top: Float, lift: Float, color: Int, parallax: Float) {
            p.color = color
            val dx = -shift * parallax
            cv.drawPath(Path().apply {
                moveTo(-w * .1f + dx, h * top)
                cubicTo(w * .3f + dx, h * (top - lift), w * .65f + dx, h * (top + lift), w * 1.1f + dx, h * (top - lift * .4f))
                lineTo(w * 1.1f + dx, h); lineTo(-w * .1f + dx, h); close()
            }, p)
        }
        hill(if (lock) .82f else .78f, .05f, NxThemeSpec.blend(base, ink, .18f), .05f)
        hill(if (lock) .89f else .86f, .04f, NxThemeSpec.blend(base, ink, .32f), .1f)

        val sparkle = NxThemeSpec.blend(Color.WHITE, ink, .25f)
        SPARKS.forEachIndexed { i, (x, y) ->
            val twinkle = if (time == 0f) 1f else .55f + .45f * sin(time * 1.3f + i * 1.7f)
            p.color = sparkle
            p.alpha = (255 * twinkle).toInt()
            val r = w * (if (i % 2 == 0) .012f else .008f) * (if (time == 0f) 1f else .85f + .15f * twinkle)
            val sx = w * x - shift * .02f
            val sy = h * y
            if (mow) {  // Mow Mow leaves paw prints instead of sparkles
                val s = r * 1.6f
                cv.drawOval(sx - 2.6f * s, sy - 1.2f * s, sx + 2.6f * s, sy + 3.2f * s, p)
                listOf(-2.6f to -3.2f, -.9f to -4.4f, .9f to -4.4f, 2.6f to -3.2f).forEach { (dx, dy) ->
                    cv.drawCircle(sx + dx * s, sy + dy * s, .95f * s, p)
                }
                return@forEachIndexed
            }
            cv.drawPath(Path().apply {
                moveTo(sx, sy - r * 2); quadTo(sx, sy, sx + r * 2, sy)
                quadTo(sx, sy, sx, sy + r * 2); quadTo(sx, sy, sx - r * 2, sy)
                quadTo(sx, sy, sx, sy - r * 2); close()
            }, p)
        }
        p.alpha = 255

        if (kind == Kind.HOME_MASCOT || kind == Kind.LOCK_MASCOT || mow) {
            val cx = w / 2
            val cy = h * (if (lock) .66f else .36f)
            val halo = w * (if (lock) .38f else .26f)
            p.color = NxThemeSpec.blend(base, ink, .08f)
            cv.drawOval(cx - halo, cy - halo * .9f, cx + halo, cy + halo * .9f, p)
            p.color = NxThemeSpec.blend(base, ink, .14f)
            val shadow = halo * .5f
            cv.drawOval(cx - shadow, cy + halo * .52f, cx + shadow, cy + halo * .6f, p)
            // The mascot vector keeps its art in the centre 60/108 of its bounds.
            val art = w * (if (lock) .40f else .28f)
            val bounds = art * 108f / 60f
            c.getDrawable(if (mow) R.drawable.nx_icon_mow_mascot_fg else R.drawable.nx_icon_mascot_fg)?.apply {
                setBounds((cx - bounds / 2).toInt(), (cy - bounds / 2).toInt(), (cx + bounds / 2).toInt(), (cy + bounds / 2).toInt())
                draw(cv)
            }
        }
    }
}
