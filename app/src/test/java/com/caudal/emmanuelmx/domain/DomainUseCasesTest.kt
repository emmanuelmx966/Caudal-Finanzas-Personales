package com.caudal.emmanuelmx.domain

import com.caudal.emmanuelmx.data.Account
import com.caudal.emmanuelmx.data.AccountRepository
import com.caudal.emmanuelmx.data.AccountType
import com.caudal.emmanuelmx.data.Budget
import com.caudal.emmanuelmx.data.BudgetRepository
import com.caudal.emmanuelmx.data.CurrencyOption
import com.caudal.emmanuelmx.data.CustomCategory
import com.caudal.emmanuelmx.data.DateFormatPref
import com.caudal.emmanuelmx.data.Debt
import com.caudal.emmanuelmx.data.DebtDirection
import com.caudal.emmanuelmx.data.FirstDayPref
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
import com.caudal.emmanuelmx.data.UserProfile
import com.caudal.emmanuelmx.domain.usecases.CalculateSafeToSpendUseCase
import com.caudal.emmanuelmx.domain.usecases.ExecuteTransactionUseCase
import com.caudal.emmanuelmx.domain.usecases.GetDashboardDataUseCase
import com.caudal.emmanuelmx.domain.usecases.ProcessDebtPaymentUseCase
import com.caudal.emmanuelmx.domain.usecases.SyncRecurringBillsUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Isolated unit tests for all 5 domain use cases (EPIC-002 Tasks 2.6 & 2.13).
 */
class DomainUseCasesTest {

    private val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    @Test
    fun getDashboardDataUseCase_combinesAllStreamsWithDefaultProfileFallback() = runBlocking {
        val monthFlow = MutableStateFlow("2026-12")
        val useCase = GetDashboardDataUseCase(
            profileRepository = FakeProfileRepo(null),
            accountRepository = FakeAccountRepo(listOf(Account(id = "a1", balanceCents = 50_000L))),
            transactionRepository = FakeTxRepo(),
            budgetRepository = FakeBudgetRepo(listOf(Budget(id = "b1", monthKey = "2026-12", monthlyLimitCents = 10_000L))),
            planningRepository = FakePlanningRepo()
        )
        val snapshot = useCase("u1", "", "test@caudal.app", monthFlow).first()
        assertEquals("Usuario", snapshot.profile.displayName)
        assertEquals("test@caudal.app", snapshot.profile.email)
        assertEquals(1, snapshot.accounts.size)
        assertEquals(1, snapshot.budgets.size)
        assertEquals("2026-12", snapshot.selectedMonthKey)
    }

    @Test
    fun executeTransactionUseCase_validatesInputsAndAssignsIdempotencyKey() = runBlocking {
        val repo = FakeTxRepo()
        val useCase = ExecuteTransactionUseCase(repo)

        assertTrue(useCase.save("", null, TransactionType.EXPENSE, 100L, "FOOD", "a1", null, "", 1L).isFailure)
        assertTrue(useCase.save("u1", null, TransactionType.EXPENSE, 0L, "FOOD", "a1", null, "", 1L).isFailure)
        assertTrue(useCase.save("u1", null, TransactionType.EXPENSE, 100L, "FOOD", "", null, "", 1L).isFailure)
        assertTrue(useCase.save("u1", null, TransactionType.TRANSFER, 100L, "TRANSFER", "a1", "a1", "", 1L).isFailure)
        assertTrue(useCase.save("u1", null, TransactionType.TRANSFER, 100L, "TRANSFER", "a1", null, "", 1L).isFailure)

        val ok = useCase.save("u1", null, TransactionType.EXPENSE, 2_500L, "FOOD", "a1", null, "Café", 1_700_000L, clientRequestId = null)
        assertTrue(ok.isSuccess)
        assertNotNull(repo.lastRequestId)
        assertTrue(repo.lastRequestId!!.isNotBlank())

        val tx = TransactionRecord(id = "tx1")
        assertTrue(useCase.softDelete("", tx).isFailure)
        assertTrue(useCase.softDelete("u1", tx).isSuccess)
        assertTrue(useCase.restore("", tx).isFailure)
        assertTrue(useCase.restore("u1", tx).isSuccess)
        assertTrue(useCase.permanentlyDelete("", tx).isFailure)
        assertTrue(useCase.permanentlyDelete("u1", tx).isSuccess)

        assertTrue(useCase.importBatch("", "a1", emptyList()).isFailure)
        assertTrue(useCase.importBatch("u1", "", emptyList()).isFailure)
        assertTrue(useCase.importBatch("u1", "a1", emptyList()).isFailure)
        val rows = listOf(ParsedCsvRow(1L, TransactionType.EXPENSE, "FOOD", 100L, "Nota", emptyList(), false, "k1"))
        assertTrue(useCase.importBatch("u1", "a1", rows).isSuccess)
    }

    @Test
    fun calculateSafeToSpendUseCase_scopesLiquidAndSingleAccountsProperly() {
        val useCase = CalculateSafeToSpendUseCase()
        val now = dateFmt.parse("2026-12-15")!!.time
        val accounts = listOf(
            Account(id = "cash", type = AccountType.CASH.name, balanceCents = 20_000L),
            Account(id = "chk", type = AccountType.CHECKING.name, balanceCents = 80_000L),
            Account(id = "sav", type = AccountType.SAVINGS.name, balanceCents = 50_000L),
            Account(id = "cc", type = AccountType.CREDIT_CARD.name, balanceCents = -30_000L),
            Account(id = "arch", type = AccountType.CHECKING.name, balanceCents = 999_000L, archived = true)
        )
        val bills = listOf(
            RecurringBill(id = "b1", accountId = "chk", type = TransactionType.EXPENSE.name, amountCents = 10_000L, nextDueMillis = now, active = true)
        )
        // Global liquid = 20k + 80k + 50k = 150k - 10k bill = 140k
        assertEquals(140_000L, useCase(accounts, bills, emptyList(), emptyList(), "2026-12", null, now))
        // Single checking = 80k - 10k = 70k
        assertEquals(70_000L, useCase(accounts, bills, emptyList(), emptyList(), "2026-12", "chk", now))
        // Missing account = 0 - 0 = 0
        assertEquals(0L, useCase(accounts, bills, emptyList(), emptyList(), "2026-12", "unknown", now))
    }

    @Test
    fun processDebtPaymentUseCase_validatesAndDetectsInterestCoverageAndPayoff() = runBlocking {
        val repo = FakePlanningRepo()
        val useCase = ProcessDebtPaymentUseCase(repo)
        val debt = Debt(id = "d1", name = "Tarjeta", remainingAmountCents = 100_000L, interestRatePct = 24.0)

        assertTrue(useCase("", debt, 10_000L, "a1").isFailure)
        assertTrue(useCase("u1", debt, 0L, "a1").isFailure)
        assertTrue(useCase("u1", debt.copy(remainingAmountCents = 0L), 10_000L, "a1").isFailure)

        val lowRes = useCase("u1", debt, 1_500L, "a1")
        assertTrue(lowRes.isSuccess)
        assertFalse(lowRes.getOrThrow().coversMonthlyInterest)
        assertFalse(lowRes.getOrThrow().willPayOffDebt)
        assertEquals(2_000L, lowRes.getOrThrow().estimatedMonthlyInterestCents)

        val payoffRes = useCase("u1", debt, 100_000L, "a1")
        assertTrue(payoffRes.isSuccess)
        assertTrue(payoffRes.getOrThrow().coversMonthlyInterest)
        assertTrue(payoffRes.getOrThrow().willPayOffDebt)
    }

    @Test
    fun syncRecurringBillsUseCase_filtersDueUpcomingAndValidatesMutations() = runBlocking {
        val repo = FakePlanningRepo()
        val useCase = SyncRecurringBillsUseCase(repo)
        val now = dateFmt.parse("2026-12-15")!!.time
        val bills = listOf(
            RecurringBill(id = "due", title = "Internet", active = true, nextDueMillis = now - 3_600_000L),
            RecurringBill(id = "soon", title = "Agua", active = true, nextDueMillis = now + 2 * 86_400_000L),
            RecurringBill(id = "inactive", title = "Viejo", active = false, nextDueMillis = now - 3_600_000L)
        )

        assertEquals(listOf("due"), useCase.dueBills(bills, now).map { it.id })
        assertEquals(2, useCase.upcomingOccurrences(bills, now, windowDays = 7).size)

        assertTrue(useCase.payBill("", bills[0]).isFailure)
        assertTrue(useCase.payBill("u1", bills[2]).isFailure)
        assertTrue(useCase.payBill("u1", bills[0]).isSuccess)

        assertTrue(useCase.toggleUnused("", bills[0]).isFailure)
        assertTrue(useCase.toggleUnused("u1", bills[0]).isSuccess)

        assertTrue(useCase.save("", null, "Luz", TransactionType.EXPENSE, 500L, "BILLS", "a1", RecurrenceFrequency.MONTHLY, now, true).isFailure)
        assertTrue(useCase.save("u1", null, "", TransactionType.EXPENSE, 500L, "BILLS", "a1", RecurrenceFrequency.MONTHLY, now, true).isFailure)
        assertTrue(useCase.save("u1", null, "Luz", TransactionType.EXPENSE, 0L, "BILLS", "a1", RecurrenceFrequency.MONTHLY, now, true).isFailure)
        assertTrue(useCase.save("u1", null, "Luz", TransactionType.EXPENSE, 500L, "BILLS", "", RecurrenceFrequency.MONTHLY, now, true).isFailure)
        assertTrue(useCase.save("u1", null, "Luz", TransactionType.EXPENSE, 500L, "BILLS", "a1", RecurrenceFrequency.MONTHLY, now, true).isSuccess)

        assertTrue(useCase.delete("", "due").isFailure)
        assertTrue(useCase.delete("u1", "due").isSuccess)
    }

    private class FakeProfileRepo(profile: UserProfile?) : ProfileRepository {
        private val flow = MutableStateFlow(profile)
        override fun observeProfile(userId: String): Flow<UserProfile?> = flow
        override suspend fun ensureUserProfile(userId: String, displayName: String, email: String?) = Result.success(Unit)
        override suspend fun updateProfile(
            userId: String, displayName: String?, currency: CurrencyOption?, themeMode: ThemeMode?,
            hideBalances: Boolean?, monthlyBudgetGoalCents: Long?, dateFormat: DateFormatPref?,
            firstDayOfWeek: FirstDayPref?, savingsGoalPct: Long?, onboardingDone: Boolean?,
            secureScreenEnabled: Boolean?
        ) = Result.success(Unit)
        override suspend fun deleteAllUserData(userId: String) = Result.success(Unit)
        override suspend fun restoreBackupJson(userId: String, plainJson: String) = Result.success(0)
    }

    private class FakeAccountRepo(accounts: List<Account> = emptyList()) : AccountRepository {
        private val flow = MutableStateFlow(accounts)
        override fun observeAccounts(userId: String): Flow<List<Account>> = flow
        override suspend fun createBasicAccounts(userId: String) = Result.success(Unit)
        override suspend fun saveAccount(
            userId: String, accountId: String?, name: String, type: AccountType, balanceCents: Long,
            creditLimitCents: Long?, colorHex: String, iconKey: String, includedInNetWorth: Boolean,
            referenceNumber: String?, statementDay: Long?, paymentDueDay: Long?, investmentKind: String?,
            linkedGoalId: String?, currencyCode: String?
        ) = Result.success(Unit)
        override suspend fun setAccountArchived(userId: String, accountId: String, archived: Boolean) = Result.success(Unit)
        override suspend fun deleteAccount(userId: String, accountId: String) = Result.success(Unit)
    }

    private class FakeTxRepo : TransactionRepository {
        private val flow = MutableStateFlow<List<TransactionRecord>>(emptyList())
        var lastRequestId: String? = null
        override fun observeTransactions(userId: String): Flow<List<TransactionRecord>> = flow
        override suspend fun saveTransaction(
            userId: String, existing: TransactionRecord?, type: TransactionType, amountCents: Long,
            categoryKey: String, accountId: String, toAccountId: String?, note: String, dateMillis: Long,
            feeCents: Long?, subcategory: String?, tags: List<String>, recurringId: String?, clientRequestId: String,
            originalCurrencyCode: String?, originalAmountCents: Long?, exchangeRate: Double?
        ): Result<Unit> {
            lastRequestId = clientRequestId
            return Result.success(Unit)
        }
        override suspend fun softDeleteTransaction(userId: String, tx: TransactionRecord) = Result.success(Unit)
        override suspend fun restoreTransaction(userId: String, tx: TransactionRecord) = Result.success(Unit)
        override suspend fun permanentlyDeleteTransaction(userId: String, tx: TransactionRecord) = Result.success(Unit)
        override suspend fun importTransactionsBatch(userId: String, accountId: String, rows: List<ParsedCsvRow>) = Result.success(Unit)
    }

    private class FakeBudgetRepo(budgets: List<Budget> = emptyList()) : BudgetRepository {
        private val flow = MutableStateFlow(budgets)
        override fun observeBudgets(userId: String): Flow<List<Budget>> = flow
        override suspend fun saveBudget(
            userId: String, budgetId: String?, categoryKey: String, monthlyLimitCents: Long,
            monthKey: String, alertThresholdPct: Long, rollover: Boolean
        ) = Result.success(Unit)
        override suspend fun transferBetweenBudgets(userId: String, fromBudget: Budget, toBudget: Budget, amountCents: Long) = Result.success(Unit)
        override suspend fun deleteBudget(userId: String, budgetId: String) = Result.success(Unit)
    }

    private class FakePlanningRepo : PlanningRepository {
        override fun observeGoals(userId: String): Flow<List<SavingsGoal>> = MutableStateFlow(emptyList())
        override fun observeDebts(userId: String): Flow<List<Debt>> = MutableStateFlow(emptyList())
        override fun observeRecurring(userId: String): Flow<List<RecurringBill>> = MutableStateFlow(emptyList())
        override fun observeCustomCategories(userId: String): Flow<List<CustomCategory>> = MutableStateFlow(emptyList())
        override suspend fun saveGoal(
            userId: String, goalId: String?, name: String, targetAmountCents: Long, currentAmountCents: Long,
            targetDateMillis: Long?, colorHex: String, iconKey: String, accountId: String?, priority: Long
        ) = Result.success(Unit)
        override suspend fun contributeToGoal(
            userId: String, goal: SavingsGoal, amountCents: Long, sourceAccountId: String?, clientRequestId: String
        ) = Result.success(Unit)
        override suspend fun deleteGoal(userId: String, goalId: String) = Result.success(Unit)
        override suspend fun saveDebt(
            userId: String, debtId: String?, name: String, direction: DebtDirection, totalAmountCents: Long,
            remainingAmountCents: Long, interestRatePct: Double, interestType: InterestType,
            minimumPaymentCents: Long, dueDayOfMonth: Long, counterparty: String
        ) = Result.success(Unit)
        override suspend fun recordDebtPayment(
            userId: String, debt: Debt, amountCents: Long, accountId: String?, clientRequestId: String
        ) = Result.success(Unit)
        override suspend fun deleteDebt(userId: String, debtId: String) = Result.success(Unit)
        override suspend fun saveRecurring(
            userId: String, recurringId: String?, title: String, type: TransactionType, amountCents: Long,
            categoryKey: String, accountId: String, frequency: RecurrenceFrequency, nextDueMillis: Long,
            active: Boolean, unused: Boolean
        ) = Result.success(Unit)
        override suspend fun toggleRecurringUnused(userId: String, bill: RecurringBill) = Result.success(Unit)
        override suspend fun payRecurring(userId: String, bill: RecurringBill, clientRequestId: String) = Result.success(Unit)
        override suspend fun deleteRecurring(userId: String, recurringId: String) = Result.success(Unit)
        override suspend fun saveCustomCategory(
            userId: String, categoryId: String?, name: String, type: TransactionType,
            colorHex: String, iconKey: String, subcategories: List<String>
        ) = Result.success(Unit)
        override suspend fun deleteCustomCategory(userId: String, categoryId: String) = Result.success(Unit)
    }
}
