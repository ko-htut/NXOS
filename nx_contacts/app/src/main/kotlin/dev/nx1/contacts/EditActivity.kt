package dev.nx1.contacts

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import dev.nx1.common.NxColors
import dev.nx1.common.NxKit
import java.util.concurrent.Executors

/**
 * New / edit contact: name, phone numbers and emails (each with a type you tap to change). Also answers other apps'
 * INSERT, INSERT_OR_EDIT (name / phone / email extras) and EDIT of a contact.
 */
class EditActivity : Activity() {
    private lateinit var c: NxColors
    private val worker = Executors.newSingleThreadExecutor()
    private fun dp(v: Number) = NxKit.dp(this, v.toFloat())

    private var contactId: Long? = null
    private var rawId: Long? = null
    private lateinit var name: EditText
    private lateinit var phonesBox: LinearLayout
    private lateinit var emailsBox: LinearLayout

    private val phoneTypes = listOf(Phone.TYPE_MOBILE, Phone.TYPE_HOME, Phone.TYPE_WORK, Phone.TYPE_OTHER)
    private val emailTypes = listOf(Email.TYPE_HOME, Email.TYPE_WORK, Email.TYPE_OTHER)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Ui.granted(this)) { startActivity(Intent(this, ContactsActivity::class.java)); finish(); return }
        c = NxColors(this)
        NxKit.edgeToEdge(this, c)
        val id = intent.getLongExtra(EXTRA_ID, -1).takeIf { it >= 0 }
            ?: if (intent.action == Intent.ACTION_EDIT) intent.data?.let { People.idFrom(this, it) } else null
        worker.execute {
            val d = id?.let { People.details(this, it) }
            runOnUiThread { build(d) }
        }
    }

    private fun build(d: Details?) {
        contactId = d?.person?.id
        rawId = d?.rawIds?.firstOrNull()
        val extraName = intent.getStringExtra(ContactsContract.Intents.Insert.NAME)
        val extraPhone = intent.getStringExtra(ContactsContract.Intents.Insert.PHONE)
        val extraEmail = intent.getStringExtra(ContactsContract.Intents.Insert.EMAIL)

        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), 0, dp(16), dp(32)) }
        val bar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(16), dp(8))
            addView(ImageView(this@EditActivity).apply {
                setImageDrawable(getDrawable(R.drawable.ic_close)?.mutate()?.apply { setTint(c.ink) })
                scaleType = ImageView.ScaleType.CENTER; contentDescription = getString(R.string.cancel)
                background = NxKit.pressable(c.page, dp(22).toFloat(), c.ink)
                setOnClickListener { finish() }
            }, LinearLayout.LayoutParams(dp(44), dp(44)))
            addView(NxKit.text(this@EditActivity, getString(if (d == null) R.string.new_contact else R.string.edit_contact), 20f, c.ink,
                NxKit.headline(this@EditActivity)).apply {
                // One line beside Save: "အဆက်အသွယ် အသစ်" shrinks to fit instead of wrapping.
                setPadding(dp(8), 0, 0, 0); maxLines = 1; gravity = Gravity.CENTER_VERTICAL
                setAutoSizeTextTypeUniformWithConfiguration(14, 20, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
            }, LinearLayout.LayoutParams(0, dp(44), 1f))
            addView(NxKit.text(this@EditActivity, getString(R.string.save), 16f, c.onPrimary, NxKit.headline(this@EditActivity)).apply {
                gravity = Gravity.CENTER; setPadding(dp(22), 0, dp(22), 0)
                background = NxKit.pressable(c.primary, dp(22).toFloat(), c.onPrimary)
                setOnClickListener { save() }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(44)))
        }

        name = field(getString(R.string.name), d?.person?.name ?: extraName.orEmpty(), InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PERSON_NAME or InputType.TYPE_TEXT_FLAG_CAP_WORDS).apply { textSize = 20f }
        col.addView(card(name))

        phonesBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        (d?.phones ?: listOfNotNull(extraPhone?.let { Entry(it, Phone.TYPE_MOBILE, null) })).ifEmpty { listOf(Entry("", Phone.TYPE_MOBILE, null)) }
            .forEach { addEntry(phonesBox, it, true) }
        col.addView(card(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(label(R.string.phones)); addView(phonesBox)
            addView(addButton(R.string.add_phone) { addEntry(phonesBox, Entry("", Phone.TYPE_MOBILE, null), true) })
        }))

        emailsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        (d?.emails ?: listOfNotNull(extraEmail?.let { Entry(it, Email.TYPE_HOME, null) })).forEach { addEntry(emailsBox, it, false) }
        col.addView(card(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(label(R.string.emails)); addView(emailsBox)
            addView(addButton(R.string.add_email) { addEntry(emailsBox, Entry("", Email.TYPE_HOME, null), false) })
        }))

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(c.page)
            addView(bar)
            addView(ScrollView(this@EditActivity).apply { isVerticalScrollBarEnabled = false; addView(col) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        }
        NxKit.padForBars(root)
        setContentView(root)
        if (d == null && extraName == null) name.post { name.requestFocus() }
    }

    private fun card(v: View) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(12), dp(18), dp(12))
        background = NxKit.rounded(c.card, dp(24).toFloat())
        addView(v)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) }
    }

    private fun label(s: Int) = NxKit.text(this, getString(s), 13f, c.muted, NxKit.headline(this)).apply { setPadding(0, 0, 0, dp(4)) }

    private fun field(hint: String, text: String, type: Int) = EditText(this).apply {
        this.hint = hint; setText(text); textSize = 16f; setTextColor(c.ink); setHintTextColor(c.muted)
        typeface = NxKit.body(this@EditActivity); background = null; inputType = type; setPadding(0, dp(6), 0, dp(6))
    }

    private fun addButton(s: Int, click: () -> Unit) = NxKit.text(this, "+  " + getString(s), 15f, c.primary, NxKit.headline(this)).apply {
        setPadding(0, dp(10), 0, dp(4))
        setOnClickListener { click() }
    }

    /** One number / email row: the value, a type chip that cycles (Mobile → Home → Work → Other), and remove. */
    private fun addEntry(box: LinearLayout, e: Entry, phone: Boolean) {
        val types = if (phone) phoneTypes else emailTypes
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val value = field(getString(if (phone) R.string.phone else R.string.email), e.value,
            if (phone) InputType.TYPE_CLASS_PHONE else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
        var type = if (e.type in types) e.type else types.last()
        val chip = NxKit.text(this, "", 13f, c.onSecondaryContainer, NxKit.headline(this)).apply {
            gravity = Gravity.CENTER; setPadding(dp(10), 0, dp(10), 0)
            background = NxKit.pressable(c.secondaryContainer, dp(14).toFloat(), c.ink)
        }
        fun paint() { chip.text = if (phone) Phone.getTypeLabel(resources, type, null) else Email.getTypeLabel(resources, type, null) }
        paint()
        chip.setOnClickListener { type = types[(types.indexOf(type) + 1) % types.size]; paint() }
        row.tag = { Entry(value.text.toString(), type, null) }
        row.addView(value, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(chip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(30)))
        row.addView(ImageView(this).apply {
            setImageDrawable(getDrawable(R.drawable.ic_close)?.mutate()?.apply { setTint(c.muted) })
            scaleType = ImageView.ScaleType.CENTER; contentDescription = getString(R.string.remove)
            setOnClickListener { box.removeView(row) }
        }, LinearLayout.LayoutParams(dp(40), dp(40)))
        box.addView(row)
    }

    @Suppress("UNCHECKED_CAST")
    private fun entries(box: LinearLayout) = (0 until box.childCount).mapNotNull { (box.getChildAt(it).tag as? () -> Entry)?.invoke() }
        .filter { it.value.isNotBlank() }

    private fun save() {
        val draft = Draft(name.text.toString(), entries(phonesBox), entries(emailsBox))
        if (draft.name.isBlank() && draft.phones.isEmpty() && draft.emails.isEmpty()) { finish(); return }
        worker.execute {
            val id = People.save(this, rawId, draft)
            runOnUiThread {
                if (id == null) { Toast.makeText(this, R.string.save_failed, Toast.LENGTH_SHORT).show(); return@runOnUiThread }
                if (intent.action == Intent.ACTION_INSERT || intent.action == Intent.ACTION_INSERT_OR_EDIT) {
                    setResult(RESULT_OK, Intent().setData(android.content.ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id)))
                } else if (contactId == null) {
                    startActivity(Intent(this, PersonActivity::class.java).putExtra(PersonActivity.EXTRA_ID, id))
                }
                finish()
            }
        }
    }

    companion object { const val EXTRA_ID = "dev.nx1.contacts.EDIT_ID" }

}
