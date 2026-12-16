package com.calculator.app.calc

/** Pure (Android-free) keypad logic so it can be unit tested. Every method returns a new [CalcState]. */
class CalcReducer(
    private val angle: () -> AngleUnit,
    private val precision: () -> Int,
    private val env: () -> Env? = { null },
) {

    private companion object {
        const val OPS = "+−×÷^"
        const val MAX_LEN = 150
        val FUNC_TOKENS = listOf("asin(", "acos(", "atan(", "sin(", "cos(", "tan(", "log(", "abs(", "ln(", "√(", "Ans")
        val LEADING_ZERO = Regex("""(^|[^\d.E])0$""")
        private const val NUM = """\d+\.?\d*(?:E[+−-]?\d+)?"""
        val START_NEG = Regex("^−($NUM)$")
        val NEG_WRAPPED = Regex("\\(−($NUM)\\)$")
        val TRAILING_NUMBER = Regex("($NUM)$")
    }

    private fun Char.isOperandEnd() = isDigit() || this == ')' || this == 'π' || this == 'e' || this == '!' || this == '%' || this == 'M'

    /** True if the text ends with something a postfix key (!, %, x²) can apply to: a number, a bracket, a constant, M or Ans. */
    private fun String.endsWithOperand() = isNotEmpty() && (last().isOperandEnd() || endsWith("Ans"))

    /** After "=" a further key continues from the exact last answer, written as Ans (so 1÷3= then ×3 gives exactly 1). */
    private fun base(s: CalcState) = if (s.justEvaluated) "Ans" else s.expression

    private fun fresh(s: CalcState) = if (s.justEvaluated) "" else s.expression
    private fun full(s: CalcState) = s.expression.length >= MAX_LEN && !s.justEvaluated

    /** Decimal preview text plus the other forms (fraction, scientific) of the result of [e]. */
    private fun compute(e: String): Pair<String, ResultForms?> {
        if (e.isEmpty()) return "" to null
        return try {
            val ev = Evaluator.evaluate(e, angle(), env())
            val f = NumberFormatter.format(ev.value, precision())
            if (f == e) "" to null else f to ResultFormsBuilder.build(ev, precision())
        } catch (ex: CalcException) {
            "" to null
        }
    }

    private fun make(e: String): CalcState {
        val (preview, forms) = compute(e)
        return CalcState(expression = e, preview = preview, forms = forms)
    }

    fun clear() = CalcState()
    fun restore(expression: String) = make(expression)
    fun refresh(s: CalcState): CalcState {
        if (s.justEvaluated) return s
        val (preview, forms) = compute(s.expression)
        return s.copy(preview = preview, forms = forms)
    }

    fun digit(s: CalcState, d: Char): CalcState {
        if (full(s)) return s
        var e = fresh(s)
        if (LEADING_ZERO.containsMatchIn(e)) e = e.dropLast(1)
        return make(e + d)
    }

    fun decimal(s: CalcState): CalcState {
        if (full(s)) return s
        val e = fresh(s)
        val tail = e.takeLastWhile { it.isDigit() || it == '.' }
        if (tail.isEmpty()) return make(e + "0.")
        if (tail.contains('.')) return s
        if (e.dropLast(tail.length).lastOrNull() == 'E') return s
        return make(e + ".")
    }

    fun operator(s: CalcState, op: Char): CalcState {
        val e = base(s)
        if (e.length >= MAX_LEN) return s
        if (e.isEmpty()) return if (op == '−') make("−") else s
        val last = e.last()
        if (last == '(') return if (op == '−') make(e + op) else s
        if (last in OPS) {
            if (op == '−' && last in "×÷^") return make(e + op) // 5×−2
            val trimmed = e.trimEnd { it in OPS }
            if (trimmed.isEmpty() || trimmed.last() == '(') return if (op == '−') make(trimmed + op) else s
            return make(trimmed + op)
        }
        return make(e + op)
    }

    fun paren(s: CalcState): CalcState {
        if (full(s)) return s
        val e = fresh(s)
        val open = e.count { it == '(' } - e.count { it == ')' }
        val close = open > 0 && e.endsWithOperand()
        return make(e + if (close) ")" else "(")
    }

    fun function(s: CalcState, token: String): CalcState = if (full(s)) s else make(fresh(s) + token)
    fun constant(s: CalcState, c: String): CalcState = if (full(s)) s else make(fresh(s) + c)

    fun postfix(s: CalcState, c: Char): CalcState {
        val e = base(s)
        if (!e.endsWithOperand() || e.length >= MAX_LEN) return s
        return make(e + c)
    }

    fun square(s: CalcState): CalcState {
        val e = base(s)
        if (!e.endsWithOperand() || e.length >= MAX_LEN) return s
        return make(e + "^2")
    }

    fun reciprocal(s: CalcState): CalcState {
        val e = base(s)
        if (e.length >= MAX_LEN - 6) return s
        return if (e.endsWithOperand()) make(e + "^(−1)") else make(e + "1÷(")
    }

    fun cube(s: CalcState): CalcState {
        val e = base(s)
        if (!e.endsWithOperand() || e.length >= MAX_LEN) return s
        return make(e + "^3")
    }

    /** 10 to the power: 10^( , written as 3×10^( after a number, Ans or M. */
    fun tenPower(s: CalcState): CalcState {
        if (full(s)) return s
        val e = base(s)
        return if (e.isNotEmpty() && (e.last().isDigit() || e.endsWith("Ans") || e.endsWith("M"))) make(e + "×10^(") else make(fresh(s) + "10^(")
    }

    /** e to the power: e^( */
    fun ePower(s: CalcState): CalcState = if (full(s)) s else make(fresh(s) + "e^(")

    /** EXP key: turns 1.5 into 1.5E, so that digits after it are the power of ten (1.5E3 = 1500). Only once per number. */
    fun exp(s: CalcState): CalcState {
        val e = s.expression
        if (e.isEmpty() || !e.last().isDigit() || e.length >= MAX_LEN) return s
        val before = e.dropLast(e.takeLastWhile { it.isDigit() || it == '.' }.length)
        if (before.endsWith("E") || before.endsWith("E−") || before.endsWith("E+")) return s
        return make(e + "E")
    }

    fun toggleSign(s: CalcState): CalcState {
        val e = s.expression
        START_NEG.matchEntire(e)?.let { return make(it.groupValues[1]) }
        NEG_WRAPPED.find(e)?.let { return make(e.substring(0, it.range.first) + it.groupValues[1]) }
        TRAILING_NUMBER.find(e)?.let {
            return make(e.substring(0, it.range.first) + "(−" + it.groupValues[1] + ")")
        }
        return s
    }

    fun backspace(s: CalcState): CalcState {
        val e = s.expression
        if (e.isEmpty()) return s.copy(error = null)
        val tok = FUNC_TOKENS.firstOrNull { e.endsWith(it) }
        return make(e.dropLast(tok?.length ?: 1))
    }

    fun equals(s: CalcState): EqualsResult {
        if (s.expression.isEmpty()) return EqualsResult(s, null)
        return try {
            val ev = Evaluator.evaluate(s.expression, angle(), env())
            val res = NumberFormatter.format(ev.value, precision())
            val record = if (res != s.expression) s.expression to res else null
            EqualsResult(CalcState(res, "", null, true, ResultFormsBuilder.build(ev, precision())), record, Answer(ev.value, ev.exact))
        } catch (ex: CalcException) {
            EqualsResult(s.copy(error = ex.message ?: "Error"), null)
        }
    }
}
