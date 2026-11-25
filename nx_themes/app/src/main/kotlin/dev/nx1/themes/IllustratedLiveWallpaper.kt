package dev.nx1.themes

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder

/** Drives the illustrated scene while Android is showing the wallpaper or its preview. */
abstract class IllustratedLiveWallpaper : WallpaperService() {
    companion object {
        private const val QUICK_FRAME_MS = 83L
        private const val IDLE_FRAME_MS = 125L
        private const val QUICK_WINDOW_MS = 6_000L

        fun preview(context: Context, service: Class<out IllustratedLiveWallpaper>): Intent =
            Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(context, service))
    }

    protected abstract val artwork: Int
    protected abstract fun drawEffects(canvas: Canvas, width: Float, height: Float, time: Float)
    protected open fun effectsEnabled(): Boolean = true

    // The active wallpaper and the system preview can each have an engine in this service.
    private val backdrop by lazy { IllustratedWallpaperArt.load(this, artwork) }
    private val colors by lazy { WallpaperColors.fromBitmap(backdrop) }
    protected val artworkAspectRatio: Float get() = backdrop.width.toFloat() / backdrop.height

    override fun onCreateEngine(): Engine = ArtworkEngine()

    private inner class ArtworkEngine : Engine() {
        private val handler = Handler(Looper.getMainLooper())
        private val backdropPaint = Paint(Paint.FILTER_BITMAP_FLAG)
        private var showing = false
        private var surfaceReady = false
        private val createdAt = SystemClock.uptimeMillis()
        private var shownAt = createdAt

        private val frame = object : Runnable {
            override fun run() {
                if (!showing || !surfaceReady) return
                val animate = effectsEnabled()
                drawFrame(surfaceHolder, animate)
                if (!animate) return
                val recentlyShown = SystemClock.uptimeMillis() - shownAt < QUICK_WINDOW_MS
                handler.postDelayed(this, if (recentlyShown) QUICK_FRAME_MS else IDLE_FRAME_MS)
            }
        }

        override fun onVisibilityChanged(visible: Boolean) {
            if (visible && !showing) shownAt = SystemClock.uptimeMillis()
            showing = visible
            updateFrames()
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            surfaceReady = width > 0 && height > 0
            updateFrames()
        }

        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) {
            if (surfaceReady) drawFrame(holder)
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            surfaceReady = false
            handler.removeCallbacks(frame)
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            showing = false
            surfaceReady = false
            handler.removeCallbacks(frame)
            super.onDestroy()
        }

        override fun onComputeColors(): WallpaperColors = colors

        private fun updateFrames() {
            handler.removeCallbacks(frame)
            if (showing && surfaceReady) handler.post(frame)
        }

        private fun drawFrame(holder: SurfaceHolder, animate: Boolean = effectsEnabled()) {
            if (!holder.surface.isValid) return
            val canvas = runCatching { holder.lockHardwareCanvas() }.getOrNull() ?: return
            try {
                val width = canvas.width.toFloat()
                val height = canvas.height.toFloat()
                val seconds = (SystemClock.uptimeMillis() - createdAt) / 1000f
                IllustratedWallpaperArt.draw(canvas, backdrop, width, height, backdropPaint)
                if (animate) drawEffects(canvas, width, height, seconds)
            } finally {
                // System preview can replace the surface between locking and posting.
                runCatching { holder.unlockCanvasAndPost(canvas) }
            }
        }
    }
}
