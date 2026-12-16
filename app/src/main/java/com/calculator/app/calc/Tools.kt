package com.calculator.app.calc

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/** Money and number formatting for the Tools screen. */
object Money {
    fun round2(v: BigDecimal): BigDecimal = v.setScale(2, RoundingMode.HALF_UP)

    /** Indian digit grouping with two decimals: 12,34,567.89 */
    fun format(v: BigDecimal): String {
        val s = round2(v)
        val plain = s.abs().toPlainString()
        val intPart = plain.substringBefore('.')
        val frac = plain.substringAfter('.', "00")
        val grouped = if (intPart.length <= 3) intPart else {
            intPart.dropLast(3).reversed().chunked(2).joinToString(",").reversed() + "," + intPart.takeLast(3)
        }
        return (if (s.signum() < 0) "−" else "") + "$grouped.$frac"
    }

    /** A plain number without trailing zeros, at most [decimals] decimals. */
    fun plain(v: BigDecimal, decimals: Int = 4): String {
        val r = v.setScale(decimals, RoundingMode.HALF_UP).stripTrailingZeros()
        return (if (r.signum() == 0) BigDecimal.ZERO else r).toPlainString().replace('-', '−')
    }
}

private val HUNDRED = BigDecimal(100)

data class GstResult(val net: BigDecimal, val gst: BigDecimal, val total: BigDecimal, val half: BigDecimal)

object Gst {
    /** [amountIsNet] true: the amount is before tax (GST is added). false: the amount already includes GST (it is taken out). */
    fun calculate(amount: BigDecimal, ratePercent: BigDecimal, amountIsNet: Boolean): GstResult {
        val net: BigDecimal
        val total: BigDecimal
        val gst: BigDecimal
        if (amountIsNet) {
            net = Money.round2(amount)
            gst = Money.round2((amount * ratePercent).divide(HUNDRED, 10, RoundingMode.HALF_UP))
            total = net + gst
        } else {
            total = Money.round2(amount)
            net = Money.round2((amount * HUNDRED).divide(HUNDRED + ratePercent, 10, RoundingMode.HALF_UP))
            gst = total - net
        }
        return GstResult(net, gst, total, Money.round2(gst.divide(BigDecimal(2), 10, RoundingMode.HALF_UP)))
    }
}

data class DiscountResult(val finalPrice: BigDecimal, val saved: BigDecimal, val effectivePercent: BigDecimal)

object Discount {
    /** One or two discounts in a row (the second is taken off the already reduced price). */
    fun calculate(price: BigDecimal, percent1: BigDecimal, percent2: BigDecimal = BigDecimal.ZERO): DiscountResult {
        val f1 = (HUNDRED - percent1).divide(HUNDRED, 10, RoundingMode.HALF_UP)
        val f2 = (HUNDRED - percent2).divide(HUNDRED, 10, RoundingMode.HALF_UP)
        val final = price * f1 * f2
        val saved = price - final
        val effective = if (price.signum() == 0) BigDecimal.ZERO else saved.divide(price, 10, RoundingMode.HALF_UP) * HUNDRED
        return DiscountResult(Money.round2(final), Money.round2(saved), Money.round2(effective))
    }
}

object Percent {
    fun of(percent: BigDecimal, value: BigDecimal): BigDecimal = (value * percent).divide(HUNDRED, 10, RoundingMode.HALF_UP)

    /** What percent [part] is of [whole]; null if [whole] is zero. */
    fun whatPercent(part: BigDecimal, whole: BigDecimal): BigDecimal? =
        if (whole.signum() == 0) null else (part * HUNDRED).divide(whole, 10, RoundingMode.HALF_UP)

    /** Percent change from [from] to [to]; null if [from] is zero. */
    fun change(from: BigDecimal, to: BigDecimal): BigDecimal? =
        if (from.signum() == 0) null else ((to - from) * HUNDRED).divide(from.abs(), 10, RoundingMode.HALF_UP)
}

data class EmiResult(val emi: BigDecimal, val totalInterest: BigDecimal, val totalPayment: BigDecimal)

object Emi {
    const val MAX_MONTHS = 1200

    /** Standard reducing-balance loan EMI. The EMI is rounded to paise, totals follow from it. Null for impossible input. */
    fun calculate(principal: BigDecimal, annualPercent: BigDecimal, months: Int): EmiResult? {
        if (principal.signum() <= 0 || annualPercent.signum() < 0 || months !in 1..MAX_MONTHS) return null
        val emi = if (annualPercent.signum() == 0) {
            principal.divide(BigDecimal(months), 10, RoundingMode.HALF_UP)
        } else {
            val mc = MathContext(40)
            val r = annualPercent.divide(BigDecimal(1200), mc)
            val growth = (BigDecimal.ONE + r).pow(months, mc)
            (principal * r * growth).divide(growth - BigDecimal.ONE, mc)
        }
        val e = Money.round2(emi)
        val total = e * BigDecimal(months)
        return EmiResult(e, total - principal, total)
    }
}

class UnitDef(val symbol: String, val name: String, val toBase: BigDecimal)

class UnitCategory(val title: String, val units: List<UnitDef>, val isTemperature: Boolean = false)

object Units {
    private fun u(symbol: String, name: String, f: String) = UnitDef(symbol, name, BigDecimal(f))
    private val MC = MathContext(30)

    val categories: List<UnitCategory> = listOf(
        UnitCategory("Length", listOf(
            u("mm", "Millimetre", "0.001"), u("cm", "Centimetre", "0.01"), u("m", "Metre", "1"), u("km", "Kilometre", "1000"),
            u("in", "Inch", "0.0254"), u("ft", "Foot", "0.3048"), u("yd", "Yard", "0.9144"), u("mi", "Mile", "1609.344"),
        )),
        UnitCategory("Weight", listOf(
            u("mg", "Milligram", "0.000001"), u("g", "Gram", "0.001"), u("kg", "Kilogram", "1"), u("qtl", "Quintal", "100"),
            u("t", "Tonne", "1000"), u("oz", "Ounce", "0.028349523125"), u("lb", "Pound", "0.45359237"), u("tola", "Tola", "0.0116638038"),
        )),
        UnitCategory("Area", listOf(
            u("cm²", "Square centimetre", "0.0001"), u("m²", "Square metre", "1"), u("km²", "Square kilometre", "1000000"),
            u("ha", "Hectare", "10000"), u("acre", "Acre", "4046.8564224"), u("sq ft", "Square foot", "0.09290304"),
            u("sq yd", "Square yard (gaj)", "0.83612736"), u("in²", "Square inch", "0.00064516"),
        )),
        UnitCategory("Volume", listOf(
            u("ml", "Millilitre", "0.001"), u("L", "Litre", "1"), u("m³", "Cubic metre", "1000"),
            u("tsp", "Teaspoon (US)", "0.00492892159375"), u("tbsp", "Tablespoon (US)", "0.01478676478125"),
            u("fl oz", "Fluid ounce (US)", "0.0295735295625"), u("cup", "Cup (US)", "0.2365882365"), u("gal", "Gallon (US)", "3.785411784"),
        )),
        UnitCategory("Speed", listOf(
            u("m/s", "Metre per second", "1"),
            UnitDef("km/h", "Kilometre per hour", BigDecimal.ONE.divide(BigDecimal("3.6"), MC)),
            u("mph", "Mile per hour", "0.44704"),
            UnitDef("kn", "Knot", BigDecimal(1852).divide(BigDecimal(3600), MC)),
        )),
        UnitCategory("Temperature", listOf(
            UnitDef("°C", "Celsius", BigDecimal.ONE), UnitDef("°F", "Fahrenheit", BigDecimal.ONE), UnitDef("K", "Kelvin", BigDecimal.ONE),
        ), isTemperature = true),
    )

    fun convert(value: BigDecimal, from: UnitDef, to: UnitDef, category: UnitCategory): BigDecimal {
        if (category.isTemperature) return fromCelsius(to.symbol, toCelsius(from.symbol, value))
        return (value * from.toBase).divide(to.toBase, MathContext(20))
    }

    private fun toCelsius(symbol: String, v: BigDecimal): BigDecimal = when (symbol) {
        "°F" -> ((v - BigDecimal(32)) * BigDecimal(5)).divide(BigDecimal(9), MathContext(20))
        "K" -> v - BigDecimal("273.15")
        else -> v
    }

    private fun fromCelsius(symbol: String, c: BigDecimal): BigDecimal = when (symbol) {
        "°F" -> (c * BigDecimal(9)).divide(BigDecimal(5), MathContext(20)) + BigDecimal(32)
        "K" -> c + BigDecimal("273.15")
        else -> c
    }
}
