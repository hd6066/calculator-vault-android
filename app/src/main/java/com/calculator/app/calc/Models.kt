package com.calculator.app.calc

data class CalcState(
    val expression: String = "",
    val preview: String = "",
    val error: String? = null,
    val justEvaluated: Boolean = false,
    val forms: ResultForms? = null,
)

data class HistoryEntry(
    val id: Long,
    val expression: String,
    val result: String,
    val angle: AngleUnit,
    val timestamp: Long,
)

data class EqualsResult(val state: CalcState, val record: Pair<String, String>?, val answer: Answer? = null)
