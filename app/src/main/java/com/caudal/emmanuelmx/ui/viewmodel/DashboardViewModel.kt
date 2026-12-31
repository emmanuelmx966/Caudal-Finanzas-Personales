package com.caudal.emmanuelmx.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.caudal.emmanuelmx.data.AccountRepository
import com.caudal.emmanuelmx.data.ProfileRepository
import com.caudal.emmanuelmx.data.RecurringBill
import com.caudal.emmanuelmx.data.UiState
import com.caudal.emmanuelmx.domain.usecases.CalculateSafeToSpendUseCase
import com.caudal.emmanuelmx.domain.usecases.SyncRecurringBillsUseCase
import com.caudal.emmanuelmx.ui.FeedbackEvent
import com.caudal.emmanuelmx.ui.FinanceDashboardData
import com.caudal.emmanuelmx.ui.FinanceSessionState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

/**
 * Orchestrates Overview and Cash-Flow Calendar screens without holding business logic.
 */
@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val sessionState: FinanceSessionState,
    private val profileRepository: ProfileRepository,
    private val accountRepository: AccountRepository,
    private val calculateSafeToSpendUseCase: CalculateSafeToSpendUseCase,
    private val syncRecurringBillsUseCase: SyncRecurringBillsUseCase
) : ViewModel() {

    val uiState: StateFlow<UiState<FinanceDashboardData>> = sessionState.uiState
    val isBusy: StateFlow<Boolean> = sessionState.isBusy
    val events: SharedFlow<FeedbackEvent> = sessionState.events
    val selectedMonthKey: StateFlow<String> = sessionState.selectedMonthKey
    val isOnline: StateFlow<Boolean> = sessionState.isOnline
    val pendingSyncCount: StateFlow<Int> = sessionState.pendingSyncCount

    fun bindUser(userId: String, displayName: String, email: String?) {
        sessionState.bindUser(userId, displayName, email)
    }

    fun syncPendingNow() {
        viewModelScope.launch {
            sessionState.syncPendingTransactions(silentIfEmpty = false)
        }
    }

    fun shiftMonth(delta: Int) = sessionState.shiftMonth(delta)

    fun selectCurrentMonth() = sessionState.selectCurrentMonth()

    fun getSafeToSpendToday(accountId: String = ""): Long {
        val current = (uiState.value as? UiState.Success)?.data ?: return 0L
        return calculateSafeToSpendUseCase(
            accounts = current.accounts,
            recurringBills = current.recurringBills,
            budgets = current.budgets,
            transactions = current.transactions,
            monthKey = current.selectedMonthKey,
            accountId = accountId.takeIf { it.isNotBlank() }
        )
    }

    fun toggleHideBalances(currentHidden: Boolean) {
        val userId = sessionState.currentUserId()
        viewModelScope.launch {
            sessionState.runMutation {
                profileRepository.updateProfile(userId, hideBalances = !currentHidden)
            }
        }
    }

    fun createBasicAccounts() {
        val userId = sessionState.currentUserId()
        viewModelScope.launch {
            sessionState.runMutation("Cuentas básicas creadas", haptic = true) {
                accountRepository.createBasicAccounts(userId)
            }
        }
    }

    fun payRecurring(bill: RecurringBill, clientRequestId: String = UUID.randomUUID().toString()) {
        val userId = sessionState.currentUserId()
        viewModelScope.launch {
            sessionState.runMutation("Pago registrado: ${bill.title}", haptic = true) {
                syncRecurringBillsUseCase.payBill(userId, bill, clientRequestId)
            }
        }
    }
}
