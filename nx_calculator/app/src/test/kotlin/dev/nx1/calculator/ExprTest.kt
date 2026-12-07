package dev.nx1.calculator

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Test

/** The calculator's arithmetic, units and Myanmar formatting (run: ./gradlew testReleaseUnitTest). */
class ExprTest {
    private fun calc(s: String, degrees: Boolean = true): String = when (val r = Expr.eval(s, degrees)) {
        is Expr.Value -> Expr.pretty(r.v)
        is Expr.Error -> r.name
    }

    @Test fun basics() {
        assertEquals("58", calc("7*8+2"))
        assertEquals("0.3", calc("0.1+0.2"))
        assertEquals("220", calc("200+10%"))
        assertEquals("180", calc("200-10%"))
        assertEquals("0.5", calc("50%"))
        assertEquals("6", calc("2(3)"))
        assertEquals("20", calc("(2+3)*4"))
        assertEquals("5", calc("(2+3"))
        assertEquals("DIVIDE_BY_ZERO", calc("1/0"))
        assertEquals("FORMAT", calc("("))
        assertEquals("1", calc(Expr.full((Expr.eval("1/3") as Expr.Value).v) + "*3"))
    }

    @Test fun scientific() {
        assertEquals("0.5", calc("sin(30)"))
        assertEquals("0", calc("sin(180)"))
        assertEquals("0", calc("cos(90)"))
        assertEquals("1", calc("tan(45)"))
        assertEquals("DOMAIN", calc("tan(90)"))
        assertEquals("0", calc("sin(π)", degrees = false).let { if (it.startsWith("1.2")) "noise" else it })
        assertEquals("1", calc("ln(e)"))
        assertEquals("2", calc("log(100)"))
        assertEquals("3", calc("√(9)"))
        assertEquals("DOMAIN", calc("√(-1)"))
        assertEquals("1,024", calc("2^10"))
        assertEquals("512", calc("2^3^2"))
        assertEquals("−4", calc("-2^2"))
        assertEquals("0.25", calc("2^-2"))
        assertEquals("120", calc("5!"))
        assertEquals("6.28318530718", calc("2π"))
        assertEquals("DOMAIN", calc("2.5!"))
        assertEquals("TOO_LARGE", calc("10^200"))
        assertEquals("9", calc("3^2"))
    }

    @Test fun units() {
        val w = Units.CATEGORIES.first { it.id == "weight" }.units
        fun u(id: String) = w.first { it.id == id }
        assertEquals("1.632932532", Expr.pretty(Units.convert(BigDecimal.ONE, u("viss"), u("kg"))))
        assertEquals("100", Expr.pretty(Units.convert(BigDecimal.ONE, u("viss"), u("tical"))))
        assertEquals("16", Expr.pretty(Units.convert(BigDecimal.ONE, u("tical"), u("pe"))))
        val t = Units.CATEGORIES.first { it.id == "temp" }.units
        assertEquals("212", Expr.pretty(Units.convert(BigDecimal(100), t[0], t[1])))
        assertEquals("−40", Expr.pretty(Units.convert(BigDecimal(-40), t[1], t[0])))
        assertEquals("273.15", Expr.pretty(Units.convert(BigDecimal.ZERO, t[0], t[2])))
    }

    @Test fun myanmar() {
        assertEquals("၁၂,၃၄၅", Myanmar.digits("12,345"))
        assertEquals("၁၂ သိန်း ၃၄,၅၆၇", Myanmar.words(BigDecimal(1234567)))
        assertEquals("၁၂ ကုဋေ ၃၄ သိန်း ၅၆,၇၈၉", Myanmar.words(BigDecimal(123456789)))
        assertEquals("၂ သောင်း ၅,၀၀၀", Myanmar.words(BigDecimal(25000)))
        assertEquals("၅ သိန်း", Myanmar.words(BigDecimal(500000)))
        assertEquals(null, Myanmar.words(BigDecimal(9999)))
    }
}
