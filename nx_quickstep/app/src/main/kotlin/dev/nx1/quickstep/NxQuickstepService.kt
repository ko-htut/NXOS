package dev.nx1.quickstep

import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.util.Log

/**
 * The service SystemUI's LauncherProxyService binds (action QUICKSTEP_SERVICE) in the package named by
 * config_recentsComponentName. It speaks com.android.systemui.shared.recents.ILauncherProxy.
 *
 * Transaction ids were read from the live NX1 SystemUI (versionCode 37) callers, 2026-11-24:
 *   7 onOverviewToggle()                 OverviewProxyRecentsImpl (3-button Recents key)
 *   8 onOverviewShown(boolean)           Recents.showRecentApps
 *   9 onOverviewHidden(boolean, boolean) Recents.hideRecentApps
 *  13 onInitialize(Bundle)               LauncherProxyService.onServiceConnected
 *  17 onSystemUiStateChanged(long, int)  LauncherProxyService.notifySystemUiStateFlags
 *  20 disable(int, int, int, boolean)    TaskbarDelegate.disable
 *  21 onSystemBarAttributesChanged(...)  TaskbarDelegate.onSystemBarAttributesChanged
 * Every other call is accepted and ignored, so a newer SystemUI can't break the binding.
 */
class NxQuickstepService : Service() {
    private val proxy by lazy { LauncherProxy(this) }

    override fun onBind(intent: Intent?): IBinder {
        NxGestures.start(this)
        // SystemUI only binds the active recents provider, and that provider owns the navigation bar.
        NavBar.attach(this)
        // NX Island (prototype): the pill at the camera notch.
        NxIsland.attach(this)
        return proxy
    }

    override fun onUnbind(intent: Intent?): Boolean {
        Log.i(TAG, "SystemUI unbound")
        NavBar.detach()
        NxIsland.detach()
        return false
    }

    override fun onDestroy() {
        NavBar.detach()
        NxIsland.detach()
        super.onDestroy()
    }

    private class LauncherProxy(private val service: NxQuickstepService) : Binder(DESCRIPTOR) {
        private val main = Handler(Looper.getMainLooper())

        override fun getInterfaceDescriptor(): String = DESCRIPTOR

        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code == INTERFACE_TRANSACTION) {
                reply?.writeString(DESCRIPTOR)
                return true
            }
            if (code < FIRST_CALL_TRANSACTION || code > LAST_CALL_TRANSACTION) {
                return super.onTransact(code, data, reply, flags)
            }
            data.enforceInterface(DESCRIPTOR)
            if (code !in QUIET) Log.d(TAG, "ILauncherProxy call $code")
            when (code) {
                ON_OVERVIEW_TOGGLE -> main.post { NxRecents.toggle(service) }
                ON_OVERVIEW_SHOWN -> main.post { NxRecents.show(service) }
                ON_OVERVIEW_HIDDEN -> main.post { NxRecents.hide() }
                ON_INITIALIZE -> {
                    val bundle = if (data.readInt() != 0) Bundle.CREATOR.createFromParcel(data) else null
                    SystemUi.onInitialize(bundle)
                }
                ON_SYSTEM_UI_STATE -> SystemUi.state = data.readLong()
                ON_DISABLE -> {
                    data.readInt() // displayId
                    NavBar.onDisable(data.readInt())
                }
                ON_SYSTEM_BAR_ATTRIBUTES_CHANGED -> {
                    data.readInt() // displayId
                    NavBar.onAppearance(data.readInt())
                }
            }
            if (flags and FLAG_ONEWAY == 0) reply?.writeNoException()
            return true
        }
    }

    companion object {
        const val TAG = "NxQuickstep"
        const val DESCRIPTOR = "com.android.systemui.shared.recents.ILauncherProxy"
        const val ON_OVERVIEW_TOGGLE = 7
        const val ON_OVERVIEW_SHOWN = 8
        const val ON_OVERVIEW_HIDDEN = 9
        const val ON_INITIALIZE = 13
        const val ON_SYSTEM_UI_STATE = 17
        const val ON_DISABLE = 20 // disable(int displayId, int state1, int state2, boolean animate)
        const val ON_SYSTEM_BAR_ATTRIBUTES_CHANGED = 21 // (int displayId, int appearance, ...)
        private val QUIET = setOf(ON_SYSTEM_UI_STATE, ON_DISABLE, ON_SYSTEM_BAR_ATTRIBUTES_CHANGED, 35)
    }
}

/** What SystemUI handed over. R1 only records it; R2 uses the proxies for gestures. */
object SystemUi {
    @Volatile var state: Long = 0
    @Volatile var binders: Map<String, IBinder> = emptyMap()

    fun onInitialize(bundle: Bundle?) {
        val found = mutableMapOf<String, IBinder>()
        bundle?.keySet()?.forEach { key ->
            runCatching { bundle.getBinder(key) }.getOrNull()?.let { found[key] = it }
        }
        binders = found
        Log.i(NxQuickstepService.TAG, "onInitialize keys=${bundle?.keySet()} binders=${found.keys}")
    }
}
