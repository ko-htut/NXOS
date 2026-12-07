package dev.nx1.car

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Low-poly BYD Atto 3 (4455 x 1875 x 1615 mm, 2720 mm wheelbase, 1575 mm track), the same model as
 * work/nx-car/bowl-renderer/index.html (ego v2). World: x forward, y left, z up, car centre on the ground.
 * Output: interleaved [x, y, z, nx, ny, nz, material] per vertex, triangles.
 * Materials: 0 paint, 1 glass, 2 tyre, 3 NX mint belt, 4 tail light, 5 black cladding, 6 alloy, 7 LED bar.
 */
object Atto3Mesh {
    const val STRIDE = 7

    fun build(): FloatArray {
        val out = ArrayList<Float>(60_000)
        fun tri(a0: FloatArray, b0: FloatArray, c0: FloatArray, m: Int, center: FloatArray) {
            var b = b0; var c = c0; val a = a0
            val u = floatArrayOf(b[0] - a[0], b[1] - a[1], b[2] - a[2])
            val w = floatArrayOf(c[0] - a[0], c[1] - a[1], c[2] - a[2])
            var n = floatArrayOf(u[1] * w[2] - u[2] * w[1], u[2] * w[0] - u[0] * w[2], u[0] * w[1] - u[1] * w[0])
            val len = sqrt(n[0] * n[0] + n[1] * n[1] + n[2] * n[2])
            if (len < 1e-9f) return
            n = floatArrayOf(n[0] / len, n[1] / len, n[2] / len)
            val cen = FloatArray(3) { (a[it] + b[it] + c[it]) / 3f }
            if (n[0] * (cen[0] - center[0]) + n[1] * (cen[1] - center[1]) + n[2] * (cen[2] - center[2]) < 0) {
                n = floatArrayOf(-n[0], -n[1], -n[2]); val t = b; b = c; c = t
            }
            for (p in arrayOf(a, b, c)) { out += p[0]; out += p[1]; out += p[2]; out += n[0]; out += n[1]; out += n[2]; out += m.toFloat() }
        }
        fun quad(a: FloatArray, b: FloatArray, c: FloatArray, d: FloatArray, m: Int, center: FloatArray) {
            tri(a, b, c, m, center); tri(a, c, d, m, center)
        }
        fun p(x: Float, y: Float, z: Float) = floatArrayOf(x, y, z)
        fun box(mn: FloatArray, mx: FloatArray, m: Int) {
            val c = FloatArray(3) { (mn[it] + mx[it]) / 2 }
            fun v(i: Int, j: Int, k: Int) = p(if (i == 0) mn[0] else mx[0], if (j == 0) mn[1] else mx[1], if (k == 0) mn[2] else mx[2])
            quad(v(0,0,0), v(1,0,0), v(1,1,0), v(0,1,0), m, c); quad(v(0,0,1), v(1,0,1), v(1,1,1), v(0,1,1), m, c)
            quad(v(0,0,0), v(1,0,0), v(1,0,1), v(0,0,1), m, c); quad(v(0,1,0), v(1,1,0), v(1,1,1), v(0,1,1), m, c)
            quad(v(0,0,0), v(0,1,0), v(0,1,1), v(0,0,1), m, c); quad(v(1,0,0), v(1,1,0), v(1,1,1), v(1,0,1), m, c)
        }

        // [x, half width, z bottom, z belt, z roof, roof half width], rear -> front
        val k = arrayOf(
            floatArrayOf(-2.23f, .82f, .40f, .80f, .82f, .55f), floatArrayOf(-2.15f, .90f, .30f, .96f, 1.30f, .58f),
            floatArrayOf(-2.00f, .93f, .24f, 1.00f, 1.50f, .64f), floatArrayOf(-1.70f, .94f, .22f, 1.01f, 1.585f, .68f),
            floatArrayOf(-0.60f, .94f, .20f, 1.01f, 1.615f, .70f), floatArrayOf(0.40f, .94f, .20f, 1.00f, 1.60f, .70f),
            floatArrayOf(0.80f, .94f, .20f, .99f, 1.50f, .68f), floatArrayOf(1.10f, .935f, .21f, .97f, 1.22f, .64f),
            floatArrayOf(1.40f, .93f, .22f, .95f, 1.00f, .62f), floatArrayOf(1.85f, .91f, .25f, .88f, .90f, .60f),
            floatArrayOf(2.12f, .86f, .30f, .78f, .79f, .56f), floatArrayOf(2.23f, .78f, .38f, .68f, .69f, .52f),
        )
        val s = ArrayList<FloatArray>()
        for (i in 0 until k.size - 1) {
            val a = k[i]; val b = k[i + 1]
            val n = max(1, ((b[0] - a[0]) / 0.08f).roundToInt())
            for (j in 0 until n) s += FloatArray(6) { a[it] + (b[it] - a[it]) * j / n }
        }
        s += k.last()
        val wx = floatArrayOf(-1.36f, 1.36f); val wr = .36f; val ar = .43f; val wy = .80f; val whw = .11f
        fun arch(x: Float): Float {
            var z = 0f
            for (w in wx) { val dx = x - w; if (abs(dx) < ar) z = max(z, wr + sqrt(ar * ar - dx * dx)) }
            return z
        }
        val c = p(0f, 0f, .8f)
        for (i in 0 until s.size - 1) {
            val (x0, w0, b0, l0, r0, rw0) = s[i].let { Six(it) }
            val (x1, w1, b1, l1, r1, rw1) = s[i + 1].let { Six(it) }
            val bot0 = max(b0, arch(x0)); val bot1 = max(b1, arch(x1))
            val cl0 = min(bot0 + .13f, l0 - .15f); val cl1 = min(bot1 + .13f, l1 - .15f)
            for (sg in floatArrayOf(1f, -1f)) {
                quad(p(x0, sg*w0, bot0), p(x1, sg*w1, bot1), p(x1, sg*w1, cl1), p(x0, sg*w0, cl0), 5, c)
                quad(p(x0, sg*w0, cl0), p(x1, sg*w1, cl1), p(x1, sg*w1, l1 - .05f), p(x0, sg*w0, l0 - .05f), 0, c)
                quad(p(x0, sg*w0, l0 - .05f), p(x1, sg*w1, l1 - .05f), p(x1, sg*w1, l1), p(x0, sg*w0, l0), 3, c)
                val glass = if (r0 - l0 > .12f && r1 - l1 > .12f) 1 else 0
                quad(p(x0, sg*w0, l0), p(x1, sg*w1, l1), p(x1, sg*rw1, r1), p(x0, sg*rw0, r0), glass, c)
            }
            val xm = (x0 + x1) / 2
            val roofMat = if ((xm > .78f && xm < 1.42f) || xm < -1.98f) 1 else 0
            quad(p(x0, rw0, r0), p(x1, rw1, r1), p(x1, -rw1, r1), p(x0, -rw0, r0), roofMat, c)
        }
        Six(s.first()).let { (x, w, b, l, r, rw) ->                               // rear: cladding, tail light, hatch
            quad(p(x, w, b), p(x, -w, b), p(x, -w, b + .16f), p(x, w, b + .16f), 5, c)
            quad(p(x, w, b + .16f), p(x, -w, b + .16f), p(x, -w, l - .16f), p(x, w, l - .16f), 0, c)
            quad(p(x, w, l - .16f), p(x, -w, l - .16f), p(x, -w, l - .08f), p(x, w, l - .08f), 4, c)
            quad(p(x, w, l - .08f), p(x, -w, l - .08f), p(x, -w, l), p(x, w, l), 0, c)
            quad(p(x, w, l), p(x, -w, l), p(x, -rw, r), p(x, rw, r), 0, c)
        }
        Six(s.last()).let { (x, w, b, l, r, rw) ->                                // nose: grille, LED bar
            quad(p(x, w, b), p(x, -w, b), p(x, -w, b + .14f), p(x, w, b + .14f), 5, c)
            quad(p(x, w, b + .14f), p(x, -w, b + .14f), p(x, -w, l - .10f), p(x, w, l - .10f), 0, c)
            quad(p(x, w, l - .10f), p(x, -w, l - .10f), p(x, -w, l - .065f), p(x, w, l - .065f), 7, c)
            quad(p(x, w, l - .065f), p(x, -w, l - .065f), p(x, -w, l), p(x, w, l), 0, c)
            quad(p(x, w, l), p(x, -w, l), p(x, -rw, r), p(x, rw, r), 0, c)
        }
        box(p(-2.05f, -.86f, .17f), p(2.05f, .86f, .52f), 5)                     // underbody / tubs
        for (sg in floatArrayOf(1f, -1f)) {
            box(p(.78f, if (sg > 0) .93f else -1.10f, .98f), p(.98f, if (sg > 0) 1.10f else -.93f, 1.12f), 0)   // mirrors
            box(p(-1.55f, if (sg > 0) .56f else -.62f, 1.60f), p(.45f, if (sg > 0) .62f else -.56f, 1.66f), 5) // roof rails
        }
        for (x in wx) for (sg in floatArrayOf(1f, -1f)) {                       // wheels: tyre, sidewall, 5-spoke alloy
            val cy = sg * wy; val seg = 20; val cen = p(x, cy, wr)
            fun q(a: Double, rad: Float, y: Float) = p(x + cos(a).toFloat() * rad, y, wr + sin(a).toFloat() * rad)
            val yo = cy + sg * whw; val yi = cy - sg * whw
            for (j in 0 until seg) {
                val a0 = j * 2 * Math.PI / seg; val a1 = (j + 1) * 2 * Math.PI / seg
                quad(q(a0, wr, yi), q(a1, wr, yi), q(a1, wr, yo), q(a0, wr, yo), 2, cen)
                quad(q(a0, wr, yo), q(a1, wr, yo), q(a1, .25f, yo), q(a0, .25f, yo), 2, cen)
                quad(q(a0, .25f, yo), q(a1, .25f, yo), q(a1, .08f, yo), q(a0, .08f, yo), if (j % 4 < 2) 6 else 5, cen)
                tri(p(x, yo, wr), q(a0, .08f, yo), q(a1, .08f, yo), 6, cen)
                tri(p(x, yi, wr), q(a0, wr, yi), q(a1, wr, yi), 2, cen)
            }
        }
        return out.toFloatArray()
    }

    /** Destructuring helper for a 6-value profile station. */
    private class Six(val v: FloatArray) {
        operator fun component1() = v[0]; operator fun component2() = v[1]; operator fun component3() = v[2]
        operator fun component4() = v[3]; operator fun component5() = v[4]; operator fun component6() = v[5]
    }
}
