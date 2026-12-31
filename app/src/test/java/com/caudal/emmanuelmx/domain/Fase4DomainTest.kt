package com.caudal.emmanuelmx.domain

import com.caudal.emmanuelmx.data.Account
import com.caudal.emmanuelmx.data.AccountType
import com.caudal.emmanuelmx.data.Budget
import com.caudal.emmanuelmx.data.RecurrenceFrequency
import com.caudal.emmanuelmx.data.RecurringBill
import com.caudal.emmanuelmx.data.SavingsGoal
import com.caudal.emmanuelmx.data.TransactionRecord
import com.caudal.emmanuelmx.data.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class Fase4DomainTest {

    private fun millisFor(year: Int, monthOneBased: Int, day: Int, hour: Int = 12): Long =
        Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthOneBased - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    @Test
    fun `generate prioritizes alerts over warnings positives and info with rollover budget exceeded`() {
        val now = millisFor(2026, 12, 28)
        val accounts = listOf(
            Account(id = "a1", name = "Banco", type = AccountType.CHECKING.name, balanceCents = 5_000L),
            Account(
                id = "cc1",
                name = "Oro",
                type = AccountType.CREDIT_CARD.name,
                balanceCents = -9_500L,
                creditLimitCents = 10_000L,
                paymentDueDay = 29L
            ),
            Account(id = "arch", name = "Vieja", type = AccountType.CHECKING.name, balanceCents = 999_999L, archived = true)
        )
        val budgets = listOf(
            Budget(id = "b_prev", categoryKey = "FOOD", monthlyLimitCents = 10_000L, monthKey = "2026-11", rollover = true),
            Budget(id = "b_cur", categoryKey = "FOOD", monthlyLimitCents = 10_000L, monthKey = "2026-12", rollover = true),
            Budget(id = "b_zero", categoryKey = "HOUSING", monthlyLimitCents = 0L, monthKey = "2026-12"),
            Budget(id = "b_del", categoryKey = "TECH", monthlyLimitCents = 1_000L, monthKey = "2026-12", deleted = true)
        )
        val transactions = listOf(
            TransactionRecord(
                id = "t_prev",
                type = TransactionType.EXPENSE.name,
                amountCents = 8_000L,
                categoryKey = "FOOD",
                accountId = "a1",
                dateMillis = millisFor(2026, 11, 15)
            ),
            TransactionRecord(
                id = "t_inc",
                type = TransactionType.INCOME.name,
                amountCents = 100_000L,
                categoryKey = "SALARY",
                accountId = "a1",
                dateMillis = millisFor(2026, 12, 5)
            ),
            TransactionRecord(
                id = "t_food",
                type = TransactionType.EXPENSE.name,
                amountCents = 15_000L, // effective limit = 10k + 2k rollover = 12k -> 125% exceeded!
                categoryKey = "FOOD",
                accountId = "a1",
                dateMillis = millisFor(2026, 12, 10)
            )
        )
        val bills = listOf(
            RecurringBill(
                id = "r1",
                title = "Renta",
                type = TransactionType.EXPENSE.name,
                amountCents = 50_000L,
                accountId = "a1",
                frequency = RecurrenceFrequency.MONTHLY.name,
                nextDueMillis = millisFor(2026, 12, 30),
                active = true,
                unused = false
            ),
            RecurringBill(
                id = "r_unused",
                title = "Gym sin uso",
                type = TransactionType.EXPENSE.name,
                amountCents = 2_000L,
                accountId = "a1",
                frequency = RecurrenceFrequency.WEEKLY.name,
                nextDueMillis = millisFor(2026, 12, 29),
                active = true,
                unused = true
            )
        )
        val goals = listOf(
            SavingsGoal(id = "g1", name = "Emergencia", targetAmountCents = 10_000L, currentAmountCents = 8_500L),
            SavingsGoal(id = "g_done", name = "Completa", targetAmountCents = 10_000L, currentAmountCents = 10_000L),
            SavingsGoal(id = "g_del", name = "Borrada", targetAmountCents = 10_000L, currentAmountCents = 9_000L, deleted = true)
        )

        val insights = FinancialInsightsEngine.generate(
            accounts = accounts,
            transactions = transactions,
            budgets = budgets,
            goals = goals,
            recurringBills = bills,
            selectedMonthKey = "2026-12",
            currencySymbol = "$",
            savingsGoalPct = 20L,
            hideBalances = false,
            categoryLabelProvider = { if (it == "FOOD") "Alimentación" else it },
            languageTag = "es",
            nowMillis = now
        )

        assertTrue(insights.any { it.kind == InsightKind.BUDGET_PACE && it.severity == InsightSeverity.ALERT })
        assertTrue(insights.any { it.kind == InsightKind.CREDIT_UTILIZATION && it.severity == InsightSeverity.ALERT && it.metricLabel == "95%" })
        assertTrue(insights.any { it.kind == InsightKind.CARD_PAYMENT_DUE && it.severity == InsightSeverity.ALERT })
        assertTrue(insights.any { it.kind == InsightKind.CASHFLOW_RISK && it.severity == InsightSeverity.ALERT })
        assertTrue(insights.any { it.kind == InsightKind.SPENDING_TREND && it.severity == InsightSeverity.WARNING })
        assertTrue(insights.any { it.kind == InsightKind.SUBSCRIPTION_AUDIT && it.severity == InsightSeverity.WARNING })
        assertTrue(insights.any { it.kind == InsightKind.SAVINGS_PACE && it.severity == InsightSeverity.POSITIVE })
        assertTrue(insights.any { it.kind == InsightKind.GOAL_PROGRESS && it.severity == InsightSeverity.POSITIVE && it.metricLabel == "85%" })

        // Verify strictly descending severity weight ordering
        val weights = insights.map { it.severity.weight }
        assertEquals(weights.sortedDescending(), weights)
    }

    @Test
    fun `generate covers warning thresholds wraparound card due date and spending drop in english`() {
        val now = millisFor(2026, 12, 28) // Dec has 31 days; due day 1 -> diff = (31 - 28) + 1 = 4 days
        val accounts = listOf(
            Account(id = "chk", name = "Checking", type = AccountType.CHECKING.name, balanceCents = 500_000L),
            Account(
                id = "cc_warn",
                name = "Sapphire",
                type = AccountType.CREDIT_CARD.name,
                balanceCents = -7_500L,
                creditLimitCents = 10_000L,
                paymentDueDay = 1L
            ),
            Account(
                id = "cc_today",
                name = "Cashback",
                type = AccountType.CREDIT_CARD.name,
                balanceCents = 0L,
                creditLimitCents = 10_000L,
                paymentDueDay = 28L
            )
        )
        val budgets = listOf(
            Budget(id = "b1", categoryKey = "FOOD", monthlyLimitCents = 10_000L, monthKey = "2026-12", rollover = false)
        )
        val transactions = listOf(
            TransactionRecord(
                id = "t_prev",
                type = TransactionType.EXPENSE.name,
                amountCents = 20_000L,
                categoryKey = "FOOD",
                accountId = "chk",
                dateMillis = millisFor(2026, 11, 10)
            ),
            TransactionRecord(
                id = "t_inc",
                type = TransactionType.INCOME.name,
                amountCents = 10_000L,
                categoryKey = "SALARY",
                accountId = "chk",
                dateMillis = millisFor(2026, 12, 5)
            ),
            TransactionRecord(
                id = "t_cur",
                type = TransactionType.EXPENSE.name,
                amountCents = 8_500L, // 85% budget -> WARNING; -58% vs 20k -> POSITIVE spending drop; savings 15% < 20% -> INFO
                categoryKey = "FOOD",
                accountId = "chk",
                dateMillis = millisFor(2026, 12, 12)
            )
        )
        val bills = listOf(
            RecurringBill(
                id = "r_bi",
                title = "Internet",
                type = TransactionType.EXPENSE.name,
                amountCents = 1_500L,
                accountId = "chk",
                frequency = RecurrenceFrequency.BIWEEKLY.name,
                nextDueMillis = millisFor(2026, 12, 29),
                active = true,
                unused = false
            ),
            RecurringBill(
                id = "r_yr",
                title = "Domain",
                type = TransactionType.EXPENSE.name,
                amountCents = 1_200L,
                accountId = "chk",
                frequency = RecurrenceFrequency.YEARLY.name,
                nextDueMillis = millisFor(2026, 12, 31),
                active = true,
                unused = false
            )
        )

        val insights = FinancialInsightsEngine.generate(
            accounts = accounts,
            transactions = transactions,
            budgets = budgets,
            goals = emptyList(),
            recurringBills = bills,
            selectedMonthKey = "2026-12",
            currencySymbol = "$",
            savingsGoalPct = 20L,
            hideBalances = false,
            categoryLabelProvider = { "Food" },
            languageTag = "en-US",
            nowMillis = now
        )

        val budgetWarning = insights.first { it.kind == InsightKind.BUDGET_PACE }
        assertEquals(InsightSeverity.WARNING, budgetWarning.severity)
        assertTrue(budgetWarning.title.startsWith("Budget near limit"))

        val cardUtil = insights.first { it.kind == InsightKind.CREDIT_UTILIZATION }
        assertEquals(InsightSeverity.WARNING, cardUtil.severity)

        val cardDues = insights.filter { it.kind == InsightKind.CARD_PAYMENT_DUE }
        assertEquals(2, cardDues.size)
        assertTrue(cardDues.any { it.severity == InsightSeverity.WARNING && it.message.contains("4 day(s)") })
        assertTrue(cardDues.any { it.severity == InsightSeverity.ALERT && it.message.contains("due today") })

        val trend = insights.first { it.kind == InsightKind.SPENDING_TREND }
        assertEquals(InsightSeverity.POSITIVE, trend.severity)
        assertTrue(trend.title.startsWith("Lower spending"))

        val subs = insights.first { it.kind == InsightKind.SUBSCRIPTION_AUDIT }
        assertEquals(InsightSeverity.INFO, subs.severity)
        assertTrue(subs.title.contains("Monthly recurring commitments"))

        val savings = insights.first { it.kind == InsightKind.SAVINGS_PACE }
        assertEquals(InsightSeverity.INFO, savings.severity)
        assertTrue(savings.title.contains("below target"))
    }

    @Test
    fun `generate hides amounts when hideBalances is true and formats portuguese insights`() {
        val now = millisFor(2026, 12, 15)
        val accounts = listOf(
            Account(id = "a1", name = "Conta", type = AccountType.CHECKING.name, balanceCents = 50_000L),
            Account(id = "cc", name = "Nubank", type = AccountType.CREDIT_CARD.name, balanceCents = -7_200L, creditLimitCents = 10_000L, paymentDueDay = 15L)
        )
        val budgets = listOf(
            Budget(id = "b1", categoryKey = "COFFEE", monthlyLimitCents = 5_000L, monthKey = "2026-12")
        )
        val transactions = listOf(
            TransactionRecord(
                id = "t_inc",
                type = TransactionType.INCOME.name,
                amountCents = 100_000L,
                categoryKey = "SALARY",
                accountId = "a1",
                dateMillis = millisFor(2026, 12, 2)
            ),
            TransactionRecord(
                id = "t_exp",
                type = TransactionType.EXPENSE.name,
                amountCents = 6_000L,
                categoryKey = "COFFEE",
                accountId = "a1",
                dateMillis = millisFor(2026, 12, 10)
            )
        )
        val goals = listOf(
            SavingsGoal(id = "g1", name = "Reserva", targetAmountCents = 20_000L, currentAmountCents = 16_000L)
        )
        val bills = listOf(
            RecurringBill(
                id = "r1",
                title = "Streaming",
                type = TransactionType.EXPENSE.name,
                amountCents = 5_000L,
                accountId = "a1",
                frequency = RecurrenceFrequency.MONTHLY.name,
                nextDueMillis = millisFor(2026, 12, 20),
                active = true,
                unused = true
            )
        )

        val ptInsights = FinancialInsightsEngine.generate(
            accounts = accounts,
            transactions = transactions,
            budgets = budgets,
            goals = goals,
            recurringBills = bills,
            selectedMonthKey = "2026-12",
            currencySymbol = "R$",
            savingsGoalPct = 20L,
            hideBalances = true,
            categoryLabelProvider = { "Café" },
            languageTag = "pt-BR",
            nowMillis = now
        )

        assertTrue(ptInsights.any { it.kind == InsightKind.BUDGET_PACE && it.title.contains("Orçamento excedido") })
        assertTrue(ptInsights.any { it.kind == InsightKind.SPENDING_TREND && it.title.contains("Maior categoria") })
        assertTrue(ptInsights.any { it.kind == InsightKind.SUBSCRIPTION_AUDIT && it.title.contains("assinatura") })
        assertTrue(ptInsights.any { it.kind == InsightKind.GOAL_PROGRESS && it.title.contains("Meta quase concluída") })

        // No raw monetary digits leaked when hideBalances = true
        val budgetMsg = ptInsights.first { it.kind == InsightKind.BUDGET_PACE }.message
        val subMetric = ptInsights.first { it.kind == InsightKind.SUBSCRIPTION_AUDIT }.metricLabel!!
        val goalMsg = ptInsights.first { it.kind == InsightKind.GOAL_PROGRESS }.message
        assertTrue(budgetMsg.contains("••••"))
        assertFalse(budgetMsg.contains("60"))
        assertTrue(subMetric.contains("••••"))
        assertTrue(goalMsg.contains("••••"))

        assertEquals("en", FinancialInsightsEngine.normalizeLang("EN-gb"))
        assertEquals("pt", FinancialInsightsEngine.normalizeLang("pt-PT"))
        assertEquals("es", FinancialInsightsEngine.normalizeLang("fr-FR"))
    }
}
