package com.calculator.app.calc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ExactFormsTest {
    private fun exact(s: String) = ExactEngine.evaluate(s)?.toString()
    private fun forms(s: String) = ResultFormsBuilder.build(Evaluator.evaluate(s, AngleUnit.DEG), 12)

    @Test fun exactArithmetic() {
        assertEquals("3/10", exact("0.1+0.2"))
        assertEquals("1/2", exact("1÷3+1÷6"))
        assertEquals("11/12", exact("2÷3+1÷4"))
        assertEquals("7/2", exact("7÷2"))
        assertEquals("4", exact("√(16)"))
        assertEquals("1/2", exact("√(1÷4)"))
        assertEquals("120", exact("5!"))
        assertEquals("1/4", exact("2^−2"))
        assertEquals("1/8", exact("(1÷2)^3"))
        assertEquals("2", exact("4^(1÷2)"))
        assertEquals("220", exact("200+10%"))
        assertEquals("1/2", exact("50%"))
        assertEquals("1001", exact("1E3+1"))
        assertEquals("3/2000", exact("1.5E-3"))
        assertEquals("14", exact("2+3×4"))
        assertEquals("14", exact("2(3+4)"))
    }

    @Test fun notExactWhenIrrationalOrInvalid() {
        for (e in listOf("√(2)", "sin(30)", "π", "2π", "ln(2)", "e^(1)", "1÷0", "0^−1", "171!", "2.5!")) assertNull(e, exact(e))
    }

    @Test fun decimalEngineStillReportsErrors() {
        try { Evaluator.evaluate("1÷0", AngleUnit.DEG); fail() } catch (e: CalcException) {}
    }

    @Test fun evaluatorUsesExactValueForAccuracy() {
        val ev = Evaluator.evaluate("0.1+0.2", AngleUnit.DEG)
        assertEquals(0.3, ev.value, 0.0)
        assertEquals("0.3", NumberFormatter.format(ev.value))
    }

    @Test fun mixedNumber() {
        val f = forms("13÷4")
        assertEquals("3 1/4", f.fraction); assertEquals("3 1/4", f.mixed); assertEquals("13/4", f.improper)
        assertEquals("3.25", f.repeating)
        assertEquals("3.25 × 10⁰", f.scientific); assertEquals("3.25×10^0", f.scientificPlain); assertEquals("3.25E0", f.eNotation)
        assertFalse(f.approximate)
    }

    @Test fun negativeAndProperFractions() {
        val n = forms("−7÷3")
        assertEquals("−2 1/3", n.mixed); assertEquals("−7/3", n.improper); assertEquals("−2.(3)", n.repeating)
        assertEquals("−2.33333333333 × 10⁰", n.scientific)
        val t = forms("1÷3")
        assertEquals("1/3", t.fraction); assertNull(t.mixed); assertEquals("0.(3)", t.repeating)
        assertEquals("3.33333333333 × 10⁻¹", t.scientific)
        assertEquals("0.1(6)", Rational.of(java.math.BigInteger.ONE, java.math.BigInteger.valueOf(6))!!.repeatingDecimal())
        assertEquals("0.(142857)", Rational.of(java.math.BigInteger.ONE, java.math.BigInteger.valueOf(7))!!.repeatingDecimal())
    }

    @Test fun integersAndSmallNumbers() {
        val i = forms("123456789")
        assertNull(i.fraction); assertNull(i.repeating); assertEquals("1.23456789 × 10⁸", i.scientific)
        val s = forms("0.000012")
        assertEquals("3/250000", s.fraction); assertEquals("0.000012", s.repeating); assertEquals("1.2 × 10⁻⁵", s.scientific)
        assertEquals("−5 × 10⁰", forms("−5").scientific)
        assertEquals("0", forms("0").scientific)
    }

    @Test fun inexactResults() {
        val half = forms("sin(30)")
        assertEquals("1/2", half.fraction); assertFalse(half.approximate); assertNull(half.repeating)
        assertNull(forms("π").fraction)
        assertEquals("3.14159265359 × 10⁰", forms("π").scientific)
        assertNull(forms("√(2)").fraction)
        assertEquals("1.41421356237 × 10⁰", forms("√(2)").scientific)
    }

    @Test fun approximateFractions() {
        assertNull(ResultFormsBuilder.approxFraction(Math.PI))
        assertNull(ResultFormsBuilder.approxFraction(Math.E))
        assertNull(ResultFormsBuilder.approxFraction(Math.sqrt(2.0)))
        val third = ResultFormsBuilder.approxFraction(0.3333333333333333)
        assertEquals("1/3", third!!.first.toString()); assertFalse(third.second)
        val seventh = ResultFormsBuilder.approxFraction(0.14285714285)
        assertNotNull(seventh); assertEquals("1/7", seventh!!.first.toString()); assertTrue(seventh.second)
        assertEquals("−1/2", "−" + ResultFormsBuilder.approxFraction(-0.5)!!.first.abs().toString())
    }

    @Test fun superscripts() {
        assertEquals("⁻⁷", ResultFormsBuilder.superscript(-7))
        assertEquals("¹²", ResultFormsBuilder.superscript(12))
        assertEquals("⁰", ResultFormsBuilder.superscript(0))
    }

    @Test fun hugeNumbersDoNotBlowUp() {
        assertNull(exact("9^9^9"))
        assertNotNull(ExpressionEngine.evaluate("2^10", AngleUnit.DEG))
    }

    @Test fun ansAndMemoryInEngines() {
        val third = Env(Answer(1.0 / 3, Rational.of(java.math.BigInteger.ONE, java.math.BigInteger.valueOf(3))), null)
        assertEquals("1", ExactEngine.evaluate("Ans×3", third)?.toString())
        assertEquals("4/3", ExactEngine.evaluate("Ans+1", third)?.toString())
        assertEquals(42.0, ExpressionEngine.evaluate("Ans×2", AngleUnit.DEG, Env(Answer(21.0, null), null)), 0.0)
        assertNull(ExactEngine.evaluate("Ans", Env(Answer(2.0, null), null))) // inexact answer: no exact fraction
        assertEquals("0", ExactEngine.evaluate("M", null)?.toString())          // empty memory counts as 0
        assertEquals(1.0, ExpressionEngine.evaluate("Msin(30)", AngleUnit.DEG, Env(null, Answer(2.0, null))), 1e-12)
        assertEquals(2.0, ExpressionEngine.evaluate("2Ans", AngleUnit.DEG, Env(Answer(1.0, null), null)), 0.0)
    }

    @Test fun evaluatorKeepsExactnessThroughAns() {
        val third = Env(Answer(1.0 / 3, Rational.of(java.math.BigInteger.ONE, java.math.BigInteger.valueOf(3))), null)
        val ev = Evaluator.evaluate("Ans×3", AngleUnit.DEG, third)
        assertEquals(1.0, ev.value, 0.0)
        assertEquals("1", ev.exact.toString())
    }
}
