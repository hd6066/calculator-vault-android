package com.calculator.app.data

import android.content.Context
import com.calculator.app.calc.AngleUnit
import com.calculator.app.calc.HistoryEntry
import com.calculator.app.ui.theme.ThemeMode
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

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

    var identityName: String
        get() = sp.getString("identity", "My Vault") ?: "My Vault"
        set(v) { sp.edit().putString("identity", v).apply() }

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
