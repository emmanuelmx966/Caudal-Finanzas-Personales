package com.caudal.emmanuelmx.domain

import com.caudal.emmanuelmx.data.Account
import com.caudal.emmanuelmx.data.Budget
import com.caudal.emmanuelmx.data.DayCashFlowProjection
import com.caudal.emmanuelmx.data.Debt
import com.caudal.emmanuelmx.data.DebtDirection
import com.caudal.emmanuelmx.data.DebtPayoffStrategy
import com.caudal.emmanuelmx.data.FormatUtils
import com.caudal.emmanuelmx.data.RecurringBill
import com.caudal.emmanuelmx.data.TransactionRecord
import com.caudal.emmanuelmx.data.TransactionType
import java.util.Calendar
import kotlin.math.ceil
import kotlin.math.roundToLong

/**
 * Pure domain calculation service (EPIC-002 Task 2.6).
 * Contains zero Android UI/Firebase SDK dependencies so all financial formulas are
 * deterministic and exhaustively testable on the JVM.
 */
object FinanceCalculations {

    fun computeNetWorth(
        accounts: List<Account>,
        debts: List<Debt>
    ): Triple<Long, Long, Long> {
        val activeIncluded = accounts.filter { !it.archived && !it.deleted && it.includedInNetWorth }
        val activeDebts = debts.filter { !it.deleted }
        // Saturating sums: plain Long addition wraps on overflow (corrupted data,
        // tampered FX caches), which would silently report an absurd net worth.
        // FIX: fold requires (Acc, Element) -> Acc, so we use explicit lambdas
        // that extract the numeric value before calling addSaturating.
        val assets = activeIncluded
            .filter { it.balanceCents > 0L }
            .fold(0L) { acc, account -> addSaturating(acc, account.balanceCents) } +
            activeDebts
                .filter { it.debtDirection == DebtDirection.OWED_TO_ME }
                .fold(0L) { acc, debt -> addSaturating(acc, debt.remainingAmountCents) }
        val liabilities = activeIncluded
            .filter { it.balanceCents < 0L }
            .fold(0L) { acc, account -> addSaturating(acc, -account.balanceCents) } +
            activeDebts
                .filter { it.debtDirection == DebtDirection.OWED_BY_ME }
                .fold(0L) { acc, debt -> addSaturating(acc, debt.remainingAmountCents) }
        return Triple(assets, liabilities, addSaturating(assets, -liabilities))
    }

    /** Long addition that saturates instead of wrapping around on overflow. */
    private fun addSaturating(a: Long, b: Long): Long = try {
        Math.addExact(a, b)
    } catch (_: ArithmeticException) {
        if (b > 0L) Long.MAX_VALUE else Long.MIN_VALUE
    }

    /**
     * Safe to Spend ("Saldo Seguro") formula:
     * currentBalance + scheduledRecurringIncome(<= endOfToday) - scheduledRecurringExpense(<= endOfToday) - unusedAllocatedBudget
     */
    fun calculateSafeToSpend(
        currentBalanceCents: Long,
        recurringBills: List<RecurringBill>,
        budgets: List<Budget>,
        transactions: List<TransactionRecord>,
        monthKey: String,
        asOfEndOfDayMillis: Long,
        accountId: String? = null
    ): Long {
        val scopedBills = recurringBills.filter { bill ->
            bill.active && !bill.deleted &&
                bill.nextDueMillis <= asOfEndOfDayMillis &&
                (accountId == null || bill.accountId == accountId)
        }
        val scheduledIncome = scopedBills
            .filter { it.transactionType == TransactionType.INCOME }
            .sumOf { it.amountCents }
        val scheduledExpense = scopedBills
            .filter { it.transactionType == TransactionType.EXPENSE }
            .sumOf { it.amountCents }

        val unusedAllocatedBudget = if (accountId == null) {
            val monthExpensesByCat = transactions
                .filter {
                    !it.deleted &&
                        it.transactionType == TransactionType.EXPENSE &&
                        FormatUtils.monthKeyFromMillis(it.dateMillis) == monthKey
                }
                .groupBy { it.categoryKey }
                .mapValues { (_, list) -> list.sumOf { it.amountCents } }

            budgets
                .filter { !it.deleted && it.monthKey == monthKey }
                .sumOf { budget ->
                    val spent = monthExpensesByCat[budget.categoryKey] ?: 0L
                    (budget.monthlyLimitCents - spent).coerceAtLeast(0L)
                }
        } else {
            0L
        }

        return currentBalanceCents + scheduledIncome - scheduledExpense - unusedAllocatedBudget
    }

    fun monthlyInterestCents(remainingCents: Long, annualInterestRatePct: Double): Long {
        if (remainingCents <= 0L || annualInterestRatePct <= 0.0) return 0L
        val monthlyRate = (annualInterestRatePct / 100.0) / 12.0
        return (remainingCents.toDouble() * monthlyRate).roundToLong()
    }

    fun isPaymentCoveringMonthlyInterest(
        remainingCents: Long,
        monthlyPaymentCents: Long,
        annualInterestRatePct: Double
    ): Boolean {
        if (remainingCents <= 0L) return true
        if (monthlyPaymentCents <= 0L) return false
        val monthlyRate = (annualInterestRatePct / 100.0) / 12.0
        if (monthlyRate <= 0.0) return true
        return monthlyPaymentCents.toDouble() > remainingCents.toDouble() * monthlyRate
    }

    fun computeSavingsRatePct(incomeCents: Long, expenseCents: Long): Int {
        if (incomeCents <= 0L) return 0
        return (((incomeCents - expenseCents).toDouble() / incomeCents.toDouble()) * 100.0)
            .toInt()
            .coerceIn(-999, 100)
    }

    fun computeEffectiveBudgetLimit(
        budget: Budget,
        previousMonthBudget: Budget?,
        previousMonthSpentCents: Long
    ): Long {
        if (!budget.rollover || previousMonthBudget == null) return budget.monthlyLimitCents
        val unused = (previousMonthBudget.monthlyLimitCents - previousMonthSpentCents).coerceAtLeast(0L)
        return budget.monthlyLimitCents + unused
    }

    fun sortDebtsByStrategy(debts: List<Debt>, strategy: DebtPayoffStrategy): List<Debt> {
        val visible = debts.filter { !it.deleted }
        val active = visible.filter { it.remainingAmountCents > 0L }
        val settled = visible.filter { it.remainingAmountCents <= 0L }
        val sortedActive = when (strategy) {
            DebtPayoffStrategy.SNOWBALL -> active.sortedBy { it.remainingAmountCents }
            DebtPayoffStrategy.AVALANCHE -> active.sortedByDescending { it.interestRatePct }
        }
        return sortedActive + settled
    }

    fun estimatePayoffMonths(
        remainingCents: Long,
        monthlyPaymentCents: Long,
        annualInterestRatePct: Double
    ): Int? {
        if (remainingCents <= 0L) return 0
        if (monthlyPaymentCents <= 0L) return null
        val monthlyRate = (annualInterestRatePct / 100.0) / 12.0
        if (monthlyRate <= 0.0) {
            return ceil(remainingCents.toDouble() / monthlyPaymentCents.toDouble()).toInt()
        }
        var balance = remainingCents.toDouble()
        val payment = monthlyPaymentCents.toDouble()
        if (payment <= balance * monthlyRate) return null
        var months = 0
        while (balance > 0.0 && months < 600) {
            balance = balance * (1.0 + monthlyRate) - payment
            months++
        }
        return if (months >= 600) null else months
    }

    fun estimatePayoffDateMillis(
        remainingCents: Long,
        monthlyPaymentCents: Long,
        annualInterestRatePct: Double,
        fromMillis: Long = System.currentTimeMillis()
    ): Long? {
        val months = estimatePayoffMonths(remainingCents, monthlyPaymentCents, annualInterestRatePct) ?: return null
        val cal = Calendar.getInstance().apply {
            timeInMillis = fromMillis
            add(Calendar.MONTH, months)
        }
        return cal.timeInMillis
    }

    fun expandRecurringOccurrencesInRange(
        bills: List<RecurringBill>,
        startMillis: Long,
        endMillis: Long
    ): List<Pair<Long, RecurringBill>> {
        val results = mutableListOf<Pair<Long, RecurringBill>>()
        bills.filter { it.active && !it.deleted && it.nextDueMillis > 0L }.forEach { bill ->
            var cursor = bill.nextDueMillis
            var guard = 0
            while (cursor <= endMillis && guard < 400) {
                if (cursor >= startMillis) {
                    results.add(cursor to bill)
                }
                val next = FormatUtils.nextRecurrenceMillis(cursor, bill.recurrenceFrequency)
                if (next <= cursor) break
                cursor = next
                guard++
            }
        }
        return results
    }

    fun computeMonthCashFlowProjections(
        monthKey: String,
        currentLiquidityCents: Long,
        transactions: List<TransactionRecord>,
        recurringBills: List<RecurringBill>,
        todayMillis: Long = System.currentTimeMillis()
    ): Map<Int, DayCashFlowProjection> {
        val parts = monthKey.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: return emptyMap()
        val monthZeroBased = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
        if (monthZeroBased !in 0..11) return emptyMap()

        val startCal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val daysInMonth = startCal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val endCal = (startCal.clone() as Calendar).apply {
            set(Calendar.DAY_OF_MONTH, daysInMonth)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }

        val todayStart = Calendar.getInstance().apply {
            timeInMillis = todayMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val todayEnd = Calendar.getInstance().apply {
            timeInMillis = todayMillis
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis

        val realByDay = transactions
            .filter { !it.deleted && it.dateMillis in startCal.timeInMillis..endCal.timeInMillis }
            .groupBy { tx ->
                Calendar.getInstance().apply { timeInMillis = tx.dateMillis }.get(Calendar.DAY_OF_MONTH)
            }

        val recByDay = expandRecurringOccurrencesInRange(recurringBills, startCal.timeInMillis, endCal.timeInMillis)
            .groupBy { (dueMillis, _) ->
                Calendar.getInstance().apply { timeInMillis = dueMillis }.get(Calendar.DAY_OF_MONTH)
            }
            .mapValues { (_, pairs) -> pairs.map { it.second } }

        val map = mutableMapOf<Int, DayCashFlowProjection>()
        var runningBalance = currentLiquidityCents

        for (day in 1..daysInMonth) {
            val dayStart = (startCal.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, day) }.timeInMillis
            val real = realByDay[day].orEmpty()
            val scheduled = recByDay[day].orEmpty()

            val dayIncome = real.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amountCents } +
                scheduled.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amountCents }
            val dayExpense = real.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amountCents } +
                scheduled.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amountCents }

            if (dayStart >= todayStart) {
                // Scheduled bills due today are NOT yet in currentLiquidity (unpaid),
                // so they must lower today's projection — this keeps the calendar
                // consistent with calculateSafeToSpend, which also counts bills
                // due <= end of today. Previously the calendar skipped today.
                val scheduledDelta = scheduled.sumOf {
                    if (it.transactionType == TransactionType.INCOME) it.amountCents else -it.amountCents
                }
                runningBalance += scheduledDelta
                if (dayStart > todayEnd) {
                    // Post-dated real transactions are not yet reflected in the
                    // account balances either; include their future delta.
                    val realDelta =
                        real.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amountCents } -
                            real.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amountCents }
                    runningBalance += realDelta
                }
            }
            val netDelta = dayIncome - dayExpense
            map[day] = DayCashFlowProjection(
                dayOfMonth = day,
                dateMillis = dayStart,
                projectedBalanceCents = runningBalance,
                dayNetDeltaCents = netDelta,
                realTransactions = real,
                scheduledRecurring = scheduled
            )
        }
        return map
    }
}