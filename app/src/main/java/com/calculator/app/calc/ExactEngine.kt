package com.calculator.app.calc

import com.calculator.app.calc.ExpressionEngine.T

/**
 * Evaluates the same expressions as [ExpressionEngine] but with exact fractions. Returns null whenever the result cannot be an exact
 * fraction (sin, ln, pi, e, non-perfect roots, enormous numbers, errors). It never replaces the decimal engine; it only adds precision.
 */
object ExactEngine {
    private class Bail : Exception()
    private class V(val v: Rational, val pct: Boolean = false)

    fun evaluate(raw: String, env: Env? = null): Rational? = try {
        val src = ExpressionEngine.autoClose(raw)
        if (src.isBlank()) null else {
            val p = P(ExpressionEngine.tokenize(src), env)
            val r = p.expr()
            if (p.i < p.t.size) null else r.v
        }
    } catch (e: Bail) {
        null
    } catch (e: CalcException) {
        null
    }

    private class P(val t: List<ExpressionEngine.Token>, val env: Env?) {
        var i = 0
        fun peek() = t.getOrNull(i)
        fun fail(): Nothing = throw Bail()

        fun expr(): V {
            var left = term()
            while (true) {
                val tk = peek()
                if (tk != null && tk.type == T.OP && (tk.text == "+" || tk.text == "-")) {
                    i++
                    val right = term()
                    val rv = if (right.pct) (left.v.mul(right.v) ?: fail()) else right.v
                    left = V((if (tk.text == "+") left.v.add(rv) else left.v.sub(rv)) ?: fail())
                } else break
            }
            return left
        }

        private fun startsOperand(tk: ExpressionEngine.Token) =
            tk.type == T.NUM || tk.type == T.CONST || tk.type == T.FUNC || tk.type == T.LP

        fun term(): V {
            var left = unary()
            while (true) {
                val tk = peek() ?: break
                if (tk.type == T.OP && (tk.text == "*" || tk.text == "/")) {
                    i++
                    val right = unary()
                    left = V((if (tk.text == "*") left.v.mul(right.v) else left.v.div(right.v)) ?: fail())
                } else if (startsOperand(tk)) {
                    val right = unary()
                    left = V(left.v.mul(right.v) ?: fail())
                } else break
            }
            return left
        }

        fun unary(): V {
            val tk = peek()
            if (tk != null && tk.type == T.OP && (tk.text == "-" || tk.text == "+")) {
                i++
                val v = unary()
                return V(if (tk.text == "-") v.v.neg() else v.v)
            }
            return power()
        }

        fun power(): V {
            val base = postfix()
            val tk = peek()
            if (tk != null && tk.type == T.OP && tk.text == "^") {
                i++
                val exp = unary().v
                return V(raise(base.v, exp))
            }
            return base
        }

        /** Exact only for integer exponents (and +/- k/2 when the base is a perfect square). */
        private fun raise(b: Rational, e: Rational): Rational {
            if (e.num.bitLength() > 20) fail()
            if (e.isInteger()) {
                val n = e.num.toInt()
                if (b.signum() == 0 && n < 0) fail()
                return b.powInt(n) ?: fail()
            }
            if (e.den.toInt() == 2) {
                val root = b.sqrtExact() ?: fail()
                if (root.signum() == 0 && e.num.signum() < 0) fail()
                return root.powInt(e.num.toInt()) ?: fail()
            }
            fail()
        }

        fun postfix(): V {
            var v = primary()
            while (true) {
                val tk = peek() ?: break
                if (tk.type == T.OP && tk.text == "!") {
                    i++
                    if (!v.v.isInteger() || v.v.num.bitLength() > 16) fail()
                    v = V(Rational.factorial(v.v.num.toInt()) ?: fail())
                } else if (tk.type == T.OP && tk.text == "%") {
                    i++
                    v = V(v.v.div(Rational.ofLong(100)) ?: fail(), true)
                } else break
            }
            return v
        }

        private fun expectRp() {
            if (peek()?.type != T.RP) fail()
            i++
        }

        fun primary(): V {
            val tk = peek() ?: fail()
            i++
            return when (tk.type) {
                T.NUM -> V(Rational.parse(tk.text) ?: fail())
                T.LP -> {
                    val r = expr()
                    expectRp()
                    V(r.v)
                }
                T.FUNC -> {
                    val arg: Rational = if (peek()?.type == T.LP) {
                        i++
                        val r = expr()
                        expectRp()
                        r.v
                    } else postfix().v
                    when (tk.text) {
                        "sqrt" -> V(arg.sqrtExact() ?: fail())
                        "abs" -> V(arg.abs())
                        else -> fail() // sin, cos, ln ... are not exact fractions
                    }
                }
                T.CONST -> when (tk.text) {
                    "Ans" -> V(env?.ans?.let { it.exact ?: fail() } ?: Rational.ZERO)
                    "M" -> V(env?.mem?.let { it.exact ?: fail() } ?: Rational.ZERO)
                    else -> fail() // pi and e are irrational
                }
                else -> fail()
            }
        }
    }
}
