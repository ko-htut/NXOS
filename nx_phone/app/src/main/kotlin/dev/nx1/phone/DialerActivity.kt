package dev.nx1.phone

import android.Manifest
import android.app.Activity
import android.app.role.RoleManager
import android.content.Intent
import android.os.Bundle
import android.provider.CallLog
import android.telephony.PhoneNumberUtils
import android.text.TextUtils
import android.text.format.DateUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import dev.nx1.common.NxColors
import dev.nx1.common.NxKit
import java.util.Locale
import java.util.concurrent.Executors

/**
 * NX Phone (NX core app A7): Keypad and Recents over an NX bottom bar, sized for 320 × 584 dp. Also the DIAL
 * handler (tel: numbers from other apps fill the keypad; nothing is called until the call button is pressed).
 * When made the default phone app, [CallService] / [InCallActivity] show calls.
 */
class DialerActivity : Activity() {
    private lateinit var c: NxColors
    private var tab = 0
    private var number = ""
    private var log: List<LogEntry> = emptyList()
    private val worker = Executors.newSingleThreadExecutor()
    private fun dp(v: Number) = NxKit.dp(this, v.toFloat())

    private val permissions = arrayOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_CALL_LOG,
        Manifest.permission.READ_CONTACTS, Manifest.permission.READ_PHONE_STATE)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        take(intent)
        if (permissions.any { !Calls.can(this, it) } && !getPreferences(MODE_PRIVATE).getBoolean("asked", false)) {
            getPreferences(MODE_PRIVATE).edit().putBoolean("asked", true).apply()
            requestPermissions(permissions, 1)
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); take(intent); render() }
    override fun onResume() {
        super.onResume()
        render()
        // As the phone app, an incoming call shows as a full-screen notification.
        if (permissions.all { Calls.can(this, it) } && Calls.isDefault(this)) NxKit.askNotificationsOnce(this)
    }
    override fun onRequestPermissionsResult(requestCode: Int, p: Array<out String>, g: IntArray) = render()
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) { super.onConfigurationChanged(newConfig); render() }

    private fun take(i: Intent?) {
        if (i?.action == Intent.ACTION_DIAL || i?.action == Intent.ACTION_VIEW) {
            i.data?.takeIf { it.scheme == "tel" }?.schemeSpecificPart?.let { number = Keys.clean(it); tab = 0 }
            // The call log (a missed-call notification): Recents.
            if (i.type == android.provider.CallLog.Calls.CONTENT_TYPE) tab = 1
        }
    }

    private fun render() {
        c = NxColors(this)
        NxKit.edgeToEdge(this, c)
        val content = FrameLayout(this)
        content.addView(if (tab == 0) keypad() else recents())
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(c.page)
            addView(content, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(navBar())
        }
        NxKit.padForBars(root)
        setContentView(root)
    }

    private fun navBar() = LinearLayout(this).apply {
        setPadding(dp(8), dp(6), dp(8), dp(6))
        setBackgroundColor(c.card)
        listOf(R.string.keypad to R.drawable.ic_dialpad, R.string.recents to R.drawable.ic_history, R.string.contacts to R.drawable.ic_person)
            .forEachIndexed { n, (label, icon) ->
                val on = n == tab
                addView(LinearLayout(this@DialerActivity).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                    addView(ImageView(this@DialerActivity).apply {
                        setImageDrawable(getDrawable(icon)?.mutate()?.apply { setTint(if (on) c.onSecondaryContainer else c.muted) })
                        scaleType = ImageView.ScaleType.CENTER
                        if (on) background = NxKit.rounded(c.secondaryContainer, dp(16).toFloat())
                    }, LinearLayout.LayoutParams(dp(56), dp(32)))
                    addView(NxKit.text(this@DialerActivity, getString(label), 12f, if (on) c.ink else c.muted, if (on) NxKit.headline(this@DialerActivity) else NxKit.body(this@DialerActivity)).apply {
                        gravity = Gravity.CENTER; setPadding(0, dp(2), 0, 0)
                    })
                    contentDescription = getString(label)
                    background = NxKit.pressable(c.card, dp(16).toFloat(), c.ink)
                    setOnClickListener {
                        if (n == 2) openContacts() else if (tab != n) { tab = n; render() }
                    }
                }, LinearLayout.LayoutParams(0, dp(60), 1f))
            }
    }

    private fun openContacts() = runCatching {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CONTACTS))
    }.onFailure { Toast.makeText(this, R.string.no_app, Toast.LENGTH_SHORT).show() }

    // -- Keypad ---------------------------------------------------------------------------------------------------------

    private fun pretty(n: String) = PhoneNumberUtils.formatNumber(n, Locale.getDefault().country.ifEmpty { "MM" }) ?: n

    private fun keypad(): View {
        val display = TextView(this).apply {
            gravity = Gravity.CENTER; setTextColor(c.ink); typeface = NxKit.body(this@DialerActivity); maxLines = 1
            setAutoSizeTextTypeUniformWithConfiguration(20, 38, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
        }
        val nameLine = NxKit.text(this, "", 14f, c.primary, NxKit.headline(this)).apply { gravity = Gravity.CENTER }
        fun paint() {
            display.text = if (number.isEmpty()) "" else pretty(number)
            nameLine.text = Calls.name(this, number).orEmpty()
        }
        paint()
        val keys = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(28), 0, dp(28), 0) }
        listOf("123", "456", "789", "*0#").forEachIndexed { r, row ->
            keys.addView(LinearLayout(this).apply {
                row.forEachIndexed { k, ch ->
                    addView(LinearLayout(this@DialerActivity).apply {
                        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                        background = NxKit.pressable(c.cardHigh, dp(28).toFloat(), c.ink)
                        addView(NxKit.text(this@DialerActivity, ch.toString(), 26f, c.ink, NxKit.headline(this@DialerActivity)).apply { gravity = Gravity.CENTER })
                        Keys.LETTERS[ch]?.let { addView(NxKit.text(this@DialerActivity, it, 10f, c.muted).apply { gravity = Gravity.CENTER; letterSpacing = .15f }) }
                        contentDescription = ch.toString()
                        setOnClickListener { v -> v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); if (number.length < 40) number += ch; paint() }
                        if (ch == '0') setOnLongClickListener { if (number.length < 40) number += "+"; paint(); true }
                    }, LinearLayout.LayoutParams(0, dp(58), 1f).apply { if (k > 0) marginStart = dp(14) })
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(58)).apply { if (r > 0) topMargin = dp(10) })
        }
        val actions = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            addView(View(this@DialerActivity), LinearLayout.LayoutParams(dp(56), dp(56)))
            addView(ImageView(this@DialerActivity).apply {
                setImageDrawable(getDrawable(R.drawable.ic_call)?.mutate()?.apply { setTint(c.onPrimary) })
                scaleType = ImageView.ScaleType.CENTER; contentDescription = getString(R.string.call)
                background = NxKit.pressable(c.primary, dp(32).toFloat(), c.onPrimary)
                setOnClickListener { call(number) }
            }, LinearLayout.LayoutParams(dp(88), dp(64)).apply { setMargins(dp(24), 0, dp(24), 0) })
            addView(ImageView(this@DialerActivity).apply {
                setImageDrawable(getDrawable(R.drawable.ic_backspace)?.mutate()?.apply { setTint(c.ink) })
                scaleType = ImageView.ScaleType.CENTER; contentDescription = getString(R.string.delete)
                background = NxKit.pressable(c.page, dp(28).toFloat(), c.ink)
                visibility = if (number.isEmpty()) View.INVISIBLE else View.VISIBLE
                setOnClickListener { number = number.dropLast(1); paint(); visibility = if (number.isEmpty()) View.INVISIBLE else View.VISIBLE }
                setOnLongClickListener { number = ""; paint(); visibility = View.INVISIBLE; true }
            }, LinearLayout.LayoutParams(dp(56), dp(56)))
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            if (!Calls.isDefault(this@DialerActivity)) addView(defaultCard())
            addView(View(this@DialerActivity), LinearLayout.LayoutParams(0, 0, 1f))
            addView(display, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)).apply { setMargins(dp(24), 0, dp(24), 0) })
            addView(nameLine, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(24)))
            addView(View(this@DialerActivity), LinearLayout.LayoutParams(0, 0, .4f))
            addView(keys)
            addView(actions, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(0, dp(16), 0, dp(16)) })
        }
    }

    private fun defaultCard() = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(16), dp(10), dp(10), dp(10))
        background = NxKit.rounded(c.primaryContainer, dp(20).toFloat())
        addView(NxKit.text(this@DialerActivity, getString(R.string.default_hint), 13f, c.onPrimaryContainer), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(NxKit.text(this@DialerActivity, getString(R.string.make_default), 14f, c.onPrimary, NxKit.headline(this@DialerActivity)).apply {
            gravity = Gravity.CENTER; setPadding(dp(14), 0, dp(14), 0)
            background = NxKit.pressable(c.primary, dp(18).toFloat(), c.onPrimary)
            setOnClickListener {
                getSystemService(RoleManager::class.java)?.takeIf { it.isRoleAvailable(RoleManager.ROLE_DIALER) }?.let {
                    @Suppress("DEPRECATION") startActivityForResult(it.createRequestRoleIntent(RoleManager.ROLE_DIALER), 2)
                }
            }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36)))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(dp(16), dp(12), dp(16), 0) }
    }

    private fun call(n: String) {
        if (Keys.clean(n).isEmpty()) return
        if (!Calls.can(this, Manifest.permission.CALL_PHONE)) { requestPermissions(arrayOf(Manifest.permission.CALL_PHONE), 3); return }
        if (!Calls.place(this, n)) Toast.makeText(this, R.string.call_failed, Toast.LENGTH_SHORT).show()
    }

    // -- Recents --------------------------------------------------------------------------------------------------------

    private fun recents(): View {
        val list = ListView(this).apply { divider = null; clipToPadding = false; setPadding(dp(12), 0, dp(12), dp(16)); selector = getDrawable(android.R.color.transparent) }
        val empty = NxKit.text(this, getString(if (Calls.can(this, Manifest.permission.READ_CALL_LOG)) R.string.no_calls else R.string.allow_call_log), 15f, c.muted).apply {
            gravity = Gravity.CENTER; setPadding(dp(24), dp(48), dp(24), dp(24))
            if (!Calls.can(this@DialerActivity, Manifest.permission.READ_CALL_LOG)) setOnClickListener { requestPermissions(permissions, 1) }
        }
        val adapter = object : BaseAdapter() {
            override fun getCount() = log.size
            override fun getItem(p: Int) = log[p]
            override fun getItemId(p: Int) = p.toLong()
            override fun getView(p: Int, convert: View?, parent: ViewGroup?) = logRow(log[p])
        }
        list.adapter = adapter
        list.emptyView = empty
        worker.execute {
            val l = Calls.log(this).map { e -> e.copy(name = e.name ?: Calls.name(this, e.number)) }
            runOnUiThread { log = l; adapter.notifyDataSetChanged() }
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(NxKit.text(this@DialerActivity, getString(R.string.recents), 32f, c.ink, NxKit.headline(this@DialerActivity)).apply { setPadding(dp(24), dp(20), dp(24), dp(8)) })
            addView(FrameLayout(this@DialerActivity).apply {
                addView(list); addView(empty, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        }
    }

    private fun logRow(e: LogEntry) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(12), dp(10), dp(6), dp(10))
        background = NxKit.pressable(c.page, dp(18).toFloat(), c.ink)
        val missed = e.type == CallLog.Calls.MISSED_TYPE || e.type == CallLog.Calls.REJECTED_TYPE
        val icon = when (e.type) { CallLog.Calls.OUTGOING_TYPE -> R.drawable.ic_outgoing; CallLog.Calls.INCOMING_TYPE -> R.drawable.ic_incoming; else -> R.drawable.ic_missed }
        addView(ImageView(this@DialerActivity).apply {
            setImageDrawable(getDrawable(icon)?.mutate()?.apply { setTint(if (missed) c.error else c.muted) })
        }, LinearLayout.LayoutParams(dp(24), dp(24)))
        addView(LinearLayout(this@DialerActivity).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, dp(8), 0)
            addView(NxKit.text(this@DialerActivity, e.name ?: pretty(e.number).ifEmpty { getString(R.string.unknown) }, 16f, if (missed) c.error else c.ink).apply {
                maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            })
            val whenText = DateUtils.getRelativeTimeSpanString(e.date, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE)
            addView(NxKit.text(this@DialerActivity, if (e.duration > 0) "$whenText · ${Keys.duration(e.duration)}" else whenText.toString(), 13f, c.muted))
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(ImageView(this@DialerActivity).apply {
            setImageDrawable(getDrawable(R.drawable.ic_call)?.mutate()?.apply { setTint(c.primary) })
            scaleType = ImageView.ScaleType.CENTER; contentDescription = getString(R.string.call)
            background = NxKit.pressable(c.page, dp(22).toFloat(), c.ink)
            setOnClickListener { call(e.number) }
        }, LinearLayout.LayoutParams(dp(44), dp(44)))
        // Tapping the row puts the number on the keypad (no call).
        setOnClickListener { number = Keys.clean(e.number); tab = 0; render() }
    }
}
