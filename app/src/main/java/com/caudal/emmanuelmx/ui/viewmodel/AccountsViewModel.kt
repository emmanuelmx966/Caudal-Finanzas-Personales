package com.caudal.emmanuelmx.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.caudal.emmanuelmx.data.AccountRepository
import com.caudal.emmanuelmx.data.AccountType
import com.caudal.emmanuelmx.ui.FinanceSessionState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Orchestrates account creation, updates, archiving, restoration, and soft-deletion.
 */
@HiltViewModel
class AccountsViewModel @Inject constructor(
    private val sessionState: FinanceSessionState,
    private val accountRepository: AccountRepository
) : ViewModel() {

    fun createBasicAccounts() {
        val userId = sessionState.currentUserId()
        viewModelScope.launch {
            sessionState.runMutation("Cuentas básicas creadas", haptic = true) {
                accountRepository.createBasicAccounts(userId)
            }
        }
    }

    fun saveAccount(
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
    ) {
        val userId = sessionState.currentUserId()
        val msg = if (accountId == null) "Cuenta creada" else "Cuenta actualizada"
        viewModelScope.launch {
            sessionState.runMutation(msg, haptic = true) {
                accountRepository.saveAccount(
                    userId, accountId, name, type, balanceCents, creditLimitCents,
                    colorHex, iconKey, includedInNetWorth, referenceNumber,
                    statementDay, paymentDueDay, investmentKind, linkedGoalId, currencyCode
                )
            }
        }
    }

    fun setAccountArchived(accountId: String, archived: Boolean) {
        val userId = sessionState.currentUserId()
        val msg = if (archived) "Cuenta archivada" else "Cuenta restaurada"
        viewModelScope.launch {
            sessionState.runMutation(msg) {
                accountRepository.setAccountArchived(userId, accountId, archived)
            }
        }
    }

    fun deleteAccount(accountId: String) {
        val userId = sessionState.currentUserId()
        viewModelScope.launch {
            sessionState.runMutation("Cuenta archivada y eliminada") {
                accountRepository.deleteAccount(userId, accountId)
            }
        }
    }
}
