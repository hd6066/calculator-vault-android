package com.calculator.app

import android.app.Application
import android.content.IntentSender
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.calculator.app.calc.Answer
import com.calculator.app.calc.AngleUnit
import com.calculator.app.calc.CalcReducer
import com.calculator.app.calc.CalcState
import com.calculator.app.calc.CalcException
import com.calculator.app.calc.Env
import com.calculator.app.calc.Evaluator
import com.calculator.app.calc.NumberFormatter
import com.calculator.app.calc.Rational
import com.calculator.app.calc.HistoryEntry
import com.calculator.app.data.AppPrefs
import com.calculator.app.data.CodeHasher
import com.calculator.app.ui.theme.ThemeMode
import com.calculator.app.update.UpdateManager
import com.calculator.app.vault.CryptoException
import com.calculator.app.vault.ImageUtil
import com.calculator.app.vault.KeystoreCipher
import com.calculator.app.vault.OriginalsRemover
import com.calculator.app.vault.RecoveryCode
import com.calculator.app.vault.SafeCopy
import com.calculator.app.vault.VaultException
import com.calculator.app.vault.VaultMediaSource
import com.calculator.app.vault.VaultEntry
import com.calculator.app.vault.VaultKind
import com.calculator.app.vault.VaultRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.IOException

/** Activity-scoped, so calculator input and history survive drawer/screen navigation and rotation. */
class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = AppPrefs(app)
    val updater = UpdateManager(app, viewModelScope)

    var themeMode by mutableStateOf(prefs.themeMode); private set
    var angle by mutableStateOf(prefs.angle); private set
    var precision by mutableStateOf(prefs.precision); private set
    var hapticsEnabled by mutableStateOf(prefs.haptics); private set
    var scientificExpanded by mutableStateOf(false); private set
    var showFractionForm by mutableStateOf(prefs.showFractionForm); private set
    var showScientificForm by mutableStateOf(prefs.showScientificForm); private set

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

    // Safe Copy (keeps an encrypted copy outside the app so the vault survives uninstalling)
    private val safe = SafeCopy(app, vault)
    var safeEnabled by mutableStateOf(prefs.safeEnabled); private set
    var safeFolderName by mutableStateOf<String?>(null); private set
    var safeLocalCount by mutableStateOf(0); private set
    var safeProtectedCount by mutableStateOf(0); private set
    var safeBusy by mutableStateOf<String?>(null); private set
    var safeMessage by mutableStateOf<String?>(null); private set
    var recoveryCodeShown by mutableStateOf<String?>(null); private set
    var safeSetupFolder by mutableStateOf<Uri?>(null); private set
    private class PendingSetup(val tree: Uri, val code: String, val key: ByteArray, val verifier: ByteArray)
    private var pending: PendingSetup? = null
    private var resync = false

    // "Hide = move": originals are deleted only after a verified copy exists (and Safe Copy is updated, if it is on)
    private val remover = OriginalsRemover(app)
    var deleteOriginals by mutableStateOf(prefs.deleteOriginals); private set
    var moveNoticeSeen by mutableStateOf(prefs.moveNoticeSeen); private set
    class PendingDelete(val sender: IntentSender, val count: Int)
    var pendingDelete by mutableStateOf<PendingDelete?>(null); private set
    private var awaitingDelete = 0

    var calc by mutableStateOf(CalcState()); private set
    val history = mutableStateListOf<HistoryEntry>().apply { addAll(prefs.loadHistory()) }

    // Ans (last answer, exact when possible) and memory M for the calculator keys
    private var lastAnswer: Answer? = null
    private var lastAnswerText: String? = null
    var memory by mutableStateOf<Answer?>(null); private set

    private val reducer = CalcReducer({ angle }, { precision }, { Env(lastAnswer, memory) })

    // ---- keypad ----
    fun onDigit(c: Char) { calc = reducer.digit(calc, c) }
    fun onDecimal() { calc = reducer.decimal(calc) }
    fun onOperator(c: Char) { calc = reducer.operator(calc, c) }
    fun onParen() { calc = reducer.paren(calc) }
    fun onFunction(token: String) { calc = reducer.function(calc, token) }
    fun onConstant(c: String) { calc = reducer.constant(calc, c) }
    fun onPostfix(c: Char) { calc = reducer.postfix(calc, c) }
    fun onSquare() { calc = reducer.square(calc) }
    fun onCube() { calc = reducer.cube(calc) }
    fun onTenPower() { calc = reducer.tenPower(calc) }
    fun onEPower() { calc = reducer.ePower(calc) }
    fun onExp() { calc = reducer.exp(calc) }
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
        val prevAns = lastAnswerText
        val prevMem = memory?.let { NumberFormatter.format(it.value, precision) }
        val r = reducer.equals(calc)
        calc = r.state
        r.answer?.let { lastAnswer = it; lastAnswerText = r.state.expression }
        // History keeps the real numbers, not the words Ans and M
        r.record?.let { addHistory(it.first.replace("Ans", prevAns ?: "0").replace("M", prevMem ?: "0"), it.second) }
    }

    // ---- Ans and memory keys ----
    fun onAns() { calc = reducer.constant(calc, "Ans") }
    fun onMemRecall() { calc = reducer.constant(calc, "M") }
    fun onMemClear() { memory = null }
    fun onMemAdd() = memoryStep(+1)
    fun onMemSub() = memoryStep(-1)

    /** M+ / M−: add or subtract what is on the display (the result, or the live value of the expression) to the memory. */
    private fun memoryStep(sign: Int) {
        val e = calc.expression
        if (e.isEmpty()) return
        val a = try {
            val ev = Evaluator.evaluate(e, angle, Env(lastAnswer, memory))
            Answer(ev.value, ev.exact)
        } catch (ex: CalcException) {
            return
        }
        val m = memory ?: Answer(0.0, Rational.ZERO)
        val exact = if (m.exact != null && a.exact != null) (if (sign > 0) m.exact.add(a.exact) else m.exact.sub(a.exact)) else null
        memory = Answer(exact?.toDouble() ?: (m.value + sign * a.value), exact)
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
        cancelSafeSetup()
        safeMessage = null
        pendingDelete = null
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

    /**
     * Copies the chosen files into the encrypted vault. With "delete originals" on, every copy is first verified (decrypted and
     * hash-compared), Safe Copy is brought up to date if it is on, and only then are the originals deleted.
     */
    fun importUris(uris: List<Uri>, kind: VaultKind) {
        endExternal()
        if (uris.isEmpty()) return
        val move = deleteOriginals
        viewModelScope.launch {
            var ok = 0
            var failed = 0
            val stored = mutableListOf<Uri>()
            for ((i, u) in uris.withIndex()) {
                vaultBusy = "Encrypting ${i + 1} of ${uris.size}…"
                try {
                    withContext(Dispatchers.IO) { vault.import(u, kind, verify = move) }
                    ok++
                    stored += u
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failed++
                }
            }
            refreshVault()
            var safeOk = true
            if (ok > 0 && safeEnabled) {
                while (safeBusy != null) delay(200)
                vaultBusy = "Updating Safe Copy…"
                safeOk = syncSafeNow()
            }
            val msg = StringBuilder("$ok added")
            if (failed > 0) msg.append(", $failed failed (those originals were not touched)")
            if (ok > 0) {
                when {
                    !move -> msg.append(". The originals are still on your phone.")
                    !safeOk -> msg.append(". Originals were NOT deleted because Safe Copy could not be updated. Fix Safe Copy, then delete them yourself.")
                    else -> {
                        vaultBusy = "Removing originals…"
                        msg.append(". ").append(removeOriginals(stored))
                    }
                }
            }
            vaultBusy = null
            vaultMessage = msg.toString()
        }
    }

    private suspend fun removeOriginals(uris: List<Uri>): String {
        val plan = withContext(Dispatchers.IO) { remover.plan(uris) }
        val parts = mutableListOf<String>()
        var failed = plan.unsupported
        if (plan.docUris.isNotEmpty()) {
            val (d, f) = withContext(Dispatchers.IO) { remover.deleteDocs(plan.docUris) }
            if (d > 0) parts += "$d original(s) deleted"
            failed += f
        }
        if (plan.mediaUris.isNotEmpty()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val sender = withContext(Dispatchers.IO) { remover.createDeleteRequest(plan.mediaUris) }
                if (sender != null) {
                    pendingDelete = PendingDelete(sender, plan.mediaUris.size)
                    parts += "please confirm deleting ${plan.mediaUris.size} original(s) from your gallery"
                } else {
                    failed += plan.mediaUris.size
                }
            } else {
                val (d, f) = withContext(Dispatchers.IO) { remover.deleteMediaDirect(plan.mediaUris) }
                if (d > 0) parts += "$d original(s) deleted"
                failed += f
            }
        }
        if (failed > 0) parts += "$failed original(s) could not be deleted automatically: delete them yourself in your gallery or Files app"
        return parts.joinToString("; ").replaceFirstChar { it.uppercase() } + "."
    }

    fun consumePendingDelete() {
        awaitingDelete = pendingDelete?.count ?: 0
        pendingDelete = null
    }

    fun onOriginalsDeleteResult(deleted: Boolean) {
        endExternal()
        vaultMessage = if (deleted) {
            "$awaitingDelete original(s) deleted from your gallery. Your hidden copies are in the vault."
        } else {
            "The originals were not deleted (you declined). Your hidden copies are safe in the vault; delete the originals yourself when you are ready."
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
            withContext(Dispatchers.IO) {
                runCatching { vault.delete(id) }
                if (safeEnabled) prefs.safeTreeUri?.let { u -> runCatching { safe.deleteRemote(Uri.parse(u), id) } }
            }
            thumbCache.remove(id)
            refreshVault()
        }
    }

    /** Blocking (opens the file and reads its header): call from Dispatchers.IO. The caller must close the returned source. */
    fun openVideo(id: String): VaultMediaSource = VaultMediaSource(vault.openRandomAccess(id))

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
    fun updateDeleteOriginals(v: Boolean) { deleteOriginals = v; prefs.deleteOriginals = v }
    fun markMoveNoticeSeen() { moveNoticeSeen = true; prefs.moveNoticeSeen = true }

    // ---- Safe Copy ----
    fun dismissSafeMessage() { safeMessage = null }

    private fun safeError(e: Exception): String = when (e) {
        is VaultException -> e.message ?: "Safe Copy failed."
        is CryptoException -> e.message ?: "Safe Copy failed."
        is SecurityException -> "Access to the folder was lost. Choose the folder again."
        is IOException -> "Could not read or write the safe folder."
        else -> "Something went wrong."
    }

    private fun wrongCodeText(entered: RecoveryCode.Kind, folder: RecoveryCode.Kind?): String = when {
        folder != null && folder != entered ->
            if (folder == RecoveryCode.Kind.NUMERIC) "This Safe Copy uses a short number code (6 to 10 digits), but you entered a long letters-and-digits code."
            else "This Safe Copy uses the long 32-character code, but you entered a short number."
        entered == RecoveryCode.Kind.STRONG -> "Wrong recovery code. Check look-alike characters: 5 and S, 2 and Z, 8 and B, 6 and G, 0 and D."
        else -> "Wrong code. Check every digit."
    }

    /** Step 1: the user picked a folder. Nothing is written yet; next the user chooses which kind of recovery code to use. */
    fun startSafeSetup(tree: Uri) {
        endExternal()
        viewModelScope.launch {
            safeBusy = "Checking the folder…"
            try {
                val hasBackup = withContext(Dispatchers.IO) {
                    safe.persist(tree)
                    safe.readVerifier(tree) != null
                }
                if (hasBackup) safeMessage = "This folder already contains a Safe Copy. Choose an empty folder, or use Restore."
                else safeSetupFolder = tree
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                safeMessage = safeError(e)
            }
            safeBusy = null
        }
    }

    /**
     * Step 2: make the recovery code. STRONG = 32 random characters. NUMERIC = 6 to 10 digits: [typed] is the user's own number,
     * or null/empty to let the app generate one of [length] digits. Nothing is written until the user confirms (step 3).
     */
    fun prepareSafeCode(kind: RecoveryCode.Kind, length: Int, typed: String?) {
        val tree = safeSetupFolder ?: return
        if (safeBusy != null) return
        val own = typed?.filter { it in '0'..'9' } ?: ""
        if (kind == RecoveryCode.Kind.NUMERIC && own.isNotEmpty()) {
            if (own.length !in RecoveryCode.NUMERIC_MIN..RecoveryCode.NUMERIC_MAX) { safeMessage = "Use 6 to 10 digits."; return }
            if (RecoveryCode.isWeakNumeric(own)) {
                safeMessage = "That number is too easy to guess (repeated digits, a simple sequence or a very common number). Choose another, or let the app generate one."
                return
            }
        }
        safeBusy = "Preparing… (this takes a few seconds)"
        viewModelScope.launch {
            try {
                val made = withContext(Dispatchers.Default) {
                    val code = when {
                        kind == RecoveryCode.Kind.STRONG -> RecoveryCode.generate()
                        own.isNotEmpty() -> own
                        else -> RecoveryCode.generateNumeric(length.coerceIn(RecoveryCode.NUMERIC_MIN, RecoveryCode.NUMERIC_MAX))
                    }
                    val v = RecoveryCode.makeVerifierFile(code, kind)
                    Triple(code, v.first, v.second)
                }
                pending = PendingSetup(tree, made.first, made.third, made.second)
                recoveryCodeShown = RecoveryCode.display(made.first, kind)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                safeMessage = safeError(e)
            }
            safeBusy = null
        }
    }

    fun cancelSafeSetup() {
        pending?.key?.fill(0)
        pending = null
        recoveryCodeShown = null
        safeSetupFolder = null
    }

    /** Step 3: the user retyped the code from their note. Turns Safe Copy on and copies existing items. */
    fun confirmSafeSetup(typed: String) {
        val p = pending ?: return
        if (safeBusy != null) return
        if (RecoveryCode.parseInput(typed)?.code != p.code) {
            safeMessage = "The code you typed does not match the code shown. Compare it with your note and try again."
            return
        }
        safeBusy = "Turning on…"
        pending = null // a second tap can no longer start a second run
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    safe.writeVerifier(p.tree, p.verifier)
                    prefs.saveSafe(p.tree.toString(), KeystoreCipher.encrypt(p.key))
                }
                p.key.fill(0)
                recoveryCodeShown = null
                safeSetupFolder = null
                safeEnabled = true
                safeBusy = null
                syncSafe()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                pending = p // let the user try again
                safeBusy = null
                safeMessage = safeError(e)
            }
        }
    }

    /** Copies new items to the safe folder and waits for it. True if Safe Copy is off or everything is copied. */
    private suspend fun syncSafeNow(): Boolean {
        if (!safeEnabled) return true
        val tree = prefs.safeTreeUri?.let { Uri.parse(it) } ?: return false
        safeBusy = "Checking…"
        var note: String
        var success = false
        try {
            val key = prefs.safeKey() ?: throw VaultException("The Safe Copy key is missing. Turn Safe Copy off and on again.")
            val n = withContext(Dispatchers.IO) { safe.sync(tree, key) { i, total -> safeBusy = "Copying $i of $total…" } }
            key.fill(0)
            note = if (n > 0) "$n item(s) copied to the safe folder." else "Everything is already copied."
            success = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            note = safeError(e)
        }
        safeBusy = null
        safeMessage = note
        refreshSafeStatus()
        return success
    }

    fun syncSafe() {
        if (!safeEnabled) return
        if (safeBusy != null) { resync = true; return }
        viewModelScope.launch {
            syncSafeNow()
            if (resync) { resync = false; syncSafe() }
        }
    }

    fun refreshSafeStatus() {
        val tree = prefs.safeTreeUri?.let { Uri.parse(it) } ?: return
        viewModelScope.launch {
            try {
                val st = withContext(Dispatchers.IO) { safe.status(tree) }
                safeFolderName = st.folderName
                safeLocalCount = st.local
                safeProtectedCount = st.protectedCount
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                safeMessage = safeError(e)
            }
        }
    }

    /** Stops copying. Files already in the folder stay there. */
    fun turnOffSafe() {
        prefs.clearSafe()
        safeEnabled = false
        safeFolderName = null
        safeMessage = "Safe Copy is off. Files already in the folder stay there, but new items will not be copied."
    }

    private val invalidCodeText = "That is not a valid recovery code. It is 32 letters and digits, or 6 to 10 digits."

    /** Tests a recovery code against the safe folder and this phone's stored key, without changing anything. */
    fun checkRecoveryCode(input: String) {
        val parsed = RecoveryCode.parseInput(input)
        if (parsed == null) { safeMessage = invalidCodeText; return }
        val tree = prefs.safeTreeUri?.let { Uri.parse(it) } ?: return
        viewModelScope.launch {
            safeBusy = if (parsed.kind == RecoveryCode.Kind.NUMERIC) "Checking… (a few seconds)" else "Checking…"
            var note: String
            try {
                note = withContext(Dispatchers.IO) {
                    val verifier = safe.readVerifier(tree) ?: throw VaultException("The recovery file is missing from the safe folder.")
                    val folderKind = RecoveryCode.verifierKind(verifier)
                    when (val r = RecoveryCode.checkVerifierFile(parsed.code, verifier)) {
                        is RecoveryCode.VerifierCheck.Ok -> {
                            val stored = prefs.safeKey()
                            val same = stored != null && stored.contentEquals(r.key)
                            r.key.fill(0)
                            stored?.fill(0)
                            if (same) "This recovery code is CORRECT. You can use it to restore."
                            else "The code matches the folder, but this phone's saved key is different. Turn Safe Copy off and on again with a new folder."
                        }
                        RecoveryCode.VerifierCheck.WrongCode -> "This code does NOT match. " + wrongCodeText(parsed.kind, folderKind)
                        RecoveryCode.VerifierCheck.Damaged ->
                            "The recovery file in the safe folder is damaged (${verifier.size} bytes, expected ${RecoveryCode.EXPECTED_SIZES})."
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                note = safeError(e)
            }
            safeBusy = null
            safeMessage = note
        }
    }

    /** After reinstalling: brings items back from a Safe Copy folder using the recovery code. */
    fun restoreFromFolder(tree: Uri, codeInput: String) {
        val parsed = RecoveryCode.parseInput(codeInput)
        if (parsed == null) { safeMessage = invalidCodeText; return }
        viewModelScope.launch {
            safeBusy = if (parsed.kind == RecoveryCode.Kind.NUMERIC) "Checking code… (a few seconds)" else "Checking code…"
            var note: String
            try {
                val (ok, bad, corrected) = withContext(Dispatchers.IO) {
                    safe.persist(tree)
                    val verifier = safe.readVerifier(tree) ?: throw VaultException("No Safe Copy found in this folder.")
                    val folderKind = RecoveryCode.verifierKind(verifier)
                    var found: ByteArray? = when (val r = RecoveryCode.checkVerifierFile(parsed.code, verifier)) {
                        is RecoveryCode.VerifierCheck.Ok -> r.key
                        RecoveryCode.VerifierCheck.Damaged ->
                            throw VaultException("The recovery file in this folder is damaged (${verifier.size} bytes, expected ${RecoveryCode.EXPECTED_SIZES}).")
                        RecoveryCode.VerifierCheck.WrongCode -> null
                    }
                    var fixed = false
                    if (found == null && parsed.kind == RecoveryCode.Kind.STRONG && folderKind == RecoveryCode.Kind.STRONG) {
                        // Often one look-alike character was misread when copying the code (5/S, 2/Z, 8/B, 6/G, 0/D).
                        val fixes = RecoveryCode.candidateFixes(parsed.code)
                        for ((i, c) in fixes.withIndex()) {
                            safeBusy = "Trying to correct a misread character ${i + 1} of ${fixes.size}…"
                            val r = RecoveryCode.checkVerifierFile(c, verifier)
                            if (r is RecoveryCode.VerifierCheck.Ok) { found = r.key; fixed = true; break }
                        }
                    }
                    val key = found ?: throw VaultException(wrongCodeText(parsed.kind, folderKind))
                    val res = safe.restore(tree, key) { i, total -> safeBusy = "Restoring $i of $total…" }
                    prefs.saveSafe(tree.toString(), KeystoreCipher.encrypt(key))
                    key.fill(0)
                    Triple(res.first, res.second, fixed)
                }
                safeEnabled = true
                note = "Restored $ok item(s)" + (if (bad > 0) ", $bad could not be restored" else "") +
                    (if (corrected) ". One look-alike character in your code was corrected, so check your note" else "") +
                    ". Safe Copy is on again."
                refreshVault()
                refreshSafeStatus()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                note = safeError(e)
            }
            safeBusy = null
            safeMessage = note
        }
    }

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
    fun updateShowFraction(v: Boolean) { showFractionForm = v; prefs.showFractionForm = v }
    fun updateShowScientific(v: Boolean) { showScientificForm = v; prefs.showScientificForm = v }
}
