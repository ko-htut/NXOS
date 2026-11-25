package dev.nx1.themes

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.sin

/** Animated rain and warm reflections in the Midnight Rouge café window. */
class RougeLiveWallpaper : IllustratedLiveWallpaper() {
    companion object {
        // Effects are authored in the same portrait coordinate space as the Lock artwork.
        private const val SCENE_WIDTH = 841f
        private const val SCENE_HEIGHT = 1870f

        fun previewIntent(context: Context) =
            IllustratedLiveWallpaper.preview(context, RougeLiveWallpaper::class.java)
    }

    override val artwork = R.drawable.nx_rouge_lock
    private val glass = Path().apply {
        moveTo(257f, 975f)
        lineTo(491f, 890f)
        lineTo(491f, 1264f)
        lineTo(257f, 1233f)
        close()
        moveTo(514f, 881f)
        lineTo(771f, 784f)
        lineTo(771f, 1318f)
        lineTo(514f, 1265f)
        close()
        moveTo(794f, 771f)
        lineTo(SCENE_WIDTH, 753f)
        lineTo(SCENE_WIDTH, 1325f)
        lineTo(794f, 1316f)
        close()
    }
    private val rain = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 1.9f
        strokeCap = Paint.Cap.ROUND
    }
    private val neonGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(611f, 1128f, 134f, 0xFFDC71AC.toInt(), 0x00DC71AC, Shader.TileMode.CLAMP)
    }
    private val lampGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(688f, 1431f, 89f, 0xFFFFB77B.toInt(), 0x00FFB77B, Shader.TileMode.CLAMP)
    }

    override fun drawEffects(canvas: Canvas, width: Float, height: Float, time: Float) {
        val scale = maxOf(width / SCENE_WIDTH, height / SCENE_HEIGHT)
        val scene = canvas.save()
        canvas.translate((width - SCENE_WIDTH * scale) / 2f, (height - SCENE_HEIGHT * scale) / 2f)
        canvas.scale(scale, scale)

        val window = canvas.save()
        canvas.clipPath(glass)
        neonGlow.alpha = (17f + sin(time * .57f) * 8f).toInt()
        canvas.drawCircle(611f, 1128f, 134f, neonGlow)
        drawRain(canvas, time)
        canvas.restoreToCount(window)

        lampGlow.alpha = (20f + sin(time * .78f + 1.2f) * 9f).toInt()
        canvas.drawCircle(688f, 1431f, 89f, lampGlow)
        canvas.restoreToCount(scene)
    }

    private fun drawRain(canvas: Canvas, time: Float) {
        for (index in 0 until 50) {
            val speed = 76f + (index % 7) * 19f
            val x = 258f + (index * 97 % 581)
            val y = 735f + (index * 113f + time * speed) % 638f
            val length = 12f + (index % 5) * 5f
            rain.color = if (index % 3 == 0) 0xFFF3ABCD.toInt() else 0xFFCBC3EF.toInt()
            rain.alpha = 47 + (index % 4) * 17
            canvas.drawLine(x, y - length, x + 1.8f, y, rain)
        }
    }
}
