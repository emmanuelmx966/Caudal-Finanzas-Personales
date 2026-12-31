package com.caudal.emmanuelmx.data

import kotlinx.coroutines.flow.Flow

/**
 * Domain-segregated repository contracts (Interface Segregation / Dependency Inversion)
 * so ViewModels depend on abstractions rather than the concrete Firebase implementation.
 */
interface ProfileRepository {
    fun observeProfile(userId: String): Flow<UserProfile?>
    suspend fun ensureUserProfile(userId: String, displayName: String, email: String?): Result<Unit>
    suspend fun updateProfile(
        userId: String,
        displayName: String? = null,
        currency: CurrencyOption? = null,
        themeMode: ThemeMode? = null,
        hideBalances: Boolean? = null,
        monthlyBudgetGoalCents: Long? = null,
        dateFormat: DateFormatPref? = null,
        firstDayOfWeek: FirstDayPref? = null,
        savingsGoalPct: Long? = null,
        onboardingDone: Boolean? = null,
        secureScreenEnabled: Boolean? = null
    ): Result<Unit>
    suspend fun deleteAllUserData(userId: String): Result<Unit>
    suspend fun restoreBackupJson(userId: String, plainJson: String): Result<Int>
}

interface AccountRepository {
    fun observeAccounts(userId: String): Flow<List<Account>>
    suspend fun createBasicAccounts(userId: String): Result<Unit>
    suspend fun saveAccount(
        userId: String,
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
        linkedGoalId: String?,
        currencyCode: String? = null
    ): Result<Unit>
    suspend fun setAccountArchived(userId: String, accountId: String, archived: Boolean): Result<Unit>
    suspend fun deleteAccount(userId: String, accountId: String): Result<Unit>
}

interface TransactionRepository {
    fun observeTransactions(userId: String): Flow<List<TransactionRecord>>
    suspend fun saveTransaction(
        userId: String,
        existing: TransactionRecord?,
        type: TransactionType,
        amountCents: Long,
        categoryKey: String,
        accountId: String,
        toAccountId: String?,
        note: String,
        dateMillis: Long,
        feeCents: Long? = null,
        subcategory: String? = null,
        tags: List<String> = emptyList(),
        recurringId: String? = null,
        clientRequestId: String = java.util.UUID.randomUUID().toString(),
        originalCurrencyCode: String? = null,
        originalAmountCents: Long? = null,
        exchangeRate: Double? = null
    ): Result<Unit>
    suspend fun softDeleteTransaction(userId: String, tx: TransactionRecord): Result<Unit>
    suspend fun restoreTransaction(userId: String, tx: TransactionRecord): Result<Unit>
    suspend fun permanentlyDeleteTransaction(userId: String, tx: TransactionRecord): Result<Unit>
    suspend fun importTransactionsBatch(
        userId: String,
        accountId: String,
        rows: List<ParsedCsvRow>
    ): Result<Unit>
}

interface BudgetRepository {
    fun observeBudgets(userId: String): Flow<List<Budget>>
    suspend fun saveBudget(
        userId: String,
        budgetId: String?,
        categoryKey: String,
        monthlyLimitCents: Long,
        monthKey: String,
        alertThresholdPct: Long,
        rollover: Boolean
    ): Result<Unit>
    suspend fun transferBetweenBudgets(
        userId: String,
        fromBudget: Budget,
        toBudget: Budget,
        amountCents: Long
    ): Result<Unit>
    suspend fun deleteBudget(userId: String, budgetId: String): Result<Unit>
}

interface PlanningRepository {
    fun observeGoals(userId: String): Flow<List<SavingsGoal>>
    fun observeDebts(userId: String): Flow<List<Debt>>
    fun observeRecurring(userId: String): Flow<List<RecurringBill>>
    fun observeCustomCategories(userId: String): Flow<List<CustomCategory>>

    suspend fun saveGoal(
        userId: String,
        goalId: String?,
        name: String,
        targetAmountCents: Long,
        currentAmountCents: Long,
        targetDateMillis: Long?,
        colorHex: String,
        iconKey: String,
        accountId: String?,
        priority: Long
    ): Result<Unit>
    suspend fun contributeToGoal(
        userId: String,
        goal: SavingsGoal,
        amountCents: Long,
        sourceAccountId: String?,
        clientRequestId: String = java.util.UUID.randomUUID().toString()
    ): Result<Unit>
    suspend fun deleteGoal(userId: String, goalId: String): Result<Unit>

    suspend fun saveDebt(
        userId: String,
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
    ): Result<Unit>
    suspend fun recordDebtPayment(
        userId: String,
        debt: Debt,
        amountCents: Long,
        accountId: String?,
        clientRequestId: String = java.util.UUID.randomUUID().toString()
    ): Result<Unit>
    suspend fun deleteDebt(userId: String, debtId: String): Result<Unit>

    suspend fun saveRecurring(
        userId: String,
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
    ): Result<Unit>
    suspend fun toggleRecurringUnused(userId: String, bill: RecurringBill): Result<Unit>
    suspend fun payRecurring(
        userId: String,
        bill: RecurringBill,
        clientRequestId: String = java.util.UUID.randomUUID().toString()
    ): Result<Unit>
    suspend fun deleteRecurring(userId: String, recurringId: String): Result<Unit>

    suspend fun saveCustomCategory(
        userId: String,
        categoryId: String?,
        name: String,
        type: TransactionType,
        colorHex: String,
        iconKey: String,
        subcategories: List<String>
    ): Result<Unit>
    suspend fun deleteCustomCategory(userId: String, categoryId: String): Result<Unit>
}
