package com.calculator.app

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.calculator.app.calc.AngleUnit
import com.calculator.app.calc.CalcReducer
import com.calculator.app.calc.CalcState
import com.calculator.app.calc.HistoryEntry
import com.calculator.app.data.AppPrefs
import com.calculator.app.ui.theme.ThemeMode
import com.calculator.app.update.UpdateManager

/** Activity-scoped, so calculator input and history survive drawer/screen navigation and rotation. */
class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = AppPrefs(app)
    val updater = UpdateManager(app, viewModelScope)

    var themeMode by mutableStateOf(prefs.themeMode); private set
    var angle by mutableStateOf(prefs.angle); private set
    var precision by mutableStateOf(prefs.precision); private set
    var hapticsEnabled by mutableStateOf(prefs.haptics); private set
    var identityName by mutableStateOf(prefs.identityName); private set
    var scientificExpanded by mutableStateOf(false); private set

    var calc by mutableStateOf(CalcState()); private set
    val history = mutableStateListOf<HistoryEntry>().apply { addAll(prefs.loadHistory()) }

    private val reducer = CalcReducer({ angle }, { precision })

    // ---- keypad ----
    fun onDigit(c: Char) { calc = reducer.digit(calc, c) }
    fun onDecimal() { calc = reducer.decimal(calc) }
    fun onOperator(c: Char) { calc = reducer.operator(calc, c) }
    fun onParen() { calc = reducer.paren(calc) }
    fun onFunction(token: String) { calc = reducer.function(calc, token) }
    fun onConstant(c: String) { calc = reducer.constant(calc, c) }
    fun onPostfix(c: Char) { calc = reducer.postfix(calc, c) }
    fun onSquare() { calc = reducer.square(calc) }
    fun onReciprocal() { calc = reducer.reciprocal(calc) }
    fun onToggleSign() { calc = reducer.toggleSign(calc) }
    fun backspace() { calc = reducer.backspace(calc) }
    fun clearAll() { calc = reducer.clear() }

    fun onEquals() {
        val r = reducer.equals(calc)
        calc = r.state
        r.record?.let { addHistory(it.first, it.second) }
    }

    fun toggleScientific() { scientificExpanded = !scientificExpanded }
    fun setScientific(v: Boolean) { scientificExpanded = v }

    fun toggleAngle() = updateAngle(if (angle == AngleUnit.DEG) AngleUnit.RAD else AngleUnit.DEG)

    // ---- history ----
    private fun addHistory(expr: String, result: String) {
        val id = (history.maxOfOrNull { it.id } ?: 0L) + 1
        history.add(0, HistoryEntry(id, expr, result, angle, System.currentTimeMillis()))
        while (history.size > 200) history.removeAt(history.lastIndex)
        prefs.saveHistory(history.toList())
    }

    fun restoreFromHistory(e: HistoryEntry) { calc = reducer.restore(e.expression) }

    fun deleteHistory(e: HistoryEntry) {
        history.remove(e)
        prefs.saveHistory(history.toList())
    }

    fun clearHistory() {
        history.clear()
        prefs.saveHistory(emptyList())
    }

    // ---- settings ----
    fun updateThemeMode(m: ThemeMode) { themeMode = m; prefs.themeMode = m }
    fun updateAngle(a: AngleUnit) { angle = a; prefs.angle = a; calc = reducer.refresh(calc) }
    fun updatePrecision(p: Int) { precision = p; prefs.precision = p; calc = reducer.refresh(calc) }
    fun updateHaptics(v: Boolean) { hapticsEnabled = v; prefs.haptics = v }
    fun updateIdentityName(v: String) { val t = v.take(24); identityName = t; prefs.identityName = t }
}
