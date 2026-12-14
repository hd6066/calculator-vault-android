package com.calculator.app.calc

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode

/** Exact fraction with big integers. Always normalized: denominator > 0 and gcd = 1. Operations return null if the numbers get absurdly large. */
class Rational private constructor(val num: BigInteger, val den: BigInteger) {

    fun isInteger() = den == BigInteger.ONE
    fun signum() = num.signum()

    fun add(o: Rational): Rational? = of(num * o.den + o.num * den, den * o.den)
    fun sub(o: Rational): Rational? = of(num * o.den - o.num * den, den * o.den)
    fun mul(o: Rational): Rational? = of(num * o.num, den * o.den)
    fun div(o: Rational): Rational? = if (o.num.signum() == 0) null else of(num * o.den, den * o.num)
    fun neg(): Rational = Rational(num.negate(), den)
    fun abs(): Rational = if (num.signum() < 0) neg() else this

    /** Integer power. 0^0 = 1 like the decimal engine; negative power of zero is not allowed (null). */
    fun powInt(e: Int): Rational? {
        if (e == 0) return ONE
        val ae = if (e < 0) -e else e
        if ((num.abs().bitLength().toLong() + den.bitLength().toLong()) * ae > 2L * MAX_BITS) return null
        val n = num.pow(ae)
        val d = den.pow(ae)
        return if (e > 0) of(n, d) else if (n.signum() == 0) null else of(d, n)
    }

    /** Exact square root if numerator and denominator are perfect squares, else null. */
    fun sqrtExact(): Rational? {
        if (num.signum() < 0) return null
        val n = perfectRoot(num) ?: return null
        val d = perfectRoot(den) ?: return null
        return of(n, d)
    }

    fun toBigDecimal(precision: Int): BigDecimal =
        BigDecimal(num).divide(BigDecimal(den), MathContext(precision, RoundingMode.HALF_EVEN))

    fun toDouble(): Double = toBigDecimal(30).toDouble()

    /** Decimal expansion with the repeating part in brackets, e.g. 1/3 -> 0.(3), 1/6 -> 0.1(6). Null if the period is too long. */
    fun repeatingDecimal(maxDigits: Int = 60): String? {
        val whole = num.abs() / den
        var rem = num.abs() % den
        val digits = StringBuilder()
        val seen = HashMap<BigInteger, Int>()
        var repeatStart = -1
        while (rem.signum() != 0 && digits.length < maxDigits) {
            val at = seen[rem]
            if (at != null) { repeatStart = at; break }
            seen[rem] = digits.length
            rem *= TEN
            digits.append((rem / den).toString())
            rem %= den
        }
        if (rem.signum() != 0 && repeatStart < 0) return null
        val head = (if (num.signum() < 0) "−" else "") + whole.toString()
        return when {
            digits.isEmpty() -> head
            repeatStart < 0 -> "$head.$digits"
            else -> head + "." + digits.substring(0, repeatStart) + "(" + digits.substring(repeatStart) + ")"
        }
    }

    override fun toString() = if (isInteger()) num.toString() else "$num/$den"
    override fun equals(other: Any?) = other is Rational && num == other.num && den == other.den
    override fun hashCode() = num.hashCode() * 31 + den.hashCode()

    companion object {
        const val MAX_BITS = 4000
        private val TEN = BigInteger.TEN
        val ZERO = Rational(BigInteger.ZERO, BigInteger.ONE)
        val ONE = Rational(BigInteger.ONE, BigInteger.ONE)

        fun of(n: BigInteger, d: BigInteger = BigInteger.ONE): Rational? {
            if (d.signum() == 0) return null
            var nn = n
            var dd = d
            if (dd.signum() < 0) { nn = nn.negate(); dd = dd.negate() }
            val g = nn.gcd(dd)
            if (g.signum() != 0 && g != BigInteger.ONE) { nn /= g; dd /= g }
            if (nn.bitLength() > MAX_BITS || dd.bitLength() > MAX_BITS) return null
            return Rational(nn, dd)
        }

        fun ofLong(v: Long): Rational = Rational(BigInteger.valueOf(v), BigInteger.ONE)

        /** Exact value of decimal text such as "12", "0.25", "5.", "1.5E-7". Null if it is malformed or the exponent is huge. */
        fun parse(text: String): Rational? {
            val bd = try { BigDecimal(text) } catch (e: NumberFormatException) { return null }
            val scale = bd.scale()
            if (scale > 1000 || scale < -1000) return null
            val unscaled = bd.unscaledValue()
            return if (scale > 0) of(unscaled, TEN.pow(scale)) else of(unscaled * TEN.pow(-scale), BigInteger.ONE)
        }

        fun factorial(n: Int): Rational? {
            if (n < 0 || n > 170) return null
            var r = BigInteger.ONE
            for (i in 2..n) r *= BigInteger.valueOf(i.toLong())
            return of(r, BigInteger.ONE)
        }

        private fun perfectRoot(v: BigInteger): BigInteger? {
            if (v.signum() == 0) return BigInteger.ZERO
            var x = BigInteger.ONE.shiftLeft((v.bitLength() + 1) / 2) // at least sqrt(v)
            while (true) {
                val y = (x + v / x).shiftRight(1)
                if (y >= x) break
                x = y
            }
            return if (x * x == v) x else null
        }
    }
}
