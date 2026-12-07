package dev.nx1.messages

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.Telephony
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.BaseAdapter
import android.widget.TextView
import android.widget.Toast
import dev.nx1.common.NxColors
import dev.nx1.common.NxKit
import java.util.concurrent.Executors

/**
 * One conversation: bubbles (sent on the right in the primary container, received on the left), and a box to write
 * and send. Without a thread it starts a new message: type numbers or choose a contact. Also answers SENDTO
 * (sms:, smsto:) from other apps, with the body in sms_body or EXTRA_TEXT.
 */
class ConversationActivity : Activity() {
    private lateinit var c: NxColors
    private var threadId = -1L
    private var addresses: List<String> = emptyList()
    private var messages: List<Message> = emptyList()
    private var adapter: BaseAdapter? = null
    private lateinit var list: ListView
    private lateinit var input: EditText
    private var to: EditText? = null
    /** A picture to send as MMS (picked, or shared from another app). */
    private var attachment: android.net.Uri? = null
    private lateinit var preview: LinearLayout
    private val thumbs = android.util.LruCache<Long, android.graphics.Bitmap>(24)
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private fun dp(v: Number) = NxKit.dp(this, v.toFloat())

    private val observer = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) = load()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Ui.granted(this)) { startActivity(Intent(this, ThreadsActivity::class.java)); finish(); return }
        threadId = intent.getLongExtra(EXTRA_THREAD, -1)
        addresses = Text.recipients(intent.getStringExtra(EXTRA_ADDRESS) ?: Text.addressFrom(intent.data))
        if (threadId < 0 && addresses.isNotEmpty()) threadId = Sms.threadId(this, addresses)
        if (intent.action == Intent.ACTION_SEND && intent.type?.startsWith("image/") == true)
            attachment = intent.getParcelableExtra(Intent.EXTRA_STREAM, android.net.Uri::class.java)
        build(intent.getStringExtra("sms_body") ?: intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty())
        contentResolver.registerContentObserver(Telephony.Sms.CONTENT_URI, true, observer)
        contentResolver.registerContentObserver(Telephony.Mms.CONTENT_URI, true, observer)
        // Some MMS changes (a downloaded message replacing its notification) are announced on mms-sms only.
        contentResolver.registerContentObserver(Telephony.MmsSms.CONTENT_URI, true, observer)
    }

    override fun onDestroy() {
        runCatching { contentResolver.unregisterContentObserver(observer) }
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        // The new-message notification for this conversation goes once it is open.
        if (threadId >= 0) runCatching { getSystemService(android.app.NotificationManager::class.java).cancel(threadId.toInt()) }
        load()
        if (threadId >= 0) worker.execute { Sms.markRead(this, threadId) }
    }

    private fun build(draft: String) {
        c = NxColors(this)
        NxKit.edgeToEdge(this, c)
        val bar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(12), dp(8))
            addView(ImageView(this@ConversationActivity).apply {
                setImageDrawable(getDrawable(R.drawable.ic_back)?.mutate()?.apply { setTint(c.ink) })
                scaleType = ImageView.ScaleType.CENTER; contentDescription = getString(R.string.back)
                background = NxKit.pressable(c.page, dp(22).toFloat(), c.ink)
                setOnClickListener { finish() }
            }, LinearLayout.LayoutParams(dp(44), dp(44)))
            if (addresses.isEmpty()) {
                // New message: numbers (comma separated) or a contact
                to = EditText(this@ConversationActivity).apply {
                    hint = getString(R.string.to_hint); setSingleLine(); inputType = InputType.TYPE_CLASS_PHONE
                    textSize = 17f; setTextColor(c.ink); setHintTextColor(c.muted); background = null
                }
                addView(to, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(8) })
                addView(ImageView(this@ConversationActivity).apply {
                    setImageDrawable(getDrawable(R.drawable.ic_person)?.mutate()?.apply { setTint(c.ink) })
                    scaleType = ImageView.ScaleType.CENTER; contentDescription = getString(R.string.choose_contact)
                    background = NxKit.pressable(c.page, dp(22).toFloat(), c.ink)
                    setOnClickListener {
                        @Suppress("DEPRECATION")
                        runCatching { startActivityForResult(Intent(Intent.ACTION_PICK).setType(ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE), PICK) }
                    }
                }, LinearLayout.LayoutParams(dp(44), dp(44)))
            } else {
                addView(NxKit.text(this@ConversationActivity, Sms.title(this@ConversationActivity, addresses), 20f, c.ink, NxKit.headline(this@ConversationActivity)).apply {
                    maxLines = 1; ellipsize = TextUtils.TruncateAt.END; setPadding(dp(8), 0, 0, 0)
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(ImageView(this@ConversationActivity).apply {
                    setImageDrawable(getDrawable(R.drawable.ic_call)?.mutate()?.apply { setTint(c.ink) })
                    scaleType = ImageView.ScaleType.CENTER; contentDescription = getString(R.string.call)
                    background = NxKit.pressable(c.page, dp(22).toFloat(), c.ink)
                    setOnClickListener { runCatching { startActivity(Intent(Intent.ACTION_DIAL, android.net.Uri.fromParts("tel", addresses.first(), null))) } }
                }, LinearLayout.LayoutParams(dp(44), dp(44)))
            }
        }

        list = ListView(this).apply {
            divider = null; transcriptMode = ListView.TRANSCRIPT_MODE_ALWAYS_SCROLL; isStackFromBottom = true
            clipToPadding = false; setPadding(dp(12), dp(8), dp(12), dp(8)); selector = getDrawable(android.R.color.transparent)
        }
        adapter = object : BaseAdapter() {
            override fun getCount() = messages.size
            override fun getItem(p: Int) = messages[p]
            override fun getItemId(p: Int) = messages[p].id
            override fun getView(p: Int, convert: View?, parent: ViewGroup?) = bubble(messages[p], p)
        }
        list.adapter = adapter

        input = EditText(this).apply {
            hint = getString(R.string.write_hint); setText(draft); textSize = 16f; setTextColor(c.ink); setHintTextColor(c.muted)
            background = null; maxLines = 5
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        val compose = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(6), dp(6), dp(10))
            addView(LinearLayout(this@ConversationActivity).apply {
                setPadding(dp(4), dp(4), dp(16), dp(4)); gravity = Gravity.CENTER_VERTICAL
                background = NxKit.rounded(c.card, dp(24).toFloat()); minimumHeight = dp(48)
                // Attach a picture (sent as MMS).
                addView(ImageView(this@ConversationActivity).apply {
                    setImageDrawable(getDrawable(R.drawable.ic_image)?.mutate()?.apply { setTint(c.muted) })
                    scaleType = ImageView.ScaleType.CENTER; contentDescription = getString(R.string.attach_picture)
                    background = NxKit.pressable(c.card, dp(20).toFloat(), c.ink)
                    setOnClickListener {
                        @Suppress("DEPRECATION")
                        runCatching { startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), ATTACH) }
                    }
                }, LinearLayout.LayoutParams(dp(40), dp(40)))
                addView(input, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(4) })
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(ImageView(this@ConversationActivity).apply {
                setImageDrawable(getDrawable(R.drawable.ic_send)?.mutate()?.apply { setTint(c.onPrimary) })
                scaleType = ImageView.ScaleType.CENTER; contentDescription = getString(R.string.send)
                background = NxKit.pressable(c.primary, dp(24).toFloat(), c.onPrimary)
                setOnClickListener { send() }
            }, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = dp(8) })
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(c.page)
            addView(bar)
            addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            preview = LinearLayout(this@ConversationActivity).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(4), dp(16), 0) }
            addView(preview)
            addView(compose)
        }
        NxKit.padForBars(root)
        setContentView(root)
        showPreview()
        if (addresses.isEmpty()) to?.post { to?.requestFocus() }
    }

    @Deprecated("Contact picker result")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == ATTACH && resultCode == RESULT_OK) { attachment = data?.data; showPreview(); return }
        if (requestCode != PICK || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        val number = runCatching {
            contentResolver.query(uri, arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull() ?: return
        to?.let { f -> f.setText(Text.recipients(f.text.toString()).plus(number).joinToString(", ")); f.setSelection(f.text.length) }
    }

    private fun load() {
        if (threadId < 0) return
        val tid = threadId
        worker.execute {
            val m = Sms.messages(this, tid)
            main.post { messages = m; adapter?.notifyDataSetChanged() }
        }
    }

    private fun send() {
        val body = input.text.toString().trim()
        val picture = attachment
        if (body.isEmpty() && picture == null) return
        val targets = if (addresses.isNotEmpty()) addresses else Text.recipients(to?.text?.toString().orEmpty())
        if (targets.isEmpty()) { Toast.makeText(this, R.string.need_recipient, Toast.LENGTH_SHORT).show(); return }
        if (picture != null && !Sms.isDefault(this)) { Toast.makeText(this, R.string.mms_needs_default, Toast.LENGTH_LONG).show(); return }
        input.setText("")
        attachment = null; showPreview()
        worker.execute {
            // A picture goes as one MMS to everyone; text alone as SMS.
            if (picture != null && !Mms.send(this, targets, body, picture))
                main.post { Toast.makeText(this, R.string.picture_unreadable, Toast.LENGTH_SHORT).show() }
            else if (picture == null) Sms.send(this, targets, body)
            if (addresses.isEmpty()) main.post {
                // From a new message to the conversation.
                startActivity(Intent(this, ConversationActivity::class.java).putExtra(EXTRA_ADDRESS, targets.joinToString(",")))
                finish()
            } else main.postDelayed({ load() }, 600)
        }
    }

    private fun bubble(m: Message, p: Int): View {
        val mine = m.type != Telephony.Sms.MESSAGE_TYPE_INBOX
        val failed = m.type == Telephony.Sms.MESSAGE_TYPE_FAILED
        val sending = m.type == Telephony.Sms.MESSAGE_TYPE_OUTBOX || m.type == Telephony.Sms.MESSAGE_TYPE_QUEUED
        val showTime = p == messages.size - 1 || messages[p + 1].date - m.date > 10 * 60_000 || (messages[p + 1].type == Telephony.Sms.MESSAGE_TYPE_INBOX) != !mine
        val fill = if (failed) c.error.let { (it and 0x00FFFFFF) or 0x33000000 } else if (mine) c.primaryContainer else c.card
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = if (mine) Gravity.END else Gravity.START
            setPadding(if (mine) dp(48) else 0, dp(2), if (mine) 0 else dp(48), if (showTime) dp(8) else dp(2))
            // MMS: its pictures, or a picture message still to download.
            m.images.forEach { partId -> addView(picture(partId), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(4) }) }
            if (m.pending > 0) addView(NxKit.text(this@ConversationActivity,
                getString(R.string.picture_message) + " · " + getString(if (m.pending == 1) R.string.downloading else R.string.tap_to_download),
                15f, c.ink, NxKit.headline(this@ConversationActivity)).apply {
                setPadding(dp(14), dp(12), dp(14), dp(12))
                background = NxKit.pressable(c.card, dp(20).toFloat(), c.ink)
                if (m.pending == 2) setOnClickListener { worker.execute { Mms.retry(this@ConversationActivity, m.id); main.post { load() } } }
            })
            if (m.body.isNotEmpty() || (m.images.isEmpty() && m.pending == 0)) addView(TextView(this@ConversationActivity).apply {
                text = m.body; textSize = 16f; setTextColor(if (mine) c.onPrimaryContainer else c.ink); typeface = NxKit.body(this@ConversationActivity)
                setTextIsSelectable(false)
                // Links, numbers and e-mails in a text open with a tap (long press still copies the text).
                autoLinkMask = android.text.util.Linkify.WEB_URLS or android.text.util.Linkify.PHONE_NUMBERS or android.text.util.Linkify.EMAIL_ADDRESSES
                setLinkTextColor(if (mine) c.onPrimaryContainer else c.primary)
                text = m.body
                setPadding(dp(14), dp(9), dp(14), dp(9))
                background = NxKit.rounded(fill, dp(20).toFloat())
                setOnLongClickListener {
                    getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("sms", m.body))
                    Toast.makeText(this@ConversationActivity, R.string.copied, Toast.LENGTH_SHORT).show(); true
                }
            })
            if (showTime || failed || sending) addView(NxKit.text(this@ConversationActivity,
                when { failed -> getString(R.string.not_sent); sending -> getString(R.string.sending); else -> Ui.time(this@ConversationActivity, m.date) },
                11f, if (failed) c.error else c.muted).apply { setPadding(dp(6), dp(2), dp(6), 0) })
        }
    }

    /** A received or sent picture: a rounded thumbnail, loaded off the main thread; a tap shows it full screen. */
    private fun picture(partId: Long) = ImageView(this).apply {
        adjustViewBounds = true; maxWidth = dp(220); maxHeight = dp(280); minimumWidth = dp(120); minimumHeight = dp(90)
        scaleType = ImageView.ScaleType.FIT_CENTER
        background = NxKit.rounded(c.card, dp(18).toFloat()); clipToOutline = true
        contentDescription = getString(R.string.picture_message)
        val cached = thumbs.get(partId)
        if (cached != null) setImageBitmap(cached) else worker.execute {
            Mms.thumbnail(this@ConversationActivity, partId, dp(280))?.let { b -> thumbs.put(partId, b); main.post { setImageBitmap(b) } }
        }
        setOnClickListener { showPicture(partId) }
    }

    private fun showPicture(partId: Long) {
        val view = ImageView(this).apply { setBackgroundColor(android.graphics.Color.BLACK); scaleType = ImageView.ScaleType.FIT_CENTER }
        val dialog = android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen).apply { setContentView(view) }
        view.setOnClickListener { dialog.dismiss() }
        dialog.show()
        val px = maxOf(resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels)
        worker.execute { Mms.thumbnail(this, partId, px)?.let { b -> main.post { view.setImageBitmap(b) } } }
    }

    /** The picture waiting to be sent, above the message box, with a button to remove it. */
    private fun showPreview() {
        if (!::preview.isInitialized) return
        preview.removeAllViews()
        val uri = attachment ?: return
        preview.addView(ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = NxKit.rounded(c.card, dp(14).toFloat()); clipToOutline = true
            contentDescription = getString(R.string.attach_picture)
            worker.execute {
                val b = runCatching {
                    val o = android.graphics.BitmapFactory.Options().apply { inSampleSize = 8 }
                    contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, o) }
                }.getOrNull()
                // A picture this app cannot read (no grant, gone): say so and drop it rather than show an empty box.
                main.post {
                    if (b != null) setImageBitmap(b)
                    else if (attachment == uri) { Toast.makeText(this@ConversationActivity, R.string.picture_unreadable, Toast.LENGTH_SHORT).show(); attachment = null; showPreview() }
                }
            }
        }, LinearLayout.LayoutParams(dp(64), dp(64)))
        preview.addView(ImageView(this).apply {
            setImageDrawable(getDrawable(R.drawable.ic_close)?.mutate()?.apply { setTint(c.ink) })
            scaleType = ImageView.ScaleType.CENTER; contentDescription = getString(R.string.remove_picture)
            background = NxKit.pressable(c.page, dp(20).toFloat(), c.ink)
            setOnClickListener { attachment = null; showPreview() }
        }, LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginStart = dp(4) })
    }

    companion object {
        const val EXTRA_THREAD = "dev.nx1.messages.THREAD"
        const val EXTRA_ADDRESS = "dev.nx1.messages.ADDRESS"
        private const val PICK = 3
        private const val ATTACH = 4
    }
}
