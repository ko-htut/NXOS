package dev.nx1.files

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.text.format.DateUtils
import android.text.format.Formatter
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import dev.nx1.common.NxColors
import dev.nx1.common.NxKit
import java.io.File
import java.util.concurrent.Executors

/**
 * NX Files (NX core app A3): Home (storage, categories, recent files, search) and folder browsing over shared
 * storage, with select → share / copy / move / rename / delete, new folder, sort and hidden files, in the theme
 * pack's colours and font at 320 dp. Needs All files access, which the person turns on in Settings.
 */
class FilesActivity : Activity() {
    private sealed interface Screen
    private object Home : Screen
    private data class Folder(val dir: File) : Screen
    private data class Cat(val cat: Category) : Screen
    private data class Search(val query: String) : Screen

    private lateinit var c: NxColors
    private val stack = ArrayList<Screen>().apply { add(Home) }
    private val screen get() = stack.last()
    private val selected = LinkedHashSet<File>()
    /** Files waiting to be pasted, and whether it is a move. */
    private var clip: List<File>? = null
    private var clipMove = false
    private var items: List<Item> = emptyList()
    private var adapter: Adapter? = null
    private var emptyView: TextView? = null
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var generation = 0

    private val prefs get() = getSharedPreferences("files", MODE_PRIVATE)
    private var sort: Sort
        get() = Sort.entries.getOrElse(prefs.getInt("sort", 0)) { Sort.NAME }
        set(v) = prefs.edit().putInt("sort", v.ordinal).apply()
    private var hidden: Boolean
        get() = prefs.getBoolean("hidden", false)
        set(v) = prefs.edit().putBoolean("hidden", v).apply()

    private fun dp(v: Number) = NxKit.dp(this, v.toFloat())
    private val granted get() = Environment.isExternalStorageManager()

    private val back = OnBackInvokedCallback { goBack() }
    private var backRegistered = false
    private var topHolder: FrameLayout? = null
    private var bottomHolder: FrameLayout? = null
    private var shownAccess: Boolean? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.getString("dir")?.let { stack += Folder(File(it)) }
        render()
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        (screen as? Folder)?.let { out.putString("dir", it.dir.path) }
    }

    /** Files may have changed while away, or access was just granted: reload, keeping a list's scroll position. */
    override fun onResume() {
        super.onResume()
        if (shownAccess != granted || screen == Home || adapter == null) render() else load()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        render()
    }

    private fun goBack() {
        when {
            selected.isNotEmpty() -> { selected.clear(); chrome(); return }
            stack.size > 1 -> stack.removeAt(stack.size - 1)
            else -> return
        }
        render()
    }

    private fun go(s: Screen) {
        selected.clear()
        stack += s
        render()
    }

    // -- Shell ----------------------------------------------------------------------------------------------------------

    /** Builds the whole screen (screen changes); selection changes only redo the bars ([chrome]). */
    private fun render() {
        c = NxColors(this)
        NxKit.edgeToEdge(this, c)
        adapter = null
        shownAccess = granted
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(c.page) }
        NxKit.padForBars(root)
        if (!granted) {
            root.addView(title(getString(R.string.app_name)))
            root.addView(accessCard())
            setContentView(root)
            return
        }
        topHolder = FrameLayout(this).also { root.addView(it) }
        val body = FrameLayout(this)
        body.addView(if (screen == Home) home() else listScreen())
        root.addView(body, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        bottomHolder = FrameLayout(this).also { root.addView(it) }
        setContentView(root)
        chrome()
    }

    /** The top and bottom bars and Back, which follow the selection and the paste clip. */
    private fun chrome() {
        val want = selected.isNotEmpty() || stack.size > 1
        if (want != backRegistered) {
            if (want) onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, back)
            else onBackInvokedDispatcher.unregisterOnBackInvokedCallback(back)
            backRegistered = want
        }
        // The search field keeps its focus and text while selecting.
        if (!(screen is Search && selected.isEmpty() && topHolder?.childCount == 1 && topHolder?.tag == "search")) {
            topHolder?.removeAllViews(); topHolder?.addView(topBar()); topHolder?.tag = if (screen is Search && selected.isEmpty()) "search" else null
        }
        bottomHolder?.removeAllViews(); bottomBar()?.let { bottomHolder?.addView(it) }
        adapter?.notifyDataSetChanged()
    }

    private fun title(s: String) = NxKit.text(this, s, 32f, c.ink, NxKit.headline(this)).apply { setPadding(dp(24), dp(20), dp(24), dp(8)) }

    private fun icon(res: Int, tint: Int) = getDrawable(res)?.mutate()?.apply { setTint(tint) }

    private fun iconButton(res: Int, desc: Int, onClick: (View) -> Unit) = ImageView(this).apply {
        setImageDrawable(icon(res, c.ink))
        scaleType = ImageView.ScaleType.CENTER
        contentDescription = getString(desc)
        background = NxKit.pressable(c.page, dp(20).toFloat(), c.ink)
        setOnClickListener { it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); onClick(it) }
    }

    private fun screenTitle(): String = when (val s = screen) {
        Home -> getString(R.string.app_name)
        is Folder -> if (s.dir.path == Fs.root.path) getString(R.string.internal_storage) else s.dir.name
        is Cat -> getString(catName(s.cat))
        is Search -> getString(R.string.search)
    }

    private fun topBar(): View {
        if (selected.isNotEmpty()) return LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            addView(iconButton(R.drawable.ic_close, R.string.cancel) { selected.clear(); chrome() }, LinearLayout.LayoutParams(dp(44), dp(44)))
            addView(NxKit.text(this@FilesActivity, getString(R.string.n_selected, selected.size), 20f, c.ink, NxKit.headline(this@FilesActivity)).apply {
                setPadding(dp(8), 0, 0, 0)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(iconButton(R.drawable.ic_select_all, R.string.select_all) {
                if (selected.size == items.size) selected.clear() else selected.addAll(items.map { it.file }); chrome()
            }, LinearLayout.LayoutParams(dp(44), dp(44)))
        }
        if (screen == Home) return title(getString(R.string.app_name))
        if (screen is Search) return searchBar()
        return LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(4))
            addView(iconButton(R.drawable.ic_back, R.string.back) { goBack() }, LinearLayout.LayoutParams(dp(44), dp(44)))
            addView(NxKit.text(this@FilesActivity, screenTitle(), 22f, c.ink, NxKit.headline(this@FilesActivity)).apply {
                setPadding(dp(8), 0, 0, 0); maxLines = 1; ellipsize = TextUtils.TruncateAt.MIDDLE
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(iconButton(R.drawable.ic_search, R.string.search) { go(Search("")) }, LinearLayout.LayoutParams(dp(44), dp(44)))
            addView(iconButton(R.drawable.ic_more, R.string.more) { menu(it) }, LinearLayout.LayoutParams(dp(44), dp(44)))
        }
    }

    private fun menu(anchor: View) = PopupMenu(this, anchor).apply {
        val folder = screen is Folder
        if (folder) menu.add(0, 1, 0, R.string.new_folder)
        val sortMenu = menu.addSubMenu(0, 2, 1, R.string.sort_by)
        listOf(Sort.NAME to R.string.sort_name, Sort.DATE to R.string.sort_date, Sort.SIZE to R.string.sort_size).forEach { (s, label) ->
            sortMenu.add(1, 10 + s.ordinal, 0, label).apply { isCheckable = true; isChecked = sort == s }
        }
        sortMenu.setGroupCheckable(1, true, true)
        if (folder) menu.add(0, 3, 2, R.string.show_hidden).apply { isCheckable = true; isChecked = hidden }
        setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> newFolder()
                3 -> { hidden = !hidden; render() }
                in 10..12 -> { sort = Sort.entries[item.itemId - 10]; render() }
            }
            true
        }
        show()
    }

    // -- All files access -----------------------------------------------------------------------------------------------

    private fun accessCard() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(24), dp(28), dp(24), dp(24))
        addView(ImageView(this@FilesActivity).apply {
            setImageDrawable(icon(R.drawable.ic_folder, c.onPrimaryContainer)); scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(22), dp(22), dp(22), dp(22)); background = NxKit.rounded(c.primaryContainer, dp(32).toFloat())
        }, LinearLayout.LayoutParams(dp(88), dp(88)))
        addView(NxKit.text(this@FilesActivity, getString(R.string.access_title), 20f, c.ink, NxKit.headline(this@FilesActivity)).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(20), 0, dp(8))
        })
        addView(NxKit.text(this@FilesActivity, getString(R.string.access_body), 15f, c.muted).apply { gravity = Gravity.CENTER })
        addView(NxKit.text(this@FilesActivity, getString(R.string.access_button), 16f, c.onPrimary, NxKit.headline(this@FilesActivity)).apply {
            gravity = Gravity.CENTER
            background = NxKit.pressable(c.primary, dp(28).toFloat(), c.onPrimary)
            setOnClickListener {
                runCatching { startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))) }
                    .onFailure { startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
            }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)).apply { topMargin = dp(24) })
    }

    // -- Home -----------------------------------------------------------------------------------------------------------

    private fun catName(cat: Category) = when (cat) {
        Category.IMAGES -> R.string.cat_images; Category.VIDEOS -> R.string.cat_videos; Category.AUDIO -> R.string.cat_audio
        Category.DOCUMENTS -> R.string.cat_documents; Category.DOWNLOADS -> R.string.cat_downloads; Category.APKS -> R.string.cat_apps
    }

    private fun catIcon(cat: Category) = when (cat) {
        Category.IMAGES -> R.drawable.ic_image; Category.VIDEOS -> R.drawable.ic_video; Category.AUDIO -> R.drawable.ic_audio
        Category.DOCUMENTS -> R.drawable.ic_doc; Category.DOWNLOADS -> R.drawable.ic_download; Category.APKS -> R.drawable.ic_apk
    }

    private fun home(): View {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), 0, dp(16), dp(24)) }
        // Search pill
        col.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), 0, dp(16), 0)
            background = NxKit.pressable(c.card, dp(28).toFloat(), c.ink)
            addView(ImageView(this@FilesActivity).apply { setImageDrawable(icon(R.drawable.ic_search, c.muted)) })
            addView(NxKit.text(this@FilesActivity, getString(R.string.search_files), 16f, c.muted).apply { setPadding(dp(12), 0, 0, 0) })
            setOnClickListener { go(Search("")) }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)))

        // Storage card
        val (used, total) = Fs.space(this)
        val pct = if (total > 0) (used * 100 / total).toInt() else 0
        col.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(18))
            background = NxKit.pressable(c.primaryContainer, dp(28).toFloat(), c.ink)
            addView(LinearLayout(this@FilesActivity).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(ImageView(this@FilesActivity).apply { setImageDrawable(icon(R.drawable.ic_storage, c.onPrimaryContainer)) })
                addView(NxKit.text(this@FilesActivity, getString(R.string.internal_storage), 18f, c.onPrimaryContainer, NxKit.headline(this@FilesActivity)).apply {
                    setPadding(dp(10), 0, 0, 0)
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(ImageView(this@FilesActivity).apply { setImageDrawable(icon(R.drawable.ic_chevron, c.onPrimaryContainer)) })
            })
            addView(LinearLayout(this@FilesActivity).apply {
                background = NxKit.rounded(c.card, dp(5).toFloat()); clipToOutline = true
                addView(View(this@FilesActivity).apply { background = NxKit.rounded(c.primary, dp(5).toFloat()) },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, pct.coerceIn(2, 100).toFloat()))
                addView(View(this@FilesActivity), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, (100 - pct).coerceAtLeast(0).toFloat()))
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(10)).apply { topMargin = dp(14) })
            addView(NxKit.text(this@FilesActivity, getString(R.string.space_line, Formatter.formatShortFileSize(this@FilesActivity, used),
                Formatter.formatShortFileSize(this@FilesActivity, total), pct), 14f, c.onPrimaryContainer).apply { setPadding(0, dp(8), 0, 0) })
            setOnClickListener { go(Folder(Fs.root)) }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(14) })

        // Categories: 3 × 2 tiles, counts filled in from MediaStore
        col.addView(header(R.string.categories))
        val counts = HashMap<Category, TextView>()
        Category.entries.chunked(3).forEachIndexed { r, row ->
            col.addView(LinearLayout(this).apply {
                row.forEachIndexed { k, cat ->
                    val count = NxKit.text(this@FilesActivity, " ", 12f, c.muted).apply { gravity = Gravity.CENTER }
                    counts[cat] = count
                    addView(LinearLayout(this@FilesActivity).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                        setPadding(dp(4), dp(12), dp(4), dp(10))
                        background = NxKit.pressable(c.card, dp(22).toFloat(), c.ink)
                        val (fill, ink) = tileColors(kindOf(cat))
                        addView(ImageView(this@FilesActivity).apply {
                            setImageDrawable(icon(catIcon(cat), ink)); scaleType = ImageView.ScaleType.CENTER
                            background = NxKit.rounded(fill, dp(14).toFloat())
                        }, LinearLayout.LayoutParams(dp(44), dp(44)))
                        addView(NxKit.text(this@FilesActivity, getString(catName(cat)), 14f, c.ink, NxKit.headline(this@FilesActivity)).apply {
                            gravity = Gravity.CENTER; maxLines = 1; setPadding(0, dp(6), 0, 0)
                        })
                        addView(count)
                        setOnClickListener { go(Cat(cat)) }
                    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { if (k > 0) marginStart = dp(8) })
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { if (r > 0) topMargin = dp(8) })
        }

        // Recent
        col.addView(header(R.string.recent))
        val recentBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = NxKit.rounded(c.card, dp(24).toFloat()); clipToOutline = true }
        col.addView(recentBox)

        val gen = ++generation
        worker.execute {
            val n = Category.entries.associateWith { Fs.count(this, it) }
            val recent = Fs.recent(this)
            main.post {
                if (gen != generation) return@post
                n.forEach { (cat, k) -> counts[cat]?.text = resources.getQuantityString(R.plurals.n_files, k, k) }
                items = recent
                if (recent.isEmpty()) recentBox.addView(NxKit.text(this, getString(R.string.no_recent), 14f, c.muted).apply {
                    gravity = Gravity.CENTER; setPadding(dp(16), dp(24), dp(16), dp(24))
                })
                recent.forEach { recentBox.addView(row(it, null)) }
            }
        }
        return ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(col) }
    }

    private fun header(s: Int) = NxKit.text(this, getString(s), 14f, c.muted, NxKit.headline(this)).apply { setPadding(dp(8), dp(20), 0, dp(8)) }

    private fun kindOf(cat: Category) = when (cat) {
        Category.IMAGES -> Kind.IMAGE; Category.VIDEOS -> Kind.VIDEO; Category.AUDIO -> Kind.AUDIO
        Category.DOCUMENTS -> Kind.DOC; Category.DOWNLOADS -> Kind.FOLDER; Category.APKS -> Kind.APK
    }

    private fun tileColors(k: Kind) = when (k) {
        Kind.FOLDER, Kind.APK -> c.primaryContainer to c.onPrimaryContainer
        Kind.IMAGE, Kind.VIDEO -> c.tertiaryContainer to c.onTertiaryContainer
        Kind.AUDIO, Kind.DOC -> c.secondaryContainer to c.onSecondaryContainer
        else -> c.cardHigh to c.muted
    }

    private fun kindIcon(k: Kind) = when (k) {
        Kind.FOLDER -> R.drawable.ic_folder; Kind.IMAGE -> R.drawable.ic_image; Kind.VIDEO -> R.drawable.ic_video
        Kind.AUDIO -> R.drawable.ic_audio; Kind.DOC -> R.drawable.ic_doc; Kind.APK -> R.drawable.ic_apk
        Kind.ARCHIVE -> R.drawable.ic_archive; Kind.OTHER -> R.drawable.ic_file
    }

    // -- Lists ----------------------------------------------------------------------------------------------------------

    private fun listScreen(): View {
        val list = ListView(this).apply {
            divider = null; isVerticalScrollBarEnabled = true; clipToPadding = false
            setPadding(dp(12), dp(4), dp(12), dp(16)); selector = getDrawable(android.R.color.transparent)
        }
        val empty = NxKit.text(this, getString(R.string.loading), 15f, c.muted).apply { gravity = Gravity.CENTER; setPadding(dp(24), dp(48), dp(24), dp(24)) }
        adapter = Adapter().also { list.adapter = it }
        list.emptyView = empty
        emptyView = empty
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        (screen as? Folder)?.let { col.addView(breadcrumbs(it.dir)) }
        col.addView(FrameLayout(this).apply {
            addView(list); addView(empty, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        load(empty)
        return col
    }

    private fun load(empty: TextView? = emptyView) {
        val s = screen
        val gen = ++generation
        val sortNow = sort; val hiddenNow = hidden
        worker.execute {
            val list = when (s) {
                is Folder -> Fs.list(s.dir, hiddenNow, sortNow)
                is Cat -> Fs.sorted(Fs.category(this, s.cat), sortNow)
                is Search -> if (s.query.isBlank()) emptyList() else Fs.search(this, s.query.trim())
                Home -> emptyList()
            }
            main.post {
                if (gen != generation) return@post
                items = list
                if (selected.retainAll(list.map { it.file }.toSet())) chrome() else adapter?.notifyDataSetChanged()
                empty?.text = getString(when {
                    s is Search && s.query.isBlank() -> R.string.search_hint
                    s is Search -> R.string.no_results
                    else -> R.string.empty_folder
                })
            }
        }
    }

    private fun breadcrumbs(dir: File): View {
        val parts = generateSequence(dir) { f -> if (f.path == Fs.root.path) null else f.parentFile }.toList().reversed()
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), 0, dp(16), dp(6)) }
        parts.forEachIndexed { n, f ->
            if (n > 0) row.addView(ImageView(this).apply { setImageDrawable(icon(R.drawable.ic_chevron, c.muted)) }, LinearLayout.LayoutParams(dp(18), dp(18)))
            val last = n == parts.size - 1
            row.addView(NxKit.text(this, if (f.path == Fs.root.path) getString(R.string.internal_storage) else f.name, 13f,
                if (last) c.onSecondaryContainer else c.muted, NxKit.headline(this)).apply {
                gravity = Gravity.CENTER_VERTICAL; setPadding(dp(10), 0, dp(10), 0)
                background = if (last) NxKit.rounded(c.secondaryContainer, dp(14).toFloat()) else NxKit.pressable(c.page, dp(14).toFloat(), c.ink)
                if (!last) setOnClickListener {
                    while (stack.size > 1 && (stack.last() as? Folder)?.dir?.path != f.path) stack.removeAt(stack.size - 1)
                    if ((stack.last() as? Folder)?.dir?.path != f.path) stack += Folder(f)
                    selected.clear(); render()
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(28)))
        }
        return HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false; addView(row)
            post { fullScroll(View.FOCUS_RIGHT) }
        }
    }

    private inner class Adapter : BaseAdapter() {
        override fun getCount() = items.size
        override fun getItem(p: Int) = items[p]
        override fun getItemId(p: Int) = p.toLong()
        override fun getView(p: Int, convert: View?, parent: ViewGroup?): View = row(items[p], convert)
    }

    private fun sub(it: Item): String {
        val date = if (DateUtils.isToday(it.modified)) DateUtils.formatDateTime(this, it.modified, DateUtils.FORMAT_SHOW_TIME)
            else DateUtils.formatDateTime(this, it.modified, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH)
        return if (it.isDir) resources.getQuantityString(R.plurals.n_items, it.children, it.children) + " · " + date
            else Formatter.formatShortFileSize(this, it.size) + " · " + date
    }

    /** One file row: icon or thumbnail, name, size or item count and date; selection shows a filled check. */
    private fun row(item: Item, convert: View?): View {
        val v = (convert as? LinearLayout) ?: LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(8), dp(12), dp(8))
            addView(ImageView(this@FilesActivity).apply { clipToOutline = true }, LinearLayout.LayoutParams(dp(44), dp(44)))
            addView(LinearLayout(this@FilesActivity).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, dp(8), 0)
                addView(NxKit.text(this@FilesActivity, "", 16f, c.ink).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.MIDDLE })
                addView(NxKit.text(this@FilesActivity, "", 13f, c.muted).apply { maxLines = 1 })
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(ImageView(this@FilesActivity), LinearLayout.LayoutParams(dp(24), dp(24)))
        }
        val iconView = v.getChildAt(0) as ImageView
        val texts = v.getChildAt(1) as LinearLayout
        val check = v.getChildAt(2) as ImageView
        val on = item.file in selected
        (texts.getChildAt(0) as TextView).text = item.name
        (texts.getChildAt(1) as TextView).text = sub(item)
        val (fill, ink) = tileColors(item.kind)
        iconView.background = NxKit.rounded(fill, dp(14).toFloat())
        iconView.setPadding(dp(10), dp(10), dp(10), dp(10))
        iconView.scaleType = ImageView.ScaleType.CENTER_CROP
        if (item.kind == Kind.IMAGE || item.kind == Kind.VIDEO) {
            Thumbs.load(iconView, item.file, item.kind, dp(44)) { iconView.setImageDrawable(icon(kindIcon(item.kind), ink)) }
        } else { iconView.tag = null; iconView.setImageDrawable(icon(kindIcon(item.kind), ink)) }
        check.visibility = if (selected.isEmpty()) View.GONE else View.VISIBLE
        // Selected: a filled primary circle with the check in on-primary (a tint alone would colour the check too).
        check.setImageDrawable(icon(if (on) R.drawable.ic_check else R.drawable.ic_unchecked, if (on) c.onPrimary else c.muted))
        check.background = if (on) NxKit.rounded(c.primary, dp(12).toFloat()) else null
        check.setPadding(if (on) dp(3) else 0, if (on) dp(3) else 0, if (on) dp(3) else 0, if (on) dp(3) else 0)
        v.background = NxKit.pressable(if (on) c.secondaryContainer else c.page, dp(18).toFloat(), c.ink)
        v.setOnClickListener {
            if (selected.isNotEmpty()) { toggle(item) } else open(item)
        }
        // Selecting works in lists; on Home a recent file just opens.
        v.setOnLongClickListener { if (screen == Home) return@setOnLongClickListener false
            it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); toggle(item); true }
        return v
    }

    private fun toggle(item: Item) {
        if (!selected.remove(item.file)) selected += item.file
        chrome()
    }

    // -- Search ---------------------------------------------------------------------------------------------------------

    private fun searchBar(): View {
        val field = EditText(this).apply {
            hint = getString(R.string.search_files); setSingleLine(); textSize = 17f; setTextColor(c.ink); setHintTextColor(c.muted)
            background = null; imeOptions = EditorInfo.IME_ACTION_SEARCH
            setText((screen as Search).query); setSelection(text.length)
        }
        val run = Runnable { stack[stack.size - 1] = Search(field.text.toString()); load() }
        field.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, d: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, d: Int) {}
            override fun afterTextChanged(s: Editable?) { main.removeCallbacks(run); main.postDelayed(run, 250) }
        })
        field.post {
            field.requestFocus()
            getSystemService(InputMethodManager::class.java)?.showSoftInput(field, 0)
        }
        return LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(12), dp(8))
            addView(iconButton(R.drawable.ic_back, R.string.back) { goBack() }, LinearLayout.LayoutParams(dp(44), dp(44)))
            addView(LinearLayout(this@FilesActivity).apply {
                gravity = Gravity.CENTER_VERTICAL; setPadding(dp(14), 0, dp(14), 0)
                background = NxKit.rounded(c.card, dp(24).toFloat())
                addView(field, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(6) })
        }
    }

    // -- Actions --------------------------------------------------------------------------------------------------------

    private fun bottomBar(): View? {
        if (selected.isNotEmpty()) return LinearLayout(this).apply {
            setPadding(dp(8), dp(6), dp(8), dp(6))
            setBackgroundColor(c.card)
            val one = selected.size == 1
            listOf(Triple(R.drawable.ic_share, R.string.share) { share() }, Triple(R.drawable.ic_copy, R.string.copy) { startClip(false) },
                Triple(R.drawable.ic_move, R.string.move) { startClip(true) }, Triple(R.drawable.ic_rename, R.string.rename) { rename() },
                Triple(R.drawable.ic_delete, R.string.delete) { delete() }).forEach { (res, label, act) ->
                val enabled = res != R.drawable.ic_rename || one
                addView(LinearLayout(this@FilesActivity).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                    alpha = if (enabled) 1f else .35f
                    addView(ImageView(this@FilesActivity).apply { setImageDrawable(icon(res, c.ink)) })
                    addView(NxKit.text(this@FilesActivity, getString(label), 12f, c.ink).apply { gravity = Gravity.CENTER; maxLines = 1 })
                    background = NxKit.pressable(c.card, dp(16).toFloat(), c.ink)
                    if (enabled) setOnClickListener { act() }
                }, LinearLayout.LayoutParams(0, dp(60), 1f))
            }
        }
        val pending = clip ?: return null
        val inFolder = screen is Folder
        return LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(10), dp(12), dp(10))
            setBackgroundColor(c.card)
            addView(NxKit.text(this@FilesActivity, getString(if (clipMove) R.string.n_to_move else R.string.n_to_copy, pending.size), 15f, c.ink,
                NxKit.headline(this@FilesActivity)).apply { maxLines = 2 }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(NxKit.text(this@FilesActivity, getString(R.string.cancel), 15f, c.ink, NxKit.headline(this@FilesActivity)).apply {
                gravity = Gravity.CENTER; setPadding(dp(14), 0, dp(14), 0)
                background = NxKit.pressable(c.card, dp(20).toFloat(), c.ink)
                setOnClickListener { clip = null; chrome() }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(44)))
            addView(NxKit.text(this@FilesActivity, getString(R.string.paste_here), 15f, c.onPrimary, NxKit.headline(this@FilesActivity)).apply {
                gravity = Gravity.CENTER; setPadding(dp(16), 0, dp(16), 0)
                background = NxKit.pressable(if (inFolder) c.primary else c.muted, dp(22).toFloat(), c.onPrimary)
                alpha = if (inFolder) 1f else .5f
                setOnClickListener { if (inFolder) paste((screen as Folder).dir) else Toast.makeText(this@FilesActivity, R.string.open_folder_first, Toast.LENGTH_SHORT).show() }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(44)).apply { marginStart = dp(8) })
        }
    }

    private fun open(item: Item) {
        if (item.isDir) { go(Folder(item.file)); return }
        Fs.uris(this, listOf(item.file)) { uris ->
            main.post {
                val uri = uris.firstOrNull() ?: run { Toast.makeText(this, R.string.cant_open, Toast.LENGTH_SHORT).show(); return@post }
                try {
                    startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, Fs.mime(item.name)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(this, R.string.no_app, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun share() {
        val files = selected.filter { it.isFile }
        if (files.isEmpty()) { Toast.makeText(this, R.string.share_files_only, Toast.LENGTH_SHORT).show(); return }
        Fs.uris(this, files) { uris ->
            main.post {
                val types = files.map { Fs.mime(it.name) }.distinct()
                val type = types.singleOrNull() ?: types.map { it.substringBefore('/') }.distinct().singleOrNull()?.let { "$it/*" } ?: "*/*"
                val send = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
                    else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                startActivity(Intent.createChooser(send.setType(type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), getString(R.string.share)))
            }
        }
    }

    private fun startClip(move: Boolean) {
        clip = selected.toList(); clipMove = move
        selected.clear()
        if (screen !is Folder) stack += Folder(clip!!.first().parentFile ?: Fs.root)
        Toast.makeText(this, R.string.pick_folder, Toast.LENGTH_SHORT).show()
        render()
    }

    private fun paste(dir: File) {
        val files = clip ?: return
        val move = clipMove
        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000 }
        val dialog = AlertDialog.Builder(this).setTitle(if (move) R.string.moving else R.string.copying)
            .setView(FrameLayout(this).apply { setPadding(dp(24), dp(12), dp(24), dp(12)); addView(bar) })
            .setCancelable(false).show()
        worker.execute {
            val old = if (move) Fs.paths(files) else emptyList()
            val out = runCatching {
                Fs.transfer(files, dir, move) { done, total -> main.post { bar.progress = if (total > 0) (done * 1000 / total).toInt() else 0 } }
            }
            Fs.scan(this, out.getOrDefault(emptyList()))
            Fs.scanPaths(this, old)
            main.post {
                dialog.dismiss()
                clip = null
                Toast.makeText(this, if (out.isSuccess) getString(R.string.done_n, out.getOrDefault(emptyList()).size) else getString(R.string.failed), Toast.LENGTH_SHORT).show()
                render()
            }
        }
    }

    private fun nameDialog(title: Int, start: String, selectTo: Int, done: (String) -> Unit) {
        val field = EditText(this).apply { setText(start); setSingleLine(); setSelection(0, selectTo.coerceIn(0, start.length)) }
        AlertDialog.Builder(this).setTitle(title)
            .setView(FrameLayout(this).apply { setPadding(dp(24), dp(8), dp(24), 0); addView(field) })
            .setPositiveButton(R.string.ok) { _, _ -> done(field.text.toString()) }
            .setNegativeButton(R.string.cancel, null).show()
        field.post { field.requestFocus(); getSystemService(InputMethodManager::class.java)?.showSoftInput(field, 0) }
    }

    private fun rename() {
        val f = selected.singleOrNull() ?: return
        val dot = if (f.isFile && f.name.lastIndexOf('.') > 0) f.name.lastIndexOf('.') else f.name.length
        nameDialog(R.string.rename, f.name, dot) { name ->
            worker.execute {
                val old = Fs.paths(listOf(f))
                val res = Fs.rename(f, name)
                if (res != null) { Fs.scanPaths(this, old); Fs.scan(this, listOf(res)) }
                main.post {
                    if (res == null) Toast.makeText(this, R.string.name_taken, Toast.LENGTH_SHORT).show()
                    selected.clear(); render()
                }
            }
        }
    }

    private fun newFolder() {
        val dir = (screen as? Folder)?.dir ?: return
        nameDialog(R.string.new_folder, getString(R.string.new_folder_name), getString(R.string.new_folder_name).length) { name ->
            if (Fs.mkdir(dir, name) == null) Toast.makeText(this, R.string.name_taken, Toast.LENGTH_SHORT).show()
            render()
        }
    }

    private fun delete() {
        val files = selected.toList()
        AlertDialog.Builder(this)
            .setTitle(resources.getQuantityString(R.plurals.delete_n, files.size, files.size))
            .setMessage(R.string.delete_warning)
            .setPositiveButton(R.string.delete) { _, _ ->
                worker.execute {
                    val paths = Fs.paths(files)
                    val ok = Fs.delete(files)
                    Fs.scanPaths(this, paths)
                    main.post {
                        if (!ok) Toast.makeText(this, R.string.failed, Toast.LENGTH_SHORT).show()
                        selected.clear(); render()
                    }
                }
            }
            .setNegativeButton(R.string.cancel, null).show()
    }
}
