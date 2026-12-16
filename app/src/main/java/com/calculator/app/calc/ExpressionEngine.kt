package com.calculator.app.calc

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

enum class AngleUnit { DEG, RAD }

class CalcException(message: String) : Exception(message)

/**
 * Safe recursive-descent expression evaluator (no eval, no scripting).
 * Grammar: expr := term (('+'|'-') term)* ; term := unary (('*'|'/')? unary)* (implicit multiply)
 * unary := ('+'|'-') unary | power ; power := postfix ('^' unary)? ; postfix := primary ('!'|'%')*
 */
object ExpressionEngine {
    private val FUNCTIONS = setOf("sin", "cos", "tan", "asin", "acos", "atan", "ln", "log", "sqrt", "abs")
    /** Words the tokenizer knows, longest first: functions plus the stored values Ans and M. */
    private val WORDS = (FUNCTIONS + "Ans" + "M").sortedByDescending { it.length }
    private const val TRAILING_OPS = "+-−×÷*/^"

    fun evaluate(raw: String, angle: AngleUnit, env: Env? = null): Double {
        val src = autoClose(raw)
        if (src.isBlank()) throw CalcException("Empty expression")
        val v = Parser(tokenize(src), angle, env).parseAll()
        if (v.isNaN()) throw CalcException("Invalid input")
        if (v.isInfinite()) throw CalcException("Overflow")
        return v
    }

    /** Drops dangling operators and closes any unclosed parentheses. */
    fun autoClose(raw: String): String {
        var s = raw.trim().trimEnd { it in TRAILING_OPS }
        val open = s.count { it == '(' } - s.count { it == ')' }
        if (open > 0) s += ")".repeat(open)
        return s
    }

    internal enum class T { NUM, OP, FUNC, CONST, LP, RP }
    internal class Token(val type: T, val text: String = "", val num: Double = 0.0)

    internal fun tokenize(s: String): List<Token> {
        val out = ArrayList<Token>()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c.isWhitespace() -> i++
                c.isDigit() || c == '.' -> {
                    val start = i
                    var seenDot = false
                    while (i < s.length && (s[i].isDigit() || (s[i] == '.' && !seenDot))) {
                        if (s[i] == '.') seenDot = true
                        i++
                    }
                    if (i < s.length && s[i] == 'E') {
                        var j = i + 1
                        if (j < s.length && (s[j] == '+' || s[j] == '-' || s[j] == '−')) j++
                        if (j < s.length && s[j].isDigit()) {
                            while (j < s.length && s[j].isDigit()) j++
                            i = j
                        }
                    }
                    val text = s.substring(start, i).replace('−', '-')
                    val v = text.toDoubleOrNull() ?: throw CalcException("Invalid number")
                    out.add(Token(T.NUM, text, v))
                }
                c == '+' || c == '-' || c == '−' || c == '×' || c == '*' || c == '÷' ||
                    c == '/' || c == '^' || c == '!' || c == '%' -> {
                    val op = when (c) {
                        '−', '-' -> '-'
                        '×', '*' -> '*'
                        '÷', '/' -> '/'
                        else -> c
                    }
                    out.add(Token(T.OP, op.toString()))
                    i++
                }
                c == '(' -> { out.add(Token(T.LP)); i++ }
                c == ')' -> { out.add(Token(T.RP)); i++ }
                c == 'π' -> { out.add(Token(T.CONST, "π")); i++ }
                c == 'e' -> { out.add(Token(T.CONST, "e")); i++ }
                c == '√' -> { out.add(Token(T.FUNC, "sqrt")); i++ }
                c.isLetter() -> {
                    val word = WORDS.firstOrNull { s.startsWith(it, i) } ?: throw CalcException("Unknown function")
                    i += word.length
                    out.add(if (word == "Ans" || word == "M") Token(T.CONST, word) else Token(T.FUNC, word))
                }
                else -> throw CalcException("Invalid character")
            }
        }
        return out
    }

    private class V(val v: Double, val pct: Boolean = false)

    private class Parser(val t: List<Token>, val angle: AngleUnit, val env: Env?) {
        var p = 0

        fun parseAll(): Double {
            val r = expr()
            if (p < t.size) throw CalcException("Invalid expression")
            return r.v
        }

        private fun peek(): Token? = t.getOrNull(p)

        private fun expr(): V {
            var left = term()
            while (true) {
                val tk = peek()
                if (tk != null && tk.type == T.OP && (tk.text == "+" || tk.text == "-")) {
                    p++
                    val right = term()
                    // "200+10%" means 200 + 10% of 200
                    val rv = if (right.pct) left.v * right.v else right.v
                    left = V(if (tk.text == "+") left.v + rv else left.v - rv)
                } else break
            }
            return left
        }

        private fun startsOperand(tk: Token) =
            tk.type == T.NUM || tk.type == T.CONST || tk.type == T.FUNC || tk.type == T.LP

        private fun term(): V {
            var left = unary()
            while (true) {
                val tk = peek() ?: break
                if (tk.type == T.OP && (tk.text == "*" || tk.text == "/")) {
                    p++
                    val right = unary()
                    left = if (tk.text == "*") {
                        V(left.v * right.v)
                    } else {
                        if (right.v == 0.0) throw CalcException("Can't divide by zero")
                        V(left.v / right.v)
                    }
                } else if (startsOperand(tk)) {
                    val right = unary() // implicit multiplication: 2π, 3(4+5)
                    left = V(left.v * right.v)
                } else break
            }
            return left
        }

        private fun unary(): V {
            val tk = peek()
            if (tk != null && tk.type == T.OP && (tk.text == "-" || tk.text == "+")) {
                p++
                val v = unary()
                return V(if (tk.text == "-") -v.v else v.v)
            }
            return power()
        }

        private fun power(): V {
            val base = postfix()
            val tk = peek()
            if (tk != null && tk.type == T.OP && tk.text == "^") {
                p++
                val exp = unary()
                if (base.v == 0.0 && exp.v < 0) throw CalcException("Can't divide by zero")
                val r = base.v.pow(exp.v)
                if (r.isNaN()) throw CalcException("Invalid input")
                return V(r)
            }
            return base
        }

        private fun postfix(): V {
            var v = primary()
            while (true) {
                val tk = peek() ?: break
                if (tk.type == T.OP && tk.text == "!") {
                    p++
                    v = V(factorial(v.v))
                } else if (tk.type == T.OP && tk.text == "%") {
                    p++
                    v = V(v.v / 100.0, true)
                } else break
            }
            return v
        }

        private fun expectRp() {
            if (peek()?.type != T.RP) throw CalcException("Missing parenthesis")
            p++
        }

        private fun primary(): V {
            val tk = peek() ?: throw CalcException("Incomplete expression")
            p++
            return when (tk.type) {
                T.NUM -> V(tk.num)
                T.CONST -> V(
                    when (tk.text) {
                        "π" -> PI
                        "e" -> Math.E
                        "Ans" -> env?.ans?.value ?: 0.0
                        else -> env?.mem?.value ?: 0.0
                    }
                )
                T.LP -> {
                    val r = expr()
                    expectRp()
                    V(r.v)
                }
                T.FUNC -> {
                    val arg: Double = if (peek()?.type == T.LP) {
                        p++
                        val r = expr()
                        expectRp()
                        r.v
                    } else postfix().v
                    V(applyFunc(tk.text, arg))
                }
                else -> throw CalcException("Invalid expression")
            }
        }

        private fun factorial(x: Double): Double {
            if (x < 0 || x != floor(x)) throw CalcException("Invalid input")
            if (x > 170) throw CalcException("Overflow")
            var r = 1.0
            var i = 2
            while (i <= x.toInt()) { r *= i; i++ }
            return r
        }

        private fun trig(f: (Double) -> Double, x: Double): Double {
            val a = if (angle == AngleUnit.DEG) Math.toRadians(x) else x
            val r = f(a)
            return if (abs(r) < 1e-14) 0.0 else r // removes sin(180°)=1.2e-16 style noise
        }

        private fun inverse(r: Double) = if (angle == AngleUnit.DEG) Math.toDegrees(r) else r

        private fun applyFunc(name: String, x: Double): Double = when (name) {
            "sin" -> trig(::sin, x)
            "cos" -> trig(::cos, x)
            "tan" -> {
                val undefined = if (angle == AngleUnit.DEG) {
                    abs((((x % 180.0) + 180.0) % 180.0) - 90.0) < 1e-9
                } else abs(cos(x)) < 1e-15
                if (undefined) throw CalcException("Undefined")
                trig(::tan, x)
            }
            "asin" -> { if (abs(x) > 1) throw CalcException("Invalid input"); inverse(asin(x)) }
            "acos" -> { if (abs(x) > 1) throw CalcException("Invalid input"); inverse(acos(x)) }
            "atan" -> inverse(atan(x))
            "ln" -> { if (x <= 0) throw CalcException("Invalid input"); ln(x) }
            "log" -> { if (x <= 0) throw CalcException("Invalid input"); log10(x) }
            "sqrt" -> { if (x < 0) throw CalcException("Invalid input"); sqrt(x) }
            "abs" -> abs(x)
            else -> throw CalcException("Unknown function")
        }
    }
}
