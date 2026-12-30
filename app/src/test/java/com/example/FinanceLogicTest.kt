package com.example

import com.example.data.Account
import com.example.data.Budget
import com.example.data.Debt
import com.example.data.DebtDirection
import com.example.data.DebtPayoffStrategy
import com.example.data.ExportImportUtils
import com.example.data.FinanceCalculations
import com.example.data.FormatUtils
import com.example.data.RecurrenceFrequency
import com.example.data.SecurityPreferences
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

class FinanceLogicTest {

    @Test
    fun netWorth_excludesArchivedAndExcludedAccounts_andCountsDebts() {
        val accounts = listOf(
            Account(id = "a1", balanceCents = 100_000L, includedInNetWorth = true, archived = false),
            Account(id = "a2", balanceCents = -20_000L, includedInNetWorth = true, archived = false),
            Account(id = "a3", balanceCents = 50_000L, includedInNetWorth = false, archived = false),
            Account(id = "a4", balanceCents = 99_000L, includedInNetWorth = true, archived = true)
        )
        val debts = listOf(
            Debt(id = "d1", direction = DebtDirection.OWED_BY_ME.name, remainingAmountCents = 15_000L),
            Debt(id = "d2", direction = DebtDirection.OWED_TO_ME.name, remainingAmountCents = 5_000L)
        )

        val (assets, liabilities, net) = FinanceCalculations.computeNetWorth(accounts, debts)
        assertEquals(105_000L, assets)
        assertEquals(35_000L, liabilities)
        assertEquals(70_000L, net)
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
    fun estimatePayoffMonths_handlesZeroInterestAndInsufficientPayment() {
        assertEquals(0, FinanceCalculations.estimatePayoffMonths(0L, 10_000L, 12.0))
        assertEquals(5, FinanceCalculations.estimatePayoffMonths(50_000L, 10_000L, 0.0))
        assertNull(FinanceCalculations.estimatePayoffMonths(100_000L, 1_000L, 24.0)) // interest = 2_000/mo > payment
        val months = FinanceCalculations.estimatePayoffMonths(100_000L, 10_000L, 12.0)
        assertEquals(11, months)
    }

    @Test
    fun csvImport_parsesRowsAndDetectsDuplicates() {
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val existingMillis = dateFmt.parse("2026-12-01")!!.time
        val existing = listOf(
            TransactionRecord(
                id = "e1",
                type = TransactionType.EXPENSE.name,
                amountCents = 1250L,
                note = "Cafe",
                dateMillis = existingMillis
            )
        )
        val csv = """
            Fecha,Tipo,Categoría,Cuenta,Monto,Nota,Etiquetas
            2026-12-01,Gasto,Café y salidas,Efectivo,12.50,Cafe,trabajo;mañana
            2026-12-02,Ingreso,Salario,Banco,1500.00,Nómina,mensual
        """.trimIndent()

        val parsed = ExportImportUtils.parseCsvForImport(csv, existing)
        assertEquals(2, parsed.size)
        assertTrue(parsed[0].isDuplicate)
        assertEquals(1250L, parsed[0].amountCents)
        assertEquals(listOf("trabajo", "mañana"), parsed[0].tags)
        assertFalse(parsed[1].isDuplicate)
        assertEquals(TransactionType.INCOME, parsed[1].type)
        assertEquals(150_000L, parsed[1].amountCents)
    }

    @Test
    fun pinHashing_isDeterministicAndSalted() {
        val h1 = SecurityPreferences.hashPin("1234")
        val h2 = SecurityPreferences.hashPin("1234")
        val h3 = SecurityPreferences.hashPin("4321")
        assertEquals(h1, h2)
        assertNotEquals(h1, h3)
    }

    @Test
    fun recurringAdvance_advancesMonthlyCorrectly() {
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val start = dateFmt.parse("2026-01-15")!!.time
        val next = FormatUtils.nextRecurrenceMillis(start, RecurrenceFrequency.MONTHLY)
        assertEquals("2026-02-15", dateFmt.format(next))
    }
}
