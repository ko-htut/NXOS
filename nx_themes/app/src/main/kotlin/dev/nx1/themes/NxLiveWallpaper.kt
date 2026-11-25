package dev.nx1.themes

import android.app.WallpaperColors
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder

/**
 * NX Hills (live): the theme's hills with twinkling sparkles and a light parallax as Home pages scroll.
 * Battery: it animates at ~15 fps for a few seconds after it becomes visible, then redraws once a second.
 */
class NxLiveWallpaper : WallpaperService() {
    override fun onCreateEngine(): Engine = HillsEngine()

    private inner class HillsEngine : Engine() {
        private val handler = Handler(Looper.getMainLooper())
        private var visible = false
        private var offset = .5f
        private var shownAt = 0L
        private var spec = ThemeStore.current(this@NxLiveWallpaper)
        private val start = SystemClock.uptimeMillis()

        private val changed = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                spec = ThemeStore.current(this@NxLiveWallpaper)
                notifyColorsChanged()
                draw()
            }
        }

        private val frame = object : Runnable {
            override fun run() {
                draw()
                if (!visible) return
                val lively = SystemClock.uptimeMillis() - shownAt < 5000
                handler.postDelayed(this, if (lively) 66 else 1000)
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            setOffsetNotificationsEnabled(true)
            registerReceiver(changed, IntentFilter(ThemeStore.ACTION_CHANGED).apply {
                addAction(Intent.ACTION_CONFIGURATION_CHANGED)
            }, Context.RECEIVER_NOT_EXPORTED)
        }

        override fun onDestroy() {
            handler.removeCallbacks(frame)
            runCatching { unregisterReceiver(changed) }
            super.onDestroy()
        }

        override fun onVisibilityChanged(v: Boolean) {
            visible = v
            handler.removeCallbacks(frame)
            if (v) {
                spec = ThemeStore.current(this@NxLiveWallpaper)
                shownAt = SystemClock.uptimeMillis()
                handler.post(frame)
            }
        }

        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) = draw()

        override fun onOffsetsChanged(xOffset: Float, yOffset: Float, xStep: Float, yStep: Float, xPx: Int, yPx: Int) {
            offset = xOffset
            draw()
        }

        override fun onComputeColors(): WallpaperColors {
            val seed = spec.seed ?: Color.parseColor("#216B48")
            return WallpaperColors(Color.valueOf(seed), Color.valueOf(spec.card), null)
        }

        private fun draw() {
            val holder = surfaceHolder ?: return
            val frameRect = holder.surfaceFrame
            if (frameRect.width() <= 0) return
            val canvas = runCatching { holder.lockHardwareCanvas() }.getOrNull() ?: return
            try {
                val t = (SystemClock.uptimeMillis() - start) / 1000f
                WallpaperArt.draw(this@NxLiveWallpaper, canvas, spec, frameRect.width().toFloat(),
                    frameRect.height().toFloat(),
                    if (spec.wallpaper == NxThemeSpec.WP_MOWMOW) WallpaperArt.Kind.HOME_MOW else WallpaperArt.Kind.HOME_HILLS,
                    time = t + .001f, offset = offset)
            } finally {
                holder.unlockCanvasAndPost(canvas)
            }
        }
    }
}
