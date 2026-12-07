package dev.nx1.messages

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract.PhoneLookup
import android.provider.Telephony
import android.telephony.SmsManager

/** A conversation in the list; [attachment] when its last message has a picture. */
data class Thread(val id: Long, val addresses: List<String>, val snippet: String, val date: Long, val read: Boolean,
                  val attachment: Boolean = false)

/**
 * One message. [type] is Telephony.Sms.MESSAGE_TYPE_* (1 received, 2 sent, 4 sending, 5 failed), which the MMS
 * message boxes share. An MMS has [mms] set, its picture part ids in [images], and [pending] 1 while it downloads,
 * 2 when its download failed (tap to retry).
 */
data class Message(val id: Long, val address: String, val body: String, val date: Long, val type: Int,
                   val mms: Boolean = false, val images: List<Long> = emptyList(), val pending: Int = 0)

/** Pure helpers (unit-tested). */
object Text {
    /** Digits and a leading + only: "+95 9-123" → "+959123". */
    fun normalize(address: String): String {
        val t = address.trim()
        val digits = t.filter { it.isDigit() }
        return if (t.startsWith("+")) "+$digits" else if (digits.isEmpty()) t else digits
    }

    /** Recipients typed in one field: split by , or ; and blank ones dropped. */
    fun recipients(field: String) = field.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }

    /** The thread id from an sms:/smsto: uri's address list, or the address itself. */
    fun addressFrom(uri: Uri?): String = uri?.schemeSpecificPart?.substringBefore('?')?.let { Uri.decode(it) }.orEmpty()
}

/**
 * Telephony provider access and sending for NX Messages. Only the default SMS app may write the provider; while
 * NX Messages is not the default, the system records what it sends, and receiving stays with the default app.
 */
object Sms {
    const val CHANNEL = "messages"
    private val CONVERSATIONS: Uri = Uri.parse("content://mms-sms/conversations?simple=true")
    private val CANONICAL: Uri = Uri.parse("content://mms-sms/canonical-addresses")

    fun isDefault(c: Context) = Telephony.Sms.getDefaultSmsPackage(c) == c.packageName

    fun threads(c: Context): List<Thread> {
        val ids = HashMap<Long, String>()
        runCatching {
            c.contentResolver.query(CANONICAL, arrayOf("_id", "address"), null, null, null)?.use { cur ->
                while (cur.moveToNext()) ids[cur.getLong(0)] = cur.getString(1) ?: ""
            }
        }
        val out = mutableListOf<Thread>()
        runCatching {
            c.contentResolver.query(CONVERSATIONS, arrayOf("_id", "date", "recipient_ids", "snippet", "read", "has_attachment"), null, null, "date DESC")?.use { cur ->
                while (cur.moveToNext()) {
                    val recips = (cur.getString(2) ?: "").split(' ').mapNotNull { it.toLongOrNull()?.let(ids::get) }
                    out += Thread(cur.getLong(0), recips, cur.getString(3) ?: "", cur.getLong(1), cur.getInt(4) == 1, cur.getInt(5) == 1)
                }
            }
        }
        return out
    }

    fun messages(c: Context, threadId: Long): List<Message> {
        val out = mutableListOf<Message>()
        runCatching {
            c.contentResolver.query(Telephony.Sms.CONTENT_URI, arrayOf(Telephony.Sms._ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY,
                Telephony.Sms.DATE, Telephony.Sms.TYPE), "${Telephony.Sms.THREAD_ID}=?", arrayOf(threadId.toString()), "${Telephony.Sms.DATE} ASC")?.use { cur ->
                while (cur.moveToNext()) out += Message(cur.getLong(0), cur.getString(1) ?: "", cur.getString(2) ?: "", cur.getLong(3), cur.getInt(4))
            }
        }
        // Pictures and group texts (MMS) of the same thread, in time order with the texts.
        return (out + Mms.messages(c, threadId)).sortedBy { it.date }
    }

    fun threadId(c: Context, addresses: List<String>): Long =
        runCatching { Telephony.Threads.getOrCreateThreadId(c, addresses.toSet()) }.getOrDefault(-1L)

    private val names = HashMap<String, String?>()

    /** The contact name for a number (cached), else null. */
    fun name(c: Context, address: String): String? = names.getOrPut(address) {
        runCatching {
            c.contentResolver.query(Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(address)),
                arrayOf(PhoneLookup.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()
    }

    fun title(c: Context, addresses: List<String>) = addresses.joinToString(", ") { name(c, it) ?: it }.ifEmpty { "?" }

    fun markRead(c: Context, threadId: Long) {
        if (!isDefault(c)) return
        runCatching {
            c.contentResolver.update(Telephony.Sms.CONTENT_URI, ContentValues().apply { put(Telephony.Sms.READ, 1); put(Telephony.Sms.SEEN, 1) },
                "${Telephony.Sms.THREAD_ID}=? AND ${Telephony.Sms.READ}=0", arrayOf(threadId.toString()))
        }
        Mms.markRead(c, threadId)
    }

    fun deleteThread(c: Context, threadId: Long) = runCatching {
        c.contentResolver.delete(Uri.withAppendedPath(Telephony.Threads.CONTENT_URI, threadId.toString()), null, null) > 0
    }.getOrDefault(false)

    /**
     * Sends [body] to each address. As the default app it records the message first (outbox) and marks it sent or
     * failed when the radio answers ([SentReceiver]); otherwise the system records it.
     */
    fun send(c: Context, addresses: List<String>, body: String) {
        val sms = c.getSystemService(SmsManager::class.java) ?: return
        for (to in addresses) {
            val uri = if (isDefault(c)) runCatching {
                c.contentResolver.insert(Telephony.Sms.Outbox.CONTENT_URI, ContentValues().apply {
                    put(Telephony.Sms.ADDRESS, to); put(Telephony.Sms.BODY, body); put(Telephony.Sms.DATE, System.currentTimeMillis())
                    put(Telephony.Sms.READ, 1); put(Telephony.Sms.SEEN, 1); put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_OUTBOX)
                    put(Telephony.Sms.THREAD_ID, threadId(c, listOf(to)))
                })
            }.getOrNull() else null
            val parts = sms.divideMessage(body)
            val sent = ArrayList<PendingIntent?>()
            parts.forEachIndexed { i, _ ->
                sent += if (uri != null && i == parts.size - 1) PendingIntent.getBroadcast(c, uri.hashCode(),
                    Intent(c, SentReceiver::class.java).setData(uri), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE) else null
            }
            runCatching { sms.sendMultipartTextMessage(to, null, parts, sent, null) }
                .onFailure { uri?.let { u -> setType(c, u, Telephony.Sms.MESSAGE_TYPE_FAILED) } }
        }
    }

    fun setType(c: Context, uri: Uri, type: Int) = runCatching {
        c.contentResolver.update(uri, ContentValues().apply { put(Telephony.Sms.TYPE, type) }, null, null)
    }

    /** A received message (default app only): stored in the inbox and shown as a notification. */
    fun received(c: Context, address: String, body: String, date: Long) {
        val tid = threadId(c, listOf(address))
        runCatching {
            c.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, ContentValues().apply {
                put(Telephony.Sms.ADDRESS, address); put(Telephony.Sms.BODY, body); put(Telephony.Sms.DATE, System.currentTimeMillis())
                put(Telephony.Sms.DATE_SENT, date); put(Telephony.Sms.READ, 0); put(Telephony.Sms.SEEN, 0)
                put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX); put(Telephony.Sms.THREAD_ID, tid)
            })
        }
        notifyMessage(c, tid, address, body)
    }

    /** The new-message notification of a thread (one per thread, replaced by the next message). */
    fun notifyMessage(c: Context, threadId: Long, address: String, body: String) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, c.getString(R.string.channel_messages), NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(c, threadId.toInt(), Intent(c, ConversationActivity::class.java)
            .putExtra(ConversationActivity.EXTRA_THREAD, threadId).putExtra(ConversationActivity.EXTRA_ADDRESS, address),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_message)
            .setContentTitle(name(c, address) ?: address)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setCategory(Notification.CATEGORY_MESSAGE)
            .setContentIntent(open).setAutoCancel(true)
            .build()
        runCatching { nm.notify(threadId.toInt(), n) }
    }
}
