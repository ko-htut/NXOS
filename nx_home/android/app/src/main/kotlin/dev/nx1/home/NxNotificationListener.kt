package dev.nx1.home

import android.app.Notification
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Tracks which packages have badge-worthy notifications so NX Home can draw
 * notification dots, following Launcher3's rules: group summaries and
 * notifications whose channel disallows badges are ignored.
 *
 * Only package names leave this service; notification content is never read
 * beyond what the filter needs.
 */
class NxNotificationListener : NotificationListenerService() {
    companion object {
        private val main = Handler(Looper.getMainLooper())

        @Volatile
        var badged: Set<String> = emptySet()
            private set

        @Volatile
        var connected = false
            private set

        /** Set by MainActivity on the main thread; called on the main thread. */
        var onChange: (() -> Unit)? = null
    }

    override fun onListenerConnected() {
        connected = true
        refresh()
    }

    override fun onListenerDisconnected() {
        connected = false
        badged = emptySet()
        notifyChange()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?, rankingMap: RankingMap?) = refresh()

    override fun onNotificationRemoved(sbn: StatusBarNotification?, rankingMap: RankingMap?) = refresh()

    override fun onNotificationRankingUpdate(rankingMap: RankingMap?) = refresh()

    private fun refresh() {
        val active = runCatching { activeNotifications }.getOrNull() ?: emptyArray()
        val ranking = runCatching { currentRanking }.getOrNull()
        val scratch = Ranking()
        val next = active.asSequence()
            .filter { (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 }
            .filter { sbn ->
                ranking == null || !ranking.getRanking(sbn.key, scratch) || scratch.canShowBadge()
            }
            .map { it.packageName }
            .toSet()
        if (next != badged) {
            badged = next
            notifyChange()
        }
    }

    private fun notifyChange() {
        main.post { onChange?.invoke() }
    }
}
