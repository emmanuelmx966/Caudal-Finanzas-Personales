package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.Account
import com.example.data.AccountType
import com.example.data.Budget
import com.example.data.CategoryCatalog
import com.example.data.CurrencyOption
import com.example.data.Debt
import com.example.data.DebtDirection
import com.example.data.FinanceRepository
import com.example.data.FormatUtils
import com.example.data.RecurrenceFrequency
import com.example.data.RecurringBill
import com.example.data.SavingsGoal
import com.example.data.ThemeMode
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.data.UiState
import com.example.data.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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
    val expenseCents: Long
)

data class FinanceDashboardData(
    val profile: UserProfile,
    val accounts: List<Account>,
    val transactions: List<TransactionRecord>,
    val budgets: List<Budget>,
    val goals: List<SavingsGoal>,
    val debts: List<Debt>,
    val recurringBills: List<RecurringBill>,
    val selectedMonthKey: String
) {
    val currencySymbol: String get() = profile.currencySymbol.ifBlank { "$" }
    val hideBalances: Boolean get() = profile.hideBalances
    val themeMode: ThemeMode get() = ThemeMode.fromRaw(profile.themeMode)

    val monthTransactions: List<TransactionRecord>
        get() = transactions.filter { FormatUtils.monthKeyFromMillis(it.dateMillis) == selectedMonthKey }

    val totalAssetsCents: Long
        get() = accounts.filter { it.includedInNetWorth && it.balanceCents > 0L }.sumOf { it.balanceCents } +
            debts.filter { it.debtDirection == DebtDirection.OWED_TO_ME }.sumOf { it.remainingAmountCents }

    val totalLiabilitiesCents: Long
        get() = accounts.filter { it.includedInNetWorth && it.balanceCents < 0L }.sumOf { -it.balanceCents } +
            debts.filter { it.debtDirection == DebtDirection.OWED_BY_ME }.sumOf { it.remainingAmountCents }

    val netWorthCents: Long get() = totalAssetsCents - totalLiabilitiesCents

    val monthIncomeCents: Long
        get() = monthTransactions.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amountCents }

    val monthExpenseCents: Long
        get() = monthTransactions.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amountCents }

    val monthNetCents: Long get() = monthIncomeCents - monthExpenseCents

    val monthSavingsRatePct: Int
        get() = if (monthIncomeCents <= 0L) 0
        else (((monthIncomeCents - monthExpenseCents).toDouble() / monthIncomeCents.toDouble()) * 100.0)
            .toInt()
            .coerceIn(-999, 100)

    val monthBudgets: List<Budget>
        get() = budgets.filter { it.monthKey == selectedMonthKey }

    val totalBudgetLimitCents: Long
        get() = monthBudgets.sumOf { it.monthlyLimitCents }

    val totalBudgetSpentCents: Long
        get() = monthBudgets.sumOf { budget -> spentForCategoryInMonth(budget.categoryKey, selectedMonthKey) }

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

    fun accountById(id: String): Account? = accounts.firstOrNull { it.id == id }

    fun spentForCategoryInMonth(categoryKey: String, monthKey: String = selectedMonthKey): Long =
        transactions
            .filter {
                it.transactionType == TransactionType.EXPENSE &&
                    it.categoryKey == categoryKey &&
                    FormatUtils.monthKeyFromMillis(it.dateMillis) == monthKey
            }
            .sumOf { it.amountCents }

    fun breakdownForMonths(type: TransactionType, monthKeys: Set<String>?): List<CategoryBreakdownItem> {
        val filtered = transactions.filter { tx ->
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
                    label = CategoryCatalog.find(key).label,
                    totalCents = sum,
                    count = list.size,
                    percentage = (sum.toFloat() / total.toFloat()) * 100f
                )
            }
            .sortedByDescending { it.totalCents }
    }

    fun lastSixMonthsSeries(): List<MonthlySeriesPoint> {
        val current = selectedMonthKey
        return (5 downTo 0).map { offset ->
            val mk = FormatUtils.shiftMonthKey(current, -offset)
            val mTx = transactions.filter { FormatUtils.monthKeyFromMillis(it.dateMillis) == mk }
            MonthlySeriesPoint(
                monthKey = mk,
                label = FormatUtils.formatShortMonth(mk),
                incomeCents = mTx.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amountCents },
                expenseCents = mTx.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amountCents }
            )
        }
    }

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

class FinanceViewModel(
    private val repository: FinanceRepository,
    private val currentUserId: String,
    initialDisplayName: String,
    initialEmail: String?
) : ViewModel() {

    private val _selectedMonthKey = MutableStateFlow(FormatUtils.currentMonthKey())
    val selectedMonthKey: StateFlow<String> = _selectedMonthKey.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(currentUserId, initialDisplayName, initialEmail)
        }
    }

    private val profileFlow = repository.observeProfile(currentUserId)
    private val accountsFlow = repository.observeAccounts(currentUserId)
    private val transactionsFlow = repository.observeTransactions(currentUserId)
    private val budgetsFlow = repository.observeBudgets(currentUserId)
    private val goalsFlow = repository.observeGoals(currentUserId)
    private val debtsFlow = repository.observeDebts(currentUserId)
    private val recurringFlow = repository.observeRecurring(currentUserId)

    private val coreDataFlow = combine(
        profileFlow,
        accountsFlow,
        transactionsFlow,
        budgetsFlow
    ) { profile, accounts, txs, budgets ->
        CoreQuad(
            profile = profile ?: UserProfile(
                id = currentUserId,
                displayName = initialDisplayName.ifBlank { "Usuario" },
                email = initialEmail.orEmpty()
            ),
            accounts = accounts,
            transactions = txs,
            budgets = budgets
        )
    }

    private val secondaryDataFlow = combine(
        goalsFlow,
        debtsFlow,
        recurringFlow,
        _selectedMonthKey
    ) { goals, debts, recurring, monthKey ->
        SecondaryQuad(goals, debts, recurring, monthKey)
    }

    val uiState: StateFlow<UiState<FinanceDashboardData>> =
        combine(coreDataFlow, secondaryDataFlow) { core, sec ->
            UiState.Success(
                FinanceDashboardData(
                    profile = core.profile,
                    accounts = core.accounts,
                    transactions = core.transactions,
                    budgets = core.budgets,
                    goals = sec.goals,
                    debts = sec.debts,
                    recurringBills = sec.recurring,
                    selectedMonthKey = sec.monthKey
                )
            ) as UiState<FinanceDashboardData>
        }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing finance data", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "No pudimos sincronizar tus finanzas."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    fun shiftMonth(delta: Int) {
        _selectedMonthKey.value = FormatUtils.shiftMonthKey(_selectedMonthKey.value, delta)
    }

    fun selectCurrentMonth() {
        _selectedMonthKey.value = FormatUtils.currentMonthKey()
    }

    private fun runMutation(successMessage: String? = null, block: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val result = block()
                result.onSuccess {
                    if (!successMessage.isNullOrBlank()) _events.emit(successMessage)
                }.onFailure { err ->
                    _events.emit(err.localizedMessage ?: "Ocurrió un error al guardar los cambios.")
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun toggleHideBalances(currentHidden: Boolean) = runMutation {
        repository.updateProfile(currentUserId, hideBalances = !currentHidden)
    }

    fun updateCurrency(currency: CurrencyOption) = runMutation("Moneda actualizada a ${currency.code}") {
        repository.updateProfile(currentUserId, currency = currency)
    }

    fun updateThemeMode(mode: ThemeMode) = runMutation {
        repository.updateProfile(currentUserId, themeMode = mode)
    }

    fun updateDisplayName(name: String) = runMutation("Nombre actualizado") {
        repository.updateProfile(currentUserId, displayName = name)
    }

    fun createBasicAccounts() = runMutation("Cuentas básicas creadas") {
        repository.createBasicAccounts(currentUserId)
    }

    fun saveAccount(
        accountId: String?,
        name: String,
        type: AccountType,
        balanceCents: Long,
        creditLimitCents: Long?,
        colorHex: String,
        iconKey: String,
        includedInNetWorth: Boolean
    ) = runMutation(if (accountId == null) "Cuenta creada" else "Cuenta actualizada") {
        repository.saveAccount(
            currentUserId,
            accountId,
            name,
            type,
            balanceCents,
            creditLimitCents,
            colorHex,
            iconKey,
            includedInNetWorth
        )
    }

    fun deleteAccount(accountId: String) = runMutation("Cuenta eliminada") {
        repository.deleteAccount(currentUserId, accountId)
    }

    fun saveTransaction(
        existing: TransactionRecord?,
        type: TransactionType,
        amountCents: Long,
        categoryKey: String,
        accountId: String,
        toAccountId: String?,
        note: String,
        dateMillis: Long
    ) = runMutation(if (existing == null) "Movimiento registrado" else "Movimiento actualizado") {
        repository.saveTransaction(
            currentUserId,
            existing,
            type,
            amountCents,
            categoryKey,
            accountId,
            toAccountId,
            note,
            dateMillis
        )
    }

    fun deleteTransaction(tx: TransactionRecord) = runMutation("Movimiento eliminado") {
        repository.deleteTransaction(currentUserId, tx)
    }

    fun saveBudget(
        budgetId: String?,
        categoryKey: String,
        monthlyLimitCents: Long,
        monthKey: String,
        alertThresholdPct: Long
    ) = runMutation(if (budgetId == null) "Presupuesto creado" else "Presupuesto actualizado") {
        repository.saveBudget(currentUserId, budgetId, categoryKey, monthlyLimitCents, monthKey, alertThresholdPct)
    }

    fun deleteBudget(budgetId: String) = runMutation("Presupuesto eliminado") {
        repository.deleteBudget(currentUserId, budgetId)
    }

    fun saveGoal(
        goalId: String?,
        name: String,
        targetAmountCents: Long,
        currentAmountCents: Long,
        targetDateMillis: Long?,
        colorHex: String,
        iconKey: String
    ) = runMutation(if (goalId == null) "Meta creada" else "Meta actualizada") {
        repository.saveGoal(currentUserId, goalId, name, targetAmountCents, currentAmountCents, targetDateMillis, colorHex, iconKey)
    }

    fun contributeToGoal(goal: SavingsGoal, amountCents: Long, sourceAccountId: String?) =
        runMutation("Aporte registrado en ${goal.name}") {
            repository.contributeToGoal(currentUserId, goal, amountCents, sourceAccountId)
        }

    fun deleteGoal(goalId: String) = runMutation("Meta eliminada") {
        repository.deleteGoal(currentUserId, goalId)
    }

    fun saveDebt(
        debtId: String?,
        name: String,
        direction: DebtDirection,
        totalAmountCents: Long,
        remainingAmountCents: Long,
        interestRatePct: Double,
        minimumPaymentCents: Long,
        dueDayOfMonth: Long,
        counterparty: String
    ) = runMutation(if (debtId == null) "Registro guardado" else "Registro actualizado") {
        repository.saveDebt(
            currentUserId,
            debtId,
            name,
            direction,
            totalAmountCents,
            remainingAmountCents,
            interestRatePct,
            minimumPaymentCents,
            dueDayOfMonth,
            counterparty
        )
    }

    fun recordDebtPayment(debt: Debt, amountCents: Long, accountId: String?) =
        runMutation("Abono registrado en ${debt.name}") {
            repository.recordDebtPayment(currentUserId, debt, amountCents, accountId)
        }

    fun deleteDebt(debtId: String) = runMutation("Deuda eliminada") {
        repository.deleteDebt(currentUserId, debtId)
    }

    fun saveRecurring(
        recurringId: String?,
        title: String,
        type: TransactionType,
        amountCents: Long,
        categoryKey: String,
        accountId: String,
        frequency: RecurrenceFrequency,
        nextDueMillis: Long,
        active: Boolean
    ) = runMutation(if (recurringId == null) "Recurrente creado" else "Recurrente actualizado") {
        repository.saveRecurring(
            currentUserId,
            recurringId,
            title,
            type,
            amountCents,
            categoryKey,
            accountId,
            frequency,
            nextDueMillis,
            active
        )
    }

    fun payRecurring(bill: RecurringBill) = runMutation("Pago registrado: ${bill.title}") {
        repository.payRecurring(currentUserId, bill)
    }

    fun deleteRecurring(recurringId: String) = runMutation("Recurrente eliminado") {
        repository.deleteRecurring(currentUserId, recurringId)
    }

    private data class CoreQuad(
        val profile: UserProfile,
        val accounts: List<Account>,
        val transactions: List<TransactionRecord>,
        val budgets: List<Budget>
    )

    private data class SecondaryQuad(
        val goals: List<SavingsGoal>,
        val debts: List<Debt>,
        val recurring: List<RecurringBill>,
        val monthKey: String
    )

    private companion object {
        const val TAG = "FinanceVM"
    }
}
