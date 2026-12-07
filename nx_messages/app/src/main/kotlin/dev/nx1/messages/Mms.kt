package dev.nx1.messages

import android.app.PendingIntent
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * MMS for NX Messages as the default SMS app: a received notification is stored and downloaded through the system
 * MMS service ([SmsManager.downloadMultimediaMessage]), the retrieved message is stored in the telephony provider
 * (content://mms, its parts and addresses), and a picture with text is sent as an m-send-req
 * ([SmsManager.sendMultimediaMessage]). PDUs are read and written by [Pdu].
 */
object Mms {
    private const val TAG = "NxMms"
    private val MMS: Uri = Telephony.Mms.CONTENT_URI
    const val ADDR_FROM = 0x89
    const val ADDR_TO = 0x97
    const val ADDR_CC = 0x82

    // Message boxes (Telephony.Mms.MESSAGE_BOX_*), the same numbers as the SMS types.
    private const val BOX_INBOX = 1
    private const val BOX_SENT = 2
    private const val BOX_OUTBOX = 4
    private const val BOX_FAILED = 5

    /** A picture's size limit when the carrier gives none (bytes for the whole message). */
    private const val DEFAULT_MAX_SIZE = 300 * 1024

    fun partUri(partId: Long): Uri = Uri.parse("content://mms/part/$partId")

    // -- Reading a conversation -----------------------------------------------------------------------------------------

    /** The MMS of a thread as [Message]s: text and picture part ids; a not-yet-downloaded one is [Message.pending]. */
    fun messages(c: Context, threadId: Long): List<Message> {
        val out = mutableListOf<Message>()
        runCatching {
            c.contentResolver.query(MMS, arrayOf("_id", "date", "msg_box", "m_type", "sub", "sub_cs"),
                "thread_id=?", arrayOf(threadId.toString()), "date ASC")?.use { cur ->
                while (cur.moveToNext()) {
                    val id = cur.getLong(0)
                    val box = cur.getInt(2)
                    val mType = cur.getInt(3)
                    val subject = cur.getString(4)?.takeIf { it.isNotBlank() }
                    val texts = mutableListOf<String>(); val images = mutableListOf<Long>()
                    if (mType != Pdu.NOTIFICATION_IND) parts(c, id).forEach { (partId, type, text) ->
                        when {
                            type == "text/plain" -> text?.let { texts += it }
                            type.startsWith("image/") -> images += partId
                        }
                    }
                    val body = listOfNotNull(subject, texts.joinToString("\n").ifBlank { null }).joinToString("\n")
                    val pending = when {
                        mType != Pdu.NOTIFICATION_IND -> 0
                        id in downloading(c) -> 1
                        else -> 2
                    }
                    out += Message(id, if (box == BOX_INBOX) from(c, id) else "", body, cur.getLong(1) * 1000, box,
                        mms = true, images = images, pending = pending)
                }
            }
        }.onFailure { Log.w(TAG, "read", it) }
        return out
    }

    /** (part id, content type, text) of a message. */
    private fun parts(c: Context, msgId: Long): List<Triple<Long, String, String?>> {
        val out = mutableListOf<Triple<Long, String, String?>>()
        c.contentResolver.query(Uri.parse("content://mms/part"), arrayOf("_id", "ct", "text"), "mid=?", arrayOf(msgId.toString()), "seq ASC")?.use {
            while (it.moveToNext()) out += Triple(it.getLong(0), it.getString(1)?.lowercase() ?: "", it.getString(2))
        }
        return out
    }

    private fun from(c: Context, msgId: Long): String = runCatching {
        c.contentResolver.query(Uri.parse("content://mms/$msgId/addr"), arrayOf("address"), "type=$ADDR_FROM", null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull() ?: ""

    fun markRead(c: Context, threadId: Long) = runCatching {
        c.contentResolver.update(MMS, ContentValues().apply { put("read", 1); put("seen", 1) },
            "thread_id=? AND read=0", arrayOf(threadId.toString()))
    }

    /** A picture part, scaled to about [maxPx] on its long side. */
    fun thumbnail(c: Context, partId: Long, maxPx: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        c.contentResolver.openInputStream(partUri(partId))?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxPx) sample *= 2
        c.contentResolver.openInputStream(partUri(partId))?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
    }.getOrNull()

    // -- Receiving ------------------------------------------------------------------------------------------------------

    private fun prefs(c: Context) = c.getSharedPreferences("mms", Context.MODE_PRIVATE)

    /** A download the MMS service has not answered after this long counts as failed (tap to retry). */
    private const val DOWNLOAD_TIMEOUT_MS = 10 * 60_000L

    /** Messages downloading now: "id:startMillis" entries younger than [DOWNLOAD_TIMEOUT_MS]. */
    fun downloading(c: Context): Set<Long> {
        val now = System.currentTimeMillis()
        return prefs(c).getStringSet("downloads", emptySet())!!.mapNotNull { e ->
            val (id, at) = e.split(':').let { it.getOrNull(0)?.toLongOrNull() to it.getOrNull(1)?.toLongOrNull() }
            id?.takeIf { at != null && now - at < DOWNLOAD_TIMEOUT_MS }
        }.toSet()
    }

    private fun setDownloading(c: Context, id: Long, on: Boolean) {
        val now = System.currentTimeMillis()
        val kept = prefs(c).getStringSet("downloads", emptySet())!!.filter { e ->
            val p = e.split(':'); p.getOrNull(0)?.toLongOrNull() != id && (p.getOrNull(1)?.toLongOrNull()?.let { now - it < DOWNLOAD_TIMEOUT_MS } == true)
        }.toSet()
        prefs(c).edit().putStringSet("downloads", if (on) kept + "$id:$now" else kept).apply()
    }

    /**
     * A WAP push from the radio: an MMS notification is stored (as a "picture message" waiting to download) and the
     * download starts. A repeated notification for the same message is ignored.
     */
    fun onPush(c: Context, data: ByteArray, subId: Int) {
        val pdu = runCatching { Pdu.parse(data) }.getOrElse { Log.w(TAG, "push", it); return }
        if (pdu.type != Pdu.NOTIFICATION_IND || pdu.contentLocation.isNullOrBlank()) return
        val seen = runCatching {
            c.contentResolver.query(MMS, arrayOf("_id"), "ct_l=? OR (tr_id IS NOT NULL AND tr_id=?)",
                arrayOf(pdu.contentLocation, pdu.transactionId ?: "\u0000"), null)?.use { it.count > 0 }
        }.getOrNull() == true
        if (seen) return
        val from = pdu.from ?: ""
        val tid = Sms.threadId(c, listOf(from.ifEmpty { "MMS" }))
        val uri = c.contentResolver.insert(Telephony.Mms.Inbox.CONTENT_URI, ContentValues().apply {
            put("thread_id", tid); put("date", System.currentTimeMillis() / 1000); put("msg_box", BOX_INBOX)
            put("m_type", Pdu.NOTIFICATION_IND); put("read", 0); put("seen", 0)
            put("ct_l", pdu.contentLocation); put("tr_id", pdu.transactionId); put("m_size", pdu.messageSize)
            put("exp", if (pdu.expiryRelative) System.currentTimeMillis() / 1000 + pdu.expiry else pdu.expiry)
            put("v", 0x12); pdu.subject?.let { put("sub", it); put("sub_cs", Pdu.UTF8) }
            put("sub_id", subId)
        }) ?: return
        addAddress(c, uri, from, ADDR_FROM)
        Sms.notifyMessage(c, tid, from, c.getString(R.string.picture_message))
        download(c, uri, pdu.contentLocation, subId)
    }

    /** Downloads a stored notification ([notification] is its content://mms uri). */
    fun download(c: Context, notification: Uri, location: String, subId: Int) {
        val id = notification.lastPathSegment?.toLongOrNull() ?: return
        val file = File(MmsFiles.dir(c), "recv-$id.pdu").apply { delete(); createNewFile() }
        val done = PendingIntent.getBroadcast(c, id.toInt(), Intent(c, MmsDownloadedReceiver::class.java).setData(notification)
            .putExtra(EXTRA_FILE, file.name).putExtra(EXTRA_SUB, subId), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
        setDownloading(c, id, true)
        runCatching {
            smsManager(c, subId).downloadMultimediaMessage(c, location, MmsFiles.uri(c, file), null, done)
        }.onFailure { Log.w(TAG, "download", it); setDownloading(c, id, false) }
    }

    /** Retries the download of a stored notification (a tap on "Tap to download"). */
    fun retry(c: Context, msgId: Long) {
        val uri = Uri.withAppendedPath(MMS, msgId.toString())
        val (location, sub) = runCatching {
            c.contentResolver.query(uri, arrayOf("ct_l", "sub_id"), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) to it.getInt(1) else null
            }
        }.getOrNull() ?: return
        if (!location.isNullOrBlank()) download(c, uri, location, sub)
    }

    /** The download finished: store the message in place of its notification, tell the MMSC, notify. */
    fun onDownloaded(c: Context, notification: Uri, fileName: String, ok: Boolean, subId: Int) {
        val id = notification.lastPathSegment?.toLongOrNull() ?: return
        setDownloading(c, id, false)
        val file = File(MmsFiles.dir(c), fileName)
        try {
            val bytes = if (ok && file.length() > 0) file.readBytes() else null
            val pdu = bytes?.let { runCatching { Pdu.parse(it) }.onFailure { e -> Log.w(TAG, "retrieve", e) }.getOrNull() }
            if (pdu == null || pdu.type != Pdu.RETRIEVE_CONF) { Log.w(TAG, "download failed ok=$ok"); return }
            val tid = c.contentResolver.query(notification, arrayOf("thread_id"), null, null, null)?.use { if (it.moveToFirst()) it.getLong(0) else null }
                ?: Sms.threadId(c, listOf(pdu.from ?: "MMS"))
            val txId = c.contentResolver.query(notification, arrayOf("tr_id"), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
            val stored = store(c, pdu, tid, BOX_INBOX, subId, read = false)
            if (stored != null) c.contentResolver.delete(notification, null, null)
            txId?.let { sendRaw(c, Pdu.notifyResponse(it), subId, null) }
            val text = pdu.parts.filter { it.contentType == "text/plain" }.joinToString("\n") { it.text() }
            Sms.notifyMessage(c, tid, pdu.from ?: "", listOfNotNull(pdu.subject, text.ifBlank { null }).joinToString("\n")
                .ifBlank { c.getString(R.string.picture_message) })
        } finally {
            file.delete()
        }
    }

    /** Stores a retrieved or sent message with its parts and addresses; returns its uri. */
    private fun store(c: Context, pdu: MmsPdu, threadId: Long, box: Int, subId: Int, read: Boolean, to: List<String> = pdu.to): Uri? {
        val target = when (box) { BOX_INBOX -> Telephony.Mms.Inbox.CONTENT_URI; BOX_OUTBOX -> Telephony.Mms.Outbox.CONTENT_URI; else -> Telephony.Mms.Sent.CONTENT_URI }
        val uri = c.contentResolver.insert(target, ContentValues().apply {
            put("thread_id", threadId); put("msg_box", box); put("read", if (read) 1 else 0); put("seen", if (read) 1 else 0)
            put("date", if (pdu.date > 0 && box == BOX_INBOX) pdu.date else System.currentTimeMillis() / 1000)
            if (box == BOX_INBOX && pdu.date > 0) put("date_sent", pdu.date)
            put("m_type", if (box == BOX_INBOX) Pdu.RETRIEVE_CONF else Pdu.SEND_REQ); put("v", 0x12)
            put("ct_t", pdu.contentType ?: Pdu.MULTIPART_RELATED)
            pdu.messageId?.let { put("m_id", it) }; pdu.transactionId?.let { put("tr_id", it) }
            pdu.subject?.let { put("sub", it); put("sub_cs", Pdu.UTF8) }
            put("text_only", if (pdu.parts.none { it.isImage }) 1 else 0)
            put("sub_id", subId)
        }) ?: return null
        val msgId = uri.lastPathSegment ?: return uri
        pdu.parts.forEachIndexed { seq, p ->
            val values = ContentValues().apply {
                put("seq", if (p.isSmil) -1 else seq); put("ct", p.contentType)
                p.name?.let { put("name", it) }; p.contentId?.let { put("cid", it) }; p.contentLocation?.let { put("cl", it) }
                if (p.isText || p.isSmil) { put("chset", Pdu.UTF8); put("text", p.text()) }
            }
            val partUri = c.contentResolver.insert(Uri.parse("content://mms/$msgId/part"), values) ?: return@forEachIndexed
            if (!p.isText && !p.isSmil) runCatching { c.contentResolver.openOutputStream(partUri)?.use { it.write(p.data) } }
                .onFailure { Log.w(TAG, "part", it) }
        }
        if (box == BOX_INBOX) addAddress(c, uri, pdu.from ?: "", ADDR_FROM)
        else addAddress(c, uri, "insert-address-token", ADDR_FROM)
        to.forEach { addAddress(c, uri, it, ADDR_TO) }
        pdu.cc.forEach { addAddress(c, uri, it, ADDR_CC) }
        return uri
    }

    private fun addAddress(c: Context, msg: Uri, address: String, type: Int) = runCatching {
        c.contentResolver.insert(Uri.parse("content://mms/${msg.lastPathSegment}/addr"), ContentValues().apply {
            put("address", address); put("type", type); put("charset", Pdu.UTF8)
        })
    }

    // -- Sending --------------------------------------------------------------------------------------------------------

    /**
     * Sends [text] and/or a picture ([image], any size: scaled and compressed to the carrier's limit) to [to] as one
     * MMS, stored in the outbox until the MMS service answers ([MmsSentReceiver]). Returns false when the picture
     * cannot be read.
     */
    fun send(c: Context, to: List<String>, text: String, image: Uri?): Boolean {
        val subId = SubscriptionManager.getDefaultSmsSubscriptionId()
        val maxSize = runCatching { smsManager(c, subId).carrierConfigValues.getInt(SmsManager.MMS_CONFIG_MAX_MESSAGE_SIZE) }
            .getOrNull()?.takeIf { it > 0 } ?: DEFAULT_MAX_SIZE
        val parts = mutableListOf<MmsPart>()
        var imageName: String? = null
        if (image != null) {
            val jpeg = compress(c, image, maxSize - 8 * 1024 - text.toByteArray().size) ?: return false
            imageName = "image.jpg"
            parts += MmsPart("image/jpeg", jpeg, name = imageName, contentId = "<image>", contentLocation = imageName)
        }
        val textName = if (text.isNotBlank()) "text.txt" else null
        if (textName != null) parts += MmsPart("text/plain", text.toByteArray(Charsets.UTF_8), Pdu.UTF8, textName, "<text>", textName)
        parts.add(0, MmsPart("application/smil", Pdu.smil(imageName, textName).toByteArray(Charsets.UTF_8), Pdu.UTF8, "smil.xml", "<smil>", "smil.xml"))
        val txId = "NX" + System.currentTimeMillis().toString(36) + (0..9999).random()
        val bytes = Pdu.sendRequest(txId, to, null, parts)
        val pdu = MmsPdu(Pdu.SEND_REQ, txId, to = to, contentType = Pdu.MULTIPART_RELATED, parts = parts)
        val stored = store(c, pdu, Sms.threadId(c, to), BOX_OUTBOX, subId, read = true)
        sendRaw(c, bytes, subId, stored)
        return true
    }

    /** Hands a PDU to the MMS service; [stored] (an outbox message) is marked sent or failed when it answers. */
    private fun sendRaw(c: Context, bytes: ByteArray, subId: Int, stored: Uri?) {
        val file = File(MmsFiles.dir(c), "send-${System.nanoTime()}.pdu").apply { writeBytes(bytes) }
        val intent = Intent(c, MmsSentReceiver::class.java).putExtra(EXTRA_FILE, file.name)
        stored?.let { intent.setData(it) }
        val sent = PendingIntent.getBroadcast(c, file.name.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
        runCatching { smsManager(c, subId).sendMultimediaMessage(c, MmsFiles.uri(c, file), null, null, sent) }
            .onFailure { Log.w(TAG, "send", it); file.delete(); stored?.let { u -> setBox(c, u, BOX_FAILED) } }
    }

    /** The MMS service answered a send: sent when it and the MMSC say so, else failed. */
    fun onSent(c: Context, stored: Uri?, fileName: String?, ok: Boolean, response: ByteArray?) {
        fileName?.let { File(MmsFiles.dir(c), it).delete() }
        stored ?: return
        val conf = response?.let { runCatching { Pdu.parse(it) }.getOrNull() }
        val accepted = ok && (conf == null || conf.type != Pdu.SEND_CONF || conf.responseStatus == Pdu.RESPONSE_OK)
        setBox(c, stored, if (accepted) BOX_SENT else BOX_FAILED, conf?.messageId)
    }

    private fun setBox(c: Context, uri: Uri, box: Int, messageId: String? = null) = runCatching {
        c.contentResolver.update(uri, ContentValues().apply { put("msg_box", box); messageId?.let { put("m_id", it) } }, null, null)
    }

    /** A picture as a JPEG of at most [maxBytes]: scaled to 1600 px or less, then smaller and lower quality until it fits. */
    private fun compress(c: Context, image: Uri, maxBytes: Int): ByteArray? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        c.contentResolver.openInputStream(image)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1600) sample *= 2
        var bmp = c.contentResolver.openInputStream(image)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
            ?: return null
        var quality = 85
        var result: ByteArray? = null
        while (result == null) {
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, quality, out)
            when {
                out.size() <= maxBytes || bmp.width < 160 -> result = out.toByteArray()
                quality > 55 -> quality -= 15
                else -> bmp = Bitmap.createScaledBitmap(bmp, (bmp.width * 0.75).toInt().coerceAtLeast(1), (bmp.height * 0.75).toInt().coerceAtLeast(1), true)
            }
        }
        result
    }.getOrNull()

    @Suppress("DEPRECATION")
    private fun smsManager(c: Context, subId: Int): SmsManager {
        val base = c.getSystemService(SmsManager::class.java)
        return if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) base.createForSubscriptionId(subId) else base
    }

    const val EXTRA_FILE = "dev.nx1.messages.FILE"
    const val EXTRA_SUB = "dev.nx1.messages.SUB"
}

/**
 * The PDU files the MMS service reads (send) and writes (download): cache/mms, shared through this provider with a
 * one-off uri grant (not exported).
 */
class MmsFiles : ContentProvider() {
    override fun onCreate() = true
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        val ctx = context ?: return null
        val name = uri.lastPathSegment ?: return null
        val file = File(dir(ctx), name)
        if (file.parentFile?.canonicalPath != dir(ctx).canonicalPath) return null
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode))
    }
    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun getType(uri: Uri) = "application/vnd.wap.mms-message"
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0

    companion object {
        fun dir(c: Context) = File(c.cacheDir, "mms").apply { mkdirs() }
        fun uri(c: Context, file: File): Uri = Uri.parse("content://${c.packageName}.mmsfiles/${file.name}")
    }
}
