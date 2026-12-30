package com.example

import com.example.data.Account
import com.example.data.Budget
import com.example.data.Debt
import com.example.data.DebtDirection
import com.example.data.DebtPayoffStrategy
import com.example.data.ExportImportUtils
import com.example.data.FinanceCalculations
import com.example.data.FormatUtils
import com.example.data.ParsedCsvRow
import com.example.data.RecurrenceFrequency
import com.example.data.RecurringBill
import com.example.data.SecurityPreferences
import com.example.data.TransactionRecord
import com.example.data.TransactionRepository
import com.example.data.TransactionType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

class FinanceLogicTest {

    @Test
    fun testCalculateNetWorth_excludesArchivedAccounts() {
        val accounts = listOf(
            Account(id = "a1", balanceCents = 100_000L, includedInNetWorth = true, archived = false),
            Account(id = "a2", balanceCents = -20_000L, includedInNetWorth = true, archived = false),
            Account(id = "a3", balanceCents = 50_000L, includedInNetWorth = false, archived = false),
            Account(id = "a4", balanceCents = 99_000L, includedInNetWorth = true, archived = true),
            Account(id = "a5", balanceCents = 75_000L, includedInNetWorth = true, archived = false, deleted = true)
        )
        val debts = listOf(
            Debt(id = "d1", direction = DebtDirection.OWED_BY_ME.name, remainingAmountCents = 15_000L),
            Debt(id = "d2", direction = DebtDirection.OWED_TO_ME.name, remainingAmountCents = 5_000L),
            Debt(id = "d3", direction = DebtDirection.OWED_BY_ME.name, remainingAmountCents = 40_000L, deleted = true)
        )

        val (assets, liabilities, net) = FinanceCalculations.computeNetWorth(accounts, debts)
        assertEquals(105_000L, assets)
        assertEquals(35_000L, liabilities)
        assertEquals(70_000L, net)
    }

    @Test
    fun testSafeToSpend_deductsScheduledBills() {
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val todayMillis = dateFmt.parse("2026-12-15")!!.time
        val dueBefore = dateFmt.parse("2026-12-10")!!.time
        val dueAfter = dateFmt.parse("2026-12-28")!!.time

        val bills = listOf(
            RecurringBill(
                id = "inc1",
                title = "Salario",
                type = TransactionType.INCOME.name,
                amountCents = 50_000L,
                accountId = "a1",
                nextDueMillis = dueBefore,
                active = true
            ),
            RecurringBill(
                id = "exp1",
                title = "Renta",
                type = TransactionType.EXPENSE.name,
                amountCents = 80_000L,
                accountId = "a1",
                nextDueMillis = dueBefore,
                active = true
            ),
            RecurringBill(
                id = "exp_future",
                title = "Seguro",
                type = TransactionType.EXPENSE.name,
                amountCents = 25_000L,
                accountId = "a1",
                nextDueMillis = dueAfter,
                active = true
            )
        )
        val budgets = listOf(
            Budget(id = "b1", categoryKey = "FOOD", monthlyLimitCents = 30_000L, monthKey = "2026-12")
        )
        val txs = listOf(
            TransactionRecord(
                id = "t1",
                type = TransactionType.EXPENSE.name,
                amountCents = 10_000L,
                categoryKey = "FOOD",
                dateMillis = dueBefore
            )
        )

        // Global: 200_000 + 50_000 - 80_000 - (30_000 - 10_000) = 150_000
        val globalSafe = FinanceCalculations.calculateSafeToSpend(
            currentBalanceCents = 200_000L,
            recurringBills = bills,
            budgets = budgets,
            transactions = txs,
            monthKey = "2026-12",
            asOfEndOfDayMillis = todayMillis,
            accountId = null
        )
        assertEquals(150_000L, globalSafe)

        // Per-account: 200_000 + 50_000 - 80_000 = 170_000
        val accSafe = FinanceCalculations.calculateSafeToSpend(
            currentBalanceCents = 200_000L,
            recurringBills = bills,
            budgets = budgets,
            transactions = txs,
            monthKey = "2026-12",
            asOfEndOfDayMillis = todayMillis,
            accountId = "a1"
        )
        assertEquals(170_000L, accSafe)
    }

    @Test
    fun testIdempotency_preventsDuplicateWrites() = runBlocking {
        val fakeRepo = FakeTransactionRepository()
        val reqId = "req_unique_001"

        val first = fakeRepo.saveTransaction(
            userId = "u1",
            existing = null,
            type = TransactionType.EXPENSE,
            amountCents = 2_500L,
            categoryKey = "FOOD",
            accountId = "a1",
            toAccountId = null,
            note = "Almuerzo",
            dateMillis = 1_700_000_000_000L,
            clientRequestId = reqId
        )
        val duplicate = fakeRepo.saveTransaction(
            userId = "u1",
            existing = null,
            type = TransactionType.EXPENSE,
            amountCents = 2_500L,
            categoryKey = "FOOD",
            accountId = "a1",
            toAccountId = null,
            note = "Almuerzo",
            dateMillis = 1_700_000_000_000L,
            clientRequestId = reqId
        )

        assertTrue(first.isSuccess)
        assertTrue(duplicate.isSuccess)
        assertEquals(1, fakeRepo.storedCount())
    }

    @Test
    fun savingsRate_handlesZeroIncomeAndPositiveSavings() {
        assertEquals(0, FinanceCalculations.computeSavingsRatePct(0L, 10_000L))
        assertEquals(25, FinanceCalculations.computeSavingsRatePct(100_000L, 75_000L))
        assertEquals(-50, FinanceCalculations.computeSavingsRatePct(100_000L, 150_000L))
    }

    @Test
    fun budgetRollover_addsUnusedAmountOnlyWhenEnabled() {
        val prev = Budget(id = "p", categoryKey = "FOOD", monthlyLimitCents = 50_000L, monthKey = "2026-11")
        val currRollover = Budget(id = "c1", categoryKey = "FOOD", monthlyLimitCents = 40_000L, monthKey = "2026-12", rollover = true)
        val currNoRollover = currRollover.copy(rollover = false)

        assertEquals(55_000L, FinanceCalculations.computeEffectiveBudgetLimit(currRollover, prev, 35_000L))
        assertEquals(40_000L, FinanceCalculations.computeEffectiveBudgetLimit(currRollover, prev, 60_000L))
        assertEquals(40_000L, FinanceCalculations.computeEffectiveBudgetLimit(currNoRollover, prev, 10_000L))
    }

    @Test
    fun debtStrategySorting_snowballVsAvalanche() {
        val dLowRateSmall = Debt(id = "1", remainingAmountCents = 10_000L, interestRatePct = 5.0)
        val dHighRateLarge = Debt(id = "2", remainingAmountCents = 80_000L, interestRatePct = 28.0)
        val dSettled = Debt(id = "3", remainingAmountCents = 0L, interestRatePct = 30.0)

        val snowball = FinanceCalculations.sortDebtsByStrategy(listOf(dHighRateLarge, dSettled, dLowRateSmall), DebtPayoffStrategy.SNOWBALL)
        assertEquals(listOf("1", "2", "3"), snowball.map { it.id })

        val avalanche = FinanceCalculations.sortDebtsByStrategy(listOf(dLowRateSmall, dSettled, dHighRateLarge), DebtPayoffStrategy.AVALANCHE)
        assertEquals(listOf("2", "1", "3"), avalanche.map { it.id })
    }

    @Test
    fun estimatePayoffMonthsAndWarning_handlesInsufficientPayment() {
        assertEquals(0, FinanceCalculations.estimatePayoffMonths(0L, 10_000L, 12.0))
        assertEquals(5, FinanceCalculations.estimatePayoffMonths(50_000L, 10_000L, 0.0))
        assertNull(FinanceCalculations.estimatePayoffMonths(100_000L, 1_000L, 24.0))
        assertFalse(FinanceCalculations.isPaymentCoveringMonthlyInterest(100_000L, 2_000L, 24.0))
        assertTrue(FinanceCalculations.isPaymentCoveringMonthlyInterest(100_000L, 10_000L, 12.0))
        assertEquals(2_000L, FinanceCalculations.monthlyInterestCents(100_000L, 24.0))
        assertNotNull(FinanceCalculations.estimatePayoffDateMillis(100_000L, 10_000L, 12.0))
    }

    @Test
    fun csvImport_detectsExactDuplicateByIdempotencyKey() {
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val existingMillis = dateFmt.parse("2026-12-01")!!.time
        val existing = listOf(
            TransactionRecord(
                id = "doc_1",
                clientRequestId = "idem_exact_abc",
                type = TransactionType.EXPENSE.name,
                amountCents = 1250L,
                note = "Cafe original",
                dateMillis = existingMillis
            )
        )
        val csv = """
            Fecha,Tipo,Categoría,Cuenta,Monto,Nota,Etiquetas,idempotency_key
            2026-12-05,Gasto,Café y salidas,Efectivo,99.99,Nota modificada,trabajo,idem_exact_abc
            2026-12-02,Ingreso,Salario,Banco,1500.00,Nómina,mensual,idem_new_xyz
        """.trimIndent()

        val parsed = ExportImportUtils.parseCsvForImport(csv, existing)
        assertEquals(2, parsed.size)
        // Even though date/amount/note changed, idempotency_key guarantees 100% duplicate match
        assertTrue(parsed[0].isDuplicate)
        assertEquals("idem_exact_abc", parsed[0].idempotencyKey)
        assertFalse(parsed[1].isDuplicate)
        assertEquals("idem_new_xyz", parsed[1].idempotencyKey)
    }

    @Test
    fun pinHashing_usesPerDeviceSaltPbkdf2() {
        val saltA = SecurityPreferences.generateSalt()
        val saltB = SecurityPreferences.generateSalt()
        val h1 = SecurityPreferences.derivePinHash("1234", saltA, iterations = 1_000)
        val h2 = SecurityPreferences.derivePinHash("1234", saltA, iterations = 1_000)
        val hDifferentSalt = SecurityPreferences.derivePinHash("1234", saltB, iterations = 1_000)
        val hDifferentPin = SecurityPreferences.derivePinHash("4321", saltA, iterations = 1_000)

        assertTrue(h1.startsWith("${SecurityPreferences.HASH_SCHEME_PBKDF2}:"))
        assertEquals(h1, h2)
        assertNotEquals(h1, hDifferentSalt)
        assertNotEquals(h1, hDifferentPin)
    }

    @Test
    fun recurringAdvance_advancesMonthlyCorrectly() {
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val start = dateFmt.parse("2026-01-15")!!.time
        val next = FormatUtils.nextRecurrenceMillis(start, RecurrenceFrequency.MONTHLY)
        assertEquals("2026-02-15", dateFmt.format(next))
    }

    private class FakeTransactionRepository : TransactionRepository {
        private val store = linkedMapOf<String, TransactionRecord>()
        private val flow = MutableStateFlow<List<TransactionRecord>>(emptyList())

        fun storedCount(): Int = store.size

        override fun observeTransactions(userId: String): Flow<List<TransactionRecord>> = flow

        override suspend fun saveTransaction(
            userId: String,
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
            recurringId: String?,
            clientRequestId: String
        ): Result<Unit> {
            val key = existing?.id?.takeIf { it.isNotBlank() } ?: clientRequestId
            if (existing == null && store.containsKey(key)) {
                return Result.success(Unit)
            }
            store[key] = TransactionRecord(
                id = key,
                type = type.name,
                amountCents = amountCents,
                categoryKey = categoryKey,
                accountId = accountId,
                toAccountId = toAccountId,
                note = note,
                dateMillis = dateMillis,
                feeCents = feeCents,
                subcategory = subcategory,
                tags = tags,
                clientRequestId = clientRequestId
            )
            flow.value = store.values.toList()
            return Result.success(Unit)
        }

        override suspend fun softDeleteTransaction(userId: String, tx: TransactionRecord) = Result.success(Unit)
        override suspend fun restoreTransaction(userId: String, tx: TransactionRecord) = Result.success(Unit)
        override suspend fun permanentlyDeleteTransaction(userId: String, tx: TransactionRecord) = Result.success(Unit)
        override suspend fun importTransactionsBatch(userId: String, accountId: String, rows: List<ParsedCsvRow>) = Result.success(Unit)
    }
}
