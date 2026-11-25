package dev.nx1.themes

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.sin

/** Konoha at sunset, with slow leaves and embers over the static theme artwork. */
class NarutoLiveWallpaper : IllustratedLiveWallpaper() {
    companion object {
        fun previewIntent(context: Context) = IllustratedLiveWallpaper.preview(context, NarutoLiveWallpaper::class.java)
    }

    override val artwork = R.drawable.nx_naruto_home
    private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val leaf = Path().apply {
        moveTo(-1f, .35f)
        cubicTo(-.9f, -.75f, .1f, -.95f, 1f, -.58f)
        cubicTo(.78f, .45f, -.2f, .8f, -1f, .35f)
        close()
    }

    override fun drawEffects(canvas: Canvas, width: Float, height: Float, time: Float) {
        drawLeaves(canvas, width, height, time)
        drawEmbers(canvas, width, height, time)
    }

    private fun drawLeaves(canvas: Canvas, width: Float, height: Float, time: Float) {
        for (index in 0 until 7) {
            val phase = (index * .193f + time * (.033f + (index % 3) * .007f)) % 1f
            val sway = sin(time * .65f + index * 1.7f)
            val x = width * (.08f + (index * .317f) % .84f + sway * .045f)
            val y = height * (.35f + phase * .59f)
            val scale = minOf(width, height) * (.005f + (index % 3) * .0012f)
            particlePaint.color = if (index % 2 == 0) 0xFFEE8B42.toInt() else 0xFFD76733.toInt()
            particlePaint.alpha = (fade(phase) * 164).toInt()
            val save = canvas.save()
            canvas.translate(x, y)
            canvas.rotate(sway * 38f - 17f)
            canvas.scale(scale, scale)
            canvas.drawPath(leaf, particlePaint)
            canvas.restoreToCount(save)
        }
    }

    private fun drawEmbers(canvas: Canvas, width: Float, height: Float, time: Float) {
        particlePaint.color = 0xFFFFBD77.toInt()
        for (index in 0 until 8) {
            val phase = (index * .239f + time * .048f) % 1f
            val x = width * (.08f + (index * .237f) % .84f + sin(time * .52f + index) * .018f)
            val y = height * (.92f - phase * .35f)
            val radius = minOf(width, height) * (.0015f + (index % 3) * .0006f)
            particlePaint.alpha = (fade(phase) * 174).toInt()
            canvas.drawCircle(x, y, radius, particlePaint)
        }
    }

    private fun fade(phase: Float): Float = minOf(1f, phase * 6f, (1f - phase) * 6f)
}
