package com.kishan.trackeasy.widget

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject

object WidgetPreferenceKeys {
    // Legacy theme keys (per widget class — kept for backward compat)
    val BALANCE_WIDGET_THEME  = stringPreferencesKey("widget_balance_theme")
    val BUDGET_WIDGET_THEME   = stringPreferencesKey("widget_budget_theme")
    val QUICK_WIDGET_THEME    = stringPreferencesKey("widget_quick_theme")

    // Cached data
    val CACHED_SNAPSHOT       = stringPreferencesKey("widget_cached_snapshot")
    val CACHE_TIMESTAMP       = longPreferencesKey("widget_cache_timestamp")

    // Per-instance config keys (appWidgetId appended)
    fun themeKey(appWidgetId: Int)        = stringPreferencesKey("cfg_theme_$appWidgetId")
    fun bgEnabledKey(appWidgetId: Int)    = stringPreferencesKey("cfg_bg_enabled_$appWidgetId")
    fun bgAlphaKey(appWidgetId: Int)      = floatPreferencesKey("cfg_bg_alpha_$appWidgetId")
    fun cornerKey(appWidgetId: Int)       = intPreferencesKey("cfg_corner_$appWidgetId")
}

val Context.widgetDataStore by preferencesDataStore(name = "widget_prefs")

/** Per-instance widget configuration */
data class WidgetInstanceConfig(
    val theme: String = "system",
    val backgroundEnabled: Boolean = true,
    val backgroundAlpha: Float = 1.0f,
    val cornerRadiusDp: Int = 16
)

class WidgetPreferences(private val context: Context) {

    private val dataStore = context.widgetDataStore

    // ── Per-widget-class theme (legacy) ──
    suspend fun getWidgetTheme(key: Preferences.Key<String>): String {
        return dataStore.data.map { it[key] ?: "system" }.first()
    }

    suspend fun setWidgetTheme(key: Preferences.Key<String>, theme: String) {
        dataStore.edit { it[key] = theme }
    }

    // ── Per-instance configuration ──
    suspend fun getInstanceConfig(appWidgetId: Int): WidgetInstanceConfig {
        val prefs = dataStore.data.first()
        return WidgetInstanceConfig(
            theme = prefs[WidgetPreferenceKeys.themeKey(appWidgetId)] ?: "system",
            backgroundEnabled = (prefs[WidgetPreferenceKeys.bgEnabledKey(appWidgetId)] ?: "true") == "true",
            backgroundAlpha = prefs[WidgetPreferenceKeys.bgAlphaKey(appWidgetId)] ?: 1.0f,
            cornerRadiusDp = prefs[WidgetPreferenceKeys.cornerKey(appWidgetId)] ?: 16
        )
    }

    suspend fun saveInstanceConfig(appWidgetId: Int, config: WidgetInstanceConfig) {
        dataStore.edit { prefs ->
            prefs[WidgetPreferenceKeys.themeKey(appWidgetId)] = config.theme
            prefs[WidgetPreferenceKeys.bgEnabledKey(appWidgetId)] = if (config.backgroundEnabled) "true" else "false"
            prefs[WidgetPreferenceKeys.bgAlphaKey(appWidgetId)] = config.backgroundAlpha
            prefs[WidgetPreferenceKeys.cornerKey(appWidgetId)] = config.cornerRadiusDp
        }
    }

    suspend fun deleteInstanceConfig(appWidgetId: Int) {
        dataStore.edit { prefs ->
            prefs.remove(WidgetPreferenceKeys.themeKey(appWidgetId))
            prefs.remove(WidgetPreferenceKeys.bgEnabledKey(appWidgetId))
            prefs.remove(WidgetPreferenceKeys.bgAlphaKey(appWidgetId))
            prefs.remove(WidgetPreferenceKeys.cornerKey(appWidgetId))
        }
    }

    // ── Snapshot caching ──
    suspend fun cacheSnapshot(snapshot: WidgetDataRepository.WidgetSnapshot) {
        val json = snapshotToJson(snapshot)
        dataStore.edit {
            it[WidgetPreferenceKeys.CACHED_SNAPSHOT] = json
            it[WidgetPreferenceKeys.CACHE_TIMESTAMP] = System.currentTimeMillis()
        }
    }

    suspend fun getCachedSnapshot(): WidgetDataRepository.WidgetSnapshot? {
        val json = dataStore.data.map { it[WidgetPreferenceKeys.CACHED_SNAPSHOT] }.first()
        return json?.let { jsonToSnapshot(it) }
    }

    fun isCacheStale(maxAgeMs: Long = 15 * 60 * 1000L): Boolean {
        return try {
            val ts = runBlocking {
                dataStore.data.map { it[WidgetPreferenceKeys.CACHE_TIMESTAMP] ?: 0L }.first()
            }
            System.currentTimeMillis() - ts > maxAgeMs
        } catch (_: Exception) { true }
    }

    // ── JSON serialization ──
    private fun snapshotToJson(s: WidgetDataRepository.WidgetSnapshot): String {
        val obj = JSONObject()
        obj.put("balance", s.balance)
        obj.put("currency", s.currency)
        obj.put("currencySymbol", s.currencySymbol)
        obj.put("walletName", s.walletName)
        obj.put("todayExpense", s.todayExpense)
        obj.put("todayIncome", s.todayIncome)
        obj.put("monthExpense", s.monthExpense)
        obj.put("monthIncome", s.monthIncome)
        obj.put("walletColorHex", s.walletColorHex)
        obj.put("lastUpdated", s.lastUpdated)
        obj.put("isLoggedIn", s.isLoggedIn)
        val budArr = JSONArray()
        s.topBudgets.forEach { b ->
            val bo = JSONObject()
            bo.put("category", b.category)
            bo.put("limitAmount", b.limitAmount)
            bo.put("spentAmount", b.spentAmount)
            bo.put("percentUsed", b.percentUsed)
            bo.put("isOver", b.isOver)
            budArr.put(bo)
        }
        obj.put("budgets", budArr)
        s.topGoal?.let { g ->
            val go = JSONObject()
            go.put("title", g.title)
            go.put("targetAmount", g.targetAmount)
            go.put("currentAmount", g.currentAmount)
            go.put("progress", g.progress)
            obj.put("topGoal", go)
        }
        return obj.toString()
    }

    private fun jsonToSnapshot(json: String): WidgetDataRepository.WidgetSnapshot? {
        return try {
            val obj = JSONObject(json)
            val budArr = obj.optJSONArray("budgets")
            val budgets = mutableListOf<WidgetDataRepository.BudgetItem>()
            if (budArr != null) {
                for (i in 0 until budArr.length()) {
                    val b = budArr.getJSONObject(i)
                    budgets.add(
                        WidgetDataRepository.BudgetItem(
                            b.getString("category"), b.getDouble("limitAmount"),
                            b.getDouble("spentAmount"), b.getDouble("percentUsed"), b.getBoolean("isOver")
                        )
                    )
                }
            }
            val goalObj = obj.optJSONObject("topGoal")
            val goal = goalObj?.let {
                WidgetDataRepository.GoalItem(
                    it.getString("title"), it.getDouble("targetAmount"),
                    it.getDouble("currentAmount"), it.getDouble("progress")
                )
            }
            WidgetDataRepository.WidgetSnapshot(
                balance = obj.getDouble("balance"),
                currency = obj.optString("currency", "INR"),
                currencySymbol = obj.optString("currencySymbol", "₹"),
                walletName = obj.optString("walletName", "Wallet"),
                todayExpense = obj.getDouble("todayExpense"),
                todayIncome = obj.getDouble("todayIncome"),
                monthExpense = obj.getDouble("monthExpense"),
                monthIncome = obj.getDouble("monthIncome"),
                topBudgets = budgets,
                topGoal = goal,
                lastUpdated = obj.getLong("lastUpdated"),
                isLoggedIn = obj.getBoolean("isLoggedIn"),
                walletColorHex = obj.optString("walletColorHex", "#FF9800")
            )
        } catch (_: Exception) { null }
    }
}
