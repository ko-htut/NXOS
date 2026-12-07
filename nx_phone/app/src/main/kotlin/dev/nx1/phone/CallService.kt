package dev.nx1.phone

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.VideoProfile

/**
 * The in-call service Telecom binds while NX Phone is the default phone app: it keeps the calls, shows an incoming
 * call as a full-screen notification (Answer / Decline), an ongoing call as a notification (Hang up), and opens
 * [InCallActivity].
 */
open class CallService : InCallService() {
    private val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) = changed()
        override fun onDetailsChanged(call: Call, details: Call.Details) = changed()
    }

    /** Turns the screen off while the phone is at the ear (earpiece calls), so a cheek cannot press buttons. */
    private var proximity: PowerManager.WakeLock? = null

    override fun onCreate() { super.onCreate(); instance = this }
    override fun onDestroy() { instance = null; proximity(false); super.onDestroy() }

    override fun onCallAdded(call: Call) {
        // Telecom keeps the call list (getCalls()); a list of our own named "calls" was shadowed by it here, and
        // adding to that read-only list crashed NX Phone on every incoming call.
        call.registerCallback(callback)
        changed()
        // A ringing call shows as a full-screen notification; without notifications (not allowed yet) open the call
        // screen directly, so an incoming call is never missed for want of a screen.
        val notificationsOff = !getSystemService(NotificationManager::class.java).areNotificationsEnabled()
        if (call.details.state != Call.STATE_RINGING || notificationsOff) open(this)
    }

    override fun onCallRemoved(call: Call) {
        call.unregisterCallback(callback)
        changed()
    }

    override fun onCallAudioStateChanged(audioState: CallAudioState) { audio = audioState; updateProximity(); listener?.invoke() }

    private fun changed() {
        notification()
        updateProximity()
        listener?.invoke()
    }

    private fun updateProximity() {
        val state = current()?.details?.state
        val talking = state == Call.STATE_ACTIVE || state == Call.STATE_DIALING || state == Call.STATE_CONNECTING
        proximity(talking && (audio?.route ?: CallAudioState.ROUTE_EARPIECE) == CallAudioState.ROUTE_EARPIECE)
    }

    private fun proximity(on: Boolean) {
        val held = proximity?.isHeld == true
        if (on && !held) {
            val pm = getSystemService(PowerManager::class.java)
            if (pm.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK))
                proximity = pm.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "nxphone:incall").apply { setReferenceCounted(false); acquire() }
        } else if (!on && held) {
            // Wait for the phone to leave the ear before the screen comes back.
            runCatching { proximity?.release(PowerManager.RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY) }
            proximity = null
        }
    }

    private fun notification() {
        val nm = getSystemService(NotificationManager::class.java)
        val call = current()
        if (call == null) { nm.cancel(NOTIFICATION); return }
        nm.createNotificationChannel(NotificationChannel(CHANNEL_INCOMING, getString(R.string.channel_incoming), NotificationManager.IMPORTANCE_HIGH)
            .apply { setSound(null, null) })
        nm.createNotificationChannel(NotificationChannel(CHANNEL_ONGOING, getString(R.string.channel_ongoing), NotificationManager.IMPORTANCE_LOW))
        val ringing = call.details.state == Call.STATE_RINGING
        val number = number(call)
        val title = Calls.name(this, number) ?: number.ifEmpty { getString(R.string.unknown) }
        val screen = PendingIntent.getActivity(this, 0, Intent(this, InCallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        fun action(label: Int, act: String, code: Int) = Notification.Action.Builder(null, getString(label),
            PendingIntent.getBroadcast(this, code, Intent(this, CallActionReceiver::class.java).setAction(act),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)).build()
        val b = Notification.Builder(this, if (ringing) CHANNEL_INCOMING else CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_call)
            .setContentTitle(title)
            .setContentText(getString(if (ringing) R.string.incoming_call else R.string.ongoing_call))
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
            .setContentIntent(screen)
        if (ringing) b.setFullScreenIntent(screen, true).addAction(action(R.string.decline, DECLINE, 1)).addAction(action(R.string.answer, ANSWER, 2))
        else b.setUsesChronometer(call.details.connectTimeMillis > 0).setWhen(call.details.connectTimeMillis).addAction(action(R.string.hang_up, HANG_UP, 3))
        runCatching { nm.notify(NOTIFICATION, b.build()) }
    }

    companion object {
        private const val NOTIFICATION = 7
        private const val CHANNEL_INCOMING = "incoming"
        private const val CHANNEL_ONGOING = "ongoing"
        const val ANSWER = "dev.nx1.phone.ANSWER"
        const val DECLINE = "dev.nx1.phone.DECLINE"
        const val HANG_UP = "dev.nx1.phone.HANG_UP"

        var instance: CallService? = null
            private set
        var audio: CallAudioState? = null
            private set
        /** Runs when a call or the audio route changes (for [InCallActivity]). */
        var listener: (() -> Unit)? = null

        /** The call to show: a ringing one first, else the newest. */
        fun current(): Call? {
            val live = instance?.calls.orEmpty().filter { it.details.state != Call.STATE_DISCONNECTED }
            return live.firstOrNull { it.details.state == Call.STATE_RINGING } ?: live.lastOrNull()
        }

        fun number(call: Call): String = call.details.handle?.schemeSpecificPart.orEmpty()

        fun open(c: Context) = runCatching { c.startActivity(Intent(c, InCallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

        fun answer() = current()?.answer(VideoProfile.STATE_AUDIO_ONLY)
        fun decline() = current()?.reject(false, null)
        fun hangUp() = current()?.disconnect()
        fun mute(on: Boolean) = instance?.setMuted(on)
        fun speaker(on: Boolean) = instance?.setAudioRoute(if (on) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_WIRED_OR_EARPIECE)
    }
}

/** Answer / Decline / Hang up from the call notification (not exported). */
class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        when (intent.action) {
            CallService.ANSWER -> { CallService.answer(); CallService.open(c) }
            CallService.DECLINE -> CallService.decline()
            CallService.HANG_UP -> CallService.hangUp()
        }
    }
}
