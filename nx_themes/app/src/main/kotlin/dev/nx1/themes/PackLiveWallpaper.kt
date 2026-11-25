package dev.nx1.themes

import android.app.WallpaperColors
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.sin

/**
 * Theme packs as data, plan step 5: one live wallpaper for every .nxtheme pack, driven by the pack's
 * wallpaper/live.json instead of a Kotlin class per pack.
 *
 *   {"effects": [
 *     {"type": "twinkle", "shape": "star",  "count": 11, "area": [0, .63, 1, .83], "color": "#FFFFFF", "size": .009, "period": 2.6},
 *     {"type": "drift",   "shape": "bird",  "count": 2,  "area": [0, .42, 1, .52], "color": "#3B4A5A", "size": .03,  "period": 34},
 *     {"type": "fall",    "shape": "petal", "count": 14, "area": [0, 0, 1, 1],     "color": "#F4B6C8", "size": .012, "period": 9},
 *     {"type": "rise",    "shape": "dot",   "count": 10, "area": [0, .5, 1, 1],    "color": "#FFE9A0", "size": .006, "period": 7},
 *     {"type": "rain",    "count": 40, "area": [0, 0, 1, 1], "color": "#B0C8E0", "size": .03, "period": 1.2}
 *   ]}
 *
 * Types: twinkle (fixed spots pulsing), drift (crossing left to right, bobbing), fall and rise (moving down or up with
 * a sway, wrapping), rain (fast slanted streaks). Shapes: star, dot, petal, bird. area is [left, top, right, bottom] as
 * fractions of the screen, size a fraction of its short side, period seconds per cycle. At most 8 effects and
 * 120 particles; anything unknown is skipped, so a newer pack still draws on an older NX Themes.
 *
 * The home image is the pack's wallpaper/home.webp. The pack shown is the one last applied (DataPacks.livePack).
 */
class PackLiveWallpaper : WallpaperService() {
    override fun onCreateEngine(): Engine = PackEngine()

    private inner class PackEngine : Engine() {
        private val handler = Handler(Looper.getMainLooper())
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        private var showing = false
        private var surfaceReady = false
        private val createdAt = SystemClock.uptimeMillis()
        private var loadedKey: String? = null
        private var backdrop: Bitmap? = null
        private var effects: List<LiveEffect> = emptyList()
        private var colors: WallpaperColors? = null

        private val frame = object : Runnable {
            override fun run() {
                if (!showing || !surfaceReady) return
                draw(surfaceHolder)
                if (effects.isNotEmpty()) handler.postDelayed(this, FRAME_MS)
            }
        }

        /** Loads the applied pack when it (or its import) changed. */
        private fun reload() {
            val c = this@PackLiveWallpaper
            val pack = DataPacks.livePack(c)
            val key = pack?.let { "$it@${DataPacks.stamp(c, it)}" }
            if (key == loadedKey) return
            loadedKey = key
            backdrop = pack?.let {
                BitmapFactory.decodeFile(DataPacks.file(c, it, "wallpaper/home.webp").path)
            }
            effects = pack?.let { LiveEffect.parse(DataPacks.liveJson(c, it)) } ?: emptyList()
            colors = backdrop?.let { WallpaperColors.fromBitmap(it) }
            notifyColorsChanged()
        }

        override fun onVisibilityChanged(visible: Boolean) {
            showing = visible
            if (visible) reload()
            update()
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            surfaceReady = width > 0 && height > 0
            reload()
            update()
        }

        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) { if (surfaceReady) draw(holder) }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            surfaceReady = false
            handler.removeCallbacks(frame)
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            showing = false; surfaceReady = false
            handler.removeCallbacks(frame)
            super.onDestroy()
        }

        override fun onComputeColors(): WallpaperColors? = colors

        private fun update() {
            handler.removeCallbacks(frame)
            if (showing && surfaceReady) handler.post(frame)
        }

        private fun draw(holder: SurfaceHolder) {
            if (!holder.surface.isValid) return
            val canvas = runCatching { holder.lockHardwareCanvas() }.getOrNull() ?: return
            try {
                val w = canvas.width.toFloat(); val h = canvas.height.toFloat()
                val bg = backdrop
                if (bg != null) IllustratedWallpaperArt.draw(canvas, bg, w, h, paint) else canvas.drawColor(0xFF20302A.toInt())
                val t = (SystemClock.uptimeMillis() - createdAt) / 1000f
                effects.forEach { it.draw(canvas, w, h, t) }
            } finally {
                runCatching { holder.unlockCanvasAndPost(canvas) }
            }
        }
    }

    companion object {
        private const val FRAME_MS = 66L
    }
}

/** One live.json effect. */
class LiveEffect private constructor(
    private val type: String, private val shape: String, private val count: Int, private val area: FloatArray,
    color: Int, private val size: Float, private val period: Float,
) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    private val baseAlpha = android.graphics.Color.alpha(color)
    private val path = Path()

    companion object {
        private val TYPES = setOf("twinkle", "drift", "fall", "rise", "rain")
        private val SHAPES = setOf("star", "dot", "petal", "bird")
        private const val MAX_EFFECTS = 8
        private const val MAX_PARTICLES = 120

        private val STAR = Path().apply {
            moveTo(0f, -1f); quadTo(.12f, -.12f, 1f, 0f); quadTo(.12f, .12f, 0f, 1f)
            quadTo(-.12f, .12f, -1f, 0f); quadTo(-.12f, -.12f, 0f, -1f); close()
        }
        private val PETAL = Path().apply {
            moveTo(0f, -1f); cubicTo(.9f, -.6f, .7f, .7f, 0f, 1f); cubicTo(-.7f, .7f, -.9f, -.6f, 0f, -1f); close()
        }

        /** Parses live.json; returns no effects for anything it cannot read. */
        fun parse(json: String?): List<LiveEffect> {
            val a = runCatching { JSONObject(json ?: return emptyList()).getJSONArray("effects") }.getOrNull() ?: return emptyList()
            var budget = MAX_PARTICLES
            val out = mutableListOf<LiveEffect>()
            for (i in 0 until minOf(a.length(), MAX_EFFECTS)) {
                val o = a.optJSONObject(i) ?: continue
                val type = o.optString("type").takeIf { it in TYPES } ?: continue
                val shape = o.optString("shape", if (type == "rain") "line" else "dot").takeIf { it in SHAPES || type == "rain" } ?: continue
                val count = o.optInt("count", 8).coerceIn(1, budget.coerceAtLeast(1))
                if (budget <= 0) break
                budget -= count
                val ar = o.optJSONArray("area")
                val area = FloatArray(4) { k -> (ar?.optDouble(k, if (k < 2) 0.0 else 1.0) ?: if (k < 2) 0.0 else 1.0).toFloat().coerceIn(0f, 1f) }
                val color = NxThemeSpec.parseHex(o.optString("color", "#FFFFFF"))?.let { c ->
                    val alpha = (o.optDouble("alpha", 1.0).coerceIn(0.0, 1.0) * 255).toInt()
                    (c and 0xFFFFFF) or (alpha shl 24)
                } ?: continue
                out += LiveEffect(type, shape, count, area, color, o.optDouble("size", .008).toFloat().coerceIn(.001f, .08f),
                    o.optDouble("period", 6.0).toFloat().coerceIn(.3f, 120f))
            }
            return out
        }
    }

    /** A stable pseudo-random number in [0, 1) for particle i and salt k. */
    private fun r(i: Int, k: Int): Float = ((sin(i * 12.9898f + k * 78.233f) * 43758.547f) % 1f + 1f) % 1f

    fun draw(cv: Canvas, w: Float, h: Float, t: Float) {
        val s = minOf(w, h)
        val left = area[0] * w; val top = area[1] * h
        val aw = (area[2] - area[0]) * w; val ah = (area[3] - area[1]) * h
        for (i in 0 until count) {
            val speed = period * (.75f + r(i, 1) * .5f)
            val phase = (t / speed + r(i, 2)) % 1f
            val sz = s * size * (.6f + r(i, 3) * .8f)
            when (type) {
                "twinkle" -> {
                    val pulse = sin(phase * PI.toFloat())
                    shape(cv, left + aw * r(i, 4), top + ah * r(i, 5), sz * pulse, pulse, 0f)
                }
                "drift" -> {
                    val x = left - aw * .1f + aw * 1.2f * phase
                    val y = top + ah * r(i, 5) + sin(t * .4f + i * 2f) * ah * .08f
                    shape(cv, x, y, sz, 1f, t * 3.2f + i * 1.3f)
                }
                "fall", "rise" -> {
                    val p = if (type == "fall") phase else 1f - phase
                    val x = left + aw * r(i, 4) + sin(t * .9f + i) * s * .02f
                    val y = top - sz * 2 + (ah + sz * 4) * p
                    shape(cv, x, y, sz, if (type == "rise") sin(phase * PI.toFloat()) else 1f, t * .8f + i)
                }
                "rain" -> {
                    val x = left + aw * r(i, 4); val y = top + ah * phase
                    paint.strokeWidth = s * .0025f; paint.alpha = (baseAlpha * .8f).toInt()
                    cv.drawLine(x, y, x - sz * .25f, y + sz, paint)
                }
            }
        }
    }

    private fun shape(cv: Canvas, x: Float, y: Float, sz: Float, fade: Float, spin: Float) {
        if (sz <= 0f || fade <= 0f) return
        paint.alpha = (baseAlpha * fade.coerceIn(0f, 1f)).toInt()
        when (shape) {
            "dot" -> { paint.style = Paint.Style.FILL; cv.drawCircle(x, y, sz, paint) }
            "star", "petal" -> {
                paint.style = Paint.Style.FILL
                val save = cv.save()
                cv.translate(x, y)
                if (shape == "petal") cv.rotate(spin * 57.3f % 360f)
                cv.scale(sz, sz)
                cv.drawPath(if (shape == "star") STAR else PETAL, paint)
                cv.restoreToCount(save)
            }
            "bird" -> {
                paint.style = Paint.Style.STROKE; paint.strokeCap = Paint.Cap.ROUND; paint.strokeWidth = sz * .14f
                val lift = sz * (.25f + .3f * sin(spin))
                path.reset()
                path.moveTo(x - sz, y); path.quadTo(x - sz / 2, y - lift, x, y); path.quadTo(x + sz / 2, y - lift, x + sz, y)
                cv.drawPath(path, paint)
            }
        }
    }
}
