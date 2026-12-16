package com.calculator.app.calc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Locale

class ExpressionEngineTest {
    private fun fmt(s: String, a: AngleUnit = AngleUnit.DEG) = NumberFormatter.format(ExpressionEngine.evaluate(s, a))
    private fun err(s: String, a: AngleUnit = AngleUnit.DEG): String {
        try { ExpressionEngine.evaluate(s, a) } catch (e: CalcException) { return e.message ?: "" }
        fail("expected error for $s"); return ""
    }

    @Test fun precedenceAndParentheses() {
        assertEquals("14", fmt("2+3×4"))
        assertEquals("20", fmt("(2+3)×4"))
        assertEquals("−4", fmt("−2^2"))
        assertEquals("512", fmt("2^3^2"))
        assertEquals("2.5", fmt("10÷4"))
        assertEquals("0.3", fmt("0.1+0.2"))
        assertEquals("0.5", fmt("2^−1"))
    }

    @Test fun implicitMultiplicationAndAutoClose() {
        assertEquals("14", fmt("2(3+4)"))
        assertEquals("6.28318530718", fmt("2π"))
        assertEquals("5", fmt("(2+3"))
        assertEquals("5", fmt("5+"))
        assertEquals("1001", fmt("1E3+1"))
    }

    @Test fun percent() {
        assertEquals("220", fmt("200+10%"))
        assertEquals("0.5", fmt("50%"))
        assertEquals("5", fmt("50×10%"))
    }

    @Test fun trigDegreesAndRadians() {
        assertEquals("0.5", fmt("sin(30)"))
        assertEquals("0", fmt("cos(90)"))
        assertEquals("1", fmt("tan(45)"))
        assertEquals("1", fmt("sin(π÷2)", AngleUnit.RAD))
        assertEquals("90", fmt("asin(1)"))
        assertEquals("Undefined", err("tan(90)"))
    }

    @Test fun logsRootsFactorial() {
        assertEquals("1", fmt("ln(e)"))
        assertEquals("3", fmt("log(1000)"))
        assertEquals("4", fmt("√(16)"))
        assertEquals("3", fmt("√9"))
        assertEquals("120", fmt("5!"))
        assertEquals("1", fmt("0!"))
        assertEquals("5", fmt("abs(−5)"))
    }

    @Test fun errors() {
        assertEquals("Can't divide by zero", err("1÷0"))
        assertEquals("Invalid input", err("√(−1)"))
        assertEquals("Invalid input", err("ln(0)"))
        assertEquals("Invalid input", err("2.5!"))
        assertEquals("Overflow", err("171!"))
        assertEquals("Invalid input", err("asin(2)"))
    }

    @Test fun formatting() {
        assertEquals("1E15", NumberFormatter.format(1e15))
        assertEquals("100000000000000", NumberFormatter.format(1e14))
        assertEquals("1E−7", NumberFormatter.format(1e-7))
        assertEquals("0.000001", NumberFormatter.format(1e-6))
        assertEquals("1.23456789012E17", NumberFormatter.format(123456789012345678.0))
        assertEquals("1,234,567.891+12", NumberFormatter.prettify("1234567.891+12", Locale.US))
    }
}

class CalcReducerTest {
    private var ans: Answer? = null
    private var mem: Answer? = null
    private val r = CalcReducer({ AngleUnit.DEG }, { 12 }, { Env(ans, mem) })

    private fun press(vararg keys: String): CalcState {
        var s = CalcState()
        for (k in keys) s = when {
            k.length == 1 && k[0].isDigit() -> r.digit(s, k[0])
            k == "." -> r.decimal(s)
            k in listOf("+", "−", "×", "÷", "^") -> r.operator(s, k[0])
            k == "()" -> r.paren(s)
            k == "⌫" -> r.backspace(s)
            k == "±" -> r.toggleSign(s)
            k == "%" || k == "!" -> r.postfix(s, k[0])
            k == "=" -> r.equals(s).let { res -> res.answer?.let { a -> ans = a }; res.state }
            k == "Ans" || k == "M" -> r.constant(s, k)
            k == "EXP" -> r.exp(s)
            k == "10ˣ" -> r.tenPower(s)
            k == "eˣ" -> r.ePower(s)
            k == "x³" -> r.cube(s)
            k.endsWith("(") -> r.function(s, k)
            else -> error("unknown key $k")
        }
        return s
    }

    @Test fun basicFlow() {
        val s = press("2", "+", "3", "=")
        assertEquals("5", s.expression); assertTrue(s.justEvaluated)
        assertEquals("10", press("2", "+", "3", "=", "×", "2", "=").expression)
        assertEquals("4", press("2", "+", "3", "=", "4").expression)
    }

    @Test fun operatorReplacementAndNegatives() {
        assertEquals("5×", press("5", "+", "×").expression)
        assertEquals("−", press("−").expression)
        assertEquals("", press("+").expression)
        assertEquals("−14", press("7", "×", "−", "2").preview)
    }

    @Test fun decimalsAndLeadingZero() {
        assertEquals("0.", press(".").expression)
        assertEquals("1.2", press("1", ".", "2", ".").expression)
        assertEquals("5", press("0", "0", "5").expression)
    }

    @Test fun previewAndErrors() {
        assertEquals("0.5", press("sin(", "3", "0").preview)
        assertEquals("220", press("2", "0", "0", "+", "1", "0", "%").preview)
        assertEquals("Can't divide by zero", press("1", "÷", "0", "=").error)
    }

    @Test fun parenSignBackspace() {
        assertEquals("(2)", press("()", "2", "()").expression)
        assertEquals("10", press("()", "2", "+", "3", "()", "×", "2", "=").expression)
        assertEquals("(−5)", press("5", "±").expression)
        assertEquals("5", press("5", "±", "±").expression)
        assertEquals("", press("sin(", "⌫").expression)
    }

    @Test fun historyRecordOnlyWhenMeaningful() {
        assertNull(r.equals(CalcState("5")).record)
        assertFalse(r.equals(CalcState("2+3")).record == null)
    }

    @Test fun powerKeys() {
        assertEquals("5E", press("5", "EXP").expression)
        val s = press("5", "EXP", "3")
        assertEquals("5E3", s.expression); assertEquals("5000", s.preview)
        assertEquals("5E3", press("5", "EXP", "3", "EXP").expression) // only once per number
        assertEquals("", press("EXP").expression)
        assertEquals("300", press("3", "10ˣ", "2").preview)
        assertEquals("1000", press("10ˣ", "3").preview)
        assertEquals("8", press("2", "x³").preview)
        assertEquals("2.71828182846", press("eˣ", "1").preview)
    }

    @Test fun formsAreAttachedToTheState() {
        assertEquals("1/3", press("1", "÷", "3").forms?.fraction)
        assertEquals("0.(3)", press("1", "÷", "3", "=").forms?.repeating)
        assertEquals("3 1/4", press("1", "3", "÷", "4", "=").forms?.fraction)
    }

    @Test fun answerChainsExactly() {
        assertEquals("Ans×", press("1", "÷", "3", "=", "×").expression)
        assertEquals("1", press("1", "÷", "3", "=", "×", "3", "=").expression) // not 0.999999999999
        assertEquals("0.5", press("1", "÷", "4", "=", "+", "1", "÷", "4", "=").expression)
        assertEquals("Ans^2", r.square(press("5", "=")).expression)
        assertEquals("120", press("5", "=", "!").preview)
        assertEquals("4", press("2", "=", "+", "2").preview)
    }

    @Test fun newDigitAfterEqualsStartsFresh() {
        assertEquals("4", press("2", "+", "3", "=", "4").expression)
        assertEquals("(", press("2", "+", "3", "=", "()").expression)
    }

    @Test fun ansKeyAndBackspace() {
        assertEquals("10", press("2", "+", "3", "=", "Ans", "×", "2", "=").expression)
        assertEquals("", press("Ans", "⌫").expression)
        assertEquals("Ans+", press("Ans", "+").expression)
    }

    @Test fun memoryValueIsUsed() {
        mem = Answer(7.0, Rational.ofLong(7))
        assertEquals("14", press("M", "×", "2").preview)
        assertEquals("Ans", press("1", "=", "Ans").expression)
    }

    @Test fun powerKeyAfterAnswer() {
        assertEquals("Ans×10^(", press("3", "=", "10ˣ").expression)
    }
}
