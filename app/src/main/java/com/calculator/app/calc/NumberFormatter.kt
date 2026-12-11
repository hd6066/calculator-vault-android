package com.calculator.app.calc

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.DecimalFormatSymbols
import java.util.Locale

object NumberFormatter {
    /** Raw (non-localized) result text, rounded to [precision] significant digits. Uses U+2212 for minus. */
    fun format(value: Double, precision: Int = 12): String {
        if (value == 0.0) return "0"
        val bd = BigDecimal(value).round(MathContext(precision, RoundingMode.HALF_EVEN)).stripTrailingZeros()
        val exp = bd.precision() - bd.scale() - 1
        val text = if (exp >= 15 || exp < -6) {
            val digits = bd.unscaledValue().abs().toString()
            val mant = if (digits.length > 1) digits[0] + "." + digits.substring(1) else digits
            (if (bd.signum() < 0) "-" else "") + mant + "E" + exp
        } else {
            bd.toPlainString()
        }
        return text.replace('-', '−')
    }

    private val NUMBER = Regex("""\d+(?:\.\d*)?|\.\d+""")

    /** Display-only: applies locale grouping and decimal separators. Never feed this back to the parser. */
    fun prettify(expr: String, locale: Locale = Locale.getDefault()): String {
        val sym = DecimalFormatSymbols.getInstance(locale)
        return NUMBER.replace(expr) { m ->
            val v = m.value
            val dot = v.indexOf('.')
            val intPart = if (dot >= 0) v.substring(0, dot) else v
            val frac = if (dot >= 0) v.substring(dot + 1) else null
            group(intPart, sym.groupingSeparator) + (if (frac != null) sym.decimalSeparator.toString() + frac else "")
        }
    }

    private fun group(int: String, sep: Char): String {
        if (int.length <= 3) return int
        val sb = StringBuilder()
        val first = int.length % 3
        if (first > 0) sb.append(int, 0, first)
        var i = first
        while (i < int.length) {
            if (sb.isNotEmpty()) sb.append(sep)
            sb.append(int, i, i + 3)
            i += 3
        }
        return sb.toString()
    }
}
