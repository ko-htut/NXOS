package dev.nx1.themes

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.cos
import kotlin.math.sin

/** Soft sparks at the window and a few illuminated dust motes below the studio lamp. */
class ErosensiLiveWallpaper : IllustratedLiveWallpaper() {
    companion object {
        fun previewIntent(context: Context) = IllustratedLiveWallpaper.preview(context, ErosensiLiveWallpaper::class.java)
    }

    override val artwork = R.drawable.nx_erosensi_lock
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun drawEffects(canvas: Canvas, width: Float, height: Float, time: Float) {
        val scale = minOf(width, height)
        paint.color = 0xFFFFC6CE.toInt()
        for (index in 0 until 12) {
            val phase = (time / 7f + index * .083f) % 1f
            val angle = index * 2.39996f
            val x = width * (.60f + cos(angle) * phase * .13f)
            val y = height * (.476f + sin(angle) * phase * .042f)
            paint.alpha = (sin(phase * Math.PI.toFloat()) * (1f - phase) * 158).toInt()
            canvas.drawCircle(x, y, scale * .0018f, paint)
        }
        paint.color = 0xFFFFDAA3.toInt()
        for (index in 0 until 7) {
            val phase = (time / 9f + index * .21f) % 1f
            val x = width * (.17f + (index % 4) * .031f + sin(phase * 6f + index) * .013f)
            val y = height * (.655f + phase * .12f)
            paint.alpha = (sin(phase * Math.PI.toFloat()) * 112).toInt()
            canvas.drawCircle(x, y, scale * (.0014f + index % 3 * .0004f), paint)
        }
    }
}
