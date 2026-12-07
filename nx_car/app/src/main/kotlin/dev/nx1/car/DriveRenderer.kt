package dev.nx1.car

import android.graphics.Rect
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.opengl.Matrix
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/**
 * Draws the NX Drive View on the Android Auto map surface with GLES 3 on its own thread.
 * v0 scene: the Atto 3 model on a neutral NX grid (no invented roads: map data comes later from OSM + GPS).
 */
class DriveRenderer : SurfaceCallback {
    private data class View(val name: String, val yaw: Float, val pitch: Float, val dist: Float, val tx: Float, val tz: Float, val fov: Float)
    private val views = listOf(
        View("Game", 180f, 26f, 13f, 0.2f, 0.3f, 60f),          // high third-person
        View("Chase", 180f, 13f, 8f, 1.2f, 0.2f, 55f),          // Tesla-like low chase
        View("Top", 180f, 89f, 15f, 0f, 0f, 55f),
    )
    private var viewIndex = 0
    val viewName: String get() = views[viewIndex].name
    fun nextView() { viewIndex = (viewIndex + 1) % views.size }

    private val thread = HandlerThread("nx-drive-gl").apply { start() }
    private val gl = Handler(thread.looper)
    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var context: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var width = 0; private var height = 0
    @Volatile private var visible: Rect? = null
    private var running = false
    // eased camera
    private var cYaw = 180f; private var cPitch = 26f; private var cDist = 13f; private var cTx = 0.2f; private var cTz = 0.3f; private var cFov = 60f
    private var lastFrame = 0L

    private var egoProg = 0; private var groundProg = 0
    private var egoVao = 0; private var egoCount = 0; private var groundVao = 0

    override fun onSurfaceAvailable(container: SurfaceContainer) {
        val surface = container.surface ?: return
        gl.post { setup(surface, container.width, container.height) }
    }
    override fun onVisibleAreaChanged(visibleArea: Rect) { visible = Rect(visibleArea) }
    override fun onStableAreaChanged(stableArea: Rect) {}
    override fun onSurfaceDestroyed(container: SurfaceContainer) { gl.post { release() } }
    fun shutdown() { gl.post { release(); thread.quitSafely() } }

    private fun setup(surface: Surface, w: Int, h: Int) {
        release()
        width = w; height = h
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val ver = IntArray(2); EGL14.eglInitialize(display, ver, 0, ver, 1)
        val attrs = intArrayOf(EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_DEPTH_SIZE, 16, EGL14.EGL_RENDERABLE_TYPE, 0x40 /* EGL_OPENGL_ES3_BIT_KHR */, EGL14.EGL_NONE)
        val cfgs = arrayOfNulls<EGLConfig>(1); val n = IntArray(1)
        EGL14.eglChooseConfig(display, attrs, 0, cfgs, 0, 1, n, 0)
        if (n[0] == 0) { Log.e(TAG, "no ES3 config"); return }
        context = EGL14.eglCreateContext(display, cfgs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0)
        eglSurface = EGL14.eglCreateWindowSurface(display, cfgs[0], surface, intArrayOf(EGL14.EGL_NONE), 0)
        EGL14.eglMakeCurrent(display, eglSurface, eglSurface, context)
        egoProg = program(EGO_VS, EGO_FS); groundProg = program(GROUND_VS, GROUND_FS)
        egoVao = vao(Atto3Mesh.build(), egoProg, intArrayOf(3, 3, 1), arrayOf("aPos", "aNor", "aMat")).also { egoCount = it.second }.first
        val g = 400f
        groundVao = vao(floatArrayOf(-g, -g, 0f, g, -g, 0f, g, g, 0f, -g, -g, 0f, g, g, 0f, -g, g, 0f), groundProg, intArrayOf(3), arrayOf("aPos")).first
        running = true; lastFrame = SystemClock.uptimeMillis()
        gl.post(frame)
    }

    private val frame: Runnable = object : Runnable {
        override fun run() {
            if (!running) return
            draw()
            gl.postDelayed(this, 33)          // ~30 fps is plenty for a head unit and saves the phone's battery
        }
    }

    private fun draw() {
        val now = SystemClock.uptimeMillis(); val e = 1f - exp(-(now - lastFrame) / 180f); lastFrame = now
        val v = views[viewIndex]
        var dy = (v.yaw - cYaw) % 360f; if (dy > 180) dy -= 360; if (dy < -180) dy += 360
        cYaw += dy * e; cPitch += (v.pitch - cPitch) * e; cDist += (v.dist - cDist) * e
        cTx += (v.tx - cTx) * e; cTz += (v.tz - cTz) * e; cFov += (v.fov - cFov) * e

        val r = visible?.takeIf { it.width() > 0 && it.height() > 0 } ?: Rect(0, 0, width, height)
        GLES30.glViewport(0, 0, width, height)
        GLES30.glClearColor(0.035f, 0.045f, 0.055f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        // Render into the area the Android Auto chrome leaves free (GL origin is bottom-left).
        GLES30.glViewport(r.left, height - r.bottom, r.width(), r.height())
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)

        val yaw = Math.toRadians(cYaw.toDouble()); val pitch = Math.toRadians(cPitch.toDouble())
        val eye = floatArrayOf((cTx + cDist * cos(pitch) * cos(yaw)).toFloat(), (cDist * cos(pitch) * sin(yaw)).toFloat(), (cTz + cDist * sin(pitch)).toFloat())
        val up = if (cPitch > 85f) floatArrayOf((-cos(yaw)).toFloat(), (-sin(yaw)).toFloat(), 0f) else floatArrayOf(0f, 0f, 1f)
        val proj = FloatArray(16); val viewM = FloatArray(16); val vp = FloatArray(16)
        Matrix.perspectiveM(proj, 0, cFov, r.width().toFloat() / r.height(), 0.1f, 500f)
        Matrix.setLookAtM(viewM, 0, eye[0], eye[1], eye[2], cTx, 0f, cTz, up[0], up[1], up[2])
        Matrix.multiplyMM(vp, 0, proj, 0, viewM, 0)

        GLES30.glUseProgram(groundProg)
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(groundProg, "uVP"), 1, false, vp, 0)
        GLES30.glUniform3fv(GLES30.glGetUniformLocation(groundProg, "uEye"), 1, eye, 0)
        GLES30.glBindVertexArray(groundVao); GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)

        GLES30.glUseProgram(egoProg)
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(egoProg, "uVP"), 1, false, vp, 0)
        GLES30.glUniform3fv(GLES30.glGetUniformLocation(egoProg, "uEye"), 1, eye, 0)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(egoProg, "uBodyCol"), 0.22f, 0.27f, 0.25f)
        GLES30.glBindVertexArray(egoVao); GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, egoCount)
        EGL14.eglSwapBuffers(display, eglSurface)
    }

    private fun release() {
        running = false
        if (display != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (eglSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, eglSurface)
            if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
            EGL14.eglTerminate(display)
        }
        display = EGL14.EGL_NO_DISPLAY; context = EGL14.EGL_NO_CONTEXT; eglSurface = EGL14.EGL_NO_SURFACE
    }

    private fun program(vs: String, fs: String): Int {
        fun sh(type: Int, src: String) = GLES30.glCreateShader(type).also {
            GLES30.glShaderSource(it, src); GLES30.glCompileShader(it)
            val ok = IntArray(1); GLES30.glGetShaderiv(it, GLES30.GL_COMPILE_STATUS, ok, 0)
            if (ok[0] == 0) Log.e(TAG, "shader: " + GLES30.glGetShaderInfoLog(it))
        }
        return GLES30.glCreateProgram().also {
            GLES30.glAttachShader(it, sh(GLES30.GL_VERTEX_SHADER, vs)); GLES30.glAttachShader(it, sh(GLES30.GL_FRAGMENT_SHADER, fs))
            GLES30.glLinkProgram(it)
        }
    }

    /** Uploads interleaved floats; returns (vao, vertex count). */
    private fun vao(data: FloatArray, prog: Int, sizes: IntArray, names: Array<String>): Pair<Int, Int> {
        val ids = IntArray(1); GLES30.glGenVertexArrays(1, ids, 0); GLES30.glBindVertexArray(ids[0])
        val buf = IntArray(1); GLES30.glGenBuffers(1, buf, 0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, buf[0])
        val fb = ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(data).also { it.position(0) }
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, data.size * 4, fb, GLES30.GL_STATIC_DRAW)
        val stride = sizes.sum() * 4; var off = 0
        for (i in sizes.indices) {
            val loc = GLES30.glGetAttribLocation(prog, names[i])
            if (loc >= 0) { GLES30.glEnableVertexAttribArray(loc); GLES30.glVertexAttribPointer(loc, sizes[i], GLES30.GL_FLOAT, false, stride, off) }
            off += sizes[i] * 4
        }
        return ids[0] to data.size / sizes.sum()
    }

    companion object {
        private const val TAG = "NxDrive"
        // Same lighting model as the Mac renderer's EGO_FS.
        private const val EGO_VS = """#version 300 es
in vec3 aPos; in vec3 aNor; in float aMat;
uniform mat4 uVP;
out vec3 vN; out vec3 vP; flat out int vM;
void main() { vN = aNor; vP = aPos; vM = int(aMat + 0.5); gl_Position = uVP * vec4(aPos, 1.0); }"""
        private const val EGO_FS = """#version 300 es
precision highp float;
in vec3 vN; in vec3 vP; flat in int vM; out vec4 o;
uniform vec3 uEye, uBodyCol;
const vec3 MAT[8] = vec3[8](vec3(0), vec3(0.035, 0.05, 0.06), vec3(0.03), vec3(0.247, 0.725, 0.541),
                            vec3(0.95, 0.10, 0.10), vec3(0.07, 0.075, 0.08), vec3(0.62, 0.64, 0.66), vec3(0.95, 0.97, 1.0));
void main() {
  vec3 n = normalize(vN), L = normalize(vec3(-0.3, 0.4, 0.85)), V = normalize(uEye - vP), H = normalize(L + V);
  vec3 base = vM == 0 ? uBodyCol : MAT[vM];
  float shin = vM == 1 ? 80.0 : (vM == 0 ? 40.0 : (vM == 6 ? 30.0 : 8.0));
  float ks = vM == 1 ? 0.8 : (vM == 0 ? 0.45 : (vM == 6 ? 0.5 : 0.05));
  vec3 c = base * (0.30 + 0.70 * max(dot(n, L), 0.0)) + ks * pow(max(dot(n, H), 0.0), shin);
  float fres = 1.0 - max(dot(n, V), 0.0);
  if (vM == 1) c += vec3(0.10, 0.14, 0.18) * fres * fres;
  if (vM == 3 || vM == 4 || vM == 7) c = base;
  if (vM == 0) c += vec3(0.247, 0.725, 0.541) * pow(fres, 3.0) * 0.22;
  o = vec4(c, 1.0);
}"""
        // Neutral NX ground: dark surface, faint 2 m grid, mint glow under the car, distance fog. No invented road markings.
        private const val GROUND_VS = """#version 300 es
in vec3 aPos; uniform mat4 uVP; out vec3 vP;
void main() { vP = aPos; gl_Position = uVP * vec4(aPos, 1.0); }"""
        private const val GROUND_FS = """#version 300 es
precision highp float;
in vec3 vP; out vec4 o; uniform vec3 uEye;
void main() {
  vec3 c = vec3(0.07, 0.085, 0.09);
  vec2 g = abs(fract(vP.xy / 2.0 - 0.5) - 0.5) * 2.0;
  float line = 1.0 - smoothstep(0.0, 0.03, min(g.x, g.y));
  c = mix(c, vec3(0.15, 0.30, 0.25), line * 0.35);
  float r = length(vP.xy / vec2(2.6, 1.4));
  c += vec3(0.247, 0.725, 0.541) * 0.10 * exp(-r * r);
  c = mix(c, vec3(0.035, 0.045, 0.055), smoothstep(25.0, 90.0, length(vP.xy - uEye.xy)));
  o = vec4(c, 1.0);
}"""
    }
}
