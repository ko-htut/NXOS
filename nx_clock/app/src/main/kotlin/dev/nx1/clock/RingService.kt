package dev.nx1.clock

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.text.format.DateFormat
import java.util.Date

/**
 * Rings an alarm or the finished timer: a foreground service (started by the exact alarm) that plays the sound on the
 * alarm stream (getting louder over 30 s unless turned off), vibrates, and shows a full-screen notification that opens [RingActivity].
 * It stops on Dismiss / Snooze / Stop, or by itself after the ring-time setting (10 min by default).
 */
class RingService : Service() {
    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    /** What is ringing: alarm ids, or null for the timer. */
    private var ringing: IntArray? = null
    private var timer = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_ALARM -> {
                val ids = Alarms.due(this).filter { id -> Alarms.get(this, id) != null }.toIntArray()
                Alarms.schedule(this)  // the next one (a repeating alarm's next day, another alarm)
                if (ids.isEmpty()) return quietStop()
                start(ids, false)
            }
            ACTION_TIMER -> {
                if (Timers.state(this).status != Timers.Status.RUNNING) return quietStop()
                Timers.finished(this)
                start(null, true)
            }
            ACTION_SNOOZE -> { ringing?.let { Alarms.snooze(this, it) }; return stopNow() }
            ACTION_DISMISS -> { ringing?.let { Alarms.dismissed(this, it) }; return stopNow() }
            ACTION_TIMER_ADD -> { Timers.start(this, 60_000); return stopNow() }
            else -> return stopNow()
        }
        return START_NOT_STICKY
    }

    private fun start(ids: IntArray?, isTimer: Boolean) {
        stopSound()
        ringing = ids
        timer = isTimer
        Timers.channels(this)
        val alarms = ids?.toList()?.mapNotNull { Alarms.get(this, it) }.orEmpty()
        val title = if (isTimer) getString(R.string.timer_done) else
            alarms.firstOrNull()?.label?.ifEmpty { null } ?: getString(R.string.alarm)
        current = Ringing(title, isTimer)
        startForeground(NOTIFICATION, notification(title, isTimer), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        val sound = alarms.firstOrNull()?.sound?.let(Uri::parse)
            ?: RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        play(sound)
        if (isTimer || alarms.any { it.vibrate }) {
            getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 700), 0),
                VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        }
        handler.postDelayed({ startService(Intent(this, RingService::class.java).setAction(if (timer) ACTION_STOP else ACTION_DISMISS)) },
            Alarms.ringMinutes(this) * 60_000L)
        listener?.invoke()
    }

    private fun play(uri: Uri) {
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                setDataSource(this@RingService, uri)
                isLooping = true
                if (Alarms.gradual(this@RingService)) setVolume(.15f, .15f)
                prepare(); start()
            }
        }.getOrNull()
        // Gradual volume (setting, on by default): 15 % to full over 30 s.
        if (Alarms.gradual(this)) for (step in 1..10) handler.postDelayed({ val v = .15f + .085f * step; player?.setVolume(v, v) }, step * 3_000L)
    }

    private fun notification(title: String, isTimer: Boolean): Notification {
        val full = PendingIntent.getActivity(this, 10, Intent(this, RingActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        fun action(label: Int, act: String, code: Int) = Notification.Action.Builder(null, getString(label),
            PendingIntent.getService(this, code, Intent(this, RingService::class.java).setAction(act),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)).build()
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(if (isTimer) R.drawable.ic_timer else R.drawable.ic_alarm)
            .setContentTitle(title)
            .setContentText(DateFormat.getTimeFormat(this).format(Date()))
            .setCategory(Notification.CATEGORY_ALARM)
            .setOngoing(true)
            .setFullScreenIntent(full, true)
            .setContentIntent(full)
            .apply {
                if (isTimer) addAction(action(R.string.timer_add_minute, ACTION_TIMER_ADD, 11)).addAction(action(R.string.stop, ACTION_STOP, 12))
                else addAction(Notification.Action.Builder(null, getString(R.string.snooze),  // the minutes don't fit a notification button
                    PendingIntent.getService(this@RingService, 13, Intent(this@RingService, RingService::class.java).setAction(ACTION_SNOOZE),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)).build()).addAction(action(R.string.dismiss, ACTION_DISMISS, 14))
            }
            .build()
    }

    private fun stopSound() {
        handler.removeCallbacksAndMessages(null)
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        getSystemService(Vibrator::class.java)?.cancel()
    }

    /** Started with startForegroundService but nothing to ring (the alarm was deleted): startForeground is still due. */
    private fun quietStop(): Int {
        Timers.channels(this)
        startForeground(NOTIFICATION, Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_alarm).build(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        return stopNow()
    }

    private fun stopNow(): Int {
        stopSound()
        ringing = null
        current = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        getSystemService(NotificationManager::class.java).cancel(NOTIFICATION)
        stopSelf()
        listener?.invoke()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopSound()
        current = null
        super.onDestroy()
    }

    data class Ringing(val title: String, val timer: Boolean)

    companion object {
        const val ACTION_ALARM = "dev.nx1.clock.RING_ALARM"
        const val ACTION_TIMER = "dev.nx1.clock.RING_TIMER"
        const val ACTION_SNOOZE = "dev.nx1.clock.SNOOZE"
        const val ACTION_DISMISS = "dev.nx1.clock.DISMISS"
        const val ACTION_STOP = "dev.nx1.clock.STOP"
        const val ACTION_TIMER_ADD = "dev.nx1.clock.TIMER_ADD"
        const val CHANNEL = "ringing"
        private const val NOTIFICATION = 1

        /** What rings now (null when quiet); [listener] runs when it changes, for [RingActivity]. */
        var current: Ringing? = null
            private set
        var listener: (() -> Unit)? = null

        fun send(c: Context, action: String) = c.startService(Intent(c, RingService::class.java).setAction(action))
    }
}
