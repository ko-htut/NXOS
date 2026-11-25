package dev.nx1.themes

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.sin

/** A slow bamboo breeze and fireflies over the sleeping panda's pond. */
class PandaLiveWallpaper : IllustratedLiveWallpaper() {
    companion object {
        fun previewIntent(context: Context) =
            IllustratedLiveWallpaper.preview(context, PandaLiveWallpaper::class.java)
    }

    override val artwork = R.drawable.nx_panda_lock
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 1f, 0xFFF9E5A1.toInt(), 0x00F9E5A1, Shader.TileMode.CLAMP)
    }
    private val leaf = Path().apply {
        moveTo(-1f, .33f)
        cubicTo(-.38f, -.6f, .38f, -.72f, 1f, -.42f)
        cubicTo(.58f, .26f, -.2f, .64f, -1f, .33f)
        close()
    }

    override fun drawEffects(canvas: Canvas, width: Float, height: Float, time: Float) {
        val size = minOf(width, height)
        for (index in 0 until 11) {
            val phase = time * .7f + index * 2.3f
            val x = width * (.22f + (index * .193f) % .56f + sin(phase * .51f) * .042f)
            val y = height * (.49f + (index * .063f) % .29f + sin(phase * .34f) * .019f)
            val light = .58f + sin(phase * 1.43f) * .37f
            val radius = size * (.010f + index % 3 * .002f)
            val mark = canvas.save()
            canvas.translate(x, y)
            canvas.scale(radius, radius)
            glow.alpha = (light * 152).toInt()
            canvas.drawCircle(0f, 0f, 1f, glow)
            canvas.restoreToCount(mark)
            paint.color = 0xFFFFEDB7.toInt()
            paint.alpha = (light * 206).toInt()
            canvas.drawCircle(x, y, size * .0025f, paint)
        }
        for (index in 0 until 6) {
            val phase = (index * .238f + time / (14f + index % 3 * 2f)) % 1f
            val sway = sin(time * .44f + index * 1.67f)
            val side = if (index % 2 == 0) .19f else .81f
            val x = width * (side + sway * .085f)
            val y = height * (.42f + phase * .51f)
            val scale = size * (.012f + index % 3 * .002f)
            val mark = canvas.save()
            canvas.translate(x, y)
            canvas.rotate(sway * 37f - 12f)
            canvas.scale(scale, scale)
            paint.color = if (index % 2 == 0) 0xFFB5CE83.toInt() else 0xFF91BD9B.toInt()
            paint.alpha = (minOf(1f, phase * 6f, (1f - phase) * 6f) * 158).toInt()
            canvas.drawPath(leaf, paint)
            canvas.restoreToCount(mark)
        }
    }
}
