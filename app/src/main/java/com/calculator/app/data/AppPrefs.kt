package com.calculator.app.data

import android.content.Context
import com.calculator.app.calc.AngleUnit
import com.calculator.app.calc.HistoryEntry
import com.calculator.app.ui.theme.ThemeMode
import com.calculator.app.vault.KeystoreCipher
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.Base64

/** Phase 0-3 storage: SharedPreferences. Phase 4 migrates history to Room and settings to DataStore. */
class AppPrefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("calculator_prefs", Context.MODE_PRIVATE)

    private inline fun <reified E : Enum<E>> enumOr(key: String, default: E): E =
        runCatching { enumValueOf<E>(sp.getString(key, default.name) ?: default.name) }.getOrDefault(default)

    var themeMode: ThemeMode
        get() = enumOr("theme", ThemeMode.DARK)
        set(v) { sp.edit().putString("theme", v.name).apply() }

    var angle: AngleUnit
        get() = enumOr("angle", AngleUnit.DEG)
        set(v) { sp.edit().putString("angle", v.name).apply() }

    var precision: Int
        get() = sp.getInt("precision", 12).coerceIn(6, 15)
        set(v) { sp.edit().putInt("precision", v).apply() }

    var haptics: Boolean
        get() = sp.getBoolean("haptics", true)
        set(v) { sp.edit().putBoolean("haptics", v).apply() }

    var showFractionForm: Boolean
        get() = sp.getBoolean("show_fraction", true)
        set(v) { sp.edit().putBoolean("show_fraction", v).apply() }

    var showScientificForm: Boolean
        get() = sp.getBoolean("show_scientific", true)
        set(v) { sp.edit().putBoolean("show_scientific", v).apply() }

    /** "Hide = move": delete the originals after they are safely stored. */
    var deleteOriginals: Boolean
        get() = sp.getBoolean("delete_originals", true)
        set(v) { sp.edit().putBoolean("delete_originals", v).apply() }

    var moveNoticeSeen: Boolean
        get() = sp.getBoolean("move_notice_seen", false)
        set(v) { sp.edit().putBoolean("move_notice_seen", v).apply() }

    var secureScreen: Boolean
        get() = sp.getBoolean("secure_screen", true)
        set(v) { sp.edit().putBoolean("secure_screen", v).apply() }

    // Safe Copy: folder (persisted SAF URI) and the recovery-derived key, wrapped by the Keystore. The recovery code itself is never stored.
    val safeEnabled: Boolean get() = sp.contains("safe_tree") && sp.contains("safe_key")
    val safeTreeUri: String? get() = sp.getString("safe_tree", null)

    fun saveSafe(tree: String, wrappedKey: ByteArray) {
        sp.edit().putString("safe_tree", tree).putString("safe_key", Base64.getEncoder().encodeToString(wrappedKey)).apply()
    }

    fun safeKey(): ByteArray? = sp.getString("safe_key", null)?.let { KeystoreCipher.decrypt(Base64.getDecoder().decode(it)) }

    fun clearSafe() { sp.edit().remove("safe_tree").remove("safe_key").apply() }

    // Secret calculator code: only a salted hash is stored, never the code itself.
    val vaultCodeSet: Boolean get() = sp.contains("vc_hash") && sp.contains("vc_salt")

    fun saveVaultCode(code: String) {
        val salt = CodeHasher.newSalt()
        val hash = CodeHasher.hash(code, salt)
        val enc = Base64.getEncoder()
        sp.edit().putString("vc_salt", enc.encodeToString(salt)).putString("vc_hash", enc.encodeToString(hash)).apply()
    }

    fun verifyVaultCode(code: String): Boolean {
        val salt = sp.getString("vc_salt", null) ?: return false
        val hash = sp.getString("vc_hash", null) ?: return false
        return try {
            val dec = Base64.getDecoder()
            CodeHasher.matches(code, dec.decode(salt), dec.decode(hash))
        } catch (e: IllegalArgumentException) {
            false
        }
    }

    fun loadHistory(): List<HistoryEntry> = try {
        val arr = JSONArray(sp.getString("history", "[]"))
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            HistoryEntry(
                id = o.getLong("id"),
                expression = o.getString("e"),
                result = o.getString("r"),
                angle = runCatching { AngleUnit.valueOf(o.getString("a")) }.getOrDefault(AngleUnit.DEG),
                timestamp = o.getLong("t"),
            )
        }
    } catch (e: JSONException) {
        emptyList()
    }

    fun saveHistory(list: List<HistoryEntry>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject().put("id", it.id).put("e", it.expression).put("r", it.result)
                    .put("a", it.angle.name).put("t", it.timestamp)
            )
        }
        sp.edit().putString("history", arr.toString()).apply()
    }
}
