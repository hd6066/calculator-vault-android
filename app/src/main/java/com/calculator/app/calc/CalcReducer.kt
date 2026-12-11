package com.calculator.app.calc

/** Pure (Android-free) keypad logic so it can be unit tested. Every method returns a new [CalcState]. */
class CalcReducer(private val angle: () -> AngleUnit, private val precision: () -> Int) {

    private companion object {
        const val OPS = "+−×÷^"
        const val MAX_LEN = 150
        val FUNC_TOKENS = listOf("asin(", "acos(", "atan(", "sin(", "cos(", "tan(", "log(", "abs(", "ln(", "√(")
        val LEADING_ZERO = Regex("""(^|[^\d.E])0$""")
        private const val NUM = """\d+\.?\d*(?:E[+−-]?\d+)?"""
        val START_NEG = Regex("^−($NUM)$")
        val NEG_WRAPPED = Regex("\\(−($NUM)\\)$")
        val TRAILING_NUMBER = Regex("($NUM)$")
    }

    private fun Char.isOperandEnd() = isDigit() || this == ')' || this == 'π' || this == 'e' || this == '!' || this == '%'

    private fun fresh(s: CalcState) = if (s.justEvaluated) "" else s.expression
    private fun full(s: CalcState) = s.expression.length >= MAX_LEN && !s.justEvaluated

    private fun previewOf(e: String): String {
        if (e.isEmpty()) return ""
        return try {
            val f = NumberFormatter.format(ExpressionEngine.evaluate(e, angle()), precision())
            if (f == e) "" else f
        } catch (ex: CalcException) {
            ""
        }
    }

    private fun make(e: String) = CalcState(expression = e, preview = previewOf(e))

    fun clear() = CalcState()
    fun restore(expression: String) = make(expression)
    fun refresh(s: CalcState) = if (s.justEvaluated) s else s.copy(preview = previewOf(s.expression))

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
        val e = s.expression
        if (e.length >= MAX_LEN) return s
        if (e.isEmpty()) return if (op == '−') make("−") else s
        val last = e.last()
        if (last == '(') return if (op == '−') make(e + op) else s
        if (last in OPS) {
            if (op == '−' && last in "×÷^") return make(e + op) // 5×−2
            val base = e.trimEnd { it in OPS }
            if (base.isEmpty() || base.last() == '(') return if (op == '−') make(base + op) else s
            return make(base + op)
        }
        return make(e + op)
    }

    fun paren(s: CalcState): CalcState {
        if (full(s)) return s
        val e = fresh(s)
        val open = e.count { it == '(' } - e.count { it == ')' }
        val close = open > 0 && e.isNotEmpty() && e.last().isOperandEnd()
        return make(e + if (close) ")" else "(")
    }

    fun function(s: CalcState, token: String): CalcState = if (full(s)) s else make(fresh(s) + token)
    fun constant(s: CalcState, c: String): CalcState = if (full(s)) s else make(fresh(s) + c)

    fun postfix(s: CalcState, c: Char): CalcState {
        val e = s.expression
        if (e.isEmpty() || !e.last().isOperandEnd() || e.length >= MAX_LEN) return s
        return make(e + c)
    }

    fun square(s: CalcState): CalcState {
        val e = s.expression
        if (e.isEmpty() || !e.last().isOperandEnd() || e.length >= MAX_LEN) return s
        return make(e + "^2")
    }

    fun reciprocal(s: CalcState): CalcState {
        val e = s.expression
        if (e.length >= MAX_LEN - 6) return s
        return if (e.isNotEmpty() && e.last().isOperandEnd()) make(e + "^(−1)") else make(e + "1÷(")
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
            val v = ExpressionEngine.evaluate(s.expression, angle())
            val res = NumberFormatter.format(v, precision())
            val record = if (res != s.expression) s.expression to res else null
            EqualsResult(CalcState(res, "", null, true), record)
        } catch (ex: CalcException) {
            EqualsResult(s.copy(error = ex.message ?: "Error"), null)
        }
    }
}
