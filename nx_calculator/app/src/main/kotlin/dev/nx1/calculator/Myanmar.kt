package dev.nx1.calculator

import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode

/** Myanmar digits (၀–၉) for display, and amounts in the units people say: ကုဋေ, သိန်း, သောင်း. */
object Myanmar {
    private const val ZERO = '၀'

    /** [s] with 0–9 shown as ၀–၉ (everything else unchanged). */
    fun digits(s: String) = buildString(s.length) { s.forEach { append(if (it in '0'..'9') ZERO + (it - '0') else it) } }

    private val KUDAY = BigInteger.TEN.pow(7)
    private val THEIN = BigInteger.TEN.pow(5)
    private val THAUNG = BigInteger.TEN.pow(4)

    /**
     * The whole part of [v] in Myanmar units, for 10,000 and above: 1,234,567 → "၁၂ သိန်း ၃၄,၅၆၇",
     * 123,456,789 → "၁၂ ကုဋေ ၃၄ သိန်း ၅၆,၇၈၉", 25,000 → "၂ သောင်း ၅,၀၀၀". Null below 10,000 or with an exponent.
     */
    fun words(v: BigDecimal): String? {
        val n = v.abs().setScale(0, RoundingMode.DOWN).toBigInteger()
        if (n < THAUNG || n.bitLength() > 160) return null
        val parts = mutableListOf<String>()
        var rest = n
        if (rest >= KUDAY) { parts += "${group(rest / KUDAY)} ကုဋေ"; rest %= KUDAY }
        if (rest >= THEIN) { parts += "${rest / THEIN} သိန်း"; rest %= THEIN }
        if (parts.isEmpty() && rest >= THAUNG) { parts += "${rest / THAUNG} သောင်း"; rest %= THAUNG }
        if (rest.signum() > 0) parts += group(rest)
        return digits((if (v.signum() < 0) "−" else "") + parts.joinToString(" "))
    }

    private fun group(n: BigInteger) = Expr.show(n.toString())
}
