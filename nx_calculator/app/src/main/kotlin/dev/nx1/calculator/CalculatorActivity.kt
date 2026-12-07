package dev.nx1.calculator

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.res.Configuration
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import dev.nx1.common.NxColors
import dev.nx1.common.NxKit
import java.math.BigDecimal

/**
 * NX Calculator (NX core app A1). Three modes on one screen sized for the NX1's 320 × 584 dp:
 *  - Basic: display (expression, live result, Myanmar amount words) over a 4 × 5 keypad.
 *  - Scientific: two extra rows (DEG/RAD, sin, cos, tan, ln, log, √, x², xʸ, !, π, e) and a shorter keypad.
 *  - Units: length, weight (with ပိဿာ, ကျပ်သား, ပဲ), area, volume, temperature, speed, data and time.
 * Theme pack colours and font (NX kit), Myanmar digits from the menu, history of the last 30 calculations.
 */
class CalculatorActivity : Activity() {
    private lateinit var c: NxColors
    private lateinit var exprView: TextView
    private lateinit var resultView: TextView
    private lateinit var wordsView: TextView
    private lateinit var keys: LinearLayout
    private lateinit var historyPanel: ScrollView
    private var angleKey: TextView? = null

    private enum class Mode { BASIC, SCIENTIFIC, UNITS }

    private var mode = Mode.BASIC
    /** Raw expression (digits . + - * / ^ % ! ( ) π e and function names). */
    private var expr = ""
    /** True right after "=": a digit starts a new calculation, an operator continues from the result. */
    private var evaluated = false
    /** The last result at full precision and as shown: a calculation continuing from it shows the rounded form. */
    private var lastResult: Pair<String, String>? = null
    private var errorShown = false
    /** Set by "=" when the expression can't be calculated; the next display update shows it. */
    private var pendingError: Expr.Error? = null
    private var degrees = true
    private var myanmar = false

    // Units mode
    private var category = 0
    private var fromUnit = 0
    private var toUnit = 1
    private var unitInput = "1"
    private lateinit var fromValue: TextView
    private lateinit var toValue: TextView
    private lateinit var formula: TextView

    private val state get() = getSharedPreferences("state", MODE_PRIVATE)
    private val my get() = resources.configuration.locales[0].language == "my"

    private fun dp(v: Number) = NxKit.dp(this, v.toFloat())
    private fun loc(s: String) = if (myanmar) Myanmar.digits(s) else s

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        state.run {
            mode = Mode.entries.getOrElse(getInt("mode", 0)) { Mode.BASIC }
            expr = getString("expr", "") ?: ""
            evaluated = getBoolean("evaluated", false)
            degrees = getBoolean("degrees", true)
            myanmar = getBoolean("myanmar", my)
            category = getInt("category", 0).coerceIn(0, Units.CATEGORIES.size - 1)
            val units = Units.CATEGORIES[category].units
            fromUnit = getInt("from", 0).coerceIn(0, units.size - 1)
            toUnit = getInt("to", 1).coerceIn(0, units.size - 1)
            unitInput = getString("unitInput", "1") ?: "1"
        }
        if (evaluated) runCatching { lastResult = expr to Expr.pretty(BigDecimal(expr)) }.onFailure { evaluated = false }
        build()
    }

    override fun onPause() {
        super.onPause()
        save()
    }

    /** Saved on pause and whenever a setting changes (an app update kills the process without onPause). */
    private fun save() {
        state.edit().putInt("mode", mode.ordinal).putString("expr", expr).putBoolean("evaluated", evaluated)
            .putBoolean("degrees", degrees).putBoolean("myanmar", myanmar).putInt("category", category)
            .putInt("from", fromUnit).putInt("to", toUnit).putString("unitInput", unitInput).apply()
    }

    /** Theme or pack colour changes (uiMode is in configChanges): rebuild with the new colours. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        build()
    }

    /** Back closes the history list (predictive back, target SDK 36: registered only while the list shows). */
    private val closeHistory = OnBackInvokedCallback { showHistory(false) }

    // -- Layout ---------------------------------------------------------------------------------------------------------

    private fun build() {
        save()
        c = NxColors(this)
        NxKit.edgeToEdge(this, c)
        onBackInvokedDispatcher.unregisterOnBackInvokedCallback(closeHistory)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(c.page)
        }
        NxKit.padForBars(root)
        root.addView(topBar())
        val body = if (mode == Mode.UNITS) unitsBody() else calcBody()
        root.addView(body, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        if (mode == Mode.UNITS) updateUnits() else update()
    }

    private fun iconButton(icon: Int, desc: String, onClick: (View) -> Unit) = ImageView(this).apply {
        setImageDrawable(getDrawable(icon)?.mutate()?.apply { setTint(c.ink) })
        scaleType = ImageView.ScaleType.CENTER
        contentDescription = desc
        background = NxKit.pressable(c.card, dp(20).toFloat(), c.ink)
        setOnClickListener(onClick)
    }

    private fun topBar() = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(16), dp(8), dp(16), dp(4))
        val history = iconButton(R.drawable.ic_history, getString(R.string.history)) {
            showHistory(historyPanel.visibility != View.VISIBLE)
        }
        if (mode == Mode.UNITS) history.visibility = View.INVISIBLE
        addView(history, LinearLayout.LayoutParams(dp(40), dp(40)))

        // Mode switch: a segmented pill.
        val segment = LinearLayout(this@CalculatorActivity).apply {
            background = NxKit.rounded(c.card, dp(20).toFloat())
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }
        listOf(Mode.BASIC to R.string.mode_basic, Mode.SCIENTIFIC to R.string.mode_sci, Mode.UNITS to R.string.mode_units)
            .forEach { (m, label) ->
                val on = m == mode
                segment.addView(NxKit.text(this@CalculatorActivity, getString(label), 13f,
                    if (on) c.onSecondaryContainer else c.muted, NxKit.headline(this@CalculatorActivity)).apply {
                    gravity = Gravity.CENTER
                    setPadding(dp(6), 0, dp(6), 0)
                    maxLines = 1
                    background = if (on) NxKit.rounded(c.secondaryContainer, dp(17).toFloat()) else NxKit.pressable(c.card, dp(17).toFloat(), c.ink)
                    setOnClickListener { if (mode != m) { mode = m; it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); build() } }
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
            }
        addView(segment, LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginStart = dp(10); marginEnd = dp(10) })

        addView(iconButton(R.drawable.ic_more, getString(R.string.menu_more)) { v -> menu(v) }, LinearLayout.LayoutParams(dp(40), dp(40)))
    }

    private fun menu(anchor: View) {
        PopupMenu(this, anchor).apply {
            menu.add(0, 1, 0, R.string.myanmar_digits).apply { isCheckable = true; isChecked = myanmar }
            setOnMenuItemClickListener { item ->
                if (item.itemId == 1) { myanmar = !myanmar; build() }
                true
            }
            show()
        }
    }

    // -- Calculator body ------------------------------------------------------------------------------------------------

    private fun calcBody(): View {
        val sci = mode == Mode.SCIENTIFIC
        exprView = TextView(this).apply {
            setTextColor(c.ink); typeface = NxKit.body(this@CalculatorActivity)
            gravity = Gravity.END or Gravity.BOTTOM
            maxLines = 2
            setAutoSizeTextTypeUniformWithConfiguration(24, if (sci) 44 else 56, 2, TypedValue.COMPLEX_UNIT_SP)
            setOnLongClickListener { copy(expr.ifEmpty { "0" }); true }
        }
        resultView = TextView(this).apply {
            textSize = 24f; setTextColor(c.muted); typeface = NxKit.body(this@CalculatorActivity)
            gravity = Gravity.END; maxLines = 1
            setOnClickListener { if (!errorShown && text.isNotEmpty()) { equals(); update() } }
            setOnLongClickListener { if (!errorShown && text.isNotEmpty()) copy(text.toString()); true }
        }
        wordsView = TextView(this).apply {
            textSize = 14f; setTextColor(c.primary); typeface = NxKit.body(this@CalculatorActivity)
            gravity = Gravity.END; maxLines = 1
        }
        val display = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.BOTTOM
            setPadding(dp(24), dp(4), dp(24), dp(10))
            addView(exprView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            // Wrap, not a fixed 36 dp: Myanmar digits (fallback Myanmar font) are taller and were clipped.
            addView(resultView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            resultView.minHeight = dp(36)
            addView(wordsView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }

        keys = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        if (sci) keys.addView(sciRows(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        keys.addView(keypad(if (sci) 50 else 60))
        historyPanel = ScrollView(this).apply { visibility = View.GONE; isVerticalScrollBarEnabled = false }
        val bottom = FrameLayout(this).apply {
            setPadding(dp(16), 0, dp(16), dp(16))
            addView(keys)
            addView(historyPanel, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(display, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(bottom, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
    }

    private enum class Kind { DIGIT, OP, CLEAR, EQUALS, FUNCTION }

    private data class Key(val label: String, val kind: Kind, val desc: Int = 0, val weight: Float = 1f,
                           val press: () -> Unit, val long: (() -> Unit)? = null)

    private fun keypad(heightDp: Int) = grid(heightDp, 10, listOf(
        listOf(Key("AC", Kind.CLEAR, R.string.key_clear, press = { clear() }),
            Key("( )", Kind.OP, R.string.key_parens, press = { brackets() }),
            Key("%", Kind.OP, R.string.key_percent, press = { postfix('%') }),
            Key("÷", Kind.OP, press = { op('/') })),
        listOf(digit("7"), digit("8"), digit("9"), Key("×", Kind.OP, press = { op('*') })),
        listOf(digit("4"), digit("5"), digit("6"), Key("−", Kind.OP, press = { op('-') })),
        listOf(digit("1"), digit("2"), digit("3"), Key("+", Kind.OP, press = { op('+') })),
        listOf(digit("0"), Key(".", Kind.DIGIT, press = { dot() }),
            Key("⌫", Kind.OP, R.string.key_backspace, press = { backspace() }, long = { clear() }),
            Key("=", Kind.EQUALS, R.string.key_equals, press = { equals() })),
    ))

    private fun sciRows(): View {
        val rows = listOf(
            listOf(Key(if (degrees) "DEG" else "RAD", Kind.FUNCTION, R.string.key_angle, press = { degrees = !degrees; angleKey?.text = if (degrees) "DEG" else "RAD"; save() }),
                fn("sin"), fn("cos"), fn("tan"), fn("ln"), fn("log")),
            listOf(Key("√", Kind.FUNCTION, press = { function("√") }),
                Key("x²", Kind.FUNCTION, press = { square() }),
                Key("xʸ", Kind.FUNCTION, press = { op('^') }),
                Key("!", Kind.FUNCTION, press = { postfix('!') }),
                Key("π", Kind.FUNCTION, press = { constant('π') }),
                Key("e", Kind.FUNCTION, press = { constant('e') })),
        )
        return grid(40, 8, rows).also { angleKey = (it.getChildAt(0) as LinearLayout).getChildAt(0) as TextView }
    }

    private fun fn(name: String) = Key(name, Kind.FUNCTION, press = { function(name) })
    private fun digit(d: String) = Key(d, Kind.DIGIT, press = { input(d) })

    private fun grid(heightDp: Int, gapDp: Int, rows: List<List<Key>>): LinearLayout {
        val h = dp(heightDp)
        val gap = dp(gapDp)
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            rows.forEachIndexed { r, row ->
                addView(LinearLayout(this@CalculatorActivity).apply {
                    row.forEachIndexed { k, key ->
                        addView(keyView(key, heightDp), LinearLayout.LayoutParams(0, h, key.weight).apply { if (k > 0) marginStart = gap })
                    }
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h).apply { if (r > 0) topMargin = gap })
            }
        }
    }

    private fun keyView(key: Key, heightDp: Int): TextView {
        val (fill, ink) = when (key.kind) {
            Kind.DIGIT -> c.cardHigh to c.ink
            Kind.OP -> c.secondaryContainer to c.onSecondaryContainer
            Kind.FUNCTION -> c.card to c.ink
            Kind.CLEAR -> c.tertiaryContainer to c.onTertiaryContainer
            Kind.EQUALS -> c.primary to c.onPrimary
        }
        return TextView(this).apply {
            text = if (key.kind == Kind.DIGIT) loc(key.label) else key.label
            gravity = Gravity.CENTER
            textSize = when {
                key.kind == Kind.FUNCTION -> 15f
                heightDp < 56 -> 22f
                key.label.length > 1 && key.kind != Kind.OP -> 20f
                else -> 26f
            }
            setTextColor(ink)
            typeface = NxKit.headline(this@CalculatorActivity)
            if (key.desc != 0) contentDescription = getString(key.desc)
            background = NxKit.pressable(fill, dp(minOf(24, heightDp / 2)).toFloat(), ink)
            setOnClickListener { v ->
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); key.press()
                if (mode == Mode.UNITS) updateUnits() else update()
            }
            key.long?.let { l ->
                setOnLongClickListener { v ->
                    v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); l()
                    if (mode == Mode.UNITS) updateUnits() else update(); true
                }
            }
            setOnTouchListener { v, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> v.animate().scaleX(.93f).scaleY(.93f).setDuration(70).start()
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
                }
                false
            }
        }
    }

    // -- Calculator input -----------------------------------------------------------------------------------------------

    private val last get() = expr.lastOrNull()
    private fun isOp(ch: Char?) = ch != null && ch in "+-*/^"

    /** True when the expression ends with a value (a number, ')', '%', '!', π or e), so a new value multiplies. */
    private fun endsValue() = last.let { it != null && (it.isDigit() || it in ")%!πe") }

    /** The number being typed (digits and '.' at the end of the expression). */
    private fun currentNumber() = expr.takeLastWhile { it.isDigit() || it == '.' }

    private fun startNew() {
        if (evaluated) { expr = ""; evaluated = false }
    }

    private fun input(d: String) {
        startNew()
        if (expr.length >= 100) return
        if (endsValue() && !last!!.isDigit()) expr += "*"
        if (currentNumber() == "0") expr = expr.dropLast(1)  // no leading zeros
        expr += d
    }

    private fun dot() {
        startNew()
        if ('.' in currentNumber()) return
        if (endsValue() && !last!!.isDigit()) expr += "*"
        expr += if (currentNumber().isEmpty()) "0." else "."
    }

    private fun op(o: Char) {
        evaluated = false
        when {
            expr.isEmpty() -> if (o == '-') expr = "-"
            last == '(' -> if (o == '-') expr += "-"
            isOp(last) -> {
                // Replace the operator; "×−", "÷−" and "^−" (a negative factor or exponent) are kept.
                if (o == '-' && last!! in "*/^") expr += "-"
                else {
                    expr = expr.trimEnd { isOp(it) }
                    if (expr.isNotEmpty() && last != '(') expr += o
                }
            }
            last == '.' -> expr = expr.dropLast(1) + o
            else -> expr += o
        }
    }

    /** '%' or '!' after a value; after "=" they apply to the result. */
    private fun postfix(p: Char) {
        evaluated = false
        if (endsValue()) expr += p
    }

    private fun square() {
        evaluated = false
        if (endsValue()) expr += "^2"
    }

    private fun function(name: String) {
        startNew()
        if (endsValue()) expr += "*"
        expr += "$name("
    }

    private fun constant(k: Char) {
        startNew()
        if (endsValue()) expr += "*"
        expr += k
    }

    private fun brackets() {
        evaluated = false
        val open = expr.count { it == '(' } - expr.count { it == ')' }
        expr += when {
            open > 0 && endsValue() -> ")"
            endsValue() -> "*("
            else -> "("
        }
    }

    private fun backspace() {
        // After "=" the expression is the full-precision result, so delete clears it rather than its last digit.
        if (evaluated) { clear(); return }
        val fn = Expr.FUNCTIONS.firstOrNull { expr.endsWith("$it(") }
        expr = if (fn != null) expr.dropLast(fn.length + 1) else expr.dropLast(1)
    }

    private fun clear() {
        expr = ""; evaluated = false
    }

    private fun equals() {
        if (expr.isEmpty() || !Expr.hasWork(expr)) return
        when (val r = Expr.eval(expr.trimEnd { isOp(it) }, degrees)) {
            is Expr.Value -> {
                // The result keeps full precision for the next step (1 ÷ 3 × 3 = 1); the display rounds it.
                addHistory(shown(expr), Expr.full(r.v))
                expr = Expr.full(r.v)
                lastResult = expr to Expr.pretty(r.v)
                evaluated = true
                exprView.alpha = .3f
                exprView.animate().alpha(1f).setDuration(180).start()
            }
            is Expr.Error -> pendingError = r
        }
    }

    // -- Calculator display ---------------------------------------------------------------------------------------------

    private fun update() {
        errorShown = false
        exprView.text = loc(when {
            expr.isEmpty() -> "0"
            evaluated -> Expr.pretty(BigDecimal(expr))
            else -> shown(expr)
        })
        exprView.setTextColor(if (expr.isEmpty()) c.muted else c.ink)
        resultView.setTextColor(c.muted)
        val work = expr.trimEnd { isOp(it) || it == '(' }
        val preview = if (!evaluated && Expr.hasWork(work)) (Expr.eval(work, degrees) as? Expr.Value)?.v else null
        resultView.text = preview?.let { loc(Expr.pretty(it)) } ?: ""
        val value = if (evaluated) runCatching { BigDecimal(expr) }.getOrNull() else preview
        val words = if (myanmar && value != null) Myanmar.words(value) else null
        wordsView.text = words ?: ""
        wordsView.visibility = if (words == null) View.GONE else View.VISIBLE
        pendingError?.let { pendingError = null; showError(it) }
    }

    /** [s] for display, with a leading full-precision result in its rounded form (0.333333333333×3, not 34 digits). */
    private fun shown(s: String): String {
        val (full, pretty) = lastResult ?: return Expr.show(s)
        return if (s.startsWith(full) && s.length > full.length && !s[full.length].isDigit() && s[full.length] != '.')
            pretty + Expr.show(s.substring(full.length)) else Expr.show(s)
    }

    private fun showError(e: Expr.Error) {
        errorShown = true
        wordsView.visibility = View.GONE
        resultView.setTextColor(c.error)
        resultView.text = getString(when (e) {
            Expr.Error.DIVIDE_BY_ZERO -> R.string.error_divide
            Expr.Error.TOO_LARGE -> R.string.error_large
            Expr.Error.DOMAIN -> R.string.error_domain
            Expr.Error.FORMAT -> R.string.error_format
        })
    }

    private fun copy(text: String) {
        val clip = getSystemService(ClipboardManager::class.java) ?: return
        clip.setPrimaryClip(ClipData.newPlainText(getString(R.string.app_name), text))
    }

    // -- History --------------------------------------------------------------------------------------------------------

    private val prefs get() = getSharedPreferences("history", MODE_PRIVATE)

    /** Entries newest first: shown expression to full-precision result. */
    private fun history(): List<Pair<String, String>> =
        (prefs.getString("items", "") ?: "").split('\n').filter { '\t' in it }.map { it.substringBefore('\t') to it.substringAfter('\t') }

    private fun saveHistory(items: List<Pair<String, String>>) =
        prefs.edit().putString("items", items.joinToString("\n") { "${it.first}\t${it.second}" }).apply()

    private fun addHistory(shown: String, result: String) = saveHistory((listOf(shown to result) + history()).take(30))

    private fun showHistory(show: Boolean) {
        if (show) fillHistory()
        onBackInvokedDispatcher.unregisterOnBackInvokedCallback(closeHistory)
        if (show) onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, closeHistory)
        historyPanel.visibility = if (show) View.VISIBLE else View.GONE
        keys.visibility = if (show) View.INVISIBLE else View.VISIBLE  // keeps the keypad's height for the list
    }

    private fun fillHistory() {
        val items = history()
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        if (items.isEmpty()) {
            column.addView(NxKit.text(this, getString(R.string.history_empty), 15f, c.muted).apply {
                gravity = Gravity.CENTER; setPadding(dp(16), dp(48), dp(16), dp(48))
            })
        } else {
            column.addView(NxKit.text(this, getString(R.string.history_hint), 13f, c.muted).apply {
                gravity = Gravity.CENTER; setPadding(dp(8), 0, dp(8), dp(8))
            })
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = NxKit.rounded(c.card, dp(24).toFloat())
            clipToOutline = true
        }
        items.forEachIndexed { n, (shown, result) ->
            card.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.END
                setPadding(dp(18), dp(12), dp(18), dp(12))
                background = NxKit.pressable(c.card, 0f, c.ink)
                addView(NxKit.text(this@CalculatorActivity, loc(shown), 14f, c.muted).apply { gravity = Gravity.END })
                addView(NxKit.text(this@CalculatorActivity, loc("= " + Expr.pretty(BigDecimal(result))), 22f, c.ink).apply { gravity = Gravity.END })
                setOnClickListener { useResult(result); showHistory(false); update() }
                setOnLongClickListener { v ->
                    v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    saveHistory(history().filterIndexed { k, _ -> k != n }); fillHistory(); true
                }
            })
            if (n < items.size - 1) card.addView(View(this).apply { setBackgroundColor(c.line) },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).apply { marginStart = dp(18); marginEnd = dp(18) })
        }
        if (items.isNotEmpty()) {
            column.addView(card)
            column.addView(NxKit.text(this, getString(R.string.history_clear), 15f, c.onTertiaryContainer, NxKit.headline(this)).apply {
                gravity = Gravity.CENTER
                background = NxKit.pressable(c.tertiaryContainer, dp(24).toFloat(), c.ink)
                setOnClickListener { prefs.edit().remove("items").apply(); fillHistory() }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)).apply { topMargin = dp(12) })
        }
        historyPanel.removeAllViews()
        historyPanel.addView(column)
    }

    /** A history result: replaces the expression, or is appended after an operator or '('. */
    private fun useResult(result: String) {
        if (evaluated || expr.isEmpty() || !(isOp(last) || last == '(')) {
            expr = result; evaluated = true  // shown rounded, kept at full precision, like a fresh "="
            lastResult = result to Expr.pretty(BigDecimal(result))
            return
        }
        // Inside an expression the number is typed out, so it is the rounded (shown) value.
        val short = Expr.short(BigDecimal(result))
        expr += if (short.startsWith("-")) "($short)" else short
    }

    // -- Units ----------------------------------------------------------------------------------------------------------

    private val units get() = Units.CATEGORIES[category].units
    private fun name(u: Units.Unit) = if (my) u.my else u.en

    private fun unitsBody(): View {
        val chips = LinearLayout(this).apply { setPadding(dp(16), dp(6), dp(16), dp(6)) }
        Units.CATEGORIES.forEachIndexed { n, cat ->
            val on = n == category
            chips.addView(NxKit.text(this, if (my) cat.my else cat.en, 14f, if (on) c.onSecondaryContainer else c.ink,
                NxKit.headline(this)).apply {
                gravity = Gravity.CENTER
                setPadding(dp(14), 0, dp(14), 0)
                background = if (on) NxKit.rounded(c.secondaryContainer, dp(18).toFloat())
                else NxKit.pressable(c.card, dp(18).toFloat(), c.ink)
                setOnClickListener {
                    if (category != n) { category = n; fromUnit = 0; toUnit = 1; build() }
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36)).apply { if (n > 0) marginStart = dp(8) })
        }
        val chipScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(chips)
            post { chips.getChildAt(category)?.let { smoothScrollTo(maxOf(0, it.left - dp(16)), 0) } }
        }

        fromValue = valueText(true)
        toValue = valueText(false)
        formula = NxKit.text(this, "", 13f, c.muted).apply { gravity = Gravity.CENTER }
        val cards = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(4), dp(16), dp(4))
            addView(unitCard(true, fromValue), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(unitCard(false, toValue), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = dp(8) })
            addView(formula, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(30)))
        }

        keys = grid(52, 10, listOf(
            listOf(unitDigit("7"), unitDigit("8"), unitDigit("9"),
                Key("⌫", Kind.OP, R.string.key_backspace, press = { unitInput = unitInput.dropLast(1) }, long = { unitInput = "" })),
            listOf(unitDigit("4"), unitDigit("5"), unitDigit("6"), Key("AC", Kind.CLEAR, R.string.key_clear, press = { unitInput = "" })),
            listOf(unitDigit("1"), unitDigit("2"), unitDigit("3"),
                Key("±", Kind.OP, R.string.key_sign, press = { unitInput = if (unitInput.startsWith("-")) unitInput.drop(1) else "-$unitInput" })),
            listOf(unitDigit("0").copy(weight = 2.13f),
                Key(".", Kind.DIGIT, press = { if ('.' !in unitInput) unitInput += if (unitInput.trimStart('-').isEmpty()) "0." else "." }),
                Key("⇅", Kind.EQUALS, R.string.unit_swap, press = { val f = fromUnit; fromUnit = toUnit; toUnit = f })),
        ))
        historyPanel = ScrollView(this)  // not used in this mode
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(chipScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(cards, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(FrameLayout(this@CalculatorActivity).apply { setPadding(dp(16), dp(4), dp(16), dp(16)); addView(keys) })
        }
    }

    private fun unitDigit(d: String) = Key(d, Kind.DIGIT, press = {
        if (unitInput.trimStart('-') == "0") unitInput = unitInput.dropLast(1)
        if (unitInput.length < 16) unitInput += d
    })

    private fun valueText(input: Boolean) = TextView(this).apply {
        setTextColor(if (input) c.ink else c.primary)
        typeface = NxKit.body(this@CalculatorActivity)
        gravity = Gravity.END or Gravity.CENTER_VERTICAL
        maxLines = 1
        setAutoSizeTextTypeUniformWithConfiguration(18, 34, 1, TypedValue.COMPLEX_UNIT_SP)
        setOnLongClickListener { copy(text.toString()); true }
    }

    private fun unitCard(input: Boolean, value: TextView) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(10), dp(16), dp(8))
        background = if (input) NxKit.rounded(c.card, dp(24).toFloat(), dp(2), c.primary) else NxKit.rounded(c.card, dp(24).toFloat())
        val chip = NxKit.text(this@CalculatorActivity, "", 14f, c.onSecondaryContainer, NxKit.headline(this@CalculatorActivity)).apply {
            tag = if (input) "from" else "to"
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, dp(10), 0)
            setCompoundDrawablesRelativeWithIntrinsicBounds(null, null,
                getDrawable(R.drawable.ic_expand)?.mutate()?.apply { setTint(c.onSecondaryContainer) }, null)
            compoundDrawablePadding = dp(4)
            background = NxKit.pressable(c.secondaryContainer, dp(16).toFloat(), c.ink)
            setOnClickListener { chooseUnit(input) }
        }
        addView(LinearLayout(this@CalculatorActivity).apply {
            addView(chip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(32)))
        })
        addView(value, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
    }

    private fun chooseUnit(input: Boolean) {
        val list = units
        AlertDialog.Builder(this)
            .setTitle(R.string.choose_unit)
            .setSingleChoiceItems(list.map { "${name(it)}  (${it.symbol})" }.toTypedArray(), if (input) fromUnit else toUnit) { d, which ->
                if (input) fromUnit = which else toUnit = which
                d.dismiss(); updateUnits()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun updateUnits() {
        val from = units[fromUnit]
        val to = units[toUnit]
        (window.decorView.findViewWithTag<TextView>("from"))?.text = name(from)
        (window.decorView.findViewWithTag<TextView>("to"))?.text = name(to)
        val raw = unitInput.trimStart('-')
        val v = runCatching { BigDecimal(if (raw.isEmpty() || raw == ".") "0" else unitInput.removeSuffix(".")) }.getOrDefault(BigDecimal.ZERO)
        fromValue.text = loc(if (unitInput.isEmpty()) "0" else Expr.show(unitInput))
        fromValue.setTextColor(if (unitInput.isEmpty()) c.muted else c.ink)
        toValue.text = loc(Expr.pretty(Units.convert(v, from, to)))
        formula.text = loc("1 ${from.symbol} = ${Expr.pretty(Units.convert(BigDecimal.ONE, from, to))} ${to.symbol}")
    }
}
