package dev.nx1.calculator

import java.math.BigDecimal
import java.math.MathContext

/**
 * Unit converter data. Each unit is a factor to its category's base unit (temperature has offsets). Names are
 * English and Myanmar; the Myanmar traditional units are the standard ones:
 *  - ပိဿာ (viss) = 100 ကျပ်သား = 1.632932532 kg; ကျပ်သား (tical) = 16.32932532 g; ပဲ = 1/16 ကျပ်သား.
 *  - တောင် (cubit) = 18 in = 0.4572 m; ဖာလုံ (furlong) = 201.168 m; ဧက (acre) = 4046.8564224 m².
 */
object Units {
    data class Unit(val id: String, val en: String, val my: String, val symbol: String, val factor: BigDecimal,
                    val offset: BigDecimal = BigDecimal.ZERO)

    data class Category(val id: String, val en: String, val my: String, val units: List<Unit>)

    private fun u(id: String, en: String, my: String, symbol: String, factor: String, offset: String = "0") =
        Unit(id, en, my, symbol, BigDecimal(factor), BigDecimal(offset))

    val CATEGORIES = listOf(
        Category("length", "Length", "အလျား", listOf(
            u("km", "Kilometre", "ကီလိုမီတာ", "km", "1000"),
            u("m", "Metre", "မီတာ", "m", "1"),
            u("cm", "Centimetre", "စင်တီမီတာ", "cm", "0.01"),
            u("mm", "Millimetre", "မီလီမီတာ", "mm", "0.001"),
            u("mi", "Mile", "မိုင်", "mi", "1609.344"),
            u("fur", "Furlong", "ဖာလုံ", "fur", "201.168"),
            u("yd", "Yard", "ကိုက်", "yd", "0.9144"),
            u("taung", "Cubit", "တောင်", "တောင်", "0.4572"),
            u("ft", "Foot", "ပေ", "ft", "0.3048"),
            u("in", "Inch", "လက်မ", "in", "0.0254"),
        )),
        Category("weight", "Weight", "အလေးချိန်", listOf(
            u("kg", "Kilogram", "ကီလိုဂရမ်", "kg", "1"),
            u("g", "Gram", "ဂရမ်", "g", "0.001"),
            u("mg", "Milligram", "မီလီဂရမ်", "mg", "0.000001"),
            u("t", "Tonne", "တန်", "t", "1000"),
            u("viss", "Viss", "ပိဿာ", "ပိဿာ", "1.632932532"),
            u("tical", "Tical", "ကျပ်သား", "ကျပ်သား", "0.01632932532"),
            u("pe", "Pe", "ပဲ", "ပဲ", "0.0010205828325"),
            u("lb", "Pound", "ပေါင်", "lb", "0.45359237"),
            u("oz", "Ounce", "အောင်စ", "oz", "0.028349523125"),
        )),
        Category("area", "Area", "ဧရိယာ", listOf(
            u("km2", "Square kilometre", "စတုရန်းကီလိုမီတာ", "km²", "1000000"),
            u("ha", "Hectare", "ဟက်တာ", "ha", "10000"),
            u("acre", "Acre", "ဧက", "ac", "4046.8564224"),
            u("m2", "Square metre", "စတုရန်းမီတာ", "m²", "1"),
            u("ft2", "Square foot", "စတုရန်းပေ", "ft²", "0.09290304"),
            u("in2", "Square inch", "စတုရန်းလက်မ", "in²", "0.00064516"),
        )),
        Category("volume", "Volume", "ထုထည်", listOf(
            u("m3", "Cubic metre", "ကုဗမီတာ", "m³", "1000"),
            u("l", "Litre", "လီတာ", "L", "1"),
            u("ml", "Millilitre", "မီလီလီတာ", "mL", "0.001"),
            u("gal", "Gallon (US)", "ဂါလံ (US)", "gal", "3.785411784"),
            u("galuk", "Gallon (UK)", "ဂါလံ (UK)", "gal", "4.54609"),
            u("floz", "Fluid ounce (US)", "အရည်အောင်စ", "fl oz", "0.0295735295625"),
        )),
        Category("temp", "Temperature", "အပူချိန်", listOf(
            // base: kelvin; value_K = value × factor + offset
            u("c", "Celsius", "စင်တီဂရိတ်", "°C", "1", "273.15"),
            u("f", "Fahrenheit", "ဖာရင်ဟိုက်", "°F", "0.5555555555555555555555555555555556", "255.3722222222222222222222222222222"),
            u("k", "Kelvin", "ကယ်လ်ဗင်", "K", "1"),
        )),
        Category("speed", "Speed", "အမြန်နှုန်း", listOf(
            u("kmh", "Kilometres per hour", "ကီလိုမီတာ/နာရီ", "km/h", "0.2777777777777777777777777777777778"),
            u("ms", "Metres per second", "မီတာ/စက္ကန့်", "m/s", "1"),
            u("mph", "Miles per hour", "မိုင်/နာရီ", "mph", "0.44704"),
            u("kn", "Knot", "နော့", "kn", "0.5144444444444444444444444444444444"),
        )),
        Category("data", "Data", "ဒေတာ", listOf(
            u("b", "Byte", "ဘိုက်", "B", "1"),
            u("kb", "Kilobyte", "ကီလိုဘိုက်", "KB", "1024"),
            u("mb", "Megabyte", "မီဂါဘိုက်", "MB", "1048576"),
            u("gb", "Gigabyte", "ဂီဂါဘိုက်", "GB", "1073741824"),
            u("tb", "Terabyte", "တီရာဘိုက်", "TB", "1099511627776"),
        )),
        Category("time", "Time", "အချိန်", listOf(
            u("s", "Second", "စက္ကန့်", "s", "1"),
            u("min", "Minute", "မိနစ်", "min", "60"),
            u("h", "Hour", "နာရီ", "h", "3600"),
            u("d", "Day", "ရက်", "d", "86400"),
            u("wk", "Week", "ပတ်", "wk", "604800"),
            u("yr", "Year (365 days)", "နှစ် (၃၆၅ ရက်)", "yr", "31536000"),
        )),
    )

    private val MC = MathContext(34)

    fun convert(v: BigDecimal, from: Unit, to: Unit): BigDecimal =
        v.multiply(from.factor, MC).add(from.offset, MC).subtract(to.offset, MC).divide(to.factor, MC)
}
