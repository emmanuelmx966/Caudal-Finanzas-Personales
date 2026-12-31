package com.caudal.emmanuelmx.domain.usecases

import com.caudal.emmanuelmx.data.Account
import com.caudal.emmanuelmx.data.AccountRepository
import com.caudal.emmanuelmx.data.Budget
import com.caudal.emmanuelmx.data.BudgetRepository
import com.caudal.emmanuelmx.data.CustomCategory
import com.caudal.emmanuelmx.data.Debt
import com.caudal.emmanuelmx.data.PlanningRepository
import com.caudal.emmanuelmx.data.ProfileRepository
import com.caudal.emmanuelmx.data.RecurringBill
import com.caudal.emmanuelmx.data.SavingsGoal
import com.caudal.emmanuelmx.data.TransactionRecord
import com.caudal.emmanuelmx.data.TransactionRepository
import com.caudal.emmanuelmx.data.UserProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject

/**
 * Pure domain snapshot aggregating all collections needed to render the user's finances.
 */
data class DashboardSnapshot(
    val profile: UserProfile,
    val accounts: List<Account>,
    val transactions: List<TransactionRecord>,
    val budgets: List<Budget>,
    val goals: List<SavingsGoal>,
    val debts: List<Debt>,
    val recurringBills: List<RecurringBill>,
    val customCategories: List<CustomCategory>,
    val selectedMonthKey: String
)

/**
 * Orchestrates live repository streams into a single reactive [DashboardSnapshot].
 */
class GetDashboardDataUseCase @Inject constructor(
    private val profileRepository: ProfileRepository,
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val budgetRepository: BudgetRepository,
    private val planningRepository: PlanningRepository
) {
    operator fun invoke(
        userId: String,
        initialDisplayName: String,
        initialEmail: String?,
        selectedMonthKey: Flow<String>
    ): Flow<DashboardSnapshot> {
        val coreFlow = combine(
            profileRepository.observeProfile(userId),
            accountRepository.observeAccounts(userId),
            transactionRepository.observeTransactions(userId),
            budgetRepository.observeBudgets(userId)
        ) { profile, accounts, txs, budgets ->
            CoreQuad(
                profile = profile ?: UserProfile(
                    id = userId,
                    displayName = initialDisplayName.ifBlank { "Usuario" },
                    email = initialEmail.orEmpty()
                ),
                accounts = accounts,
                transactions = txs,
                budgets = budgets
            )
        }

        val secondaryFlow = combine(
            planningRepository.observeGoals(userId),
            planningRepository.observeDebts(userId),
            planningRepository.observeRecurring(userId),
            planningRepository.observeCustomCategories(userId),
            selectedMonthKey
        ) { goals, debts, recurring, categories, monthKey ->
            SecondaryQuint(goals, debts, recurring, categories, monthKey)
        }

        return combine(coreFlow, secondaryFlow) { core, sec ->
            DashboardSnapshot(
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
        }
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
}
