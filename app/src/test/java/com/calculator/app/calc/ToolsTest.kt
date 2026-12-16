package com.calculator.app.calc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

class ToolsTest {
    private fun d(s: String) = BigDecimal(s)
    private fun cat(name: String) = Units.categories.first { it.title == name }
    private fun unit(c: UnitCategory, sym: String) = c.units.first { it.symbol == sym }
    private fun conv(category: String, v: String, from: String, to: String): String {
        val c = cat(category)
        return NumberFormatter.format(Units.convert(d(v), unit(c, from), unit(c, to), c).toDouble(), 10)
    }

    @Test fun indianMoneyFormat() {
        assertEquals("12,34,567.89", Money.format(d("1234567.891")))
        assertEquals("999.50", Money.format(d("999.5")))
        assertEquals("1,000.00", Money.format(d("1000")))
        assertEquals("1,00,000.00", Money.format(d("100000")))
        assertEquals("−1,500.50", Money.format(d("-1500.5")))
        assertEquals("1,23,45,678.90", Money.format(d("12345678.9")))
        assertEquals("0.00", Money.format(d("0")))
    }

    @Test fun plainNumbers() {
        assertEquals("25", Money.plain(d("25.0000")))
        assertEquals("−20", Money.plain(d("-20")))
        assertEquals("33.3333", Money.plain(d("33.33333333")))
        assertEquals("0", Money.plain(d("0.00001")))
    }

    @Test fun gstAddAndRemove() {
        val a = Gst.calculate(d("1000"), d("18"), true)
        assertEquals("1000.00", a.net.toPlainString()); assertEquals("180.00", a.gst.toPlainString())
        assertEquals("1180.00", a.total.toPlainString()); assertEquals("90.00", a.half.toPlainString())
        val b = Gst.calculate(d("1180"), d("18"), false)
        assertEquals("1000.00", b.net.toPlainString()); assertEquals("180.00", b.gst.toPlainString()); assertEquals("1180.00", b.total.toPlainString())
        val c = Gst.calculate(d("999"), d("12"), true)
        assertEquals("119.88", c.gst.toPlainString()); assertEquals("1118.88", c.total.toPlainString()); assertEquals("59.94", c.half.toPlainString())
        val e = Gst.calculate(d("500"), d("5"), false)
        assertEquals("476.19", e.net.toPlainString()); assertEquals("23.81", e.gst.toPlainString()); assertEquals("11.91", e.half.toPlainString())
    }

    @Test fun discounts() {
        val a = Discount.calculate(d("2000"), d("20"), d("10"))
        assertEquals("1440.00", a.finalPrice.toPlainString()); assertEquals("560.00", a.saved.toPlainString()); assertEquals("28.00", a.effectivePercent.toPlainString())
        val b = Discount.calculate(d("999"), d("15"))
        assertEquals("849.15", b.finalPrice.toPlainString()); assertEquals("149.85", b.saved.toPlainString()); assertEquals("15.00", b.effectivePercent.toPlainString())
    }

    @Test fun percentTools() {
        assertEquals("36", Money.plain(Percent.of(d("15"), d("240"))))
        assertEquals("15", Money.plain(Percent.whatPercent(d("36"), d("240"))!!))
        assertEquals("25", Money.plain(Percent.change(d("80"), d("100"))!!))
        assertEquals("−20", Money.plain(Percent.change(d("100"), d("80"))!!))
        assertNull(Percent.change(d("0"), d("5")))
        assertNull(Percent.whatPercent(d("5"), d("0")))
    }

    @Test fun emi() {
        val a = Emi.calculate(d("100000"), d("10"), 12)!!
        assertEquals("8791.59", a.emi.toPlainString()); assertEquals("5499.08", a.totalInterest.toPlainString()); assertEquals("105499.08", a.totalPayment.toPlainString())
        val b = Emi.calculate(d("500000"), d("8.5"), 60)!!
        assertEquals("10258.27", b.emi.toPlainString()); assertEquals("115496.20", b.totalInterest.toPlainString())
        val c = Emi.calculate(d("120000"), d("0"), 12)!!
        assertEquals("10000.00", c.emi.toPlainString()); assertEquals("0.00", c.totalInterest.toPlainString())
        val e = Emi.calculate(d("2500000"), d("7.2"), 240)!!
        assertEquals("19683.73", e.emi.toPlainString()); assertEquals("4724095.20", e.totalPayment.toPlainString())
        assertNull(Emi.calculate(d("0"), d("10"), 12)); assertNull(Emi.calculate(d("1000"), d("10"), 0)); assertNull(Emi.calculate(d("1000"), d("-1"), 12))
        assertNull(Emi.calculate(d("1000"), d("10"), Emi.MAX_MONTHS + 1))
    }

    @Test fun unitConversions() {
        assertEquals("1609.344", conv("Length", "1", "mi", "m"))
        assertEquals("2.204622622", conv("Weight", "1", "kg", "lb"))
        assertEquals("11.6638038", conv("Weight", "1", "tola", "g"))
        assertEquals("43560", conv("Area", "1", "acre", "sq ft"))
        assertEquals("0.2777777778", conv("Speed", "1", "km/h", "m/s"))
        assertEquals("3.785411784", conv("Volume", "1", "gal", "L"))
    }

    @Test fun temperatures() {
        assertEquals("212", conv("Temperature", "100", "°C", "°F"))
        assertEquals("273.15", conv("Temperature", "0", "°C", "K"))
        assertEquals("100", conv("Temperature", "212", "°F", "°C"))
        assertEquals("38.05555556", conv("Temperature", "100.5", "°F", "°C"))
        assertEquals("-40", conv("Temperature", "-40", "°C", "°F").replace('−', '-'))
    }
}
