package dev.nx1.themes

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.text.Editable
import android.text.TextWatcher
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import org.json.JSONObject
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.format.DateUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * NX Theme Store 2.0 (design spec: work/nx-theme-pro/theme-store-ux.md, round 2).
 * Home: compact top bar, a snapping banner carousel of character packs, a grid of art thumbnails, then rows of
 * colour packs, icon packs and fonts. A fixed bottom bar switches Themes, Icons, Fonts and Mine. A pack opens its
 * page (PackDetailActivity) with previews, component chips and a sticky Apply bar.
 */
class StoreActivity : NxPage() {
    private var tab = 0
    /** Store work (icons, fonts, restores, mixes) runs in ApplyState under keys "store:…", so it survives restarts. */
    private val busy get() = ApplyState.busy
    private val note: String? get() = ApplyState.reportFor(KEY, prefix = true)?.title
    private lateinit var nav: LinearLayout
    /** Where the section builders add views: the page, or the home results area while searching. */
    private lateinit var out: LinearLayout
    private var homeBody: LinearLayout? = null
    private var query = ""
    private var category: String? = null
    private val handler = Handler(Looper.getMainLooper())
    private var carousel: HorizontalScrollView? = null
    private var dots: LinearLayout? = null
    private var pages = 0
    private var page = 0
    private var touching = false

    private val advance = object : Runnable {
        override fun run() {
            val c = carousel
            if (c != null && pages > 1 && !touching && c.isAttachedToWindow) showPage((page + 1) % pages)
            handler.postDelayed(this, 5000)
        }
    }

    /** A colour, font or dark-mode change recreates the page; keep the tab, search and category across it. */
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", tab); outState.putString("query", query); outState.putString("category", category)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.let {
            tab = it.getInt("tab", 0); query = it.getString("query").orEmpty(); category = it.getString("category")
        }
        // Re-home NxPage's scroll view under a frame so a bottom navigation bar can float above it.
        val scroll = list.parent as ScrollView
        (scroll.parent as ViewGroup).removeView(scroll)
        list.setPadding(dp(16), 0, dp(16), dp(104))
        // The page takes the first focus, so the search field does not open the keyboard by itself.
        list.isFocusableInTouchMode = true
        list.descendantFocusability = ViewGroup.FOCUS_BEFORE_DESCENDANTS
        nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = GradientDrawable().apply {
                setColor(surface); cornerRadii = floatArrayOf(dpf(24), dpf(24), dpf(24), dpf(24), 0f, 0f, 0f, 0f)
            }
            elevation = dpf(10)
            setOnApplyWindowInsetsListener { v, insets ->
                v.setPadding(dp(8), dp(8), dp(8), insets.getInsets(WindowInsets.Type.systemBars()).bottom + dp(6)); insets
            }
        }
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(paper)
            addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(nav, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        })
    }

    override fun onResume() {
        super.onResume()
        ApplyState.listen(this) { render() }
        handler.removeCallbacks(advance); handler.postDelayed(advance, 5000)
    }

    override fun onPause() { handler.removeCallbacks(advance); ApplyState.unlisten(this); super.onPause() }

    override fun render() {
        list.removeAllViews()
        out = list
        homeBody = null
        carousel = null; dots = null
        val accent = ThemeStore.current(this).ink
        out.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(18), dp(4), dp(6))
            addView(text(getString(when (tab) {
                1 -> R.string.tab_icons; 2 -> R.string.tab_fonts; 3 -> R.string.tab_mine; else -> R.string.store_title
            }), 26f, ink, true))
        })
        note?.let { out.addView(text(it, 14f, accent, true).apply { setPadding(dp(6), dp(6), dp(6), dp(4)) }) }
        when (tab) {
            0 -> home()
            1 -> iconsTab()
            2 -> fontsTab()
            else -> mineTab()
        }
        renderNav(accent)
    }

    private fun renderNav(accent: Int) {
        nav.removeAllViews()
        listOf(R.drawable.ic_tab_themes to R.string.tab_themes, R.drawable.ic_tab_icons to R.string.tab_icons,
            R.drawable.ic_tab_fonts to R.string.tab_fonts, R.drawable.ic_tab_mine to R.string.tab_mine).forEachIndexed { i, (icon, label) ->
            val on = i == tab
            val color = if (on) onCard(accent) else muted
            nav.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                setPadding(0, dp(4), 0, dp(4))
                isClickable = true; background = selectable(true)
                contentDescription = getString(label)
                setOnClickListener {
                    if (!on) {
                        tab = i
                        ApplyState.reportFor(KEY, prefix = true)?.let { ApplyState.dismiss(it.key) }
                        render(); (list.parent as ScrollView).scrollTo(0, 0)
                    }
                }
                addView(FrameLayout(context).apply {
                    if (on) background = GradientDrawable().apply { setColor(soft(accent, .82f)); cornerRadius = dpf(16) }
                    addView(ImageView(context).apply { setImageResource(icon); imageTintList = ColorStateList.valueOf(color) },
                        FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
                }, LinearLayout.LayoutParams(dp(60), dp(32)))
                // A vertical LinearLayout gives children MATCH_PARENT width by default; centre the label itself.
                addView(text(getString(label), 12f, color, on).apply {
                    gravity = Gravity.CENTER; maxLines = 1; setPadding(0, dp(3), 0, 0)
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    // -- Home ---------------------------------------------------------------------------------------------------

    /**
     * The store's packs: character packs (built-in, files and your own with a colour) and the NX colour packs. Your own
     * themes come only from the custom list, so one with a built-in's icons is not listed twice.
     */
    private fun storePacks(): Pair<List<NxThemeSpec>, List<NxThemeSpec>> {
        val packs = ThemeStore.all(this).filter {
            DataPacks.isData(it.id) || it.builtIn && it.seed != null && it.iconPack != IconPacks.KEEP && it.wallpaper != NxThemeSpec.WP_KEEP
        }
        val character = packs.filter { it.iconPack != IconPacks.NX || DataPacks.isData(it.id) } +
            ThemeStore.custom(this).filter { it.seed != null }
        val colour = packs.filter { it.iconPack == IconPacks.NX && !DataPacks.isData(it.id) }
        return character to colour
    }

    private fun open(pack: NxThemeSpec) =
        startActivity(Intent(this, PackDetailActivity::class.java).putExtra(PackDetailActivity.EXTRA_ID, pack.id))

    /** Home: a search field and category chips over the browse page, or over the results while searching (plan A3). */
    private fun home() {
        val (character, colour) = storePacks()
        out.addView(searchBox(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })
        val cats = StoreSearch.categories(character + colour)
        if (cats.isNotEmpty()) out.addView(categoryChips(cats), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        out.addView(body)
        homeBody = body
        fillHome(body)
    }

    /** Fills the area under the search field; typing refills only this, so the field keeps its focus and keyboard. */
    private fun fillHome(body: LinearLayout) {
        body.removeAllViews()
        carousel = null; dots = null; pages = 0
        val saved = out
        out = body
        try {
            if (query.isBlank() && category == null) browse() else results()
        } finally {
            out = saved
        }
    }

    private fun searchBox(): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(18), 0, dp(4), 0)
        background = GradientDrawable().apply { setColor(surface); cornerRadius = dpf(24) }
        val field = EditText(context).apply {
            hint = getString(R.string.search_hint); setHintTextColor(muted); setTextColor(ink); textSize = 15f
            background = null; isSingleLine = true; imeOptions = EditorInfo.IME_ACTION_SEARCH
            setPadding(0, dp(12), 0, dp(12))
            setText(query); setSelection(query.length)
        }
        val clear = text("✕", 16f, muted).apply {
            gravity = Gravity.CENTER; isClickable = true; background = selectable(true)
            contentDescription = getString(R.string.search_clear)
            visibility = if (query.isEmpty()) View.GONE else View.VISIBLE
        }
        fun hideKeyboard() {
            getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(field.windowToken, 0)
            field.clearFocus()
        }
        field.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s?.toString().orEmpty()
                if (q == query) return
                query = q
                clear.visibility = if (q.isEmpty()) View.GONE else View.VISIBLE
                homeBody?.let { fillHome(it) }
            }
        })
        field.setOnEditorActionListener { _, action, _ -> if (action == EditorInfo.IME_ACTION_SEARCH) { hideKeyboard(); true } else false }
        clear.setOnClickListener { field.setText(""); hideKeyboard() }
        addView(field, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(clear, LinearLayout.LayoutParams(dp(44), dp(44)))
    }

    private fun categoryChips(cats: List<String>): View {
        val accent = ThemeStore.current(this).ink
        return hRow((listOf<String?>(null) + cats).map { cat ->
            val on = category == cat
            val label = if (cat == null) getString(R.string.tag_all) else StoreSearch.label(this, cat)
            text(label, 13.5f, if (on) onFill(accent) else ink, on).apply {
                gravity = Gravity.CENTER; maxLines = 1
                setPadding(dp(16), dp(8), dp(16), dp(8))
                background = GradientDrawable().apply {
                    setColor(if (on) accent else surface); cornerRadius = dpf(18)
                    if (!on) setStroke(dp(1), line)
                }
                isClickable = true; contentDescription = label
                setOnClickListener { if (!on) { category = cat; render() } }
            }
        }, dp(8))
    }

    /** Search and category results: matching theme packs, then icon sets and fonts whose names match. */
    private fun results() {
        val current = ThemeStore.current(this)
        val (character, colour) = storePacks()
        val packs = (character + colour).filter { (category == null || category in it.tags) && StoreSearch.matches(this, it, query) }
        val icons = if (category == null) IconPacks.ALL.filter { StoreSearch.matchesIconPack(this, it, query) } else emptyList()
        val fonts = if (category == null) FontStyles.ALL.filter { StoreSearch.matchesFont(this, it, query) } else emptyList()
        if (packs.isEmpty() && icons.isEmpty() && fonts.isEmpty()) {
            out.addView(text(getString(R.string.search_none), 14f, muted).apply { setPadding(dp(8), dp(24), dp(8), 0) })
            return
        }
        if (packs.isNotEmpty()) {
            sectionHeader(getString(R.string.search_packs, packs.size), null) {}
            packGrid(packs, current)
        }
        if (icons.isNotEmpty()) {
            sectionHeader(getString(R.string.tab_icons), getString(R.string.store_see_all)) { tab = 1; render() }
            out.addView(hRow(icons.map { pack -> iconPackCard(pack, compact = true) }, dp(10)))
        }
        if (fonts.isNotEmpty()) {
            sectionHeader(getString(R.string.tab_fonts), getString(R.string.store_see_all)) { tab = 2; render() }
            out.addView(hRow(fonts.map { fontTile(it) }, dp(10)))
        }
    }

    /** Theme packs as art thumbnails in three columns. */
    private fun packGrid(packs: List<NxThemeSpec>, current: NxThemeSpec) {
        val cols = 3
        val cellGap = dp(10)
        val cellW = (resources.displayMetrics.widthPixels - dp(32) - cellGap * (cols - 1)) / cols
        out.addView(GridLayout(this).apply {
            columnCount = cols
            packs.forEachIndexed { i, p ->
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    isClickable = true; contentDescription = p.name; setOnClickListener { open(p) }
                    addView(PackThumb(context, p, p.id == current.id))
                    addView(TextView(context).apply {
                        text = p.name; textSize = 14f; setTextColor(ink); maxLines = 1
                        ellipsize = android.text.TextUtils.TruncateAt.END
                        typeface = FontStyles.headline(StoreArt.headlineStyle(p)); setPadding(dp(2), dp(6), 0, 0)
                    })
                }, GridLayout.LayoutParams(GridLayout.spec(i / cols), GridLayout.spec(i % cols)).apply {
                    width = cellW
                    if (i % cols != 0) marginStart = cellGap
                    if (i >= cols) topMargin = dp(12)
                })
            }
        })
    }

    private fun fontTile(style: String): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
        setPadding(dp(18), dp(12), dp(18), dp(12))
        background = GradientDrawable().apply { setColor(surface); cornerRadius = dpf(20) }
        isClickable = true; setOnClickListener { tab = 2; render() }
        addView(TextView(context).apply { text = "Aa"; textSize = 30f; setTextColor(ink); typeface = FontStyles.headline(style) })
        addView(text(FontStyles.label(context, style), 12f, muted))
    }

    /** The browse page: banner carousel, pack grid, colour packs, then icon sets and fonts. */
    private fun browse() {
        val current = ThemeStore.current(this)
        val (character, colour) = storePacks()

        // Banner carousel.
        val pageWidth = resources.displayMetrics.widthPixels - dp(32)
        pages = character.size
        page = page.coerceIn(0, maxOf(0, pages - 1))
        carousel = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                character.forEach { p ->
                    addView(PackBanner(context, p, "").apply {
                        isClickable = true; contentDescription = p.name; setOnClickListener { open(p) }
                    }, LinearLayout.LayoutParams(pageWidth, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(12) })
                }
            })
            setOnTouchListener { v, e ->
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> touching = true
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        touching = false
                        v.post { showPage(((v.scrollX + (pageWidth + dp(12)) / 2) / (pageWidth + dp(12))).coerceIn(0, maxOf(0, pages - 1))) }
                    }
                }
                false
            }
        }
        out.addView(carousel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })
        dots = LinearLayout(this).apply { gravity = Gravity.CENTER; setPadding(0, dp(10), 0, 0) }
        out.addView(dots)
        updateDots()
        carousel?.post { carousel?.scrollTo(page * (pageWidth + dp(12)), 0) }

        // Theme packs: art thumbnails.
        sectionHeader(getString(R.string.store_packs), null) {}
        packGrid(character, current)

        // Colour packs: a row of swatches.
        sectionHeader(getString(R.string.store_colour_packs), null) {}
        out.addView(hRow(colour.map { p ->
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
                isClickable = true; contentDescription = p.name; setOnClickListener { open(p) }
                addView(View(context).apply {
                    background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(p.card, p.ink)).apply {
                        shape = GradientDrawable.OVAL
                        if (p.id == current.id) setStroke(dp(3), ink) else setStroke(dp(1), line)
                    }
                }, LinearLayout.LayoutParams(dp(58), dp(58)))
                addView(text(p.name, 12f, ink).apply { gravity = Gravity.CENTER; maxLines = 1; setPadding(0, dp(6), 0, 0) },
                    LinearLayout.LayoutParams(dp(72), ViewGroup.LayoutParams.WRAP_CONTENT))
            }
        }, dp(8)))

        // Icon packs and fonts, each opening its tab.
        sectionHeader(getString(R.string.tab_icons), getString(R.string.store_see_all)) { tab = 1; render() }
        out.addView(hRow(IconPacks.ALL.map { pack -> iconPackCard(pack, compact = true) }, dp(10)))
        sectionHeader(getString(R.string.tab_fonts), getString(R.string.store_see_all)) { tab = 2; render() }
        out.addView(hRow(FontStyles.ALL.map { fontTile(it) }, dp(10)))
    }

    private fun showPage(i: Int) {
        val c = carousel ?: return
        page = i
        val w = resources.displayMetrics.widthPixels - dp(32) + dp(12)
        c.smoothScrollTo(i * w, 0)
        updateDots()
    }

    private fun updateDots() {
        val d = dots ?: return
        d.removeAllViews()
        repeat(pages) { i ->
            d.addView(View(this).apply {
                background = GradientDrawable().apply { setColor(if (i == page) ink else line); cornerRadius = dpf(4) }
            }, LinearLayout.LayoutParams(if (i == page) dp(18) else dp(7), dp(7)).apply { marginStart = dp(3); marginEnd = dp(3) })
        }
    }

    private fun sectionHeader(title: String, action: String?, onAction: () -> Unit) {
        out.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(26), dp(4), dp(10))
            addView(text(title, 18f, ink, true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (action != null) addView(text("$action ›", 14f, mint, true).apply {
                isClickable = true; background = selectable(false); setPadding(dp(8), dp(4), dp(4), dp(4)); setOnClickListener { onAction() }
            })
        })
    }

    private fun hRow(items: List<View>, gap: Int) = HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            items.forEach { addView(it, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = gap }) }
        })
    }

    private fun iconPackCard(pack: String, compact: Boolean): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(12), dp(12), dp(12), dp(12))
        background = GradientDrawable().apply { setColor(surface); cornerRadius = dpf(22) }
        isClickable = true; contentDescription = IconPacks.label(context, pack)
        if (compact) setOnClickListener { tab = 1; render() }
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            IconPacks.previewIcons(pack).forEach { id ->
                addView(ImageView(context).apply { setImageResource(id) },
                    LinearLayout.LayoutParams(if (compact) dp(44) else 0, if (compact) dp(44) else dp(60), if (compact) 0f else 1f))
            }
        })
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(8), dp(4), 0)
            addView(text(IconPacks.label(context, pack), 14f, ink, true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (pack == IconPacks.current(context)) addView(badge())
        })
    }

    private fun badge() = text(getString(R.string.store_in_use), 11f, Color.WHITE, true).apply {
        setPadding(dp(8), dp(2), dp(8), dp(2))
        background = GradientDrawable().apply { setColor(ThemeStore.current(context).ink); cornerRadius = dpf(10) }
    }

    // -- Icons, fonts, mine -------------------------------------------------------------------------------------

    private val applyingIcons: String? get() = ApplyState.running?.removePrefix("$KEY:icons:")?.takeIf { ApplyState.running?.startsWith("$KEY:icons:") == true }

    /** Icons: a compact two-column grid. Each card shows four icons on matching tiles in the pack's own colours. */
    private fun iconsTab() {
        val current = IconPacks.current(this)
        val gap = dp(12)
        val colW = (resources.displayMetrics.widthPixels - dp(32) - gap) / 2
        out.addView(GridLayout(this).apply {
            columnCount = 2
            IconPacks.ALL.forEachIndexed { i, pack ->
                addView(iconPackTile(pack, pack == current, colW), GridLayout.LayoutParams(GridLayout.spec(i / 2), GridLayout.spec(i % 2)).apply {
                    width = colW; topMargin = if (i < 2) dp(12) else gap; if (i % 2 == 1) marginStart = gap
                })
            }
        })
    }

    private fun iconPackTile(pack: String, inUse: Boolean, width: Int): View {
        val spec = ThemeStore.builtIns(this).firstOrNull { it.iconPack == pack } ?: ThemeStore.builtIns(this).first()
        val name = IconPacks.label(this, pack)
        val pad = dp(12)
        val icon = (width - 2 * pad - dp(10)) / 2
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, dp(10))
            background = GradientDrawable().apply {
                setColor(spec.card); cornerRadius = dpf(22)
                if (inUse) setStroke(dp(2), spec.ink)
            }
            isClickable = !inUse
            contentDescription = if (inUse) "$name, ${getString(R.string.store_in_use)}" else getString(R.string.store_use_icons_named, name)
            if (!inUse) setOnClickListener { applyIcons(pack) }
            addView(GridLayout(context).apply {
                columnCount = 2
                IconPacks.previewIcons(pack).forEachIndexed { i, id ->
                    // Every icon on the same paper tile, so packs with and without their own tile line up.
                    addView(ImageView(context).apply {
                        setImageResource(id); scaleType = ImageView.ScaleType.FIT_CENTER
                        background = GradientDrawable().apply { setColor(Color.parseColor("#F7FAF8")); cornerRadius = icon * .3f }
                        clipToOutline = true
                    }, GridLayout.LayoutParams(GridLayout.spec(i / 2), GridLayout.spec(i % 2)).apply {
                        this.width = icon; height = icon
                        if (i % 2 == 1) marginStart = dp(10)
                        if (i >= 2) topMargin = dp(10)
                    })
                }
            })
            // The name gets the full width; the action sits under it as a slim bar, the same size on every card.
            addView(text(name, 14f, ink, true).apply {
                maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(dp(2), dp(10), dp(2), 0)
            })
            addView(text(when {
                inUse -> "✓ " + getString(R.string.store_in_use)
                applyingIcons == pack -> getString(R.string.applying)
                else -> getString(R.string.store_use_short)
            }, 13f, if (inUse) onCard(spec.ink) else Color.WHITE, true).apply {
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    cornerRadius = dpf(16)
                    if (inUse) { setColor(surface); setStroke(dp(1), onCard(spec.ink)) } else setColor(spec.ink)
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(34)).apply { topMargin = dp(8) })
        }
    }

    private fun applyIcons(pack: String) {
        if (busy) return
        run("icons:$pack") { c ->
            ThemeStore.snapshot(c)
            val r = IconPacks.apply(c, pack)
            c.getString(R.string.icons_system_selected, IconPacks.label(c, pack), r.systemEnabled, r.systemTargets)
        }
    }

    private val applyingFont: String? get() = ApplyState.running?.removePrefix("$KEY:font:")?.takeIf { ApplyState.running?.startsWith("$KEY:font:") == true }

    /** Fonts: one compact row per style: an "Aa" tile and the name in that font, a short sample and a slim action. */
    private fun fontsTab() {
        val current = ThemeStore.currentFont(this)
        val accent = ThemeStore.current(this).ink
        val tint = soft(accent, .86f)
        FontStyles.ALL.forEach { style ->
            val inUse = style == current
            val name = FontStyles.label(this, style)
            out.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(10), dp(12), dp(10))
                background = GradientDrawable().apply {
                    setColor(surface); cornerRadius = dpf(20)
                    if (inUse) setStroke(dp(2), accent)
                }
                isClickable = !inUse
                contentDescription = if (inUse) "$name, ${getString(R.string.store_in_use)}" else getString(R.string.store_use_font_named, name)
                if (!inUse) setOnClickListener { applyFont(style) }
                addView(TextView(context).apply {
                    text = "Aa"; textSize = 24f; setTextColor(accent); typeface = FontStyles.headline(style); gravity = Gravity.CENTER
                    background = GradientDrawable().apply { setColor(tint); cornerRadius = dpf(14) }
                }, LinearLayout.LayoutParams(dp(52), dp(52)))
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(12), 0, dp(8), 0)
                    addView(TextView(context).apply {
                        text = name; textSize = 18f; setTextColor(ink); typeface = FontStyles.headline(style); maxLines = 1
                        ellipsize = android.text.TextUtils.TruncateAt.END
                    })
                    addView(TextView(context).apply {
                        text = getString(R.string.store_font_sample); textSize = 13f; setTextColor(muted); typeface = FontStyles.body(style)
                        maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
                    })
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(text(when {
                    inUse -> "✓ " + getString(R.string.store_in_use)
                    applyingFont == style -> getString(R.string.applying)
                    else -> getString(R.string.store_use_short)
                }, 13f, if (inUse) onCard(accent) else Color.WHITE, true).apply {
                    gravity = Gravity.CENTER; setPadding(dp(14), 0, dp(14), 0)
                    background = GradientDrawable().apply {
                        cornerRadius = dpf(16)
                        if (inUse) { setColor(surface); setStroke(dp(1), onCard(accent)) } else setColor(accent)
                    }
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34)))
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })
        }
    }

    private fun applyFont(style: String) {
        if (busy) return
        run("font:$style") { c ->
            ThemeStore.snapshot(c)
            ThemeStore.setFont(c, style).message(c, FontStyles.label(c, style))
        }
    }

    /** Mine: the look in use, undo, your packs and the tools, each one line. */
    private fun mineTab() {
        val current = ThemeStore.current(this)
        out.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(10), dp(14), dp(10))
            background = GradientDrawable().apply { setColor(surface); cornerRadius = dpf(22) }
            isClickable = true; contentDescription = current.name
            setOnClickListener { open(current) }
            addView(PackBanner(context, current, "", showText = false), LinearLayout.LayoutParams(dp(112), ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, dp(6), 0)
                addView(TextView(context).apply {
                    text = current.name; textSize = 19f; setTextColor(ink); maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END; typeface = FontStyles.headline(StoreArt.headlineStyle(current))
                })
                addView(text(listOf(
                    getString(R.string.store_has_icons) + " " + (IconPacks.homePack(context)?.let { ThemeStore.find(context, it)?.name }
                        ?: IconPacks.label(context, IconPacks.current(context))),
                    getString(R.string.store_has_font) + " " + FontStyles.label(context, ThemeStore.currentFont(context)),
                    getString(R.string.store_has_sounds) + " " + SoundPacks.label(context, SoundPacks.current(context)),
                ).joinToString(" · "), 12f, muted).apply { maxLines = 2; setPadding(0, dp(3), 0, 0) })
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(text("›", 22f, muted))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })

        // Save my mix (plan A5): the look in use, whichever packs its parts came from, as a theme of its own.
        out.addView(card(iconRow(R.drawable.ic_nx_add, getString(R.string.mix_title)) {
            if (!busy) saveMixDialog()
        }), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })

        // Recent looks (plan A4): the last five looks before a store apply; tapping one goes back to it.
        val history = ThemeStore.history(this)
        if (history.isNotEmpty()) {
            sectionHeader(getString(R.string.history_title), null) {}
            out.addView(card(*history.flatMapIndexed { i, h -> listOfNotNull(if (i > 0) divider() else null, historyRow(i, h)) }.toTypedArray()))
        }

        val custom = ThemeStore.custom(this)
        if (custom.isNotEmpty()) {
            sectionHeader(getString(R.string.store_your_packs), null) {}
            out.addView(hRow(custom.map { p ->
                LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    isClickable = true; setOnClickListener { open(p) }
                    addView(PackThumb(context, p, p.id == current.id), LinearLayout.LayoutParams(dp(96), ViewGroup.LayoutParams.WRAP_CONTENT))
                    addView(text(p.name, 13f, ink).apply { maxLines = 1; setPadding(dp(4), dp(6), 0, 0) })
                }
            }, dp(10)))
        }

        // Tools: one line each.
        out.addView(card(
            iconRow(R.drawable.ic_nx_add, getString(R.string.store_make)) { startActivity(Intent(this, EditorActivity::class.java)) },
            divider(),
            // .nxtheme files from Files, Downloads or Drive (DataPacks).
            iconRow(R.drawable.ic_nx_download, getString(R.string.pack_import)) {
                runCatching {
                    startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("*/*"), REQUEST_PACK)
                }
            },
            divider(),
            iconRow(R.drawable.ic_nx_tune, getString(R.string.store_customize)) { startActivity(Intent(this, MainActivity::class.java)) },
            divider(),
            iconRow(R.drawable.ic_nx_wallpaper, getString(R.string.wallpapers_title)) { startActivity(Intent(this, WallpaperActivity::class.java)) },
            divider(),
            iconRow(R.drawable.ic_nx_paste, getString(R.string.import_title)) {
                startActivity(Intent(this, MainActivity::class.java).putExtra("import", true))
            },
        ), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(14) })
    }

    /** A one-line row with an icon in a soft accent circle. */
    private fun iconRow(icon: Int, title: String, summary: String? = null, onClick: () -> Unit): View = LinearLayout(this).apply {
        val accent = ThemeStore.current(context).ink
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(14), dp(10), dp(14), dp(10))
        isClickable = true; background = selectable(false); contentDescription = title
        setOnClickListener { onClick() }
        addView(FrameLayout(context).apply {
            background = GradientDrawable().apply { setColor(soft(accent, .86f)); shape = GradientDrawable.OVAL }
            addView(ImageView(context).apply { setImageResource(icon); imageTintList = ColorStateList.valueOf(accent) },
                FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER))
        }, LinearLayout.LayoutParams(dp(36), dp(36)))
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, dp(8), 0)
            addView(text(title, 15f, ink))
            if (summary != null) addView(text(summary, 12f, muted).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(text("›", 22f, muted))
    }

    @Deprecated("Activity result API is not used in this app")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode == REQUEST_PACK && resultCode == RESULT_OK && uri != null) {
            startActivity(Intent(this, PackImportActivity::class.java).setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        }
    }

    /** One look in the history: its pack's art, name, when it was replaced, and its icons and font. */
    private fun historyRow(index: Int, h: JSONObject): View = LinearLayout(this).apply {
        val theme = ThemeStore.find(context, h.optString("themeId"))
        val restoring = ApplyState.running == "$KEY:restore:$index"
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(12), dp(10), dp(14), dp(10))
        isClickable = true; background = selectable(false)
        contentDescription = getString(R.string.history_restore_named, theme?.name ?: "—")
        setOnClickListener { if (!busy) run("restore:$index") { c -> c.getString(if (ThemeStore.restore(c, index)) R.string.restore_done else R.string.failed) } }
        if (theme != null) addView(PackBanner(context, theme, "", showText = false), LinearLayout.LayoutParams(dp(64), ViewGroup.LayoutParams.WRAP_CONTENT))
        else addView(View(context).apply {
            background = GradientDrawable().apply { setColor(line); cornerRadius = dpf(12) }
        }, LinearLayout.LayoutParams(dp(64), dp(40)))
        val icons = if (!h.isNull("homeIcons") && h.optString("homeIcons").isNotEmpty()) ThemeStore.find(context, h.optString("homeIcons"))?.name
            else null
        val font = FontStyles.current(runCatching { JSONObject(h.optString("monet")) }.getOrDefault(JSONObject()))
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, dp(8), 0)
            addView(text(theme?.name ?: "—", 15f, ink).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
            addView(text(if (restoring) getString(R.string.applying) else listOf(
                DateUtils.getRelativeTimeSpanString(h.optLong("at"), System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString(),
                getString(R.string.store_has_icons) + " " + (icons ?: IconPacks.label(context, h.optString("iconPack").takeIf { it in IconPacks.ALL } ?: IconPacks.NX)),
                getString(R.string.store_has_font) + " " + FontStyles.label(context, font),
            ).joinToString(" · "), 12f, muted).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_nx_history); imageTintList = ColorStateList.valueOf(muted)
        }, LinearLayout.LayoutParams(dp(20), dp(20)))
    }

    private fun saveMixDialog() {
        val field = EditText(this).apply {
            setText(getString(R.string.mix_default_name)); isSingleLine = true; selectAll()
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.mix_title)
            .setView(FrameLayout(this).apply { setPadding(dp(22), dp(4), dp(22), 0); addView(field) })
            .setPositiveButton(R.string.save) { _, _ ->
                val name = field.text.toString()
                run("mix") { c -> c.getString(R.string.saved, ThemeStore.saveMix(c, name).name) }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
        field.requestFocus()
    }

    private companion object {
        const val REQUEST_PACK = 7
        const val KEY = "store"
    }

    /** Runs store work in ApplyState (key "store:<what>"); its one-line result shows under the title. */
    private fun run(what: String, job: (Context) -> String) {
        val app = applicationContext
        val key = "$KEY:$what"
        ApplyState.run(key, getString(R.string.failed)) { ApplyReport(key, job(app)) }
        render()
    }
}
