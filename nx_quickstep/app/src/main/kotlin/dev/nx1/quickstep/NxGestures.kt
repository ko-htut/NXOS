package dev.nx1.quickstep

import android.content.BroadcastReceiver
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.database.Cursor
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.util.Log
import kotlin.math.sqrt

/**
 * NX gestures (NX OS 1.2).
 *
 * - Double-tap Home to lock: NX Home calls [NxActionsProvider]; the phone goes to sleep (DEVICE_POWER).
 * - Lift to wake and double-press power for camera: the framework's own gestures (WAKE_GESTURE sensor,
 *   GestureLauncherService); NX only switches their secure settings.
 * - Flip to silence: face down for 1.5 s silences the ringer; lifting it restores the previous mode.
 * - Shake for flashlight: two quick shakes toggle the torch while the screen is on.
 *
 * Double-tap to wake is not offered: the jadard touch driver has the node, but no process may write it on this
 * vendor's SELinux policy.
 */
object NxGestures : SensorEventListener {
    private const val TAG = "NXGestures"
    const val DOUBLE_TAP_SLEEP = "double_tap_sleep"
    const val FLIP_SILENCE = "flip_silence"
    const val SHAKE_TORCH = "shake_torch"

    private val main = Handler(Looper.getMainLooper())
    private var app: Context? = null
    private var sensors: SensorManager? = null
    private var listening = false
    private var screenOn = true

    fun prefs(context: Context): SharedPreferences =
        context.createDeviceProtectedStorageContext().getSharedPreferences("nx_gestures", Context.MODE_PRIVATE)

    fun enabled(context: Context, key: String) = prefs(context).getBoolean(key, key == DOUBLE_TAP_SLEEP)

    fun set(context: Context, key: String, on: Boolean) {
        prefs(context).edit().putBoolean(key, on).apply()
        start(context)
        refresh()
    }

    /** Called once from the always-bound NX Quickstep service. */
    fun start(context: Context) = main.post {
        if (app != null) return@post
        val c = context.applicationContext
        app = c
        sensors = c.getSystemService(SensorManager::class.java)
        screenOn = c.getSystemService(PowerManager::class.java).isInteractive
        c.registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, i: Intent) {
                screenOn = i.action == Intent.ACTION_SCREEN_ON
                refresh()
            }
        }, IntentFilter().apply { addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF) })
        refresh()
    }

    /** The accelerometer runs only while a motion gesture needs it. */
    fun refresh() = main.post {
        val c = app ?: return@post
        val want = enabled(c, FLIP_SILENCE) || (enabled(c, SHAKE_TORCH) && screenOn)
        if (want == listening) return@post
        val s = sensors ?: return@post
        if (want) {
            val accel = s.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return@post
            // A shake must stand out from gravity, but stay below what this accelerometer can report.
            shakeThreshold = minOf(13f, accel.maximumRange * 0.8f - SensorManager.GRAVITY_EARTH).coerceAtLeast(6f)
            listening = s.registerListener(this, accel, SensorManager.SENSOR_DELAY_UI, main)
            Log.i(TAG, "motion on: range=${accel.maximumRange} shake>${shakeThreshold}")
        } else {
            s.unregisterListener(this)
            listening = false
        }
    }

    // ------------------------------------------------------------------ double-tap Home to lock

    fun sleep(context: Context): Boolean = runCatching {
        val pm = context.getSystemService(PowerManager::class.java)
        PowerManager::class.java.getMethod("goToSleep", Long::class.javaPrimitiveType).invoke(pm, SystemClock.uptimeMillis())
        true
    }.onFailure { Log.w(TAG, "sleep", it) }.getOrDefault(false)

    // ------------------------------------------------------------------ motion

    private var faceDownSince = 0L
    private var faceUpSince = 0L
    private var silencedFrom = -1
    private var lastPeak = 0L
    private var peaks = 0
    private var torchCooldown = 0L
    private var shakeThreshold = 13f

    override fun onSensorChanged(e: SensorEvent) {
        val c = app ?: return
        val (x, y, z) = Triple(e.values[0], e.values[1], e.values[2])
        val now = SystemClock.uptimeMillis()
        if (enabled(c, FLIP_SILENCE)) flip(c, z, now)
        if (screenOn && enabled(c, SHAKE_TORCH)) shake(c, sqrt(x * x + y * y + z * z), now)
    }

    private fun flip(c: Context, z: Float, now: Long) {
        val audio = c.getSystemService(AudioManager::class.java)
        if (z < -8.5f) {
            faceUpSince = 0
            if (faceDownSince == 0L) faceDownSince = now
            if (silencedFrom < 0 && now - faceDownSince > 1500 && audio.ringerMode != AudioManager.RINGER_MODE_SILENT) {
                silencedFrom = audio.ringerMode
                setRinger(audio, AudioManager.RINGER_MODE_SILENT)
                buzz(c, 40)
            }
        } else {
            faceDownSince = 0
            if (silencedFrom >= 0 && z > 2f) {
                if (faceUpSince == 0L) faceUpSince = now
                if (now - faceUpSince > 800) {
                    // Restore only if nobody changed the mode while the phone lay face down.
                    if (audio.ringerMode == AudioManager.RINGER_MODE_SILENT) setRinger(audio, silencedFrom)
                    silencedFrom = -1
                    faceUpSince = 0
                }
            }
        }
    }

    private fun shake(c: Context, magnitude: Float, now: Long) {
        if (now < torchCooldown) return
        if (magnitude - SensorManager.GRAVITY_EARTH > shakeThreshold) {
            val gap = now - lastPeak
            if (gap < 150) return
            peaks = if (gap < 700) peaks + 1 else 1
            lastPeak = now
            if (peaks >= 2) {
                Log.i(TAG, "shake detected")
                peaks = 0
                torchCooldown = now + 1500
                toggleTorch(c)
            }
        }
    }

    private var torchOn = false
    private var torchWatched = false

    fun toggleTorch(c: Context) = runCatching {
        val cm = c.getSystemService(CameraManager::class.java)
        if (!torchWatched) {
            cm.registerTorchCallback(object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(id: String, enabled: Boolean) { torchOn = enabled }
            }, main)
            torchWatched = true
        }
        val id = cm.cameraIdList.firstOrNull {
            cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return@runCatching
        cm.setTorchMode(id, !torchOn)
        Log.i(TAG, "torch $id -> ${!torchOn}")
        buzz(c, 30)
    }.onFailure { Log.w(TAG, "torch", it) }

    /** Silent needs DND access through the public API; the internal ringer path does not (same as the volume panel). */
    private fun setRinger(audio: AudioManager, mode: Int) {
        runCatching {
            AudioManager::class.java.getMethod("setRingerModeInternal", Int::class.javaPrimitiveType).invoke(audio, mode)
        }.onFailure { runCatching { audio.ringerMode = mode } }
    }

    private fun buzz(c: Context, ms: Long) = runCatching {
        c.getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    // ------------------------------------------------------------------ framework gestures

    fun liftToWakeSupported(c: Context) =
        c.getSystemService(SensorManager::class.java).getDefaultSensor(23 /* hidden TYPE_WAKE_GESTURE */) != null

    fun liftToWake(c: Context) = Settings.Secure.getInt(c.contentResolver, "wake_gesture_enabled", 0) == 1
    fun setLiftToWake(c: Context, on: Boolean) = Settings.Secure.putInt(c.contentResolver, "wake_gesture_enabled", if (on) 1 else 0)

    fun cameraGestureSupported(c: Context): Boolean {
        val r = android.content.res.Resources.getSystem()
        val id = r.getIdentifier("config_cameraDoubleTapPowerGestureEnabled", "bool", "android")
        return id != 0 && r.getBoolean(id)
    }

    fun cameraGesture(c: Context) = Settings.Secure.getInt(c.contentResolver, "camera_double_tap_power_gesture_disabled", 0) == 0
    fun setCameraGesture(c: Context, on: Boolean) =
        Settings.Secure.putInt(c.contentResolver, "camera_double_tap_power_gesture_disabled", if (on) 0 else 1)
}

/**
 * content://dev.nx1.quickstep.actions: actions NX Home may ask for. Only NX Home is served.
 * call("doubleTapHome") puts the phone to sleep when the gesture is on.
 */
class NxActionsProvider : ContentProvider() {
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (callingPackage != "dev.nx1.home" && callingPackage != "com.android.shell") return null
        val c = context ?: return null
        return when (method) {
            "doubleTapHome" -> if (callingPackage != "dev.nx1.home") null else Bundle().apply {
                putBoolean("done", NxGestures.enabled(c, NxGestures.DOUBLE_TAP_SLEEP) && NxGestures.sleep(c))
            }
            // adb check: `content call --uri content://dev.nx1.quickstep.actions --method torch` (shell only).
            "torch" -> if (callingPackage == "com.android.shell") Bundle().apply {
                putBoolean("done", NxGestures.toggleTorch(c).isSuccess)
            } else null
            else -> null
        }
    }

    // The provider is created with the Quickstep process, so the motion gestures run even before (or without)
    // SystemUI binding NX Quickstep, e.g. right after an app update.
    override fun onCreate(): Boolean {
        context?.let { NxGestures.start(it) }
        return true
    }
    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
}
