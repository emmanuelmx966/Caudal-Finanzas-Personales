package com.caudal.emmanuelmx.domain.usecases

import com.caudal.emmanuelmx.data.Account
import com.caudal.emmanuelmx.data.AccountType
import com.caudal.emmanuelmx.data.Budget
import com.caudal.emmanuelmx.data.FormatUtils
import com.caudal.emmanuelmx.data.RecurringBill
import com.caudal.emmanuelmx.data.TransactionRecord
import com.caudal.emmanuelmx.domain.FinanceCalculations
import java.util.Calendar
import javax.inject.Inject

/**
 * Pure domain use case that computes Safe to Spend ("Saldo Seguro") for either the
 * combined liquid balance or an individual account as of the end of the target day.
 */
class CalculateSafeToSpendUseCase @Inject constructor() {

    operator fun invoke(
        accounts: List<Account>,
        recurringBills: List<RecurringBill>,
        budgets: List<Budget>,
        transactions: List<TransactionRecord>,
        monthKey: String = FormatUtils.currentMonthKey(),
        accountId: String? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        val activeAccounts = accounts.filter { !it.archived && !it.deleted }
        val baseBalance = if (!accountId.isNullOrBlank()) {
            activeAccounts.firstOrNull { it.id == accountId }?.balanceCents ?: 0L
        } else {
            activeAccounts
                .filter {
                    it.accountType == AccountType.CASH ||
                        it.accountType == AccountType.CHECKING ||
                        it.accountType == AccountType.SAVINGS
                }
                .sumOf { it.balanceCents }
        }

        val endOfDay = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis

        return FinanceCalculations.calculateSafeToSpend(
            currentBalanceCents = baseBalance,
            recurringBills = recurringBills,
            budgets = budgets,
            transactions = transactions.filter { !it.deleted },
            monthKey = monthKey,
            asOfEndOfDayMillis = endOfDay,
            accountId = accountId?.takeIf { it.isNotBlank() }
        )
    }
}
