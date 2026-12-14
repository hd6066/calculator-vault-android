package com.calculator.app.calc

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max

/** The same result written in other ways. */
data class ResultForms(
    val fraction: String?,      // what the display chip shows: a mixed number when there is a whole part, otherwise p/q
    val improper: String?,      // 13/4
    val mixed: String?,         // 3 1/4 (only when the value is above 1)
    val repeating: String?,     // 0.(3)  (exact results only)
    val scientific: String,     // 3.25 × 10⁰
    val scientificPlain: String, // 3.25×10^0   (for copying)
    val eNotation: String,      // 3.25E0
    val approximate: Boolean,   // the fraction is a close approximation of the decimal, not exact
)

object ResultFormsBuilder {
    private const val SUPERSCRIPT = "⁰¹²³⁴⁵⁶⁷⁸⁹"

    fun build(ev: Evaluation, precision: Int): ResultForms {
        var approximate = false
        var r: Rational? = ev.exact
        if (r == null) {
            val a = approxFraction(ev.value)
            if (a != null) { r = a.first; approximate = a.second }
        }
        var fraction: String? = null
        var improper: String? = null
        var mixed: String? = null
        var repeating: String? = null
        if (r != null && !r.isInteger()) {
            val sign = if (r.signum() < 0) "−" else ""
            val n = r.num.abs()
            improper = "$sign$n/${r.den}"
            val whole = n / r.den
            if (whole.signum() != 0) mixed = "$sign$whole ${n % r.den}/${r.den}"
            fraction = mixed ?: improper
            if (ev.exact != null) repeating = r.repeatingDecimal()
        }
        val big = ev.exact?.toBigDecimal(precision + 5) ?: BigDecimal(ev.value)
        val (mant, exp) = scientificParts(big, precision)
        val neg = if (mant.startsWith("-")) "−" else ""
        val m = mant.removePrefix("-")
        return ResultForms(
            fraction = fraction, improper = improper, mixed = mixed, repeating = repeating,
            scientific = if (mant == "0") "0" else "$neg$m × 10${superscript(exp)}",
            scientificPlain = if (mant == "0") "0" else "$mant×10^$exp",
            eNotation = if (mant == "0") "0" else "${mant}E$exp",
            approximate = approximate,
        )
    }

    /** Mantissa text (with a leading "-" if negative) and the power of ten. */
    fun scientificParts(value: BigDecimal, precision: Int): Pair<String, Int> {
        if (value.signum() == 0) return "0" to 0
        val bd = value.round(MathContext(precision, RoundingMode.HALF_EVEN)).stripTrailingZeros()
        val exp = bd.precision() - bd.scale() - 1
        val digits = bd.unscaledValue().abs().toString()
        val mant = if (digits.length > 1) digits[0] + "." + digits.substring(1) else digits
        return ((if (bd.signum() < 0) "-" else "") + mant) to exp
    }

    fun superscript(n: Int): String =
        n.toString().map { if (it == '-') '⁻' else SUPERSCRIPT[it - '0'] }.joinToString("")

    /**
     * A small fraction that equals [x] to about 9 digits (continued fractions, denominator up to 10000), or null.
     * The Boolean says whether it is only an approximation. Irrational values such as pi give null.
     */
    fun approxFraction(x: Double, maxDen: Long = 10_000, relTol: Double = 1e-9): Pair<Rational, Boolean>? {
        if (x.isNaN() || x.isInfinite() || abs(x) > 1e12) return null
        val a = abs(x)
        if (a == 0.0) return null
        var h0 = 0L; var h1 = 1L
        var k0 = 1L; var k1 = 0L
        var r = a
        for (iter in 0 until 40) {
            val ai = floor(r).toLong()
            if (ai > 1_000_000_000L) return null
            val h2 = ai * h1 + h0
            val k2 = ai * k1 + k0
            if (k2 > maxDen) return null
            h0 = h1; h1 = h2; k0 = k1; k1 = k2
            val approx = h1.toDouble() / k1.toDouble()
            if (abs(a - approx) <= relTol * a) {
                val num = if (x < 0) -h1 else h1
                val rat = Rational.of(java.math.BigInteger.valueOf(num), java.math.BigInteger.valueOf(k1)) ?: return null
                return rat to (abs(a - approx) > 1e-12 * max(a, 1e-300))
            }
            val frac = r - ai
            if (frac < 1e-15) return null
            r = 1.0 / frac
        }
        return null
    }
}
