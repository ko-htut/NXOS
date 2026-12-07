package dev.nx1.messages

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.text.format.DateUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import dev.nx1.common.NxColors
import dev.nx1.common.NxKit
import java.util.concurrent.Executors

object Ui {
    val PERMISSIONS = arrayOf(Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS, Manifest.permission.READ_CONTACTS)

    fun granted(c: Context) = c.checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED &&
        c.checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED

    fun initials(name: String): String {
        val t = name.trim()
        if (t.isEmpty()) return "?"
        if (t.first().isDigit() || t.first() == '+') return "#"
        return t.first().uppercase()
    }

    fun avatar(c: Context, k: NxColors, name: String, px: Int): View = TextView(c).apply {
        val tones = listOf(k.primaryContainer to k.onPrimaryContainer, k.secondaryContainer to k.onSecondaryContainer, k.tertiaryContainer to k.onTertiaryContainer)
        val (fill, ink) = tones[Math.floorMod(name.lowercase().hashCode(), 3)]
        text = initials(name); gravity = Gravity.CENTER; setTextColor(ink); typeface = NxKit.headline(c)
        textSize = px / c.resources.displayMetrics.density * 0.42f
        background = NxKit.rounded(fill, px / 2f)
    }

    fun time(c: Context, ms: Long): String = when {
        DateUtils.isToday(ms) -> DateUtils.formatDateTime(c, ms, DateUtils.FORMAT_SHOW_TIME)
        System.currentTimeMillis() - ms < 6 * DateUtils.DAY_IN_MILLIS -> DateUtils.formatDateTime(c, ms, DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY)
        else -> DateUtils.formatDateTime(c, ms, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH)
    }
}

/**
 * NX Messages (NX core app A6): conversations, newest first, with unread ones bold. While it is not the default SMS
 * app a card offers to make it the default (the system asks); + starts a new message.
 */
class ThreadsActivity : Activity() {
    private lateinit var c: NxColors
    private var threads: List<Thread> = emptyList()
    private var adapter: BaseAdapter? = null
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private fun dp(v: Number) = NxKit.dp(this, v.toFloat())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Ui.granted(this)) requestPermissions(Ui.PERMISSIONS, 1)
    }

    override fun onResume() {
        super.onResume()
        render()
        // As the SMS app, new messages show as notifications.
        if (Ui.granted(this) && Sms.isDefault(this)) NxKit.askNotificationsOnce(this)
    }
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) = render()
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) { super.onConfigurationChanged(newConfig); render() }

    private fun render() {
        c = NxColors(this)
        NxKit.edgeToEdge(this, c)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(c.page) }
        NxKit.padForBars(root)
        root.addView(NxKit.text(this, getString(R.string.app_name), 32f, c.ink, NxKit.headline(this)).apply { setPadding(dp(24), dp(20), dp(24), dp(8)) })
        if (!Ui.granted(this)) {
            root.addView(card(getString(R.string.access_title), getString(R.string.access_body), getString(R.string.allow)) { requestPermissions(Ui.PERMISSIONS, 1) })
            setContentView(root); return
        }
        if (!Sms.isDefault(this)) root.addView(card(getString(R.string.default_title), getString(R.string.default_body), getString(R.string.make_default)) {
            getSystemService(RoleManager::class.java)?.takeIf { it.isRoleAvailable(RoleManager.ROLE_SMS) }?.let {
                @Suppress("DEPRECATION") startActivityForResult(it.createRequestRoleIntent(RoleManager.ROLE_SMS), 2)
            }
        })
        val list = ListView(this).apply {
            divider = null; clipToPadding = false; setPadding(dp(12), dp(4), dp(12), dp(96)); selector = getDrawable(android.R.color.transparent)
        }
        val empty = NxKit.text(this, getString(R.string.no_conversations), 15f, c.muted).apply { gravity = Gravity.CENTER; setPadding(dp(24), dp(48), dp(24), dp(24)) }
        adapter = object : BaseAdapter() {
            override fun getCount() = threads.size
            override fun getItem(p: Int) = threads[p]
            override fun getItemId(p: Int) = threads[p].id
            override fun getView(p: Int, convert: View?, parent: ViewGroup?) = row(threads[p])
        }
        list.adapter = adapter
        list.emptyView = empty
        root.addView(FrameLayout(this).apply {
            addView(list); addView(empty, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(ImageView(this@ThreadsActivity).apply {
                setImageDrawable(getDrawable(R.drawable.ic_add)?.mutate()?.apply { setTint(c.onPrimaryContainer) })
                scaleType = ImageView.ScaleType.CENTER
                background = NxKit.pressable(c.primaryContainer, dp(20).toFloat(), c.ink)
                elevation = dp(3).toFloat(); contentDescription = getString(R.string.new_message)
                setOnClickListener { startActivity(Intent(this@ThreadsActivity, ConversationActivity::class.java)) }
            }, FrameLayout.LayoutParams(dp(60), dp(60), Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, dp(20), dp(20)) })
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        worker.execute {
            val t = Sms.threads(this)
            t.forEach { th -> th.addresses.forEach { Sms.name(this, it) } }  // warm the name cache off the main thread
            main.post { threads = t; adapter?.notifyDataSetChanged() }
        }
    }

    private fun card(title: String, body: String, button: String, click: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(14), dp(18), dp(14))
        background = NxKit.rounded(c.primaryContainer, dp(24).toFloat())
        addView(NxKit.text(this@ThreadsActivity, title, 16f, c.onPrimaryContainer, NxKit.headline(this@ThreadsActivity)))
        addView(NxKit.text(this@ThreadsActivity, body, 14f, c.onPrimaryContainer).apply { setPadding(0, dp(4), 0, dp(10)) })
        addView(NxKit.text(this@ThreadsActivity, button, 15f, c.onPrimary, NxKit.headline(this@ThreadsActivity)).apply {
            gravity = Gravity.CENTER; setPadding(dp(18), 0, dp(18), 0)
            background = NxKit.pressable(c.primary, dp(20).toFloat(), c.onPrimary)
            setOnClickListener { click() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(dp(16), 0, dp(16), dp(8)) }
    }

    private fun row(t: Thread) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(10), dp(10), dp(12), dp(10))
        background = NxKit.pressable(c.page, dp(18).toFloat(), c.ink)
        val title = Sms.title(this@ThreadsActivity, t.addresses)
        addView(Ui.avatar(this@ThreadsActivity, c, title, dp(44)), LinearLayout.LayoutParams(dp(44), dp(44)))
        addView(LinearLayout(this@ThreadsActivity).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, dp(8), 0)
            addView(NxKit.text(this@ThreadsActivity, title, 16f, c.ink).apply {
                maxLines = 1; ellipsize = TextUtils.TruncateAt.END; if (!t.read) setTypeface(typeface, Typeface.BOLD)
            })
            addView(NxKit.text(this@ThreadsActivity, t.snippet.ifBlank { getString(R.string.picture_message) }  /* no text: a picture, or an MMS still to download */, 14f, if (t.read) c.muted else c.ink).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(LinearLayout(this@ThreadsActivity).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.END
            // WRAP_CONTENT: a vertical LinearLayout's default MATCH_PARENT child counts for nothing in a wrap_content
            // column, so next to the unread dot the time was cut to the dot's 8 dp ("W" for "Wed").
            addView(NxKit.text(this@ThreadsActivity, Ui.time(this@ThreadsActivity, t.date), 12f, if (t.read) c.muted else c.primary),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            if (!t.read) addView(View(this@ThreadsActivity).apply { background = NxKit.rounded(c.primary, dp(4).toFloat()) },
                LinearLayout.LayoutParams(dp(8), dp(8)).apply { topMargin = dp(6); gravity = Gravity.END })
        })
        setOnClickListener {
            startActivity(Intent(this@ThreadsActivity, ConversationActivity::class.java)
                .putExtra(ConversationActivity.EXTRA_THREAD, t.id).putExtra(ConversationActivity.EXTRA_ADDRESS, t.addresses.joinToString(",")))
        }
        setOnLongClickListener {
            if (Sms.isDefault(this@ThreadsActivity)) AlertDialog.Builder(this@ThreadsActivity).setTitle(R.string.delete_conversation_q)
                .setMessage(R.string.delete_conversation_body)
                .setPositiveButton(R.string.delete) { _, _ -> worker.execute { Sms.deleteThread(this@ThreadsActivity, t.id); main.post { render() } } }
                .setNegativeButton(R.string.cancel, null).show()
            true
        }
    }
}
