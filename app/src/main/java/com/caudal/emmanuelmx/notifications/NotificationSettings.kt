package com.caudal.emmanuelmx.notifications

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.caudal.emmanuelmx.data.FormatUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

private val Context.notificationDataStore: DataStore<Preferences> by preferencesDataStore(name = "caudal_notifications")

data class NotificationPreferences(
    val masterEnabled: Boolean = true,
    val debtReminders: Boolean = true,
    val recurringReminders: Boolean = true,
    val budgetAlerts: Boolean = true,
    val goalReminders: Boolean = true,
    val safeDayReminder: Boolean = true,
    /** F3.1: weekly summary delivered every Sunday evening. */
    val weeklySummary: Boolean = true
)

data class CachedReminderDebt(
    val name: String,
    val remainingCents: Long,
    val dueDayOfMonth: Int
)

data class CachedReminderBill(
    val title: String,
    val amountCents: Long,
    val nextDueMillis: Long
)

data class CachedReminderBudget(
    val categoryLabel: String,
    val spentCents: Long,
    val limitCents: Long
)

data class CachedReminderGoal(
    val name: String,
    val currentCents: Long,
    val targetCents: Long,
    val targetDateMillis: Long?
)

data class CachedReminderSnapshot(
    val currencySymbol: String = "$",
    val hideBalances: Boolean = false,
    val flagSecureEnabled: Boolean = false,
    val todayExpenseCount: Int = 0,
    /** F3.1: rolling 7-day totals feeding the Sunday weekly summary. */
    val weekIncomeCents: Long = 0L,
    val weekExpenseCents: Long = 0L,
    val debts: List<CachedReminderDebt> = emptyList(),
    val bills: List<CachedReminderBill> = emptyList(),
    val budgets: List<CachedReminderBudget> = emptyList(),
    val goals: List<CachedReminderGoal> = emptyList()
)

enum class ReminderChannel(val channelId: String) {
    DEBTS("caudal_debts"),
    RECURRING("caudal_recurring"),
    BUDGETS("caudal_budgets"),
    GOALS("caudal_goals"),
    SAFE_DAY("caudal_safe_day"),
    WEEKLY("caudal_weekly")
}

data class ReminderNotification(
    val id: Int,
    val channel: ReminderChannel,
    val title: String,
    val body: String
)

/**
 * Persists per-category notification preferences and a lightweight cached snapshot
 * so WorkManager can evaluate reminders in the background without keeping Firestore open.
 */
class NotificationStore(private val context: Context) {

    private object Keys {
        val MASTER = booleanPreferencesKey("notif_master")
        val DEBTS = booleanPreferencesKey("notif_debts")
        val RECURRING = booleanPreferencesKey("notif_recurring")
        val BUDGETS = booleanPreferencesKey("notif_budgets")
        val GOALS = booleanPreferencesKey("notif_goals")
        val SAFE_DAY = booleanPreferencesKey("notif_safe_day")
        val WEEKLY = booleanPreferencesKey("notif_weekly")
        val SNAPSHOT_JSON = stringPreferencesKey("notif_snapshot_json")
        val WEEKLY_LAST_WEEK = stringPreferencesKey("notif_weekly_last_week")
    }

    val preferences: Flow<NotificationPreferences> = context.notificationDataStore.data.map { p ->
        NotificationPreferences(
            masterEnabled = p[Keys.MASTER] ?: true,
            debtReminders = p[Keys.DEBTS] ?: true,
            recurringReminders = p[Keys.RECURRING] ?: true,
            budgetAlerts = p[Keys.BUDGETS] ?: true,
            goalReminders = p[Keys.GOALS] ?: true,
            safeDayReminder = p[Keys.SAFE_DAY] ?: true,
            weeklySummary = p[Keys.WEEKLY] ?: true
        )
    }

    suspend fun getPreferences(): NotificationPreferences = preferences.first()

    suspend fun updatePreferences(transform: (NotificationPreferences) -> NotificationPreferences) {
        val updated = transform(getPreferences())
        context.notificationDataStore.edit { p ->
            p[Keys.MASTER] = updated.masterEnabled
            p[Keys.DEBTS] = updated.debtReminders
            p[Keys.RECURRING] = updated.recurringReminders
            p[Keys.BUDGETS] = updated.budgetAlerts
            p[Keys.GOALS] = updated.goalReminders
            p[Keys.SAFE_DAY] = updated.safeDayReminder
            p[Keys.WEEKLY] = updated.weeklySummary
        }
    }

    /** Week key already delivered a weekly summary for (F3.1 dedup). */
    suspend fun getLastWeeklySummaryWeek(): String? =
        context.notificationDataStore.data.first()[Keys.WEEKLY_LAST_WEEK]

    suspend fun setLastWeeklySummaryWeek(weekKey: String) {
        context.notificationDataStore.edit { p -> p[Keys.WEEKLY_LAST_WEEK] = weekKey }
    }

    suspend fun saveSnapshot(snapshot: CachedReminderSnapshot) {
        context.notificationDataStore.edit { p ->
            p[Keys.SNAPSHOT_JSON] = encodeSnapshot(snapshot)
        }
    }

    suspend fun loadSnapshot(): CachedReminderSnapshot? {
        val raw = context.notificationDataStore.data.first()[Keys.SNAPSHOT_JSON] ?: return null
        return decodeSnapshot(raw)
    }

    /**
     * Drops the cached reminder snapshot (debt/bill/budget/goal names and amounts) so
     * background workers cannot leak a previous session's finances after sign-out.
     */
    suspend fun clearSnapshot() {
        context.notificationDataStore.edit { p -> p.remove(Keys.SNAPSHOT_JSON) }
    }

    companion object {
        fun encodeSnapshot(s: CachedReminderSnapshot): String {
            val root = JSONObject()
                .put("currencySymbol", s.currencySymbol)
                .put("hideBalances", s.hideBalances)
                .put("flagSecureEnabled", s.flagSecureEnabled)
                .put("todayExpenseCount", s.todayExpenseCount)
                .put("weekIncomeCents", s.weekIncomeCents)
                .put("weekExpenseCents", s.weekExpenseCents)

            val debtsArr = JSONArray()
            s.debts.forEach { d ->
                debtsArr.put(
                    JSONObject()
                        .put("name", d.name)
                        .put("remainingCents", d.remainingCents)
                        .put("dueDayOfMonth", d.dueDayOfMonth)
                )
            }
            root.put("debts", debtsArr)

            val billsArr = JSONArray()
            s.bills.forEach { b ->
                billsArr.put(
                    JSONObject()
                        .put("title", b.title)
                        .put("amountCents", b.amountCents)
                        .put("nextDueMillis", b.nextDueMillis)
                )
            }
            root.put("bills", billsArr)

            val budgetsArr = JSONArray()
            s.budgets.forEach { b ->
                budgetsArr.put(
                    JSONObject()
                        .put("categoryLabel", b.categoryLabel)
                        .put("spentCents", b.spentCents)
                        .put("limitCents", b.limitCents)
                )
            }
            root.put("budgets", budgetsArr)

            val goalsArr = JSONArray()
            s.goals.forEach { g ->
                goalsArr.put(
                    JSONObject()
                        .put("name", g.name)
                        .put("currentCents", g.currentCents)
                        .put("targetCents", g.targetCents)
                        .put("targetDateMillis", g.targetDateMillis ?: -1L)
                )
            }
            root.put("goals", goalsArr)
            return root.toString()
        }

        fun decodeSnapshot(raw: String): CachedReminderSnapshot? = runCatching {
            val root = JSONObject(raw)
            val debts = mutableListOf<CachedReminderDebt>()
            val dArr = root.optJSONArray("debts") ?: JSONArray()
            for (i in 0 until dArr.length()) {
                val o = dArr.getJSONObject(i)
                debts.add(
                    CachedReminderDebt(
                        name = o.optString("name"),
                        remainingCents = o.optLong("remainingCents"),
                        dueDayOfMonth = o.optInt("dueDayOfMonth")
                    )
                )
            }
            val bills = mutableListOf<CachedReminderBill>()
            val bArr = root.optJSONArray("bills") ?: JSONArray()
            for (i in 0 until bArr.length()) {
                val o = bArr.getJSONObject(i)
                bills.add(
                    CachedReminderBill(
                        title = o.optString("title"),
                        amountCents = o.optLong("amountCents"),
                        nextDueMillis = o.optLong("nextDueMillis")
                    )
                )
            }
            val budgets = mutableListOf<CachedReminderBudget>()
            val bgArr = root.optJSONArray("budgets") ?: JSONArray()
            for (i in 0 until bgArr.length()) {
                val o = bgArr.getJSONObject(i)
                budgets.add(
                    CachedReminderBudget(
                        categoryLabel = o.optString("categoryLabel"),
                        spentCents = o.optLong("spentCents"),
                        limitCents = o.optLong("limitCents")
                    )
                )
            }
            val goals = mutableListOf<CachedReminderGoal>()
            val gArr = root.optJSONArray("goals") ?: JSONArray()
            for (i in 0 until gArr.length()) {
                val o = gArr.getJSONObject(i)
                val targetDate = o.optLong("targetDateMillis", -1L).takeIf { it > 0L }
                goals.add(
                    CachedReminderGoal(
                        name = o.optString("name"),
                        currentCents = o.optLong("currentCents"),
                        targetCents = o.optLong("targetCents"),
                        targetDateMillis = targetDate
                    )
                )
            }
            CachedReminderSnapshot(
                currencySymbol = root.optString("currencySymbol", "$"),
                hideBalances = root.optBoolean("hideBalances", false),
                flagSecureEnabled = root.optBoolean("flagSecureEnabled", false),
                todayExpenseCount = root.optInt("todayExpenseCount", 0),
                weekIncomeCents = root.optLong("weekIncomeCents", 0L),
                weekExpenseCents = root.optLong("weekExpenseCents", 0L),
                debts = debts,
                bills = bills,
                budgets = budgets,
                goals = goals
            )
        }.getOrNull()

        /**
         * Stable week key for the weekly-summary dedup ("YYYY-'W'ww" ISO-style,
         * week starting Monday so Sunday belongs to the week being summarized).
         *
         * Uses the ISO week-YEAR correction (not the calendar year): the last days
         * of December can belong to week 1 of the next year and the first days of
         * January to the last week of the previous one — otherwise a Thursday and
         * the Sunday of the same week would land on different keys and the dedup
         * would silently break at year boundaries.
         */
        fun weekKeyFor(nowMillis: Long): String {
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                firstDayOfWeek = Calendar.MONDAY
                setMinimalDaysInFirstWeek(4)
            }
            val year = cal.get(Calendar.YEAR)
            val week = cal.get(Calendar.WEEK_OF_YEAR)
            val weekYear = when {
                cal.get(Calendar.MONTH) == Calendar.DECEMBER && week == 1 -> year + 1
                cal.get(Calendar.MONTH) == Calendar.JANUARY && week >= 52 -> year - 1
                else -> year
            }
            return "$weekYear-W${"%02d".format(week)}"
        }

        /**
         * Pure-JVM reminder evaluator respecting user toggles and privacy masking
         * (`hideBalances` or `flagSecureEnabled` suppresses all currency figures).
         * [lastWeeklySummaryWeek] dedups the Sunday summary (one per week).
         */
        fun evaluateReminders(
            snapshot: CachedReminderSnapshot,
            prefs: NotificationPreferences,
            nowMillis: Long = System.currentTimeMillis(),
            lastWeeklySummaryWeek: String? = null
        ): List<ReminderNotification> {
            if (!prefs.masterEnabled) return emptyList()
            val maskAmounts = snapshot.hideBalances || snapshot.flagSecureEnabled
            val formatAmount: (Long) -> String = { cents ->
                if (maskAmounts) "••••" else FormatUtils.formatMoney(cents, snapshot.currencySymbol, decimals = 0)
            }
            val alerts = mutableListOf<ReminderNotification>()
            val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
            val tomorrowCal = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                add(Calendar.DAY_OF_MONTH, 1)
            }
            val tomorrowDay = tomorrowCal.get(Calendar.DAY_OF_MONTH)
            val daysInTomorrowsMonth = tomorrowCal.getActualMaximum(Calendar.DAY_OF_MONTH)
            // Due-days 29–31 do not exist in shorter months (e.g. February):
            // clamp to the month length so the reminder fires on the last day
            // instead of being silently skipped.
            val effectiveTomorrowDay = tomorrowDay
            val oneDayMs = 86_400_000L

            if (prefs.debtReminders) {
                snapshot.debts
                    .filter { debt ->
                        debt.remainingCents > 0L &&
                            debt.dueDayOfMonth.coerceAtMost(daysInTomorrowsMonth) == effectiveTomorrowDay
                    }
                    .forEachIndexed { idx, debt ->
                        alerts.add(
                            ReminderNotification(
                                id = 1100 + idx,
                                channel = ReminderChannel.DEBTS,
                                title = "Pago próximo: ${debt.name}",
                                body = if (maskAmounts) {
                                    "Tu pago vence mañana. Abre Caudal para ver detalles."
                                } else {
                                    "Vence mañana. Saldo pendiente: ${formatAmount(debt.remainingCents)}."
                                }
                            )
                        )
                    }
            }

            if (prefs.recurringReminders) {
                snapshot.bills
                    .filter { it.nextDueMillis in (nowMillis - oneDayMs)..(nowMillis + oneDayMs) }
                    .forEachIndexed { idx, bill ->
                        alerts.add(
                            ReminderNotification(
                                id = 1200 + idx,
                                channel = ReminderChannel.RECURRING,
                                title = "Factura por vencer: ${bill.title}",
                                body = if (maskAmounts) {
                                    "Tienes un cargo recurrente programado pronto."
                                } else {
                                    "Monto estimado: ${formatAmount(bill.amountCents)}."
                                }
                            )
                        )
                    }
            }

            if (prefs.budgetAlerts) {
                snapshot.budgets
                    .filter { it.limitCents > 0L }
                    .forEachIndexed { idx, b ->
                        val pct = ((b.spentCents.toDouble() / b.limitCents.toDouble()) * 100.0).toInt()
                        if (pct >= 100) {
                            alerts.add(
                                ReminderNotification(
                                    id = 1300 + idx,
                                    channel = ReminderChannel.BUDGETS,
                                    title = "Presupuesto excedido: ${b.categoryLabel}",
                                    body = if (maskAmounts) {
                                        "Alcanzaste el límite de esta categoría."
                                    } else {
                                        "Llevas ${formatAmount(b.spentCents)} de ${formatAmount(b.limitCents)} ($pct%)."
                                    }
                                )
                            )
                        } else if (pct >= 80) {
                            alerts.add(
                                ReminderNotification(
                                    id = 1350 + idx,
                                    channel = ReminderChannel.BUDGETS,
                                    title = "Alerta de presupuesto: ${b.categoryLabel}",
                                    body = if (maskAmounts) {
                                        "Te acercas al límite mensual configurado."
                                    } else {
                                        "Uso actual: $pct% (${formatAmount(b.spentCents)} / ${formatAmount(b.limitCents)})."
                                    }
                                )
                            )
                        }
                    }
            }

            if (prefs.goalReminders) {
                snapshot.goals
                    .filter {
                        val targetDate = it.targetDateMillis ?: return@filter false
                        it.currentCents < it.targetCents &&
                            targetDate in nowMillis..(nowMillis + 7L * oneDayMs)
                    }
                    .forEachIndexed { idx, goal ->
                        val missing = (goal.targetCents - goal.currentCents).coerceAtLeast(0L)
                        alerts.add(
                            ReminderNotification(
                                id = 1400 + idx,
                                channel = ReminderChannel.GOALS,
                                title = "Meta próxima: ${goal.name}",
                                body = if (maskAmounts) {
                                    "La fecha límite de tu meta está cerca."
                                } else {
                                    "Te faltan ${formatAmount(missing)} para completar tu objetivo."
                                }
                            )
                        )
                    }
            }

            val hour = cal.get(Calendar.HOUR_OF_DAY)
            if (prefs.safeDayReminder && snapshot.todayExpenseCount == 0 && hour >= 19) {
                alerts.add(
                    ReminderNotification(
                        id = 1500,
                        channel = ReminderChannel.SAFE_DAY,
                        title = "¡Día seguro sin gastos!",
                        body = "Hoy no registraste salidas de dinero. Excelente disciplina financiera."
                    )
                )
            }

            // F3.1 — Weekly summary: every Sunday evening, once per week.
            if (prefs.weeklySummary &&
                cal.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY &&
                hour >= 17 &&
                (snapshot.weekIncomeCents > 0L || snapshot.weekExpenseCents > 0L)
            ) {
                val currentWeek = weekKeyFor(nowMillis)
                if (currentWeek != lastWeeklySummaryWeek) {
                    val net = snapshot.weekIncomeCents - snapshot.weekExpenseCents
                    alerts.add(
                        ReminderNotification(
                            id = 1600,
                            channel = ReminderChannel.WEEKLY,
                            title = "Resumen de tu semana",
                            body = if (maskAmounts) {
                                "Abre Caudal para ver el balance de tus últimos 7 días."
                            } else {
                                val trend = if (net >= 0) "superávit" else "déficit"
                                "Últimos 7 días: ingresos ${formatAmount(snapshot.weekIncomeCents)}, " +
                                    "gastos ${formatAmount(snapshot.weekExpenseCents)} ($trend de ${formatAmount(kotlin.math.abs(net))})."
                            }
                        )
                    )
                }
            }

            return alerts
        }
    }
}
