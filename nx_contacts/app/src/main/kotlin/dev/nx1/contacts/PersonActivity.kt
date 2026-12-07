package dev.nx1.contacts

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import dev.nx1.common.NxColors
import dev.nx1.common.NxKit
import java.util.concurrent.Executors

/**
 * One contact: avatar, name, Call / Message / Email, numbers and emails (tap to dial or write, touch & hold to copy),
 * favourite, edit and delete. Calling opens the dialer with the number (it does not call by itself).
 */
class PersonActivity : Activity() {
    private lateinit var c: NxColors
    private var contactId = -1L
    private var details: Details? = null
    private val worker = Executors.newSingleThreadExecutor()
    private fun dp(v: Number) = NxKit.dp(this, v.toFloat())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Ui.granted(this)) { startActivity(Intent(this, ContactsActivity::class.java)); finish(); return }
        contactId = intent.getLongExtra(EXTRA_ID, -1)
        if (contactId < 0) intent.data?.let { u -> contactId = People.idFrom(this, u) ?: -1 }
        if (contactId < 0) { finish(); return }
    }

    override fun onResume() {
        super.onResume()
        if (contactId < 0) return
        worker.execute {
            val d = People.details(this, contactId)
            runOnUiThread { if (d == null) finish() else { details = d; render(d) } }
        }
    }

    private fun render(d: Details) {
        c = NxColors(this)
        NxKit.edgeToEdge(this, c)
        val p = d.person
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(dp(16), 0, dp(16), dp(32)) }

        // Top bar: back, favourite, edit, more
        val bar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            addView(icon(R.drawable.ic_back, R.string.back) { finish() })
            addView(View(this@PersonActivity), LinearLayout.LayoutParams(0, 1, 1f))
            addView(icon(if (p.starred) R.drawable.ic_star_on else R.drawable.ic_star, if (p.starred) R.string.unfavourite else R.string.favourite) {
                worker.execute { People.star(this@PersonActivity, p.id, !p.starred); runOnUiThread { onResume() } }
            })
            addView(icon(R.drawable.ic_rename, R.string.edit) {
                startActivity(Intent(this@PersonActivity, EditActivity::class.java).putExtra(EditActivity.EXTRA_ID, p.id))
            })
            addView(icon(R.drawable.ic_delete, R.string.delete) { confirmDelete(p) })
        }

        col.addView(Ui.avatar(this, c, p.name, p.photo, dp(112)), LinearLayout.LayoutParams(dp(112), dp(112)).apply { topMargin = dp(8) })
        col.addView(NxKit.text(this, p.name.ifEmpty { getString(R.string.no_name) }, 26f, c.ink, NxKit.headline(this)).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(14), 0, dp(16))
        })

        // Quick actions
        val first = d.phones.firstOrNull()?.value
        val email = d.emails.firstOrNull()?.value
        col.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER
            listOf(Triple(R.drawable.ic_call, R.string.call, first?.let { { dial(it) } }),
                Triple(R.drawable.ic_message, R.string.message, first?.let { { sms(it) } }),
                Triple(R.drawable.ic_email, R.string.email, email?.let { { mail(it) } })).forEach { (res, label, act) ->
                addView(LinearLayout(this@PersonActivity).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                    alpha = if (act == null) .4f else 1f
                    addView(ImageView(this@PersonActivity).apply {
                        setImageDrawable(getDrawable(res)?.mutate()?.apply { setTint(c.onSecondaryContainer) })
                        scaleType = ImageView.ScaleType.CENTER
                        background = NxKit.rounded(c.secondaryContainer, dp(24).toFloat())
                    }, LinearLayout.LayoutParams(dp(64), dp(48)))
                    addView(NxKit.text(this@PersonActivity, getString(label), 13f, c.ink).apply { gravity = Gravity.CENTER; setPadding(0, dp(4), 0, 0) })
                    if (act != null) setOnClickListener { it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); act() }
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })

        // Numbers and emails
        if (d.phones.isNotEmpty() || d.emails.isNotEmpty()) col.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = NxKit.rounded(c.card, dp(24).toFloat())
            clipToOutline = true
            d.phones.forEach { e -> addView(entryRow(R.drawable.ic_call, e.value, People.phoneLabel(this@PersonActivity, e), { dial(e.value) }, { sms(e.value) })) }
            d.emails.forEach { e -> addView(entryRow(R.drawable.ic_email, e.value, People.emailLabel(this@PersonActivity, e), { mail(e.value) }, null)) }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        else col.addView(NxKit.text(this, getString(R.string.no_details), 14f, c.muted).apply { gravity = Gravity.CENTER })

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(c.page)
            addView(bar)
            addView(ScrollView(this@PersonActivity).apply { isVerticalScrollBarEnabled = false; addView(col) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        }
        NxKit.padForBars(root)
        setContentView(root)
    }

    private fun icon(res: Int, desc: Int, click: () -> Unit) = ImageView(this).apply {
        setImageDrawable(getDrawable(res)?.mutate()?.apply { setTint(c.ink) })
        scaleType = ImageView.ScaleType.CENTER; contentDescription = getString(desc)
        background = NxKit.pressable(c.page, dp(22).toFloat(), c.ink)
        setOnClickListener { click() }
        layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
    }

    private fun entryRow(res: Int, value: String, label: String, tap: () -> Unit, second: (() -> Unit)?) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(18), dp(12), dp(10), dp(12))
        background = NxKit.pressable(c.card, 0f, c.ink)
        addView(ImageView(this@PersonActivity).apply { setImageDrawable(getDrawable(res)?.mutate()?.apply { setTint(c.primary) }) }, LinearLayout.LayoutParams(dp(24), dp(24)))
        addView(LinearLayout(this@PersonActivity).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(16), 0, 0, 0)
            addView(NxKit.text(this@PersonActivity, value, 16f, c.ink))
            addView(NxKit.text(this@PersonActivity, label, 13f, c.muted))
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (second != null) addView(ImageView(this@PersonActivity).apply {
            setImageDrawable(getDrawable(R.drawable.ic_message)?.mutate()?.apply { setTint(c.ink) })
            scaleType = ImageView.ScaleType.CENTER; contentDescription = getString(R.string.message)
            background = NxKit.pressable(c.card, dp(20).toFloat(), c.ink)
            setOnClickListener { second() }
        }, LinearLayout.LayoutParams(dp(44), dp(44)))
        setOnClickListener { tap() }
        setOnLongClickListener {
            getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(label, value)); true
        }
    }

    private fun launch(i: Intent) = try { startActivity(i) } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, R.string.no_app, Toast.LENGTH_SHORT).show()
    }

    private fun dial(n: String) = launch(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", n, null)))
    private fun sms(n: String) = launch(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", n, null)))
    private fun mail(e: String) = launch(Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", e, null)))

    private fun confirmDelete(p: Person) {
        AlertDialog.Builder(this).setTitle(getString(R.string.delete_q, p.name.ifEmpty { getString(R.string.no_name) }))
            .setMessage(R.string.delete_body)
            .setPositiveButton(R.string.delete) { _, _ -> worker.execute { People.delete(this, p.id); runOnUiThread { finish() } } }
            .setNegativeButton(R.string.cancel, null).show()
    }

    companion object { const val EXTRA_ID = "dev.nx1.contacts.ID" }
}
