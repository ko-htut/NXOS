package dev.nx1.quickstep

import android.animation.ValueAnimator
import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Binder
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.os.Parcelable
import android.util.Log
import android.view.SurfaceControl
import android.view.animation.PathInterpolator
import kotlin.math.max
import kotlin.math.min

/**
 * Swipe-up from the NX handle with the app window following the finger: WM Shell's recents transition.
 *
 *   IRecentTasks.startRecentsTransition(PendingIntent, Intent, Bundle, WCT, IApplicationThread, runner) = 6
 *   IRecentsAnimationRunner.onAnimationStart(controller, apps[], wallpapers[], Rect, Bundle, TransitionInfo) = 3
 *   IRecentsAnimationRunner.onAnimationCanceled(int[], TaskSnapshot[]) = 2
 *   IRecentsAnimationController.finish(boolean toRecents, boolean userLeaveHint, IResultReceiver) = 2
 * (ids read from the live NX1 SystemUI/Shell, 2026-11-24)
 *
 * The recents activity of the transition is NX Recents. Finishing "to recents" brings it to the top; for a
 * swipe to Home it is told to hand straight over to Home.
 */
object SwipeGesture {
    private const val TAG = NxQuickstepService.TAG
    private const val RECENT_TASKS = "com.android.wm.shell.recents.IRecentTasks"
    private const val RUNNER = "com.android.wm.shell.recents.IRecentsAnimationRunner"
    private const val CONTROLLER = "com.android.wm.shell.recents.IRecentsAnimationController"
    private const val START_RECENTS_TRANSITION = 6
    private const val RUNNER_ON_START = 3
    private const val RUNNER_ON_CANCELED = 2
    private const val CONTROLLER_FINISH = 2
    private const val MODE_CLOSING = 1
    private const val ACTIVITY_TYPE_HOME = 2

    enum class End { HOME, RECENTS, CANCEL }

    private val main = Handler(Looper.getMainLooper())
    private val emphasized = PathInterpolator(0.2f, 0f, 0f, 1f)

    private var active = false

    /** A swipe transition is in progress (NX Recents keeps its content hidden meanwhile). */
    val running: Boolean get() = active
    private var controller: IBinder? = null
    private var leashes: List<Pair<SurfaceControl, Rect>> = emptyList()
    private var closingPackage: String? = null
    private var progress = 0f
    private var pendingEnd: End? = null
    private var screenW = 1
    private var screenH = 1
    private var appContext: Context? = null

    /** Finger left the slop zone going up: start the transition (the app keeps drawing, now in a leash). */
    fun start(context: Context) {
        if (active) return
        appContext = context.applicationContext
        val recentTasks = SystemUi.binders[RECENT_TASKS] ?: run { Log.w(TAG, "no IRecentTasks"); return }
        active = true
        controller = null
        leashes = emptyList()
        progress = 0f
        pendingEnd = null
        context.resources.displayMetrics.let { screenW = it.widthPixels; screenH = it.heightPixels }
        HomeBackdrop.load(appContext!!)

        val intent = Intent(context, RecentsActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // Shell (uid 1000) sends this PendingIntent; Android 14+ also needs the creator (us, holding
        // START_ACTIVITIES_FROM_BACKGROUND) to opt in, or the start is BAL-blocked and Shell cancels the gesture.
        val creatorOptions = ActivityOptions.makeBasic().apply {
            setPendingIntentCreatorBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
        }.toBundle()
        // CANCEL_CURRENT: the creator BAL mode is recorded only when the PendingIntent record is created, so an
        // older record (made without it) must not be reused.
        val pending = PendingIntent.getActivity(context, 1, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_CANCEL_CURRENT, creatorOptions)
        val options = ActivityOptions.makeBasic().apply {
            setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
            runCatching { javaClass.getMethod("setTransientLaunch").invoke(this) }
                .onFailure { Log.w(TAG, "setTransientLaunch unavailable", it) }
        }.toBundle()
        val appThread = runCatching {
            val at = Class.forName("android.app.ActivityThread")
            val thread = at.getMethod("currentActivityThread").invoke(null)
            val app = at.getMethod("getApplicationThread").invoke(thread)
            app.javaClass.getMethod("asBinder").invoke(app) as IBinder
        }.getOrNull()

        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(RECENT_TASKS)
            data.writeTypedObject(pending, 0)
            data.writeTypedObject(intent, 0)
            data.writeTypedObject(options, 0)
            data.writeInt(0) // WindowContainerTransaction: none
            data.writeStrongBinder(appThread)
            data.writeStrongBinder(runner)
            recentTasks.transact(START_RECENTS_TRANSITION, data, reply, 0)
            Log.i(TAG, "recents transition requested")
        } catch (e: Exception) {
            Log.e(TAG, "startRecentsTransition failed", e)
            active = false
        } finally {
            data.recycle(); reply.recycle()
        }
    }

    /** 0 = app full screen, 1 = app shrunk to about half. */
    fun update(fraction: Float) {
        if (!active) return
        progress = fraction.coerceIn(0f, 1.2f)
        apply(progress, 1f)
    }

    fun end(how: End) {
        if (!active) return
        if (controller == null) {
            pendingEnd = how // runner not started yet; finish as soon as it is
            return
        }
        animateOut(how)
    }

    private fun animateOut(how: End) {
        if (how == End.HOME) {
            val icon = closingPackage?.let { iconBounds(it) }
            Log.i(TAG, "home: $closingPackage icon=$icon")
            if (icon != null && leashes.isNotEmpty()) {
                animateIntoIcon(icon)
                return
            }
        }
        val from = progress
        val to = when (how) { End.HOME -> 1.6f; End.RECENTS -> 0.82f; End.CANCEL -> 0f }
        val fadeTo = if (how == End.HOME) 0f else 1f
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = if (how == End.HOME) 260 else 300
            interpolator = emphasized
            addUpdateListener {
                val t = it.animatedValue as Float
                apply(from + (to - from) * t, 1f + (fadeTo - 1f) * t)
            }
            doOnEnd { finish(how) }
            start()
        }
    }

    private fun ValueAnimator.doOnEnd(block: () -> Unit) = addListener(object : android.animation.AnimatorListenerAdapter() {
        override fun onAnimationEnd(animation: android.animation.Animator) = block()
    })

    /** The app's icon on the visible NX Home page or dock, in screen pixels, or null. */
    private fun iconBounds(packageName: String): Rect? = runCatching {
        val ctx = appContext ?: return null
        val out = ctx.contentResolver.call(
            android.net.Uri.parse("content://dev.nx1.home.iconbounds"), "bounds", packageName, null,
        )
        val r = out?.getIntArray("rect") ?: return null
        Rect(r[0], r[1], r[2], r[3]).takeIf { it.width() > 0 && it.height() > 0 }
    }.onFailure { Log.w(TAG, "icon bounds for $packageName failed", it) }.getOrNull()

    /**
     * Home: the window keeps its current shrink, then crops to a square, shrinks onto the app's NX Home icon and
     * fades into it (the icon is drawn by NX Home underneath; NX Recents stays invisible during the swipe).
     */
    private fun animateIntoIcon(icon: Rect) {
        val p0 = progress
        val s0 = max(0.12f, 1f - 0.5f * min(p0, 1.6f))
        val lift0 = screenH * 0.18f * p0
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 340
            interpolator = emphasized
            addUpdateListener {
                val t = it.animatedValue as Float
                val tx = SurfaceControl.Transaction()
                for ((leash, bounds) in leashes) {
                    val w = bounds.width().toFloat()
                    val h = bounds.height().toFloat()
                    val side = min(w, h)
                    val cropTop = (h - side) / 2f * t
                    val cropBottom = h - (h - side) / 2f * t
                    val sF = icon.width() / side
                    val scale = s0 + (sF - s0) * t
                    val x0 = bounds.left + (w - w * s0) / 2f
                    val y0 = bounds.top + (h - h * s0) / 2f - lift0
                    val xF = icon.left.toFloat() - (w - side) / 2f * sF
                    val yF = icon.top.toFloat() - (h - side) / 2f * sF
                    tx.setCrop(leash, Rect(0, cropTop.toInt(), w.toInt(), cropBottom.toInt()))
                    tx.setScale(leash, scale, scale)
                    tx.setPosition(leash, x0 + (xF - x0) * t, y0 + (yF - y0) * t)
                    tx.setAlpha(leash, if (t < 0.7f) 1f else 1f - (t - 0.7f) / 0.3f)
                    val r0 = 22f * (screenW / 360f)
                    val rF = icon.width() * 0.3f
                    setCornerRadius(tx, leash, (r0 + (rF - r0) * t) / scale)
                }
                tx.apply()
            }
            doOnEnd { finish(End.HOME) }
            start()
        }
    }

    /** Scale the app around the screen centre and lift it with the gesture. */
    private fun apply(p: Float, alpha: Float) {
        if (leashes.isEmpty()) return
        val scale = max(0.12f, 1f - 0.5f * min(p, 1.6f))
        val lift = screenH * 0.18f * p
        val tx = SurfaceControl.Transaction()
        for ((leash, bounds) in leashes) {
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat()
            tx.setScale(leash, scale, scale)
            tx.setPosition(leash, bounds.left + (w - w * scale) / 2f, bounds.top + (h - h * scale) / 2f - lift)
            tx.setAlpha(leash, alpha)
            setCornerRadius(tx, leash, 22f * (screenW / 360f) * min(1f, p * 4f) / scale)
        }
        tx.apply()
    }

    private fun setCornerRadius(tx: SurfaceControl.Transaction, leash: SurfaceControl, radius: Float) {
        runCatching {
            tx.javaClass.getMethod("setCornerRadius", SurfaceControl::class.java, java.lang.Float.TYPE)
                .invoke(tx, leash, radius)
        }
    }

    private fun finish(how: End) {
        val ctrl = controller
        active = false
        controller = null
        if (how == End.HOME) NxRecents.goHomeOnNextOpen = true
        if (how == End.RECENTS) NxRecents.dismissOnNextOpen = false
        if (how == End.RECENTS) main.post { NxRecents.reveal() }
        if (ctrl != null) {
            val data = Parcel.obtain()
            val reply = Parcel.obtain()
            try {
                data.writeInterfaceToken(CONTROLLER)
                data.writeBoolean(how != End.CANCEL) // true: the recents activity (NX Recents) comes to top
                data.writeBoolean(how != End.CANCEL) // user leave hint for the app
                data.writeStrongBinder(null)
                ctrl.transact(CONTROLLER_FINISH, data, reply, 0)
            } catch (e: Exception) {
                Log.e(TAG, "recents finish failed", e)
            } finally {
                data.recycle(); reply.recycle()
            }
        }
        leashes = emptyList()
        Log.i(TAG, "recents transition finished: $how")
        if (how == End.CANCEL) {
            // Shell reorders the app to top and then the (standard-type) recents task above it again;
            // NX Recents steps aside so the app is what stays on screen.
            NxRecents.dismissOnNextOpen = true
            main.post { NxRecents.hide() }
        }
        if (how == End.HOME) {
            // NX Recents may already be resumed by the transient launch; go Home from here as well.
            // Start Home first, then let NX Recents go: finishing it first briefly resumed the app below it,
            // which flashed the app again just before Home (audit round 7).
            appContext?.let { ctx ->
                main.post {
                    NxRecents.goHomeOnNextOpen = false
                    SystemTasks.goHome(ctx)
                    main.postDelayed({ NxRecents.hide() }, 400)
                }
            }
        }
    }

    // ------------------------------------------------------------------ runner

    @Suppress("UNCHECKED_CAST")
    private val targetCreator: Parcelable.Creator<Any> by lazy {
        Class.forName("android.view.RemoteAnimationTarget").getField("CREATOR").get(null) as Parcelable.Creator<Any>
    }

    private val runner = object : Binder(RUNNER) {
        override fun getInterfaceDescriptor() = RUNNER

        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code == INTERFACE_TRANSACTION) { reply?.writeString(RUNNER); return true }
            if (code < FIRST_CALL_TRANSACTION || code > LAST_CALL_TRANSACTION) return super.onTransact(code, data, reply, flags)
            data.enforceInterface(RUNNER)
            when (code) {
                RUNNER_ON_START -> {
                    val ctrl = data.readStrongBinder()
                    val apps = runCatching { data.createTypedArray(targetCreator) }.getOrNull() ?: emptyArray()
                    val closing = apps.mapNotNull { target -> leashOf(target) }
                    val pkg = apps.firstNotNullOfOrNull { target -> closingPackageOf(target) }
                    Log.i(TAG, "recents transition started: ${apps.size} targets, ${closing.size} closing")
                    main.post {
                        controller = ctrl
                        leashes = closing
                        closingPackage = pkg
                        if (!active) {
                            // The finger already let go and the end was handled; just cancel cleanly.
                            controller = ctrl; active = true; finish(End.CANCEL); return@post
                        }
                        pendingEnd?.let { pendingEnd = null; animateOut(it) } ?: apply(progress, 1f)
                    }
                }
                RUNNER_ON_CANCELED -> main.post {
                    Log.i(TAG, "recents transition canceled by Shell")
                    active = false; controller = null; leashes = emptyList()
                }
            }
            if (flags and FLAG_ONEWAY == 0) reply?.writeNoException()
            return true
        }
    }

    /** RemoteAnimationTarget.taskInfo.baseActivity of the closing app. */
    private fun closingPackageOf(target: Any): String? = runCatching {
        val cls = target.javaClass
        if (cls.getField("mode").getInt(target) != MODE_CLOSING || isHome(target)) return null
        val info = cls.getField("taskInfo").get(target) as? android.app.TaskInfo ?: return null
        (info.baseActivity ?: info.topActivity)?.packageName
    }.getOrNull()

    /** Home itself (swipe started on NX Home) is never shrunk: it would be left floating over NX Recents. */
    private fun isHome(target: Any): Boolean = runCatching {
        val info = target.javaClass.getField("taskInfo").get(target) ?: return false
        val field = Class.forName("android.app.TaskInfo").getDeclaredField("topActivityType")
        field.isAccessible = true
        field.getInt(info) == ACTIVITY_TYPE_HOME
    }.getOrDefault(false)

    private fun leashOf(target: Any): Pair<SurfaceControl, Rect>? = runCatching {
        val cls = target.javaClass
        val mode = cls.getField("mode").getInt(target)
        if (mode != MODE_CLOSING || isHome(target)) return null
        val leash = cls.getField("leash").get(target) as SurfaceControl
        val bounds = (cls.getField("screenSpaceBounds").get(target) as? Rect) ?: Rect(0, 0, screenW, screenH)
        leash to Rect(bounds)
    }.onFailure { Log.w(TAG, "bad RemoteAnimationTarget", it) }.getOrNull()
}
