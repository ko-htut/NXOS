package dev.nx1.calculator

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode

/**
 * The calculator's arithmetic, in BigDecimal so 0.1 + 0.2 is 0.3.
 *
 * Raw expression: digits, '.', + - * / ^, '%' and '!' after a value, brackets (missing closing brackets at the end
 * are closed), the constants π and e, and the functions sin( cos( tan( ln( log( √(. Like phone calculators,
 * "a + b%" and "a − b%" add or take b percent of a; any other "b%" is b / 100. A value right before '(' , a constant
 * or a function multiplies: 2(3) = 6, 2π, 3sin(30). Transcendental functions go through double and are rounded.
 */
object Expr {
    sealed interface Result
    data class Value(val v: BigDecimal) : Result
    enum class Error : Result { DIVIDE_BY_ZERO, FORMAT, TOO_LARGE, DOMAIN }

    private val MC = MathContext(34, RoundingMode.HALF_EVEN)
    private val LIMIT = BigDecimal.TEN.pow(100)
    val FUNCTIONS = listOf("sin", "cos", "tan", "ln", "log", "√")

    private class Fail(val e: Error) : Exception()

    fun eval(s: String, degrees: Boolean = true): Result {
        if (s.isEmpty()) return Error.FORMAT
        return try {
            val p = Parser(s, degrees)
            val v = p.expr()
            if (p.i != s.length) throw Fail(Error.FORMAT)
            if (v.abs() >= LIMIT) Error.TOO_LARGE else Value(v)
        } catch (f: Fail) {
            f.e
        } catch (_: ArithmeticException) {
            Error.FORMAT
        } catch (_: NumberFormatException) {
            Error.FORMAT
        }
    }

    /** True when [s] has something to calculate, not just a number. */
    fun hasWork(s: String) = s.drop(1).any { it in "+-*/%(^!" } || s.any { it.isLetter() || it == 'π' || it == '√' } ||
        s.startsWith("(")

    private class Parser(val s: String, val degrees: Boolean) {
        var i = 0
        private fun peek() = if (i < s.length) s[i] else '\u0000'

        fun expr(): BigDecimal {
            var (v, _) = term()
            while (peek() == '+' || peek() == '-') {
                val op = s[i++]
                val (t, percent) = term()
                // a ± b% = a ± a·b/100
                val rhs = if (percent) v.multiply(t, MC) else t
                v = if (op == '+') v.add(rhs, MC) else v.subtract(rhs, MC)
            }
            return v
        }

        /** True when the next character starts a value that multiplies without a sign: 2(3), 2π, 3sin(…). */
        private fun startsValue() = peek().let { it == '(' || it == 'π' || it == '√' || it.isLetter() }

        /** A product; the flag is true when it is a single percentage ("b%"), whose value is then b / 100. */
        private fun term(): Pair<BigDecimal, Boolean> {
            var (v, percent) = unary()
            while (true) {
                val c = peek()
                when {
                    c == '*' || c == '/' -> {
                        i++
                        val rhs = unary().first
                        v = if (c == '*') v.multiply(rhs, MC) else {
                            if (rhs.signum() == 0) throw Fail(Error.DIVIDE_BY_ZERO)
                            v.divide(rhs, MC)
                        }
                        percent = false
                    }
                    startsValue() -> { v = v.multiply(unary().first, MC); percent = false }
                    else -> return v to percent
                }
            }
        }

        private fun unary(): Pair<BigDecimal, Boolean> = when (peek()) {
            '-' -> { i++; val (v, p) = unary(); v.negate() to p }
            '+' -> { i++; unary() }
            else -> power()
        }

        /** base ^ exponent, right-associative (2^3^2 = 2^9), binding tighter than a sign: −2^2 = −4. */
        private fun power(): Pair<BigDecimal, Boolean> {
            val (base, percent) = postfix()
            if (peek() != '^') return base to percent
            i++
            return pow(base, unary().first) to false
        }

        private fun postfix(): Pair<BigDecimal, Boolean> {
            var v = primary()
            var percent = false
            while (peek() == '%' || peek() == '!') {
                if (s[i++] == '%') { v = v.divide(BigDecimal(100), MC); percent = true }
                else { v = factorial(v); percent = false }
            }
            return v to percent
        }

        private fun primary(): BigDecimal {
            val c = peek()
            if (c == '(') {
                i++
                val v = expr()
                if (peek() == ')') i++ else if (i < s.length) throw Fail(Error.FORMAT)
                return v
            }
            if (c == 'π') { i++; return BigDecimal("3.141592653589793238462643383279503") }
            if (c == '√' || c.isLetter()) {
                val start = i
                if (c == '√') i++ else while (peek().isLetter()) i++
                val name = s.substring(start, i)
                if (name == "e") return BigDecimal("2.718281828459045235360287471352662")
                if (name !in FUNCTIONS || peek() != '(') throw Fail(Error.FORMAT)
                return function(name, primary())  // primary() reads the bracket
            }
            val start = i
            while (peek().isDigit() || peek() == '.') i++
            val num = s.substring(start, i)
            if (num.isEmpty() || num == "." || num.count { it == '.' } > 1) throw Fail(Error.FORMAT)
            return BigDecimal(if (num.endsWith('.')) num.dropLast(1) else num)
        }

        private fun function(name: String, x: BigDecimal): BigDecimal = when (name) {
            "√" -> if (x.signum() < 0) throw Fail(Error.DOMAIN) else number(Math.sqrt(x.toDouble()))
            "ln" -> if (x.signum() <= 0) throw Fail(Error.DOMAIN) else number(Math.log(x.toDouble()))
            "log" -> if (x.signum() <= 0) throw Fail(Error.DOMAIN) else number(Math.log10(x.toDouble()))
            else -> trig(name, x)
        }

        private fun trig(name: String, x: BigDecimal): BigDecimal {
            if (degrees) {
                // Exact values at multiples of 90° (sin 180 = 0, not 1.2e−16; tan 90 is undefined).
                val quarter = x.remainder(BigDecimal(90)).signum() == 0
                if (quarter) {
                    val q = x.divideToIntegralValue(BigDecimal(90)).toBigInteger().mod(BigInteger.valueOf(4)).toInt()
                    return when (name) {
                        "sin" -> BigDecimal(intArrayOf(0, 1, 0, -1)[q])
                        "cos" -> BigDecimal(intArrayOf(1, 0, -1, 0)[q])
                        else -> if (q % 2 == 1) throw Fail(Error.DOMAIN) else BigDecimal.ZERO
                    }
                }
            }
            val r = if (degrees) Math.toRadians(x.toDouble()) else x.toDouble()
            return number(when (name) { "sin" -> Math.sin(r); "cos" -> Math.cos(r); else -> Math.tan(r) })
        }

        private fun pow(base: BigDecimal, exp: BigDecimal): BigDecimal {
            val whole = exp.signum() == 0 || exp.stripTrailingZeros().scale() <= 0
            if (whole && exp.abs() <= BigDecimal(9999)) {
                val n = exp.toInt()
                if (base.signum() == 0 && n < 0) throw Fail(Error.DIVIDE_BY_ZERO)
                if (base.signum() != 0 && n * Math.log10(base.abs().toDouble()) > 101) throw Fail(Error.TOO_LARGE)
                return base.pow(n, MC)
            }
            if (base.signum() < 0) throw Fail(Error.DOMAIN)
            return number(Math.pow(base.toDouble(), exp.toDouble()))
        }

        private fun factorial(x: BigDecimal): BigDecimal {
            if (x.signum() < 0 || x.stripTrailingZeros().scale() > 0) throw Fail(Error.DOMAIN)
            if (x > BigDecimal(80)) throw Fail(Error.TOO_LARGE)  // 70! is already above 1e100
            var f = BigInteger.ONE
            for (k in 2..x.toInt()) f = f.multiply(BigInteger.valueOf(k.toLong()))
            return BigDecimal(f)
        }

        /** A double result as BigDecimal, with float noise below 1e−15 dropped. */
        private fun number(d: Double): BigDecimal {
            if (d.isNaN()) throw Fail(Error.DOMAIN)
            if (d.isInfinite()) throw Fail(Error.TOO_LARGE)
            if (Math.abs(d) < 1e-15) return BigDecimal.ZERO
            return BigDecimal(d).round(MathContext(15))
        }
    }

    // -- Formatting ------------------------------------------------------------------------------------------------------

    private val SHOW = MathContext(12, RoundingMode.HALF_EVEN)

    /** [v] at full precision (34 digits) as plain digits the parser reads back: the expression after "=". */
    fun full(v: BigDecimal): String {
        val r = v.round(MC).stripTrailingZeros()
        return if (r.signum() == 0) "0" else r.toPlainString()
    }

    /** [v] rounded to the 12 shown digits, as plain digits (a number typed into an expression). */
    fun short(v: BigDecimal): String {
        val r = v.round(SHOW).stripTrailingZeros()
        return if (r.signum() == 0) "0" else r.toPlainString()
    }

    /** [v] for display: grouped digits, or scientific notation (1.5e15) when very large or very small. */
    fun pretty(v: BigDecimal): String {
        val r = v.round(SHOW).stripTrailingZeros()
        if (r.signum() == 0) return "0"
        val exp = r.precision() - r.scale() - 1
        if (exp >= 15 || exp < -8) {
            val mantissa = r.movePointLeft(exp).stripTrailingZeros().toPlainString()
            return "${mantissa}e$exp".replace("-", "−")
        }
        return show(r.toPlainString())
    }

    /** A raw expression as shown: × ÷ − and grouped whole-number digits (12,345.678). */
    fun show(s: String): String {
        val out = StringBuilder()
        var j = 0
        while (j < s.length) {
            val c = s[j]
            if (c.isDigit() && (j == 0 || s[j - 1] != '.')) {
                var k = j
                while (k < s.length && s[k].isDigit()) k++
                val run = s.substring(j, k)
                run.forEachIndexed { n, d -> if (n > 0 && (run.length - n) % 3 == 0) out.append(','); out.append(d) }
                if (k < s.length && s[k] == '.') {  // the fraction stays ungrouped
                    out.append('.'); k++
                    while (k < s.length && s[k].isDigit()) out.append(s[k++])
                }
                j = k
                continue
            }
            out.append(when (c) { '*' -> '×'; '/' -> '÷'; '-' -> '−'; else -> c })
            j++
        }
        return out.toString()
    }
}
