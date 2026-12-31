package com.caudal.emmanuelmx.widget

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.glance.appwidget.updateAll
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.flow.first

private val Context.widgetDataStore: DataStore<Preferences> by preferencesDataStore(name = "caudal_widget")

data class WidgetTransactionItem(
    val title: String,
    val amountCents: Long,
    val isIncome: Boolean,
    val isTransfer: Boolean
)

data class WidgetSnapshot(
    val safeToSpendCents: Long = 0L,
    val todayIncomeCents: Long = 0L,
    val todayExpenseCents: Long = 0L,
    val monthIncomeCents: Long = 0L,
    val monthExpenseCents: Long = 0L,
    val monthNetCents: Long = 0L,
    val currencySymbol: String = "$",
    val hideBalances: Boolean = false,
    val recentTransactions: List<WidgetTransactionItem> = emptyList(),
    val updatedAtMillis: Long = 0L
)

object WidgetDataStore {
    private val KEY_SNAPSHOT = stringPreferencesKey("widget_snapshot_json")

    suspend fun saveAndRefresh(context: Context, snapshot: WidgetSnapshot) {
        context.widgetDataStore.edit { prefs ->
            prefs[KEY_SNAPSHOT] = encode(snapshot)
        }
        runCatching { CaudalGlanceWidget().updateAll(context) }
    }

    suspend fun load(context: Context): WidgetSnapshot {
        val raw = context.widgetDataStore.data.first()[KEY_SNAPSHOT] ?: return WidgetSnapshot()
        return decode(raw)
    }

    /**
     * Removes any cached financial snapshot from the widget DataStore and refreshes
     * the widgets so a previous session's data (balances, recent transaction notes)
     * never lingers on the home screen after sign-out.
     */
    suspend fun clear(context: Context) {
        context.widgetDataStore.edit { prefs -> prefs.remove(KEY_SNAPSHOT) }
        runCatching { CaudalGlanceWidget().updateAll(context) }
    }

    fun encode(snapshot: WidgetSnapshot): String {
        val arr = JSONArray()
        snapshot.recentTransactions.take(3).forEach { item ->
            arr.put(
                JSONObject()
                    .put("title", item.title)
                    .put("amountCents", item.amountCents)
                    .put("isIncome", item.isIncome)
                    .put("isTransfer", item.isTransfer)
            )
        }
        return JSONObject()
            .put("safeToSpendCents", snapshot.safeToSpendCents)
            .put("todayIncomeCents", snapshot.todayIncomeCents)
            .put("todayExpenseCents", snapshot.todayExpenseCents)
            .put("monthIncomeCents", snapshot.monthIncomeCents)
            .put("monthExpenseCents", snapshot.monthExpenseCents)
            .put("monthNetCents", snapshot.monthNetCents)
            .put("currencySymbol", snapshot.currencySymbol)
            .put("hideBalances", snapshot.hideBalances)
            .put("updatedAtMillis", snapshot.updatedAtMillis)
            .put("recent", arr)
            .toString()
    }

    fun decode(raw: String): WidgetSnapshot = runCatching {
        val obj = JSONObject(raw)
        val arr = obj.optJSONArray("recent") ?: JSONArray()
        val recent = mutableListOf<WidgetTransactionItem>()
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            recent.add(
                WidgetTransactionItem(
                    title = item.optString("title"),
                    amountCents = item.optLong("amountCents"),
                    isIncome = item.optBoolean("isIncome"),
                    isTransfer = item.optBoolean("isTransfer")
                )
            )
        }
        WidgetSnapshot(
            safeToSpendCents = obj.optLong("safeToSpendCents"),
            todayIncomeCents = obj.optLong("todayIncomeCents"),
            todayExpenseCents = obj.optLong("todayExpenseCents"),
            monthIncomeCents = obj.optLong("monthIncomeCents"),
            monthExpenseCents = obj.optLong("monthExpenseCents"),
            monthNetCents = obj.optLong("monthNetCents"),
            currencySymbol = obj.optString("currencySymbol", "$"),
            hideBalances = obj.optBoolean("hideBalances", false),
            recentTransactions = recent,
            updatedAtMillis = obj.optLong("updatedAtMillis")
        )
    }.getOrDefault(WidgetSnapshot())
}
