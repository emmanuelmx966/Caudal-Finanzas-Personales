package com.caudal.emmanuelmx.ui

import com.caudal.emmanuelmx.data.Account
import com.caudal.emmanuelmx.data.AccountType
import com.caudal.emmanuelmx.data.Budget
import com.caudal.emmanuelmx.data.CategoryCatalog
import com.caudal.emmanuelmx.data.CustomCategory
import com.caudal.emmanuelmx.data.DateFormatPref
import com.caudal.emmanuelmx.data.DayCashFlowProjection
import com.caudal.emmanuelmx.data.Debt
import com.caudal.emmanuelmx.data.DebtDirection
import com.caudal.emmanuelmx.data.FirstDayPref
import com.caudal.emmanuelmx.data.FormatUtils
import com.caudal.emmanuelmx.data.RecurrenceFrequency
import com.caudal.emmanuelmx.data.RecurringBill
import com.caudal.emmanuelmx.data.SavingsGoal
import com.caudal.emmanuelmx.data.ThemeMode
import com.caudal.emmanuelmx.data.TransactionRecord
import com.caudal.emmanuelmx.data.TransactionType
import com.caudal.emmanuelmx.data.UserProfile
import com.caudal.emmanuelmx.domain.ConsolidatedNetWorth
import com.caudal.emmanuelmx.domain.CurrencyConversionEngine
import com.caudal.emmanuelmx.domain.FinanceCalculations
import com.caudal.emmanuelmx.domain.FxRatesSnapshot
import com.caudal.emmanuelmx.domain.usecases.DashboardSnapshot
import java.util.Calendar
import kotlin.math.abs

data class CategoryBreakdownItem(
    val categoryKey: String,
    val label: String,
    val totalCents: Long,
    val count: Int,
    val percentage: Float
)

data class MonthlySeriesPoint(
    val monthKey: String,
    val label: String,
    val incomeCents: Long,
    val expenseCents: Long,
    val cumulativeSavingsCents: Long
)

data class TagBreakdownItem(
    val tag: String,
    val totalCents: Long,
    val count: Int
)

sealed interface FeedbackEvent {
    data class Message(val text: String, val haptic: Boolean = false) : FeedbackEvent
    data class UndoDelete(val text: String, val tx: TransactionRecord) : FeedbackEvent
    data class GoalCompleted(val goalName: String) : FeedbackEvent
}

/**
 * Builds the UI dashboard model. Task 0.2: the heavy derived values (safe-to-spend,
 * consolidated net worth) are computed HERE so that, when this mapper runs inside a
 * flow collected with `flowOn(Dispatchers.Default)` (see FinanceSessionState), they
 * are calculated off the main thread exactly once per data change instead of being
 * recomputed on every recomposition.
 */
fun DashboardSnapshot.toUiData(fxSnapshot: FxRatesSnapshot = FxRatesSnapshot()): FinanceDashboardData {
    val base = FinanceDashboardData(
        profile = profile,
        accounts = accounts,
        transactions = transactions,
        budgets = budgets,
        goals = goals,
        debts = debts,
        recurringBills = recurringBills,
        customCategories = customCategories,
        selectedMonthKey = selectedMonthKey,
        fxSnapshot = fxSnapshot
    )
    return base.copy(
        precomputedSafeToSpendCents = base.safeToSpendTodayCents(),
        precomputedNetWorth = base.consolidatedNetWorth
    )
}

data class FinanceDashboardData(
    val profile: UserProfile,
    val accounts: List<Account>,
    val transactions: List<TransactionRecord>,
    val budgets: List<Budget>,
    val goals: List<SavingsGoal>,
    val debts: List<Debt>,
    val recurringBills: List<RecurringBill>,
    val customCategories: List<CustomCategory>,
    val selectedMonthKey: String,
    val fxSnapshot: FxRatesSnapshot = FxRatesSnapshot(),
    /**
     * Task 0.2: values precomputed once in [toUiData] (off the main thread).
     * `-1` / `null` mean "not precomputed" and trigger the legacy on-demand
     * computation, so hand-built instances (tests, previews) keep working.
     */
    val precomputedSafeToSpendCents: Long = -1L,
    val precomputedNetWorth: ConsolidatedNetWorth? = null
) {
    val currencySymbol: String get() = profile.currencySymbol.ifBlank { "$" }
    val hideBalances: Boolean get() = profile.hideBalances
    val themeMode: ThemeMode get() = ThemeMode.fromRaw(profile.themeMode)
    val dateFormatPref: DateFormatPref get() = DateFormatPref.fromRaw(profile.dateFormat)
    val firstDayPref: FirstDayPref get() = FirstDayPref.fromRaw(profile.firstDayOfWeek)

    val activeAccounts: List<Account> get() = accounts.filter { !it.archived }
    val archivedAccounts: List<Account> get() = accounts.filter { it.archived }
    val activeTransactions: List<TransactionRecord> get() = transactions.filter { !it.deleted }
    val trashTransactions: List<TransactionRecord>
        get() {
            val cutoff = System.currentTimeMillis() - (30L * 24L * 60L * 60L * 1000L)
            return transactions.filter { it.deleted && (it.deletedAtMillis ?: Long.MAX_VALUE) >= cutoff }
        }

    val monthTransactions: List<TransactionRecord>
        get() = activeTransactions.filter { FormatUtils.monthKeyFromMillis(it.dateMillis) == selectedMonthKey }

    val previousMonthKey: String get() = FormatUtils.shiftMonthKey(selectedMonthKey, -1)

    val allAvailableTags: List<String>
        get() = activeTransactions.flatMap { it.tags }.distinct().sorted()

    val consolidatedNetWorth: ConsolidatedNetWorth
        get() = precomputedNetWorth ?: CurrencyConversionEngine.computeConsolidatedNetWorth(
            accounts = accounts,
            debts = debts,
            baseCurrency = profile.currencyCode,
            usdRates = fxSnapshot.usdRates
        )
    val hasMixedCurrencies: Boolean
        get() = activeAccounts.any { it.effectiveCurrencyCode(profile.currencyCode) != profile.currencyCode }
    val totalAssetsCents: Long get() = consolidatedNetWorth.assetsCents
    val totalLiabilitiesCents: Long get() = consolidatedNetWorth.liabilitiesCents
    val netWorthCents: Long get() = consolidatedNetWorth.netWorthCents

    val monthIncomeCents: Long
        get() = monthTransactions.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amountCents }

    val monthExpenseCents: Long
        get() = monthTransactions.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amountCents }

    val monthNetCents: Long get() = monthIncomeCents - monthExpenseCents

    val monthSavingsRatePct: Int
        get() = FinanceCalculations.computeSavingsRatePct(monthIncomeCents, monthExpenseCents)

    val avgDailyExpenseCents: Long
        get() {
            val cal = Calendar.getInstance()
            val curKey = FormatUtils.currentMonthKey()
            val daysElapsed = if (selectedMonthKey == curKey) cal.get(Calendar.DAY_OF_MONTH).coerceAtLeast(1) else 30
            return monthExpenseCents / daysElapsed
        }

    val monthBudgets: List<Budget>
        get() = budgets.filter { it.monthKey == selectedMonthKey }

    fun effectiveBudgetLimitCents(budget: Budget): Long {
        val prevKey = FormatUtils.shiftMonthKey(budget.monthKey, -1)
        val prevBudget = budgets.firstOrNull { it.monthKey == prevKey && it.categoryKey == budget.categoryKey }
        val prevSpent = spentForCategoryInMonth(budget.categoryKey, prevKey)
        return FinanceCalculations.computeEffectiveBudgetLimit(budget, prevBudget, prevSpent)
    }

    val totalBudgetLimitCents: Long
        get() = monthBudgets.sumOf { effectiveBudgetLimitCents(it) }

    val totalBudgetSpentCents: Long
        get() = monthBudgets.sumOf { budget -> spentForCategoryInMonth(budget.categoryKey, selectedMonthKey) }

    val liquidBalanceCents: Long
        get() = activeAccounts
            .filter {
                it.accountType == AccountType.CASH ||
                    it.accountType == AccountType.CHECKING ||
                    it.accountType == AccountType.SAVINGS
            }
            .sumOf { acc ->
                val cur = acc.effectiveCurrencyCode(profile.currencyCode)
                if (cur == profile.currencyCode) acc.balanceCents
                else CurrencyConversionEngine.convertCents(acc.balanceCents, cur, profile.currencyCode, fxSnapshot.usdRates)
                    ?: acc.balanceCents
            }

    fun accountCurrencySymbol(account: Account?): String {
        val code = account?.effectiveCurrencyCode(profile.currencyCode) ?: profile.currencyCode
        return CurrencyConversionEngine.symbolForCode(code)
    }

    fun safeToSpendTodayCents(accountId: String? = null, nowMillis: Long = System.currentTimeMillis()): Long {
        // Task 0.2: the combined-balance value is precomputed off the main thread
        // in toUiData(); per-account values fall through to on-demand computation
        // (bounded by the account list, not by the full transaction history).
        if (accountId == null && precomputedSafeToSpendCents >= 0L) {
            return precomputedSafeToSpendCents
        }
        val endOfDay = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
        val baseBalance = if (accountId != null) {
            activeAccounts.firstOrNull { it.id == accountId }?.balanceCents ?: 0L
        } else {
            liquidBalanceCents
        }
        return FinanceCalculations.calculateSafeToSpend(
            currentBalanceCents = baseBalance,
            recurringBills = recurringBills,
            budgets = budgets,
            transactions = activeTransactions,
            monthKey = FormatUtils.currentMonthKey(),
            asOfEndOfDayMillis = endOfDay,
            accountId = accountId
        )
    }

    /**
     * Task 0.2: memoized per month key so the Cash-Flow Calendar stops recomputing
     * the full-month projection on every recomposition (previously every scroll
     * frame re-ran this over the entire transaction history).
     */
    private val cashFlowMemo = java.util.concurrent.ConcurrentHashMap<String, Map<Int, DayCashFlowProjection>>()

    fun projectedCashFlowForMonth(monthKey: String = selectedMonthKey): Map<Int, DayCashFlowProjection> =
        cashFlowMemo.getOrPut(monthKey) {
            FinanceCalculations.computeMonthCashFlowProjections(
                monthKey = monthKey,
                currentLiquidityCents = liquidBalanceCents,
                transactions = activeTransactions,
                recurringBills = recurringBills
            )
        }

    fun upcomingSevenDaysRecurring(nowMillis: Long = System.currentTimeMillis()): List<Pair<Long, RecurringBill>> {
        val end = nowMillis + 7L * 24L * 60L * 60L * 1000L
        return FinanceCalculations.expandRecurringOccurrencesInRange(recurringBills, nowMillis - 86_400_000L, end)
            .sortedBy { it.first }
    }

    val safeDailySpendCents: Long
        get() {
            val remaining = (totalBudgetLimitCents - totalBudgetSpentCents).coerceAtLeast(0L)
            val daysLeft = FormatUtils.daysRemainingInMonth(selectedMonthKey)
            return if (daysLeft > 0) remaining / daysLeft else remaining
        }

    val totalSavingsGoalsCents: Long get() = goals.sumOf { it.currentAmountCents }
    val totalSavingsTargetsCents: Long get() = goals.sumOf { it.targetAmountCents }

    val totalOwedByMeCents: Long
        get() = debts.filter { it.debtDirection == DebtDirection.OWED_BY_ME }.sumOf { it.remainingAmountCents }
    val totalOwedToMeCents: Long
        get() = debts.filter { it.debtDirection == DebtDirection.OWED_TO_ME }.sumOf { it.remainingAmountCents }

    val activeRecurringUpcoming: List<RecurringBill>
        get() = recurringBills.filter { it.active }.sortedBy { it.nextDueMillis }

    val monthlySubscriptionsEstimateCents: Long
        get() = recurringBills
            .filter { it.active && it.transactionType == TransactionType.EXPENSE }
            .sumOf {
                when (it.recurrenceFrequency) {
                    RecurrenceFrequency.WEEKLY -> it.amountCents * 4L
                    RecurrenceFrequency.BIWEEKLY -> it.amountCents * 2L
                    RecurrenceFrequency.MONTHLY -> it.amountCents
                    RecurrenceFrequency.YEARLY -> it.amountCents / 12L
                }
            }

    fun accountById(id: String): Account? = accounts.firstOrNull { it.id == id }

    fun hasTransactionsForAccount(accountId: String): Boolean =
        transactions.any { it.accountId == accountId || it.toAccountId == accountId }

    fun categoryLabel(key: String): String =
        CategoryCatalog.find(key, customCategories).label

    fun spentForCategoryInMonth(categoryKey: String, monthKey: String = selectedMonthKey): Long =
        activeTransactions
            .filter {
                it.transactionType == TransactionType.EXPENSE &&
                    it.categoryKey == categoryKey &&
                    FormatUtils.monthKeyFromMillis(it.dateMillis) == monthKey
            }
            .sumOf { it.amountCents }

    fun dailyExpensesForMonth(monthKey: String = selectedMonthKey): Map<Int, Long> {
        val cal = Calendar.getInstance()
        return activeTransactions
            .filter {
                it.transactionType == TransactionType.EXPENSE &&
                    FormatUtils.monthKeyFromMillis(it.dateMillis) == monthKey
            }
            .groupBy {
                cal.timeInMillis = it.dateMillis
                cal.get(Calendar.DAY_OF_MONTH)
            }
            .mapValues { (_, list) -> list.sumOf { it.amountCents } }
    }

    fun breakdownForMonths(type: TransactionType, monthKeys: Set<String>?): List<CategoryBreakdownItem> {
        val filtered = activeTransactions.filter { tx ->
            tx.transactionType == type &&
                (monthKeys == null || FormatUtils.monthKeyFromMillis(tx.dateMillis) in monthKeys)
        }
        val total = filtered.sumOf { it.amountCents }
        if (total <= 0L) return emptyList()
        return filtered.groupBy { it.categoryKey }
            .map { (key, list) ->
                val sum = list.sumOf { it.amountCents }
                CategoryBreakdownItem(
                    categoryKey = key,
                    label = categoryLabel(key),
                    totalCents = sum,
                    count = list.size,
                    percentage = (sum.toFloat() / total.toFloat()) * 100f
                )
            }
            .sortedByDescending { it.totalCents }
    }

    fun tagBreakdownForMonths(monthKeys: Set<String>?): List<TagBreakdownItem> {
        val map = mutableMapOf<String, Pair<Long, Int>>()
        activeTransactions
            .filter {
                it.transactionType == TransactionType.EXPENSE &&
                    (monthKeys == null || FormatUtils.monthKeyFromMillis(it.dateMillis) in monthKeys)
            }
            .forEach { tx ->
                tx.tags.forEach { tag ->
                    val prev = map[tag] ?: (0L to 0)
                    map[tag] = (prev.first + tx.amountCents) to (prev.second + 1)
                }
            }
        return map.map { (tag, pair) -> TagBreakdownItem(tag, pair.first, pair.second) }
            .sortedByDescending { it.totalCents }
    }

    fun lastSixMonthsSeries(): List<MonthlySeriesPoint> {
        var runningSavings = 0L
        return (5 downTo 0).map { offset ->
            val mk = FormatUtils.shiftMonthKey(selectedMonthKey, -offset)
            val mTx = activeTransactions.filter { FormatUtils.monthKeyFromMillis(it.dateMillis) == mk }
            val inc = mTx.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amountCents }
            val exp = mTx.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amountCents }
            runningSavings += (inc - exp)
            MonthlySeriesPoint(
                monthKey = mk,
                label = FormatUtils.formatShortMonth(mk),
                incomeCents = inc,
                expenseCents = exp,
                cumulativeSavingsCents = runningSavings
            )
        }
    }

    fun buildStructuredInsights(languageTag: String = "es"): List<com.caudal.emmanuelmx.domain.FinancialInsight> =
        com.caudal.emmanuelmx.domain.FinancialInsightsEngine.generate(
            accounts = accounts,
            transactions = transactions,
            budgets = budgets,
            goals = goals,
            recurringBills = recurringBills,
            selectedMonthKey = selectedMonthKey,
            currencySymbol = currencySymbol,
            savingsGoalPct = profile.savingsGoalPct,
            hideBalances = hideBalances,
            categoryLabelProvider = { categoryLabel(it) },
            liquidBalanceCents = liquidBalanceCents,
            languageTag = languageTag
        )

    fun buildInsights(languageTag: String = "es"): List<String> =
        buildStructuredInsights(languageTag).map { "${it.title}: ${it.message}" }

    fun buildShareReportText(): String {
        val sb = StringBuilder()
        sb.appendLine("Reporte Financiero — Caudal")
        sb.appendLine("Mes: ${FormatUtils.formatMonthLabel(selectedMonthKey)}")
        sb.appendLine("--------------------------------")
        sb.appendLine("Patrimonio neto: ${FormatUtils.formatMoney(netWorthCents, currencySymbol)}")
        sb.appendLine("Activos: ${FormatUtils.formatMoney(totalAssetsCents, currencySymbol)}")
        sb.appendLine("Deudas/Pasivos: ${FormatUtils.formatMoney(totalLiabilitiesCents, currencySymbol)}")
        sb.appendLine()
        sb.appendLine("Resumen del mes:")
        sb.appendLine("• Ingresos: ${FormatUtils.formatMoney(monthIncomeCents, currencySymbol)}")
        sb.appendLine("• Gastos: ${FormatUtils.formatMoney(monthExpenseCents, currencySymbol)}")
        sb.appendLine("• Balance neto: ${FormatUtils.formatMoney(monthNetCents, currencySymbol, showSign = true)}")
        sb.appendLine("• Tasa de ahorro: $monthSavingsRatePct%")
        val breakdown = breakdownForMonths(TransactionType.EXPENSE, setOf(selectedMonthKey)).take(6)
        if (breakdown.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("Principales gastos:")
            breakdown.forEach {
                sb.appendLine("• ${it.label}: ${FormatUtils.formatMoney(it.totalCents, currencySymbol)} (${it.percentage.toInt()}%)")
            }
        }
        return sb.toString()
    }
}
