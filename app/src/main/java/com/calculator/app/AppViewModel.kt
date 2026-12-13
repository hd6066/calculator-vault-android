package com.calculator.app

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.LruCache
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
import com.calculator.app.data.CodeHasher
import com.calculator.app.ui.theme.ThemeMode
import com.calculator.app.update.UpdateManager
import com.calculator.app.vault.ImageUtil
import com.calculator.app.vault.VaultEntry
import com.calculator.app.vault.VaultKind
import com.calculator.app.vault.VaultRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream

/** Activity-scoped, so calculator input and history survive drawer/screen navigation and rotation. */
class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = AppPrefs(app)
    val updater = UpdateManager(app, viewModelScope)

    var themeMode by mutableStateOf(prefs.themeMode); private set
    var angle by mutableStateOf(prefs.angle); private set
    var precision by mutableStateOf(prefs.precision); private set
    var hapticsEnabled by mutableStateOf(prefs.haptics); private set
    var scientificExpanded by mutableStateOf(false); private set

    // Private dashboard (opened only by typing the secret code in the calculator and pressing =)
    var vaultOpen by mutableStateOf(false); private set
    var vaultCodeSet by mutableStateOf(prefs.vaultCodeSet); private set
    var secureScreen by mutableStateOf(prefs.secureScreen); private set
    private var checkingCode = false

    // Encrypted storage
    private val vault = VaultRepository(app)
    val vaultItems = mutableStateListOf<VaultEntry>()
    var vaultBusy by mutableStateOf<String?>(null); private set
    var vaultMessage by mutableStateOf<String?>(null); private set
    /** True while a system picker/file dialog is open, so leaving our app does not auto-lock and drop its result. */
    var externalPending = false; private set
    private val thumbCache = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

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

    /**
     * "=": if the typed digits are exactly the secret code, open the private dashboard (nothing is evaluated,
     * nothing goes to history). Any other input is a normal calculation, so a wrong guess looks like a calculator.
     */
    fun onEquals() {
        val expr = calc.expression
        val maybeCode = !calc.justEvaluated && vaultCodeSet && expr.length in 4..8 && expr.all { it in '0'..'9' }
        if (!maybeCode) { evaluate(); return }
        if (checkingCode) return
        checkingCode = true
        viewModelScope.launch {
            val ok = withContext(Dispatchers.Default) { prefs.verifyVaultCode(expr) }
            checkingCode = false
            if (ok && calc.expression == expr) {
                calc = reducer.clear() // the code must not stay on the calculator screen
                vaultOpen = true
                refreshVault()
            } else {
                evaluate()
            }
        }
    }

    private fun evaluate() {
        val r = reducer.equals(calc)
        calc = r.state
        r.record?.let { addHistory(it.first, it.second) }
    }

    fun toggleScientific() { scientificExpanded = !scientificExpanded }
    fun setScientific(v: Boolean) { scientificExpanded = v }
    fun toggleAngle() = updateAngle(if (angle == AngleUnit.DEG) AngleUnit.RAD else AngleUnit.DEG)

    // ---- private dashboard ----
    fun lockVault() {
        vaultOpen = false
        externalPending = false
        vaultMessage = null
        vaultItems.clear()
        thumbCache.evictAll()
    }

    fun beginExternal() { externalPending = true }
    fun endExternal() { externalPending = false }
    fun dismissVaultMessage() { vaultMessage = null }

    fun refreshVault() {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { runCatching { vault.list() }.getOrDefault(emptyList()) }
            if (vaultOpen) { vaultItems.clear(); vaultItems.addAll(list) }
        }
    }

    /** Copies the chosen files into the encrypted vault. Originals are never modified or deleted. */
    fun importUris(uris: List<Uri>, kind: VaultKind) {
        endExternal()
        if (uris.isEmpty()) return
        viewModelScope.launch {
            var ok = 0
            var failed = 0
            for ((i, u) in uris.withIndex()) {
                vaultBusy = "Encrypting ${i + 1} of ${uris.size}…"
                try {
                    withContext(Dispatchers.IO) { vault.import(u, kind) }
                    ok++
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failed++
                }
            }
            vaultBusy = null
            vaultMessage = buildString {
                append("$ok added")
                if (failed > 0) append(", $failed failed")
                if (ok > 0) append(". The originals are still on your phone. Delete them yourself after checking the copies here.")
            }
            refreshVault()
        }
    }

    fun exportItem(id: String, target: Uri) {
        endExternal()
        viewModelScope.launch {
            vaultBusy = "Exporting…"
            vaultMessage = try {
                withContext(Dispatchers.IO) { vault.exportTo(id, target) }
                "Exported. The exported copy is NOT encrypted."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "Export failed."
            }
            vaultBusy = null
        }
    }

    fun deleteItem(id: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { runCatching { vault.delete(id) } }
            thumbCache.remove(id)
            refreshVault()
        }
    }

    suspend fun loadThumb(id: String): Bitmap? {
        thumbCache.get(id)?.let { return it }
        val bmp = withContext(Dispatchers.IO) {
            runCatching {
                vault.thumbnailBytes(id)?.let { b -> ImageUtil.decode({ ByteArrayInputStream(b) }, 320) }
            }.getOrNull()
        }
        if (bmp != null) thumbCache.put(id, bmp)
        return bmp
    }

    suspend fun loadImage(id: String): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = vault.contentBytes(id)
            ImageUtil.decode({ ByteArrayInputStream(bytes) }, 1600)
        }.getOrNull()
    }

    fun saveVaultCode(code: String) {
        if (!CodeHasher.isValidFormat(code)) return
        viewModelScope.launch {
            withContext(Dispatchers.Default) { prefs.saveVaultCode(code) }
            vaultCodeSet = true
        }
    }

    fun updateSecureScreen(v: Boolean) { secureScreen = v; prefs.secureScreen = v }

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
}
