package dev.nx1.themes

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.sin

/** Low morning mist drifting above the ground, with a soft warmth in the open sky. */
class BaganLiveWallpaper : IllustratedLiveWallpaper() {
    companion object {
        fun previewIntent(context: Context) = IllustratedLiveWallpaper.preview(context, BaganLiveWallpaper::class.java)
    }

    override val artwork = R.drawable.nx_bagan_home
    override fun effectsEnabled(): Boolean = ValueAnimator.areAnimatorsEnabled()

    private val mist = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 1f, 0xFFFFEBD1.toInt(), 0x00FFEBD1, Shader.TileMode.CLAMP)
    }
    private val light = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 1f, 0xFFFFD191.toInt(), 0x00FFD191, Shader.TileMode.CLAMP)
    }

    override fun drawEffects(canvas: Canvas, width: Float, height: Float, time: Float) {
        // Use the same centered crop as the still artwork to keep the mist on its horizon.
        val ratio = artworkAspectRatio
        val imageWidth = maxOf(width, height * ratio)
        val imageHeight = imageWidth / ratio
        val imageX = (width - imageWidth) / 2f
        val imageY = (height - imageHeight) / 2f

        light.alpha = (22f + sin(time * .14f) * 6f).toInt()
        glow(canvas, light, imageX + imageWidth * .81f, imageY + imageHeight * .326f,
            imageWidth * .39f, imageHeight * .147f)

        for (band in 0 until 3) {
            val phase = time * (.12f + band * .018f) + band * 1.94f
            val x = .22f + band * .27f + sin(phase) * .11f
            val y = .448f + band * .021f + sin(phase * .48f) * .0035f
            mist.alpha = (27f + sin(phase + .7f) * 8f).toInt()
            glow(canvas, mist, imageX + imageWidth * x, imageY + imageHeight * y,
                imageWidth * (.40f + band * .038f), imageHeight * (.013f + band * .003f))
        }
    }

    private fun glow(canvas: Canvas, paint: Paint, x: Float, y: Float, radiusX: Float, radiusY: Float) {
        val save = canvas.save()
        canvas.translate(x, y)
        canvas.scale(radiusX, radiusY)
        canvas.drawCircle(0f, 0f, 1f, paint)
        canvas.restoreToCount(save)
    }
}
