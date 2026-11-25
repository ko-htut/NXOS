package dev.nx1.themes

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.sin

/** The straw hat at sea, with sun glints twinkling on the water and two gulls gliding across the sky. */
class LuffyLiveWallpaper : IllustratedLiveWallpaper() {
    companion object {
        fun previewIntent(context: Context) = IllustratedLiveWallpaper.preview(context, LuffyLiveWallpaper::class.java)
    }

    override val artwork = R.drawable.nx_luffy_home
    private val glint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    private val gull = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF3B4A5A.toInt()
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val star = Path().apply {
        moveTo(0f, -1f)
        quadTo(.12f, -.12f, 1f, 0f)
        quadTo(.12f, .12f, 0f, 1f)
        quadTo(-.12f, .12f, -1f, 0f)
        quadTo(-.12f, -.12f, 0f, -1f)
        close()
    }
    private val wing = Path()

    override fun drawEffects(canvas: Canvas, width: Float, height: Float, time: Float) {
        val scale = minOf(width, height)
        // Glints on the sea between the horizon (about 62%) and the railing (about 83%).
        for (index in 0 until 11) {
            val phase = (time / (2.6f + index % 4 * .7f) + index * .37f) % 1f
            val x = width * ((index * .413f + .07f) % .94f)
            val y = height * (.635f + (index * .229f % 1f) * .18f)
            val size = scale * (.006f + index % 3 * .003f) * sin(phase * Math.PI.toFloat())
            if (size <= 0f) continue
            glint.alpha = (sin(phase * Math.PI.toFloat()) * 220).toInt()
            val save = canvas.save()
            canvas.translate(x, y)
            canvas.scale(size, size)
            canvas.drawPath(star, glint)
            canvas.restoreToCount(save)
        }
        // Two gulls crossing slowly, wings flapping.
        gull.strokeWidth = scale * .0042f
        for (index in 0 until 2) {
            val travel = (time / (34f + index * 9f) + index * .5f) % 1f
            val x = width * (-.1f + travel * 1.2f)
            val y = height * (.42f + index * .09f + sin(time * .4f + index * 2f) * .012f)
            val span = scale * (.03f - index * .007f)
            val lift = span * (.25f + .3f * sin(time * 3.2f + index * 1.3f))
            wing.reset()
            wing.moveTo(x - span, y)
            wing.quadTo(x - span / 2, y - lift, x, y)
            wing.quadTo(x + span / 2, y - lift, x + span, y)
            canvas.drawPath(wing, gull)
        }
    }
}
