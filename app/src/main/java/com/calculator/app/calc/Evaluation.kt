package com.calculator.app.calc

import kotlin.math.abs
import kotlin.math.max

/** [value] is what is shown as the decimal; [exact] is the exact fraction when the result is one. */
data class Evaluation(val value: Double, val exact: Rational?)

object Evaluator {
    /** Throws [CalcException] exactly like [ExpressionEngine.evaluate]. The exact part is dropped if it ever disagrees with the decimal engine. */
    fun evaluate(raw: String, angle: AngleUnit): Evaluation {
        val v = ExpressionEngine.evaluate(raw, angle)
        val exact = ExactEngine.evaluate(raw)?.takeIf { agrees(v, it.toDouble()) }
        return Evaluation(exact?.toDouble() ?: v, exact)
    }

    private fun agrees(a: Double, b: Double): Boolean =
        !b.isNaN() && !b.isInfinite() && abs(a - b) <= 1e-9 * max(1.0, abs(a))
}
