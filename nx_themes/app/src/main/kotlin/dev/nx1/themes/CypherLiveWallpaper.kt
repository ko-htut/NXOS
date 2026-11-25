package dev.nx1.themes

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.sin

/** Nuclear Cypher: code rain falls in a few columns, the reactor core glow pulses and a scanline sweeps down. */
class CypherLiveWallpaper : IllustratedLiveWallpaper() {
    companion object {
        fun previewIntent(context: Context) = IllustratedLiveWallpaper.preview(context, CypherLiveWallpaper::class.java)
        private const val GLYPHS = "0123456789ABCDEF<>/{}[]#$%&*+=?:"

        // Same as HOME_CORE in work/nx-theme-pro/make_cypher_art.py.
        private const val CORE_X = .5f
        private const val CORE_Y = .66f
    }

    override val artwork = R.drawable.nx_cypher_home
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val scan = Paint().apply { color = 0xFF39FF88.toInt() }
    private var glowSize = 0f

    override fun drawEffects(canvas: Canvas, width: Float, height: Float, time: Float) {
        val scale = minOf(width, height)
        drawCore(canvas, width, height, scale, time)
        drawRain(canvas, width, height, scale, time)
        // A faint scanline sweeping down every 7 seconds.
        val y = height * ((time / 7f) % 1f)
        scan.alpha = 26
        canvas.drawRect(0f, y, width, y + scale * .004f, scan)
    }

    private fun drawCore(canvas: Canvas, width: Float, height: Float, scale: Float, time: Float) {
        val radius = scale * .55f
        if (glowSize != radius) {
            glowSize = radius
            glow.shader = RadialGradient(0f, 0f, radius, 0x5539FF88, 0x0039FF88, Shader.TileMode.CLAMP)
        }
        glow.alpha = (110 + 90 * sin(time * 1.6f)).toInt().coerceIn(0, 255)
        val save = canvas.save()
        canvas.translate(width * CORE_X, height * CORE_Y)
        canvas.drawCircle(0f, 0f, radius, glow)
        canvas.restoreToCount(save)
    }

    private fun drawRain(canvas: Canvas, width: Float, height: Float, scale: Float, time: Float) {
        val size = scale * .034f
        text.textSize = size
        for (column in 0 until 7) {
            val speed = .05f + (column % 3) * .018f
            val head = ((time * speed + column * .37f) % 1.3f) * height
            val x = width * (.06f + (column * .147f) % .9f)
            for (k in 0 until 10) {
                val y = head - k * size * 1.2f
                if (y < -size || y > height + size) continue
                val seed = (column * 31 + k * 7 + (time * 6).toInt()) % GLYPHS.length
                text.color = if (k == 0) 0xFFB6FF3B.toInt() else 0xFF39FF88.toInt()
                text.alpha = if (k == 0) 210 else (140 * (1f - k / 10f)).toInt()
                canvas.drawText(GLYPHS, seed, seed + 1, x, y, text)
            }
        }
    }
}
