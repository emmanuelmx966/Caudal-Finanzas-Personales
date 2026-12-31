package com.caudal.emmanuelmx.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.caudal.emmanuelmx.data.Account
import com.caudal.emmanuelmx.data.AccountRepository
import com.caudal.emmanuelmx.data.AccountType
import com.caudal.emmanuelmx.data.Budget
import com.caudal.emmanuelmx.data.BudgetRepository
import com.caudal.emmanuelmx.data.CategoryCatalog
import com.caudal.emmanuelmx.data.CurrencyOption
import com.caudal.emmanuelmx.data.CustomCategory
import com.caudal.emmanuelmx.data.DateFormatPref
import com.caudal.emmanuelmx.data.DayCashFlowProjection
import com.caudal.emmanuelmx.data.Debt
import com.caudal.emmanuelmx.data.DebtDirection
import com.caudal.emmanuelmx.data.DebtPayoffStrategy
import com.caudal.emmanuelmx.data.FinanceCalculations
import com.caudal.emmanuelmx.data.FinanceRepository
import com.caudal.emmanuelmx.data.FirstDayPref
import com.caudal.emmanuelmx.data.FormatUtils
import com.caudal.emmanuelmx.data.InterestType
import com.caudal.emmanuelmx.data.ParsedCsvRow
import com.caudal.emmanuelmx.data.PlanningRepository
import com.caudal.emmanuelmx.data.ProfileRepository
import com.caudal.emmanuelmx.data.RecurrenceFrequency
import com.caudal.emmanuelmx.data.RecurringBill
import com.caudal.emmanuelmx.data.SavingsGoal
import com.caudal.emmanuelmx.data.ThemeMode
import com.caudal.emmanuelmx.data.TransactionRecord
import com.caudal.emmanuelmx.data.TransactionRepository
import com.caudal.emmanuelmx.data.TransactionType
import com.caudal.emmanuelmx.data.UiState
import com.caudal.emmanuelmx.data.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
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
import java.util.Calendar
import java.util.UUID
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

data class FinanceDashboardData(
    val profile: UserProfile,
    val accounts: List<Account>,
    val transactions: List<TransactionRecord>,
    val budgets: List<Budget>,
    val goals: List<SavingsGoal>,
    val debts: List<Debt>,
    val recurringBills: List<RecurringBill>,
    val customCategories: List<CustomCategory>,
    val selectedMonthKey: String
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

    private val netWorthTriple by lazy { FinanceCalculations.computeNetWorth(accounts, debts) }
    val totalAssetsCents: Long get() = netWorthTriple.first
    val totalLiabilitiesCents: Long get() = netWorthTriple.second
    val netWorthCents: Long get() = netWorthTriple.third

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
            .sumOf { it.balanceCents }

    fun safeToSpendTodayCents(accountId: String? = null, nowMillis: Long = System.currentTimeMillis()): Long {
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

    fun projectedCashFlowForMonth(monthKey: String = selectedMonthKey): Map<Int, DayCashFlowProjection> =
        FinanceCalculations.computeMonthCashFlowProjections(
            monthKey = monthKey,
            currentLiquidityCents = liquidBalanceCents,
            transactions = activeTransactions,
            recurringBills = recurringBills
        )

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
            .filter { it.transactionType == TransactionType.EXPENSE && (monthKeys == null || FormatUtils.monthKeyFromMillis(it.dateMillis) in monthKeys) }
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

    fun buildInsights(): List<String> {
        val list = mutableListOf<String>()
        val curTop = breakdownForMonths(TransactionType.EXPENSE, setOf(selectedMonthKey)).firstOrNull()
        if (curTop != null) {
            val prevSpent = spentForCategoryInMonth(curTop.categoryKey, previousMonthKey)
            if (prevSpent > 0L) {
                val pctDiff = (((curTop.totalCents - prevSpent).toDouble() / prevSpent.toDouble()) * 100.0).toInt()
                if (abs(pctDiff) >= 5) {
                    val word = if (pctDiff > 0) "más" else "menos"
                    list.add("Has gastado un ${abs(pctDiff)}% $word en ${curTop.label} comparado con el mes anterior.")
                }
            } else {
                list.add("Tu mayor gasto este mes es ${curTop.label} (${curTop.percentage.toInt()}% del total).")
            }
        }
        val subs = monthlySubscriptionsEstimateCents
        if (subs > 0L) {
            list.add("Tus pagos recurrentes estimados suman ${FormatUtils.formatMoney(subs, currencySymbol)} al mes.")
        }
        val unusedCount = recurringBills.count { it.unused }
        if (unusedCount > 0) {
            list.add("Tienes $unusedCount suscripción(es) marcada(s) sin usar; considera cancelarlas.")
        }
        if (monthIncomeCents > 0L) {
            val targetPct = profile.savingsGoalPct.toInt()
            if (monthSavingsRatePct >= targetPct) {
                list.add("¡Vas por buen camino! Tu tasa de ahorro ($monthSavingsRatePct%) cumple tu meta del $targetPct%.")
            } else {
                list.add("Tu tasa de ahorro actual es $monthSavingsRatePct% (meta configurada: $targetPct%).")
            }
        }
        val soonCards = activeAccounts.filter { it.accountType == AccountType.CREDIT_CARD && it.paymentDueDay != null }
        if (soonCards.isNotEmpty()) {
            val today = Calendar.getInstance().get(Calendar.DAY_OF_MONTH)
            soonCards.forEach { card ->
                val due = card.paymentDueDay?.toInt() ?: return@forEach
                val diff = due - today
                if (diff in 0..3) {
                    list.add("La tarjeta ${card.name} tiene pago próximo el día $due.")
                }
            }
        }
        return list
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

@HiltViewModel(assistedFactory = FinanceViewModel.Factory::class)
class FinanceViewModel @AssistedInject constructor(
    private val profileRepository: ProfileRepository,
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val budgetRepository: BudgetRepository,
    private val planningRepository: PlanningRepository,
    @Assisted("userId") private val currentUserId: String,
    @Assisted("displayName") initialDisplayName: String,
    @Assisted("email") initialEmail: String?
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(
            @Assisted("userId") currentUserId: String,
            @Assisted("displayName") initialDisplayName: String,
            @Assisted("email") initialEmail: String?
        ): FinanceViewModel
    }

    constructor(
        repository: FinanceRepository,
        currentUserId: String,
        initialDisplayName: String,
        initialEmail: String?
    ) : this(
        profileRepository = repository,
        accountRepository = repository,
        transactionRepository = repository,
        budgetRepository = repository,
        planningRepository = repository,
        currentUserId = currentUserId,
        initialDisplayName = initialDisplayName,
        initialEmail = initialEmail
    )

    private val _selectedMonthKey = MutableStateFlow(FormatUtils.currentMonthKey())
    val selectedMonthKey: StateFlow<String> = _selectedMonthKey.asStateFlow()

    private val _events = MutableSharedFlow<FeedbackEvent>(extraBufferCapacity = 12)
    val events = _events.asSharedFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    init {
        viewModelScope.launch {
            profileRepository.ensureUserProfile(currentUserId, initialDisplayName, initialEmail)
        }
    }

    private val coreDataFlow = combine(
        profileRepository.observeProfile(currentUserId),
        accountRepository.observeAccounts(currentUserId),
        transactionRepository.observeTransactions(currentUserId),
        budgetRepository.observeBudgets(currentUserId)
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
        planningRepository.observeGoals(currentUserId),
        planningRepository.observeDebts(currentUserId),
        planningRepository.observeRecurring(currentUserId),
        planningRepository.observeCustomCategories(currentUserId),
        _selectedMonthKey
    ) { goals, debts, recurring, categories, monthKey ->
        SecondaryQuint(goals, debts, recurring, categories, monthKey)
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
                    customCategories = sec.categories,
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

    /**
     * Exposes Safe to Spend ("Saldo Seguro") for the whole liquid balance or a single account.
     */
    fun getSafeToSpendToday(accountId: String = ""): Long {
        val current = (uiState.value as? UiState.Success)?.data ?: return 0L
        return current.safeToSpendTodayCents(accountId = accountId.takeIf { it.isNotBlank() })
    }

    private fun runMutation(
        successMessage: String? = null,
        haptic: Boolean = false,
        block: suspend () -> Result<Unit>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val result = block()
                result.onSuccess {
                    if (!successMessage.isNullOrBlank()) {
                        _events.emit(FeedbackEvent.Message(successMessage, haptic = haptic))
                    }
                }.onFailure { err ->
                    _events.emit(FeedbackEvent.Message(err.localizedMessage ?: "Ocurrió un error al guardar."))
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    // --- Profile ---
    fun toggleHideBalances(currentHidden: Boolean) = runMutation {
        profileRepository.updateProfile(currentUserId, hideBalances = !currentHidden)
    }

    fun updateCurrency(currency: CurrencyOption) = runMutation("Moneda actualizada a ${currency.code}") {
        profileRepository.updateProfile(currentUserId, currency = currency)
    }

    fun updateThemeMode(mode: ThemeMode) = runMutation {
        profileRepository.updateProfile(currentUserId, themeMode = mode)
    }

    fun updateDateFormat(pref: DateFormatPref) = runMutation("Formato de fecha actualizado") {
        profileRepository.updateProfile(currentUserId, dateFormat = pref)
    }

    fun updateFirstDay(pref: FirstDayPref) = runMutation("Primer día actualizado") {
        profileRepository.updateProfile(currentUserId, firstDayOfWeek = pref)
    }

    fun updateSavingsGoalPct(pct: Long) = runMutation("Meta de ahorro mensual: $pct%") {
        profileRepository.updateProfile(currentUserId, savingsGoalPct = pct)
    }

    fun updateDisplayName(name: String) = runMutation("Nombre actualizado") {
        profileRepository.updateProfile(currentUserId, displayName = name)
    }

    // --- Accounts ---
    fun createBasicAccounts() = runMutation("Cuentas básicas creadas", haptic = true) {
        accountRepository.createBasicAccounts(currentUserId)
    }

    fun saveAccount(
        accountId: String?,
        name: String,
        type: AccountType,
        balanceCents: Long,
        creditLimitCents: Long?,
        colorHex: String,
        iconKey: String,
        includedInNetWorth: Boolean,
        referenceNumber: String?,
        statementDay: Long?,
        paymentDueDay: Long?,
        investmentKind: String?,
        linkedGoalId: String?
    ) = runMutation(if (accountId == null) "Cuenta creada" else "Cuenta actualizada", haptic = true) {
        accountRepository.saveAccount(
            currentUserId, accountId, name, type, balanceCents, creditLimitCents,
            colorHex, iconKey, includedInNetWorth, referenceNumber, statementDay, paymentDueDay, investmentKind, linkedGoalId
        )
    }

    fun setAccountArchived(accountId: String, archived: Boolean) =
        runMutation(if (archived) "Cuenta archivada" else "Cuenta restaurada") {
            accountRepository.setAccountArchived(currentUserId, accountId, archived)
        }

    fun deleteAccount(accountId: String) = runMutation("Cuenta archivada y eliminada") {
        accountRepository.deleteAccount(currentUserId, accountId)
    }

    // --- Transactions ---
    fun saveTransaction(
        existing: TransactionRecord?,
        type: TransactionType,
        amountCents: Long,
        categoryKey: String,
        accountId: String,
        toAccountId: String?,
        note: String,
        dateMillis: Long,
        feeCents: Long?,
        subcategory: String?,
        tags: List<String>,
        clientRequestId: String?
    ) = runMutation(if (existing == null) "Movimiento registrado" else "Movimiento actualizado", haptic = true) {
        val reqId = clientRequestId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        transactionRepository.saveTransaction(
            currentUserId, existing, type, amountCents, categoryKey, accountId, toAccountId,
            note, dateMillis, feeCents, subcategory, tags, clientRequestId = reqId
        )
    }

    fun softDeleteTransactionWithUndo(tx: TransactionRecord) {
        viewModelScope.launch {
            val result = transactionRepository.softDeleteTransaction(currentUserId, tx)
            result.onSuccess {
                _events.emit(FeedbackEvent.UndoDelete("Movimiento enviado a la papelera", tx))
            }.onFailure { err ->
                _events.emit(FeedbackEvent.Message(err.localizedMessage ?: "No se pudo eliminar."))
            }
        }
    }

    fun restoreTransaction(tx: TransactionRecord) = runMutation("Movimiento restaurado", haptic = true) {
        transactionRepository.restoreTransaction(currentUserId, tx)
    }

    fun permanentlyDeleteTransaction(tx: TransactionRecord) = runMutation("Archivado definitivamente") {
        transactionRepository.permanentlyDeleteTransaction(currentUserId, tx)
    }

    fun importCsvRows(accountId: String, rows: List<ParsedCsvRow>) =
        runMutation("Se importaron ${rows.size} movimientos", haptic = true) {
            transactionRepository.importTransactionsBatch(currentUserId, accountId, rows)
        }

    // --- Budgets ---
    fun saveBudget(
        budgetId: String?,
        categoryKey: String,
        monthlyLimitCents: Long,
        monthKey: String,
        alertThresholdPct: Long,
        rollover: Boolean
    ) = runMutation(if (budgetId == null) "Presupuesto creado" else "Presupuesto actualizado") {
        budgetRepository.saveBudget(currentUserId, budgetId, categoryKey, monthlyLimitCents, monthKey, alertThresholdPct, rollover)
    }

    fun transferBetweenBudgets(from: Budget, to: Budget, amountCents: Long) =
        runMutation("Fondos movidos entre sobres", haptic = true) {
            budgetRepository.transferBetweenBudgets(currentUserId, from, to, amountCents)
        }

    fun deleteBudget(budgetId: String) = runMutation("Presupuesto eliminado") {
        budgetRepository.deleteBudget(currentUserId, budgetId)
    }

    // --- Savings Goals ---
    fun saveGoal(
        goalId: String?,
        name: String,
        targetAmountCents: Long,
        currentAmountCents: Long,
        targetDateMillis: Long?,
        colorHex: String,
        iconKey: String,
        accountId: String?,
        priority: Long
    ) = runMutation(if (goalId == null) "Meta creada" else "Meta actualizada", haptic = true) {
        planningRepository.saveGoal(
            currentUserId, goalId, name, targetAmountCents, currentAmountCents,
            targetDateMillis, colorHex, iconKey, accountId, priority
        )
    }

    fun contributeToGoal(
        goal: SavingsGoal,
        amountCents: Long,
        sourceAccountId: String?,
        clientRequestId: String = UUID.randomUUID().toString()
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val res = planningRepository.contributeToGoal(currentUserId, goal, amountCents, sourceAccountId, clientRequestId)
                res.onSuccess {
                    val willComplete = goal.currentAmountCents < goal.targetAmountCents &&
                        (goal.currentAmountCents + amountCents) >= goal.targetAmountCents
                    if (willComplete) {
                        _events.emit(FeedbackEvent.GoalCompleted(goal.name))
                    } else {
                        _events.emit(FeedbackEvent.Message("Aporte registrado en ${goal.name}", haptic = true))
                    }
                }.onFailure { err ->
                    _events.emit(FeedbackEvent.Message(err.localizedMessage ?: "No se pudo registrar el aporte."))
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun deleteGoal(goalId: String) = runMutation("Meta eliminada") {
        planningRepository.deleteGoal(currentUserId, goalId)
    }

    // --- Debts ---
    fun saveDebt(
        debtId: String?,
        name: String,
        direction: DebtDirection,
        totalAmountCents: Long,
        remainingAmountCents: Long,
        interestRatePct: Double,
        interestType: InterestType,
        minimumPaymentCents: Long,
        dueDayOfMonth: Long,
        counterparty: String
    ) = runMutation(if (debtId == null) "Registro guardado" else "Registro actualizado") {
        planningRepository.saveDebt(
            currentUserId, debtId, name, direction, totalAmountCents, remainingAmountCents,
            interestRatePct, interestType, minimumPaymentCents, dueDayOfMonth, counterparty
        )
    }

    fun recordDebtPayment(
        debt: Debt,
        amountCents: Long,
        accountId: String?,
        clientRequestId: String = UUID.randomUUID().toString()
    ) = runMutation("Abono registrado en ${debt.name}", haptic = true) {
        planningRepository.recordDebtPayment(currentUserId, debt, amountCents, accountId, clientRequestId)
    }

    fun deleteDebt(debtId: String) = runMutation("Deuda eliminada") {
        planningRepository.deleteDebt(currentUserId, debtId)
    }

    // --- Recurring ---
    fun saveRecurring(
        recurringId: String?,
        title: String,
        type: TransactionType,
        amountCents: Long,
        categoryKey: String,
        accountId: String,
        frequency: RecurrenceFrequency,
        nextDueMillis: Long,
        active: Boolean,
        unused: Boolean = false
    ) = runMutation(if (recurringId == null) "Recurrente creado" else "Recurrente actualizado") {
        planningRepository.saveRecurring(currentUserId, recurringId, title, type, amountCents, categoryKey, accountId, frequency, nextDueMillis, active, unused)
    }

    fun toggleRecurringUnused(bill: RecurringBill) = runMutation(
        if (!bill.unused) "Marcada como sin usar" else "Marcada en uso"
    ) {
        planningRepository.toggleRecurringUnused(currentUserId, bill)
    }

    fun payRecurring(
        bill: RecurringBill,
        clientRequestId: String = UUID.randomUUID().toString()
    ) = runMutation("Pago registrado: ${bill.title}", haptic = true) {
        planningRepository.payRecurring(currentUserId, bill, clientRequestId)
    }

    fun deleteRecurring(recurringId: String) = runMutation("Recurrente eliminado") {
        planningRepository.deleteRecurring(currentUserId, recurringId)
    }

    // --- Custom Categories ---
    fun saveCustomCategory(
        categoryId: String?,
        name: String,
        type: TransactionType,
        colorHex: String,
        iconKey: String,
        subcategories: List<String>
    ) = runMutation(if (categoryId == null) "Categoría creada" else "Categoría actualizada") {
        planningRepository.saveCustomCategory(currentUserId, categoryId, name, type, colorHex, iconKey, subcategories)
    }

    fun deleteCustomCategory(categoryId: String) = runMutation("Categoría eliminada") {
        planningRepository.deleteCustomCategory(currentUserId, categoryId)
    }

    // --- Data Privacy ---
    fun deleteAllUserData() = runMutation("Cuenta y registros desactivados permanentemente") {
        profileRepository.deleteAllUserData(currentUserId)
    }

    private data class CoreQuad(
        val profile: UserProfile,
        val accounts: List<Account>,
        val transactions: List<TransactionRecord>,
        val budgets: List<Budget>
    )

    private data class SecondaryQuint(
        val goals: List<SavingsGoal>,
        val debts: List<Debt>,
        val recurring: List<RecurringBill>,
        val categories: List<CustomCategory>,
        val monthKey: String
    )

    private companion object {
        const val TAG = "FinanceVM"
    }
}
