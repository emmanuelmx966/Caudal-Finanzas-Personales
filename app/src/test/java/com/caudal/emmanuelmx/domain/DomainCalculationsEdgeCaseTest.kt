package com.caudal.emmanuelmx.domain

import com.caudal.emmanuelmx.data.Account
import com.caudal.emmanuelmx.data.Budget
import com.caudal.emmanuelmx.data.Debt
import com.caudal.emmanuelmx.data.DebtDirection
import com.caudal.emmanuelmx.data.DebtPayoffStrategy
import com.caudal.emmanuelmx.data.RecurrenceFrequency
import com.caudal.emmanuelmx.data.RecurringBill
import com.caudal.emmanuelmx.data.TransactionRecord
import com.caudal.emmanuelmx.data.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Edge-case unit test suite for pure domain calculations (EPIC-002 Task 2.13).
 */
class DomainCalculationsEdgeCaseTest {

    private val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    @Test
    fun computeNetWorth_handlesEmptyZeroNegativeAndLargeBalances() {
        assertEquals(Triple(0L, 0L, 0L), FinanceCalculations.computeNetWorth(emptyList(), emptyList()))

        val accounts = listOf(
            Account(id = "zero", balanceCents = 0L, includedInNetWorth = true),
            Account(id = "big_pos", balanceCents = 500_000_000_000L, includedInNetWorth = true),
            Account(id = "neg", balanceCents = -250_000L, includedInNetWorth = true),
            Account(id = "excluded", balanceCents = 999_999L, includedInNetWorth = false),
            Account(id = "archived", balanceCents = 999_999L, archived = true),
            Account(id = "deleted", balanceCents = 999_999L, deleted = true)
        )
        val debts = listOf(
            Debt(id = "owe", direction = DebtDirection.OWED_BY_ME.name, remainingAmountCents = 100_000L),
            Debt(id = "owed", direction = DebtDirection.OWED_TO_ME.name, remainingAmountCents = 50_000L),
            Debt(id = "del", direction = DebtDirection.OWED_BY_ME.name, remainingAmountCents = 900_000L, deleted = true)
        )

        val (assets, liabilities, net) = FinanceCalculations.computeNetWorth(accounts, debts)
        assertEquals(500_000_050_000L, assets)
        assertEquals(350_000L, liabilities)
        assertEquals(499_999_700_000L, net)
    }

    @Test
    fun interestAndPayoff_handlesZeroNegativeAndExtremeRates() {
        // Zero & negative balances
        assertEquals(0L, FinanceCalculations.monthlyInterestCents(0L, 24.0))
        assertEquals(0L, FinanceCalculations.monthlyInterestCents(-5_000L, 24.0))
        assertEquals(0L, FinanceCalculations.monthlyInterestCents(100_000L, 0.0))
        assertEquals(0L, FinanceCalculations.monthlyInterestCents(100_000L, -5.0))
        assertEquals(16_667L, FinanceCalculations.monthlyInterestCents(100_000L, 200.0))

        // Coverage checks
        assertTrue(FinanceCalculations.isPaymentCoveringMonthlyInterest(0L, 0L, 24.0))
        assertFalse(FinanceCalculations.isPaymentCoveringMonthlyInterest(10_000L, 0L, 12.0))
        assertTrue(FinanceCalculations.isPaymentCoveringMonthlyInterest(10_000L, 500L, 0.0))
        assertTrue(FinanceCalculations.isPaymentCoveringMonthlyInterest(10_000L, 500L, -3.0))
        assertFalse(FinanceCalculations.isPaymentCoveringMonthlyInterest(100_000L, 10_000L, 200.0))

        // Payoff months
        assertEquals(0, FinanceCalculations.estimatePayoffMonths(-100L, 1_000L, 12.0))
        assertNull(FinanceCalculations.estimatePayoffMonths(10_000L, 0L, 12.0))
        assertEquals(4, FinanceCalculations.estimatePayoffMonths(10_000L, 3_000L, 0.0))
        assertEquals(4, FinanceCalculations.estimatePayoffMonths(10_000L, 3_000L, -2.0))
        assertNull(FinanceCalculations.estimatePayoffMonths(100_000L, 1_000L, 120.0))
        // At 0% interest formula divides directly; very tiny payment with 0.01% APR exceeds 600-month cap and returns null
        assertEquals(10_000_000, FinanceCalculations.estimatePayoffMonths(1_000_000_000L, 100L, 0.0))
        assertNull(FinanceCalculations.estimatePayoffMonths(100_000_000L, 10_000L, 0.01))
        assertNull(FinanceCalculations.estimatePayoffDateMillis(100_000L, 100L, 24.0))
        assertNotNull(FinanceCalculations.estimatePayoffDateMillis(50_000L, 10_000L, 12.0, fromMillis = dateFmt.parse("2024-02-29")!!.time))
    }

    @Test
    fun savingsRate_clampsExtremeDeficitsAndHandlesNegativeIncome() {
        assertEquals(0, FinanceCalculations.computeSavingsRatePct(0L, 0L))
        assertEquals(0, FinanceCalculations.computeSavingsRatePct(-1000L, 500L))
        assertEquals(100, FinanceCalculations.computeSavingsRatePct(50_000L, 0L))
        assertEquals(-999, FinanceCalculations.computeSavingsRatePct(1_000L, 50_000L))
    }

    @Test
    fun budgetRollover_handlesNullPreviousMonth() {
        val current = Budget(id = "b1", categoryKey = "FOOD", monthlyLimitCents = 25_000L, monthKey = "2026-12", rollover = true)
        assertEquals(25_000L, FinanceCalculations.computeEffectiveBudgetLimit(current, null, 0L))
    }

    @Test
    fun sortDebts_excludesDeletedAndPlacesSettledLast() {
        val debts = listOf(
            Debt(id = "deleted", remainingAmountCents = 5_000L, interestRatePct = 50.0, deleted = true),
            Debt(id = "settled", remainingAmountCents = 0L, interestRatePct = 40.0),
            Debt(id = "a", remainingAmountCents = 50_000L, interestRatePct = 10.0),
            Debt(id = "b", remainingAmountCents = 20_000L, interestRatePct = 25.0)
        )
        assertEquals(listOf("b", "a", "settled"), FinanceCalculations.sortDebtsByStrategy(debts, DebtPayoffStrategy.SNOWBALL).map { it.id })
        assertEquals(listOf("b", "a", "settled"), FinanceCalculations.sortDebtsByStrategy(debts, DebtPayoffStrategy.AVALANCHE).map { it.id })
        assertTrue(FinanceCalculations.sortDebtsByStrategy(emptyList(), DebtPayoffStrategy.SNOWBALL).isEmpty())
    }

    @Test
    fun cashFlowProjection_handlesLeapYearAndInvalidMonthKey() {
        assertTrue(FinanceCalculations.computeMonthCashFlowProjections("invalid", 10_000L, emptyList(), emptyList()).isEmpty())
        assertTrue(FinanceCalculations.computeMonthCashFlowProjections("2024-13", 10_000L, emptyList(), emptyList()).isEmpty())

        val feb2024 = FinanceCalculations.computeMonthCashFlowProjections(
            monthKey = "2024-02",
            currentLiquidityCents = 100_000L,
            transactions = listOf(
                TransactionRecord(id = "tx1", type = TransactionType.EXPENSE.name, amountCents = 15_000L, dateMillis = dateFmt.parse("2024-02-29")!!.time),
                TransactionRecord(id = "tx_del", type = TransactionType.EXPENSE.name, amountCents = 50_000L, dateMillis = dateFmt.parse("2024-02-10")!!.time, deleted = true)
            ),
            recurringBills = listOf(
                RecurringBill(id = "r_inc", title = "Bono", type = TransactionType.INCOME.name, amountCents = 20_000L, nextDueMillis = dateFmt.parse("2024-02-28")!!.time, frequency = RecurrenceFrequency.MONTHLY.name, active = true),
                RecurringBill(id = "r_exp", title = "Luz", type = TransactionType.EXPENSE.name, amountCents = 5_000L, nextDueMillis = dateFmt.parse("2024-02-29")!!.time, frequency = RecurrenceFrequency.MONTHLY.name, active = true)
            ),
            todayMillis = dateFmt.parse("2024-02-15")!!.time
        )
        assertEquals(29, feb2024.size)
        assertEquals(120_000L, feb2024[28]!!.projectedBalanceCents)
        // Post-dated real expense (tx1, Feb 29) and the scheduled bill both count
        // toward the projection now: projectedBalance[29] - projectedBalance[28]
        // equals dayNetDeltaCents (previously the real transaction was shown in
        // dayNetDeltaCents but silently excluded from the projected balance).
        assertEquals(100_000L, feb2024[29]!!.projectedBalanceCents)
        assertEquals(-20_000L, feb2024[29]!!.dayNetDeltaCents)
        assertTrue(feb2024[29]!!.hasActivity)
        assertTrue(feb2024[29]!!.isPositive)
        assertFalse(feb2024[1]!!.hasActivity)

        val feb2025 = FinanceCalculations.computeMonthCashFlowProjections(
            monthKey = "2025-02",
            currentLiquidityCents = 10_000L,
            transactions = emptyList(),
            recurringBills = emptyList(),
            todayMillis = dateFmt.parse("2025-02-10")!!.time
        )
        assertEquals(28, feb2025.size)
    }

    @Test
    fun expandRecurring_ignoresInactiveDeletedAndZeroDue() {
        val start = dateFmt.parse("2026-01-01")!!.time
        val end = dateFmt.parse("2026-01-31")!!.time
        val bills = listOf(
            RecurringBill(id = "weekly", title = "Gym", nextDueMillis = dateFmt.parse("2026-01-02")!!.time, frequency = RecurrenceFrequency.WEEKLY.name, active = true),
            RecurringBill(id = "inactive", title = "Old", nextDueMillis = dateFmt.parse("2026-01-02")!!.time, active = false),
            RecurringBill(id = "deleted", title = "Del", nextDueMillis = dateFmt.parse("2026-01-02")!!.time, deleted = true),
            RecurringBill(id = "zero", title = "Zero", nextDueMillis = 0L, active = true)
        )
        val occurrences = FinanceCalculations.expandRecurringOccurrencesInRange(bills, start, end)
        assertEquals(5, occurrences.size) // Jan 2, 9, 16, 23, 30
        assertTrue(occurrences.all { it.second.id == "weekly" })
    }

    @Test
    fun stressTest_handlesTwoThousandTransactionsUnderOneSecond() {
        val baseMillis = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 1, 12, 0, 0)
        }.timeInMillis
        val txs = (1..2000).map { i ->
            TransactionRecord(
                id = "tx_$i",
                type = if (i % 5 == 0) TransactionType.INCOME.name else TransactionType.EXPENSE.name,
                amountCents = (i * 100L),
                categoryKey = if (i % 2 == 0) "FOOD" else "TRANSPORT",
                dateMillis = baseMillis + (i % 28) * 86_400_000L
            )
        }
        val budgets = listOf(
            Budget(id = "b1", categoryKey = "FOOD", monthlyLimitCents = 100_000_000L, monthKey = "2026-12")
        )
        val started = System.currentTimeMillis()
        val safe = FinanceCalculations.calculateSafeToSpend(
            currentBalanceCents = 500_000_000L,
            recurringBills = emptyList(),
            budgets = budgets,
            transactions = txs,
            monthKey = "2026-12",
            asOfEndOfDayMillis = baseMillis + 86_400_000L * 28
        )
        val elapsed = System.currentTimeMillis() - started
        assertTrue(safe > 0L)
        assertTrue("Expected < 1000ms, got ${elapsed}ms", elapsed < 1000L)
    }

    @Test
    fun safeToSpend_excludesDeletedBillsBudgetsAndTransactions() {
        val d = dateFmt.parse("2026-12-15")!!.time
        val result = FinanceCalculations.calculateSafeToSpend(
            currentBalanceCents = 100_000L,
            recurringBills = listOf(
                RecurringBill(id = "del", amountCents = 50_000L, nextDueMillis = d, deleted = true),
                RecurringBill(id = "off", amountCents = 50_000L, nextDueMillis = d, active = false)
            ),
            budgets = listOf(
                Budget(id = "b_del", categoryKey = "FOOD", monthlyLimitCents = 40_000L, monthKey = "2026-12", deleted = true),
                Budget(id = "b_over", categoryKey = "FOOD", monthlyLimitCents = 20_000L, monthKey = "2026-12")
            ),
            transactions = listOf(
                TransactionRecord(id = "t_over", type = TransactionType.EXPENSE.name, amountCents = 35_000L, categoryKey = "FOOD", dateMillis = d),
                TransactionRecord(id = "t_del", type = TransactionType.EXPENSE.name, amountCents = 99_000L, categoryKey = "FOOD", dateMillis = d, deleted = true)
            ),
            monthKey = "2026-12",
            asOfEndOfDayMillis = d
        )
        // Overspent budget clamps unused portion to 0; deleted bill/budget ignored
        assertEquals(100_000L, result)
    }
}
