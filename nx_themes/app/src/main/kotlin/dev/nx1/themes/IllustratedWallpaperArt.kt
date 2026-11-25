package dev.nx1.themes

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint

object IllustratedWallpaperArt {
    fun load(context: Context, resource: Int, sampleSize: Int = 1): Bitmap {
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return checkNotNull(BitmapFactory.decodeResource(context.resources, resource, options)).apply {
            density = Bitmap.DENSITY_NONE
        }
    }

    /** Cover the canvas with the artwork, preserving its proportions and center. */
    fun draw(canvas: Canvas, bitmap: Bitmap, width: Float, height: Float, paint: Paint) {
        val scale = maxOf(width / bitmap.width, height / bitmap.height)
        val save = canvas.save()
        canvas.translate((width - bitmap.width * scale) / 2f, (height - bitmap.height * scale) / 2f)
        canvas.scale(scale, scale)
        canvas.drawBitmap(bitmap, 0f, 0f, paint)
        canvas.restoreToCount(save)
    }
}
