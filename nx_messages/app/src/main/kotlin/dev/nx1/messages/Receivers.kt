package dev.nx1.messages

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SubscriptionManager

/** SMS_DELIVER (sent only to the default SMS app): store each message and notify. */
class SmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val parts = runCatching { Telephony.Sms.Intents.getMessagesFromIntent(intent) }.getOrNull() ?: return
        // A long message arrives in parts from one sender: join them.
        parts.filterNotNull().groupBy { it.displayOriginatingAddress ?: "" }.forEach { (from, msgs) ->
            Sms.received(c, from, msgs.joinToString("") { it.displayMessageBody ?: "" }, msgs.first().timestampMillis)
        }
    }
}

/** WAP_PUSH_DELIVER (sent only to the default SMS app): an MMS notification, stored and downloaded ([Mms.onPush]). */
class MmsReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val data = intent.getByteArrayExtra("data") ?: return
        val sub = intent.getIntExtra(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX,
            intent.getIntExtra("subscription", SubscriptionManager.getDefaultSmsSubscriptionId()))
        background { Mms.onPush(c.applicationContext, data, sub) }
    }
}

/** The MMS service finished a download (not exported): store the message ([Mms.onDownloaded]). */
class MmsDownloadedReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val uri = intent.data ?: return
        val file = intent.getStringExtra(Mms.EXTRA_FILE) ?: return
        val ok = resultCode == android.app.Activity.RESULT_OK
        val sub = intent.getIntExtra(Mms.EXTRA_SUB, SubscriptionManager.getDefaultSmsSubscriptionId())
        background { Mms.onDownloaded(c.applicationContext, uri, file, ok, sub) }
    }
}

/** The MMS service finished a send (not exported): mark the message sent or failed ([Mms.onSent]). */
class MmsSentReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val ok = resultCode == android.app.Activity.RESULT_OK
        val response = intent.getByteArrayExtra(SmsManager.EXTRA_MMS_DATA)
        background { Mms.onSent(c.applicationContext, intent.data, intent.getStringExtra(Mms.EXTRA_FILE), ok, response) }
    }
}

/** Provider and file work off the main thread, keeping the broadcast alive until it is done. */
private fun BroadcastReceiver.background(work: () -> Unit) {
    val pending = goAsync()
    java.lang.Thread { try { work() } finally { pending.finish() } }.start()  // (Thread alone is the conversation class here)
}

/** The radio's answer for a message sent as the default app: mark it sent or failed. */
class SentReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val uri = intent.data ?: return
        Sms.setType(c, uri, if (resultCode == android.app.Activity.RESULT_OK) Telephony.Sms.MESSAGE_TYPE_SENT else Telephony.Sms.MESSAGE_TYPE_FAILED)
    }
}

/** "Reply with a message" from the incoming-call screen (RESPOND_VIA_MESSAGE): sends the chosen text. */
class RespondService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val to = Text.addressFrom(intent?.data)
        val text = intent?.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        if (to.isNotEmpty() && text.isNotEmpty()) Sms.send(this, Text.recipients(to), text)
        stopSelf(startId)
        return START_NOT_STICKY
    }
}
