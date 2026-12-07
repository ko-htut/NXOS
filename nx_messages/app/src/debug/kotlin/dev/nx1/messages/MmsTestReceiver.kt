package dev.nx1.messages

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import android.telephony.SubscriptionManager
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Debug builds only: runs the real MMS receive path with a fake message, no network or MMS APN needed.
 * TEST_PUSH: a notification-ind through [Mms.onPush] (stored, then the download is tried and fails without an APN).
 * TEST_RETRIEVED: a retrieve-conf (picture + text) handed to [Mms.onDownloaded] as if the download had worked.
 *   adb shell am broadcast -n dev.nx1.messages/.MmsTestReceiver -a dev.nx1.messages.TEST_PUSH
 */
class MmsTestReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val app = c.applicationContext
        val from = intent.getStringExtra("from") ?: "+959000000001"
        val location = intent.getStringExtra("loc") ?: "http://nx.test/mms/1"
        val tx = intent.getStringExtra("tx") ?: "NXTEST1"
        val text = intent.getStringExtra("text") ?: "NX MMS test · ပုံပါတဲ့ စာ စမ်းသပ်ချက်"
        val sub = SubscriptionManager.getDefaultSmsSubscriptionId()
        val pending = goAsync()
        java.lang.Thread {
            try {
                when (intent.action) {
                    "dev.nx1.messages.TEST_PUSH" -> Mms.onPush(app, notification(from, location, tx), sub)
                    "dev.nx1.messages.TEST_RETRIEVED" -> {
                        val id = app.contentResolver.query(Uri.parse("content://mms"), arrayOf("_id"), "ct_l=?", arrayOf(location), null)
                            ?.use { if (it.moveToFirst()) it.getLong(0) else null }
                        if (id == null) Log.w(TAG, "no stored notification for $location")
                        else {
                            val file = File(MmsFiles.dir(app), "recv-$id.pdu").apply { writeBytes(retrieveConf(from, tx, text)) }
                            Mms.onDownloaded(app, Uri.parse("content://mms/$id"), file.name, true, sub)
                        }
                    }
                }
                Log.i(TAG, "done ${intent.action}")
            } catch (e: Exception) {
                Log.w(TAG, "failed ${intent.action}", e)
            } finally {
                pending.finish()
            }
        }.start()
    }

    private fun text(o: ByteArrayOutputStream, s: String) { o.write(s.toByteArray(Charsets.UTF_8)); o.write(0) }

    /** m-notification-ind: from, a 60 KB message at [location], expiring in a day. */
    private fun notification(from: String, location: String, tx: String) = ByteArrayOutputStream().apply {
        write(0x8C); write(Pdu.NOTIFICATION_IND)
        write(0x98); text(this, tx)
        write(0x8D); write(0x92)
        val addr = "$from/TYPE=PLMN"
        write(0x89); write(addr.toByteArray().size + 2); write(0x80); text(this, addr)
        write(0x8A); write(0x80)
        write(0x8E); write(0x02); write(0xEA); write(0x60)
        write(0x88); write(0x05); write(0x81); write(0x03); write(0x01); write(0x51); write(0x80)
        write(0x83); text(this, location)
    }.toByteArray()

    /** m-retrieve-conf from [from]: a drawn picture and [text], laid out by SMIL (written as a send-req, retyped). */
    private fun retrieveConf(from: String, tx: String, text: String): ByteArray {
        val bmp = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)
        Canvas(bmp).apply {
            drawRect(0f, 0f, 640f, 480f, Paint().apply { shader = LinearGradient(0f, 0f, 640f, 480f, Color.rgb(196, 181, 253), Color.rgb(251, 207, 232), Shader.TileMode.CLAMP) })
            drawText("NX MMS", 320f, 260f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(76, 29, 149); textSize = 96f; textAlign = Paint.Align.CENTER; isFakeBoldText = true })
        }
        val jpeg = ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
        val parts = listOf(
            MmsPart("application/smil", Pdu.smil("image.jpg", "text.txt").toByteArray(), Pdu.UTF8, "smil.xml", "<smil>", "smil.xml"),
            MmsPart("image/jpeg", jpeg, name = "image.jpg", contentId = "<image>", contentLocation = "image.jpg"),
            MmsPart("text/plain", text.toByteArray(), Pdu.UTF8, "text.txt", "<text>", "text.txt"),
        )
        val req = Pdu.sendRequest(tx, listOf("+959000000002"), null, parts)
        // send-req → retrieve-conf, and the insert-address From → the sender's address.
        val out = ByteArrayOutputStream()
        out.write(req, 0, 1); out.write(Pdu.RETRIEVE_CONF)
        var i = 2
        while (i < req.size) {
            if (i + 2 < req.size && (req[i].toInt() and 0xFF) == 0x89 && req[i + 1].toInt() == 1 && (req[i + 2].toInt() and 0xFF) == 0x81) {
                val addr = "$from/TYPE=PLMN".toByteArray()
                out.write(0x89); out.write(addr.size + 2); out.write(0x80); out.write(addr); out.write(0)
                out.write(req, i + 3, req.size - i - 3)
                break
            }
            out.write(req[i].toInt()); i++
        }
        return out.toByteArray()
    }

    private companion object { const val TAG = "NxMmsTest" }
}
