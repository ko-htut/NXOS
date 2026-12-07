package dev.nx1.contacts

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import dev.nx1.common.NxColors
import dev.nx1.common.NxKit
import java.util.concurrent.Executors

/** Shared bits of the NX Contacts screens. */
object Ui {
    /** Avatar fills from the theme's container colours, chosen per name. */
    fun tones(c: NxColors) = listOf(c.primaryContainer to c.onPrimaryContainer, c.secondaryContainer to c.onSecondaryContainer,
        c.tertiaryContainer to c.onTertiaryContainer, c.cardHigh to c.ink, c.primaryContainer to c.onPrimaryContainer,
        c.tertiaryContainer to c.onTertiaryContainer)

    /** A round avatar: the contact photo, else initials on a colour. */
    fun avatar(ctx: Context, c: NxColors, name: String, photo: String?, sizePx: Int): View = FrameLayout(ctx).apply {
        val (fill, ink) = tones(c)[Names.tone(name)]
        background = NxKit.rounded(fill, sizePx / 2f)
        clipToOutline = true
        addView(TextView(ctx).apply {
            text = Names.initials(name); gravity = Gravity.CENTER; setTextColor(ink); typeface = NxKit.headline(ctx)
            textSize = sizePx / ctx.resources.displayMetrics.density * 0.4f
        }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        if (photo != null) addView(ImageView(ctx).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            runCatching { setImageURI(Uri.parse(photo)) }
        }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    fun granted(ctx: Context) = ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED &&
        ctx.checkSelfPermission(Manifest.permission.WRITE_CONTACTS) == PackageManager.PERMISSION_GRANTED
}

/**
 * NX Contacts (NX core app A5): favourites and everyone A–Z (Myanmar names under their first letter), search, and
 * + to add. Also answers ACTION_PICK for a contact or a phone number. Sized for 320 dp, theme pack colours.
 */
class ContactsActivity : Activity() {
    private lateinit var c: NxColors
    private var people: List<Person> = emptyList()
    private var rows: List<Any> = emptyList()  // String = section header, Person = row
    private var query = ""
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var generation = 0
    private var adapter: BaseAdapter? = null
    private lateinit var empty: TextView

    private fun dp(v: Number) = NxKit.dp(this, v.toFloat())

    /** Picking for another app: a contact, or a phone number. */
    private val picking get() = intent?.action == Intent.ACTION_PICK || intent?.action == Intent.ACTION_GET_CONTENT
    private val pickPhone get() = intent?.type == ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE ||
        intent?.data?.toString()?.contains("phones") == true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Ui.granted(this)) requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS), 1)
    }

    override fun onResume() { super.onResume(); render() }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) = render()

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) { super.onConfigurationChanged(newConfig); render() }

    private fun render() {
        c = NxColors(this)
        NxKit.edgeToEdge(this, c)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(c.page) }
        NxKit.padForBars(root)
        root.addView(NxKit.text(this, getString(if (picking) R.string.choose_contact else R.string.app_name), 32f, c.ink, NxKit.headline(this)).apply {
            setPadding(dp(24), dp(20), dp(24), dp(8))
        })
        if (!Ui.granted(this)) { root.addView(accessCard()); setContentView(root); return }

        // Search
        val search = EditText(this).apply {
            hint = getString(R.string.search_contacts); setSingleLine(); textSize = 16f; setTextColor(c.ink); setHintTextColor(c.muted)
            background = null; setText(query); typeface = NxKit.body(this@ContactsActivity)
        }
        val reload = Runnable { load() }
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, d: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, d: Int) {}
            override fun afterTextChanged(s: Editable?) { query = s.toString(); main.removeCallbacks(reload); main.postDelayed(reload, 200) }
        })
        root.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), 0, dp(16), 0)
            background = NxKit.rounded(c.card, dp(26).toFloat())
            addView(ImageView(this@ContactsActivity).apply { setImageDrawable(getDrawable(R.drawable.ic_search)?.mutate()?.apply { setTint(c.muted) }) })
            addView(search, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(10) })
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)).apply { setMargins(dp(16), 0, dp(16), dp(8)) })

        val list = ListView(this).apply {
            divider = null; clipToPadding = false; isFastScrollEnabled = true
            setPadding(dp(12), 0, dp(12), dp(96)); selector = getDrawable(android.R.color.transparent)
        }
        empty = NxKit.text(this, getString(R.string.loading), 15f, c.muted).apply { gravity = Gravity.CENTER; setPadding(dp(24), dp(48), dp(24), dp(24)) }
        adapter = object : BaseAdapter() {
            override fun getCount() = rows.size
            override fun getItem(p: Int) = rows[p]
            override fun getItemId(p: Int) = p.toLong()
            override fun getViewTypeCount() = 2
            override fun getItemViewType(p: Int) = if (rows[p] is String) 0 else 1
            override fun isEnabled(p: Int) = rows[p] is Person
            override fun getView(p: Int, convert: View?, parent: ViewGroup?): View = when (val r = rows[p]) {
                is String -> NxKit.text(this@ContactsActivity, r, 13f, c.primary, NxKit.headline(this@ContactsActivity)).apply { setPadding(dp(14), dp(14), 0, dp(4)) }
                else -> row(r as Person)
            }
        }
        list.adapter = adapter
        list.emptyView = empty
        val body = FrameLayout(this).apply {
            addView(list); addView(empty, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            if (!picking) addView(ImageView(this@ContactsActivity).apply {
                setImageDrawable(getDrawable(R.drawable.ic_add)?.mutate()?.apply { setTint(c.onPrimaryContainer) })
                scaleType = ImageView.ScaleType.CENTER
                background = NxKit.pressable(c.primaryContainer, dp(20).toFloat(), c.ink)
                elevation = dp(3).toFloat()
                contentDescription = getString(R.string.new_contact)
                setOnClickListener { startActivity(Intent(this@ContactsActivity, EditActivity::class.java)) }
            }, FrameLayout.LayoutParams(dp(60), dp(60), Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, dp(20), dp(20)) })
        }
        root.addView(body, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        load()
    }

    private fun accessCard() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(24), dp(28), dp(24), dp(24))
        addView(NxKit.text(this@ContactsActivity, getString(R.string.access_title), 20f, c.ink, NxKit.headline(this@ContactsActivity)).apply { gravity = Gravity.CENTER })
        addView(NxKit.text(this@ContactsActivity, getString(R.string.access_body), 15f, c.muted).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, 0) })
        addView(NxKit.text(this@ContactsActivity, getString(R.string.allow), 16f, c.onPrimary, NxKit.headline(this@ContactsActivity)).apply {
            gravity = Gravity.CENTER
            background = NxKit.pressable(c.primary, dp(28).toFloat(), c.onPrimary)
            setOnClickListener { requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS), 1) }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)).apply { topMargin = dp(24) })
    }

    private fun load() {
        val gen = ++generation
        val q = query
        worker.execute {
            val list = People.list(this, q)
            main.post {
                if (gen != generation) return@post
                people = list
                val out = mutableListOf<Any>()
                val fav = list.filter { it.starred }
                if (q.isBlank() && fav.isNotEmpty()) { out.add(getString(R.string.favourites)); out.addAll(fav) }
                var section: String? = null
                list.forEach { p ->
                    val s = Names.section(p.name)
                    if (s != section) { out += s; section = s }
                    out += p
                }
                rows = out
                empty.text = getString(if (q.isBlank()) R.string.no_contacts else R.string.no_results)
                adapter?.notifyDataSetChanged()
            }
        }
    }

    private fun row(p: Person) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(10), dp(8), dp(10), dp(8))
        background = NxKit.pressable(c.page, dp(18).toFloat(), c.ink)
        addView(Ui.avatar(this@ContactsActivity, c, p.name, p.photo, dp(42)), LinearLayout.LayoutParams(dp(42), dp(42)))
        addView(NxKit.text(this@ContactsActivity, p.name.ifEmpty { getString(R.string.no_name) }, 16f, c.ink).apply {
            maxLines = 1; ellipsize = TextUtils.TruncateAt.END; setPadding(dp(14), 0, 0, 0)
            if (p.starred) setTypeface(typeface, Typeface.BOLD)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        setOnClickListener { open(p) }
    }

    private fun open(p: Person) {
        if (!picking) { startActivity(Intent(this, PersonActivity::class.java).putExtra(PersonActivity.EXTRA_ID, p.id)); return }
        if (!pickPhone) {
            setResult(RESULT_OK, Intent().setData(ContactsContract.Contacts.getLookupUri(p.id, p.lookup)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            finish(); return
        }
        // A phone number: the only one, or let the person choose.
        worker.execute {
            val numbers = People.details(this, p.id)?.phones.orEmpty()
            main.post {
                fun done(e: Entry) {
                    val uri = People.phoneUri(this, p.id, e.value) ?: return
                    setResult(RESULT_OK, Intent().setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)); finish()
                }
                when (numbers.size) {
                    0 -> android.widget.Toast.makeText(this, R.string.no_number, android.widget.Toast.LENGTH_SHORT).show()
                    1 -> done(numbers[0])
                    else -> android.app.AlertDialog.Builder(this).setTitle(p.name)
                        .setItems(numbers.map { "${it.value}  ·  ${People.phoneLabel(this, it)}" }.toTypedArray()) { _, i -> done(numbers[i]) }.show()
                }
            }
        }
    }
}
