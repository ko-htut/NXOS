package dev.nx1.browser

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject

/**
 * NX Browser: the NX web browser on the system WebView.
 *
 * Layout (one-hand, like Safari / Samsung Internet):
 *   address pill + progress line on top · page (or the NX start page) · bottom bar: back, forward, home, tabs, menu.
 * Tabs are kept in memory and their URLs saved across launches; bookmarks and settings live in SharedPreferences.
 * Colours are Monet (follows NX Themes); pages darken in dark mode (algorithmic darkening).
 */
class BrowserActivity : Activity() {
    private class Tab(val web: WebView) {
        var title: String = ""
        var url: String? = null   // null = NX start page
    }

    private val tabs = mutableListOf<Tab>()
    private var current = 0
    private val tab get() = tabs[current]

    private lateinit var content: FrameLayout
    private lateinit var address: EditText
    private lateinit var lock: ImageView
    private lateinit var reload: ImageView
    private lateinit var progress: ProgressBar
    private lateinit var backBtn: ImageView
    private lateinit var forwardBtn: ImageView
    private lateinit var tabsBtn: TextView
    private var customView: View? = null
    private var customCallback: WebChromeClient.CustomViewCallback? = null
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private val prefs by lazy { getSharedPreferences("nx_browser", Context.MODE_PRIVATE) }

    // ------------------------------------------------------------------ colours

    private val dark get() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    private fun sys(id: Int) = getColor(id)
    private val surface get() = sys(if (dark) android.R.color.system_neutral1_900 else android.R.color.system_neutral1_10)
    private val bar get() = sys(if (dark) android.R.color.system_neutral1_800 else android.R.color.system_neutral1_50)
    private val pill get() = sys(if (dark) android.R.color.system_neutral1_700 else android.R.color.system_accent1_50)
    private val ink get() = sys(if (dark) android.R.color.system_neutral1_50 else android.R.color.system_neutral1_900)
    private val muted get() = sys(if (dark) android.R.color.system_neutral2_300 else android.R.color.system_neutral2_600)
    private val accent get() = sys(if (dark) android.R.color.system_accent1_200 else android.R.color.system_accent1_600)
    private val tiles = listOf("#C6E1EF", "#F1CAD8", "#B9E4CF", "#F5E6AD").map(Color::parseColor)

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()
    private fun dpf(v: Int) = dp(v).toFloat()

    // ------------------------------------------------------------------ lifecycle

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WebView.setWebContentsDebuggingEnabled(false)
        window.setDecorFitsSystemWindows(false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        buildUi()
        restoreTabs()
        handleIntent(intent, fromLaunch = true)
        render()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent, fromLaunch = false)
    }

    override fun onPause() {
        super.onPause()
        saveTabs()
        CookieManager.getInstance().flush()
        tabs.forEach { it.web.onPause() }
    }

    override fun onResume() {
        super.onResume()
        tabs.forEach { it.web.onResume() }
    }

    override fun onDestroy() {
        tabs.forEach { it.web.destroy() }
        super.onDestroy()
    }

    @Deprecated("Activity result for the file chooser")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == FILE_REQUEST) {
            fileCallback?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data))
            fileCallback = null
        } else super.onActivityResult(requestCode, resultCode, data)
    }

    @Deprecated("Back handling for API 33+ falls back here")
    override fun onBackPressed() {
        when {
            customView != null -> exitFullscreen()
            address.hasFocus() -> { address.clearFocus(); hideKeyboard(); render() }
            tab.url != null && tab.web.canGoBack() -> tab.web.goBack()
            tab.url != null -> { tab.url = null; render() }
            else -> super.onBackPressed()
        }
    }

    // ------------------------------------------------------------------ UI

    private fun buildUi() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(bar) }

        // Top: address pill + progress.
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bar)
        }
        val pillRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), 0, dp(6), 0)
            background = GradientDrawable().apply { setColor(pill); cornerRadius = dpf(24) }
        }
        lock = ImageView(this).apply { setImageResource(R.drawable.ic_search); setColorFilter(muted) }
        pillRow.addView(lock, LinearLayout.LayoutParams(dp(18), dp(18)))
        address = EditText(this).apply {
            hint = getString(R.string.search_hint)
            setHintTextColor(muted); setTextColor(ink); textSize = 15f
            background = null
            isSingleLine = true
            inputType = InputType.TYPE_TEXT_VARIATION_URI or InputType.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_GO
            setSelectAllOnFocus(true)
            setPadding(dp(10), dp(10), dp(4), dp(10))
            setOnEditorActionListener { _, action, _ ->
                if (action == EditorInfo.IME_ACTION_GO) { go(text.toString()); true } else false
            }
            setOnFocusChangeListener { _, focused -> if (focused) setText(tab.url ?: "") else render() }
        }
        pillRow.addView(address, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        reload = icon(R.drawable.ic_reload, 20).apply {
            setOnClickListener { if (tab.web.progress in 1..99) tab.web.stopLoading() else if (tab.url != null) tab.web.reload() }
        }
        pillRow.addView(reload, LinearLayout.LayoutParams(dp(40), dp(40)))
        top.addView(pillRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)).apply {
            setMargins(dp(12), dp(8), dp(12), dp(6))
        })
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100; progressTintList = ColorStateList.valueOf(accent); progressBackgroundTintList = ColorStateList.valueOf(bar)
            visibility = View.INVISIBLE
        }
        top.addView(progress, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3)))
        root.addView(top)

        content = FrameLayout(this).apply { setBackgroundColor(surface) }
        root.addView(content, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // Bottom bar.
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(bar)
        }
        backBtn = barButton(R.drawable.ic_back, R.string.back) { onBackPressed() }
        forwardBtn = barButton(R.drawable.ic_forward, R.string.forward) { if (tab.web.canGoForward()) { tab.url = tab.url ?: ""; tab.web.goForward() } }
        val homeBtn = barButton(R.drawable.ic_home, R.string.home) { tab.url = null; render() }
        tabsBtn = TextView(this).apply {
            gravity = Gravity.CENTER; textSize = 13f; typeface = Typeface.DEFAULT_BOLD; setTextColor(ink)
            background = GradientDrawable().apply { setStroke(dp(2), ink); cornerRadius = dpf(7) }
            contentDescription = getString(R.string.tabs)
            setOnClickListener { showTabs() }
        }
        val menuBtn = barButton(R.drawable.ic_menu, R.string.menu) { showMenu(it) }
        for (v in listOf(backBtn, forwardBtn, homeBtn)) bottom.addView(v, LinearLayout.LayoutParams(0, dp(52), 1f))
        bottom.addView(FrameLayout(this).apply {
            addView(tabsBtn, FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER))
        }, LinearLayout.LayoutParams(0, dp(52), 1f))
        bottom.addView(menuBtn, LinearLayout.LayoutParams(0, dp(52), 1f))
        root.addView(bottom)

        root.setOnApplyWindowInsetsListener { v, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars())
            val ime = insets.getInsets(WindowInsets.Type.ime())
            v.setPadding(0, bars.top, 0, maxOf(bars.bottom, ime.bottom))
            bottom.visibility = if (ime.bottom > 0) View.GONE else View.VISIBLE
            insets
        }
        setContentView(root)
        val light = if (dark) 0 else WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(light,
            WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS)
    }

    private fun icon(res: Int, size: Int) = ImageView(this).apply {
        setImageResource(res); setColorFilter(ink); scaleType = ImageView.ScaleType.CENTER_INSIDE
        val p = dp(maxOf(0, (40 - size) / 2)); setPadding(p, p, p, p)
        background = selectable()
    }

    private fun barButton(res: Int, label: Int, onClick: (View) -> Unit) = icon(res, 24).apply {
        contentDescription = getString(label); setOnClickListener(onClick)
    }

    private fun selectable() = obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackgroundBorderless))
        .let { a -> a.getDrawable(0).also { a.recycle() } }

    /** Shows the current tab (page or start page) and refreshes the bars. */
    private fun render() {
        content.removeAllViews()
        val t = tab
        if (t.url == null) content.addView(startPage()) else {
            (t.web.parent as? ViewGroup)?.removeView(t.web)
            content.addView(t.web)
        }
        if (!address.hasFocus()) {
            val u = t.url
            address.setText(if (u == null) "" else Uri.parse(u).host?.removePrefix("www.") ?: u)
        }
        val secure = t.url?.startsWith("https://") == true
        lock.setImageResource(if (secure) R.drawable.ic_lock else R.drawable.ic_search)
        lock.contentDescription = if (secure) getString(R.string.secure) else null
        backBtn.alpha = if (t.url != null) 1f else 0.35f
        forwardBtn.alpha = if (t.web.canGoForward()) 1f else 0.35f
        tabsBtn.text = tabs.size.toString()
        val loading = t.url != null && t.web.progress in 1..99
        reload.setImageResource(if (loading) R.drawable.ic_close else R.drawable.ic_reload)
        reload.contentDescription = getString(if (loading) R.string.stop else R.string.reload)
        reload.visibility = if (t.url == null) View.INVISIBLE else View.VISIBLE
    }

    private fun startPage(): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(20), dp(36), dp(20), dp(24))
        }
        col.addView(ImageView(this).apply { setImageResource(R.drawable.nx_mascot) }, LinearLayout.LayoutParams(dp(84), dp(84)))
        col.addView(text(getString(R.string.greeting), 24f, ink, true).apply { setPadding(0, dp(14), 0, dp(18)) })
        col.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), 0, dp(18), 0)
            background = GradientDrawable().apply { setColor(pill); cornerRadius = dpf(26) }
            addView(ImageView(context).apply { setImageResource(R.drawable.ic_search); setColorFilter(muted) },
                LinearLayout.LayoutParams(dp(20), dp(20)))
            addView(text(getString(R.string.search_hint), 15f, muted).apply { setPadding(dp(12), 0, 0, 0) })
            setOnClickListener { address.requestFocus(); showKeyboard() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)))

        col.addView(section(getString(R.string.shortcuts)))
        val shortcuts = listOf("Google" to "https://www.google.com", "YouTube" to "https://m.youtube.com",
            "Facebook" to "https://m.facebook.com", "Wikipedia" to "https://www.wikipedia.org")
        col.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            shortcuts.forEachIndexed { i, (name, url) ->
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
                    addView(text(name.take(1), 22f, Color.parseColor("#35594D"), true).apply {
                        gravity = Gravity.CENTER
                        background = GradientDrawable().apply { setColor(tiles[i % tiles.size]); cornerRadius = dpf(20) }
                    }, LinearLayout.LayoutParams(dp(56), dp(56)))
                    addView(text(name, 12f, muted).apply { setPadding(0, dp(6), 0, 0); maxLines = 1 })
                    background = selectable()
                    setOnClickListener { load(url) }
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        col.addView(section(getString(R.string.bookmarks)))
        val marks = bookmarks()
        if (marks.isEmpty()) col.addView(text(getString(R.string.no_bookmarks), 13f, muted).apply { setPadding(dp(4), 0, 0, 0) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply { setColor(bar); cornerRadius = dpf(22) }
        }
        marks.forEach { (title, url) ->
            card.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(12), dp(16), dp(12))
                background = obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground)).let { a -> a.getDrawable(0).also { a.recycle() } }
                addView(text(title.ifBlank { url }, 15f, ink).apply { maxLines = 1 })
                addView(text(Uri.parse(url).host ?: url, 12f, muted).apply { maxLines = 1 })
                setOnClickListener { load(url) }
                setOnLongClickListener { toggleBookmark(url, title); render(); true }
            })
        }
        if (marks.isNotEmpty()) col.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return ScrollView(this).apply { isFillViewport = true; addView(col) }
    }

    private fun section(title: String) = text(title, 14f, accent, true).apply { setPadding(dp(4), dp(26), 0, dp(10)) }
        .also { it.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT) }

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color); setLineSpacing(0f, 1.15f)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    // ------------------------------------------------------------------ navigation

    private fun go(input: String) {
        address.clearFocus(); hideKeyboard()
        val q = input.trim()
        if (q.isEmpty()) { render(); return }
        val looksLikeUrl = q.contains("://") || (!q.contains(' ') && (q.contains('.') || q.startsWith("localhost")))
        load(if (looksLikeUrl) (if (q.contains("://")) q else "https://$q") else searchUrl(q))
    }

    private fun searchUrl(q: String) = when (prefs.getString("engine", "google")) {
        "duckduckgo" -> "https://duckduckgo.com/?q="
        "bing" -> "https://www.bing.com/search?q="
        else -> "https://www.google.com/search?q="
    } + Uri.encode(q)

    private fun load(url: String, inTab: Tab = tab) {
        inTab.url = url
        inTab.web.loadUrl(url)
        if (inTab === tab) render()
    }

    private fun handleIntent(intent: Intent?, fromLaunch: Boolean) {
        val url = when (intent?.action) {
            Intent.ACTION_VIEW -> intent.dataString
            Intent.ACTION_WEB_SEARCH -> intent.getStringExtra("query")?.let { searchUrl(it) }
            else -> null
        } ?: return
        // Reuse the current tab when it is an empty start page; otherwise open the link in a new tab.
        if (tab.url != null) newTab(select = true)
        load(url)
    }

    // ------------------------------------------------------------------ tabs

    @SuppressLint("SetJavaScriptEnabled")
    private fun newTab(select: Boolean): Tab {
        val web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            settings.setSupportMultipleWindows(false)
            settings.isAlgorithmicDarkeningAllowed = true
            if (prefs.getBoolean("desktop", false)) settings.userAgentString = desktopUa()
            setBackgroundColor(surface)
        }
        val t = Tab(web)
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val u = request.url
                if (u.scheme == "http" || u.scheme == "https" || u.scheme == "about" || u.scheme == "data") return false
                openExternal(u.toString()); return true
            }
            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                t.url = url; if (t === tab) { progress.visibility = View.VISIBLE; render() }
            }
            override fun onPageFinished(view: WebView, url: String) {
                t.url = url; t.title = view.title ?: url
                if (t === tab) { progress.visibility = View.INVISIBLE; render() }
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, p: Int) { if (t === tab) { progress.progress = p; if (p >= 100) progress.visibility = View.INVISIBLE } }
            override fun onReceivedTitle(view: WebView, title: String) { t.title = title }
            override fun onShowCustomView(view: View, callback: CustomViewCallback) { enterFullscreen(view, callback) }
            override fun onHideCustomView() { exitFullscreen() }
            override fun onShowFileChooser(view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
                fileCallback?.onReceiveValue(null)
                fileCallback = callback
                return try { startActivityForResult(params.createIntent(), FILE_REQUEST); true }
                catch (e: ActivityNotFoundException) { fileCallback = null; false }
            }
        }
        web.setDownloadListener { url, userAgent, disposition, mime, _ ->
            val name = URLUtil.guessFileName(url, disposition, mime)
            runCatching {
                val req = DownloadManager.Request(Uri.parse(url))
                    .setMimeType(mime)
                    .addRequestHeader("Cookie", CookieManager.getInstance().getCookie(url) ?: "")
                    .addRequestHeader("User-Agent", userAgent)
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
                getSystemService(DownloadManager::class.java).enqueue(req)
                Toast.makeText(this, getString(R.string.download_started, name), Toast.LENGTH_SHORT).show()
            }
        }
        tabs += t
        if (select) current = tabs.lastIndex
        return t
    }

    private fun closeTab(index: Int) {
        val t = tabs.removeAt(index)
        (t.web.parent as? ViewGroup)?.removeView(t.web)
        t.web.destroy()
        if (index < current) current--
        if (tabs.isEmpty()) newTab(select = true)
        current = current.coerceIn(0, tabs.lastIndex)
        render()
    }

    private fun showTabs() {
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), dp(8), dp(8), dp(8)) }
        val dialog = AlertDialog.Builder(this).setTitle(getString(R.string.tabs))
            .setView(ScrollView(this).apply { addView(list) })
            .setPositiveButton(R.string.new_tab) { _, _ -> newTab(select = true); render(); address.requestFocus(); showKeyboard() }
            .setNeutralButton(R.string.close_all_tabs) { _, _ ->
                tabs.forEach { (it.web.parent as? ViewGroup)?.removeView(it.web); it.web.destroy() }
                tabs.clear(); newTab(select = true); render()
            }
            .create()
        tabs.forEachIndexed { i, t ->
            list.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(10), dp(4), dp(10))
                background = GradientDrawable().apply {
                    setColor(if (i == this@BrowserActivity.current) pill else Color.TRANSPARENT); cornerRadius = dpf(18)
                }
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(text(if (t.url == null) getString(R.string.new_tab) else t.title.ifBlank { t.url!! }, 15f, ink).apply { maxLines = 1 })
                    addView(text(t.url?.let { Uri.parse(it).host } ?: "NX", 12f, muted).apply { maxLines = 1 })
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(icon(R.drawable.ic_close, 18).apply {
                    setOnClickListener { dialog.dismiss(); closeTab(i) }
                }, LinearLayout.LayoutParams(dp(40), dp(40)))
                setOnClickListener { dialog.dismiss(); current = i; render() }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(4) })
        }
        dialog.show()
    }

    private fun saveTabs() {
        val arr = JSONArray()
        tabs.forEach { arr.put(it.url ?: "") }
        prefs.edit().putString("tabs", arr.toString()).putInt("current", current).apply()
    }

    private fun restoreTabs() {
        val arr = runCatching { JSONArray(prefs.getString("tabs", "[]")) }.getOrDefault(JSONArray())
        for (i in 0 until arr.length()) {
            val t = newTab(select = false)
            val u = arr.optString(i)
            if (u.isNotEmpty()) { t.url = u; t.web.loadUrl(u) }
        }
        if (tabs.isEmpty()) newTab(select = false)
        current = prefs.getInt("current", 0).coerceIn(0, tabs.lastIndex)
    }

    // ------------------------------------------------------------------ menu, bookmarks, settings

    private fun showMenu(anchor: View) {
        val menu = PopupMenu(this, anchor)
        val url = tab.url
        menu.menu.add(0, 1, 0, R.string.new_tab)
        if (url != null) {
            menu.menu.add(0, 2, 1, if (isBookmarked(url)) R.string.remove_bookmark else R.string.add_bookmark)
            menu.menu.add(0, 3, 2, R.string.share)
        }
        menu.menu.add(0, 4, 3, R.string.desktop_site).isCheckable = true
        menu.menu.findItem(4).isChecked = prefs.getBoolean("desktop", false)
        menu.menu.add(0, 5, 4, R.string.search_engine)
        menu.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> { newTab(select = true); render(); address.requestFocus(); showKeyboard() }
                2 -> { toggleBookmark(url!!, tab.title) }
                3 -> startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, url).putExtra(Intent.EXTRA_SUBJECT, tab.title), null))
                4 -> {
                    val on = !prefs.getBoolean("desktop", false)
                    prefs.edit().putBoolean("desktop", on).apply()
                    tabs.forEach { t -> t.web.settings.userAgentString = if (on) desktopUa() else null }
                    if (tab.url != null) tab.web.reload()
                }
                5 -> chooseEngine()
            }
            true
        }
        menu.show()
    }

    private fun chooseEngine() {
        val ids = arrayOf("google", "duckduckgo", "bing")
        val names = arrayOf("Google", "DuckDuckGo", "Bing")
        val sel = ids.indexOf(prefs.getString("engine", "google")).coerceAtLeast(0)
        AlertDialog.Builder(this).setTitle(R.string.search_engine)
            .setSingleChoiceItems(names, sel) { d, which -> prefs.edit().putString("engine", ids[which]).apply(); d.dismiss() }
            .setNegativeButton(R.string.cancel, null).show()
    }

    private fun bookmarks(): List<Pair<String, String>> = runCatching {
        val arr = JSONArray(prefs.getString("bookmarks", "[]"))
        (0 until arr.length()).map { arr.getJSONObject(it).let { o -> o.optString("title") to o.getString("url") } }
    }.getOrDefault(emptyList())

    private fun isBookmarked(url: String) = bookmarks().any { it.second == url }

    private fun toggleBookmark(url: String, title: String) {
        val marks = bookmarks().toMutableList()
        val removed = marks.removeAll { it.second == url }
        if (!removed) marks.add(0, title to url)
        val arr = JSONArray()
        marks.forEach { (t, u) -> arr.put(JSONObject().put("title", t).put("url", u)) }
        prefs.edit().putString("bookmarks", arr.toString()).apply()
        Toast.makeText(this, if (removed) R.string.bookmark_removed else R.string.bookmark_added, Toast.LENGTH_SHORT).show()
    }

    /** The default (mobile) WebView user agent with a desktop platform and no "Mobile" token. */
    private fun desktopUa() = android.webkit.WebSettings.getDefaultUserAgent(this)
        .replace(Regex("\\(Linux; Android[^)]*\\)"), "(X11; Linux x86_64)").replace(" Mobile", "")

    // ------------------------------------------------------------------ helpers

    private fun openExternal(url: String) {
        val intent = runCatching { Intent.parseUri(url, Intent.URI_INTENT_SCHEME) }.getOrNull() ?: return
        intent.addCategory(Intent.CATEGORY_BROWSABLE).setComponent(null).selector = null
        AlertDialog.Builder(this).setMessage(R.string.open_in_app)
            .setPositiveButton(R.string.open) { _, _ ->
                try { startActivity(intent) } catch (e: ActivityNotFoundException) {
                    intent.getStringExtra("browser_fallback_url")?.let { load(it) }
                }
            }
            .setNegativeButton(R.string.cancel, null).show()
    }

    private fun enterFullscreen(view: View, callback: WebChromeClient.CustomViewCallback) {
        if (customView != null) { callback.onCustomViewHidden(); return }
        customView = view; customCallback = callback
        (window.decorView as FrameLayout).addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        view.setBackgroundColor(Color.BLACK)
        window.insetsController?.hide(WindowInsets.Type.systemBars())
    }

    private fun exitFullscreen() {
        val v = customView ?: return
        (window.decorView as FrameLayout).removeView(v)
        customView = null
        customCallback?.onCustomViewHidden(); customCallback = null
        window.insetsController?.show(WindowInsets.Type.systemBars())
    }

    private fun showKeyboard() = getSystemService(InputMethodManager::class.java).showSoftInput(address, 0)
    private fun hideKeyboard() = getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(address.windowToken, 0)

    companion object {
        private const val FILE_REQUEST = 7
    }
}
