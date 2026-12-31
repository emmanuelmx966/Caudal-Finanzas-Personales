package com.caudal.emmanuelmx.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.caudal.emmanuelmx.data.Budget
import com.caudal.emmanuelmx.data.BudgetRepository
import com.caudal.emmanuelmx.data.Debt
import com.caudal.emmanuelmx.data.DebtDirection
import com.caudal.emmanuelmx.data.InterestType
import com.caudal.emmanuelmx.data.PlanningRepository
import com.caudal.emmanuelmx.data.RecurrenceFrequency
import com.caudal.emmanuelmx.data.RecurringBill
import com.caudal.emmanuelmx.data.SavingsGoal
import com.caudal.emmanuelmx.data.TransactionType
import com.caudal.emmanuelmx.domain.usecases.ProcessDebtPaymentUseCase
import com.caudal.emmanuelmx.domain.usecases.SyncRecurringBillsUseCase
import com.caudal.emmanuelmx.ui.FeedbackEvent
import com.caudal.emmanuelmx.ui.FinanceSessionState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Orchestrates Budgets, Goals, Debts, Recurring Bills, and Custom Categories.
 */
@HiltViewModel
class PlanningViewModel @Inject constructor(
    private val sessionState: FinanceSessionState,
    private val budgetRepository: BudgetRepository,
    private val planningRepository: PlanningRepository,
    private val processDebtPaymentUseCase: ProcessDebtPaymentUseCase,
    private val syncRecurringBillsUseCase: SyncRecurringBillsUseCase
) : ViewModel() {

    fun shiftMonth(delta: Int) = sessionState.shiftMonth(delta)
    fun selectCurrentMonth() = sessionState.selectCurrentMonth()

    // --- Budgets ---
    fun saveBudget(
        budgetId: String?,
        categoryKey: String,
        monthlyLimitCents: Long,
        monthKey: String,
        alertThresholdPct: Long,
        rollover: Boolean
    ) {
        val userId = sessionState.currentUserId()
        val msg = if (budgetId == null) "Presupuesto creado" else "Presupuesto actualizado"
        viewModelScope.launch {
            sessionState.runMutation(msg) {
                budgetRepository.saveBudget(userId, budgetId, categoryKey, monthlyLimitCents, monthKey, alertThresholdPct, rollover)
            }
        }
    }

    fun transferBetweenBudgets(from: Budget, to: Budget, amountCents: Long) {
        val userId = sessionState.currentUserId()
        viewModelScope.launch {
            sessionState.runMutation("Fondos movidos entre sobres", haptic = true) {
                budgetRepository.transferBetweenBudgets(userId, from, to, amountCents)
            }
        }
    }

    fun deleteBudget(budgetId: String) {
        val userId = sessionState.currentUserId()
        viewModelScope.launch {
            sessionState.runMutation("Presupuesto eliminado") {
                budgetRepository.deleteBudget(userId, budgetId)
            }
        }
    }

    // --- Savings Goals ---
    fun saveGoal(
        goalId: String?,
        name: String,
        targetAmountCents: Long,
        currentAmountCents: Long,
        targetDateMillis: Long?,
        colorHex: String,
        iconKey: String,
        accountId: String?,
        priority: Long
    ) {
        val userId = sessionState.currentUserId()
        val msg = if (goalId == null) "Meta creada" else "Meta actualizada"
        viewModelScope.launch {
            sessionState.runMutation(msg, haptic = true) {
                planningRepository.saveGoal(userId, goalId, name, targetAmountCents, currentAmountCents, targetDateMillis, colorHex, iconKey, accountId, priority)
            }
        }
    }

    fun contributeToGoal(
        goal: SavingsGoal,
        amountCents: Long,
        sourceAccountId: String?,
        clientRequestId: String = ""
    ) {
        val userId = sessionState.currentUserId()
        viewModelScope.launch {
            // Deterministic idempotency key: goal + amount + progress at the time
            // of the action (see ProcessDebtPaymentUseCase for the rationale).
            val reqId = clientRequestId.ifBlank {
                "goal_${goal.id}_${amountCents}_${goal.currentAmountCents}"
            }
            planningRepository.contributeToGoal(userId, goal, amountCents, sourceAccountId, reqId)
                .onSuccess {
                    val willComplete = goal.currentAmountCents < goal.targetAmountCents &&
                        (goal.currentAmountCents + amountCents) >= goal.targetAmountCents
                    if (willComplete) {
                        sessionState.emitEvent(FeedbackEvent.GoalCompleted(goal.name))
                    } else {
                        sessionState.emitEvent(FeedbackEvent.Message("Aporte registrado en ${goal.name}", haptic = true))
                    }
                }
                .onFailure { err ->
                    sessionState.emitEvent(FeedbackEvent.Message(err.localizedMessage ?: "No se pudo registrar el aporte."))
                }
        }
    }

    fun deleteGoal(goalId: String) {
        val userId = sessionState.currentUserId()
        viewModelScope.launch {
            sessionState.runMutation("Meta eliminada") {
                planningRepository.deleteGoal(userId, goalId)
            }
        }
    }

    // --- Debts ---
    fun saveDebt(
        debtId: String?,
        name: String,
        direction: DebtDirection,
        totalAmountCents: Long,
        remainingAmountCents: Long,
        interestRatePct: Double,
        interestType: InterestType,
        minimumPaymentCents: Long,
        dueDayOfMonth: Long,
        counterparty: String
    ) {
        val userId = sessionState.currentUserId()
        val msg = if (debtId == null) "Registro guardado" else "Registro actualizado"
        viewModelScope.launch {
            sessionState.runMutation(msg) {
                planningRepository.saveDebt(userId, debtId, name, direction, totalAmountCents, remainingAmountCents, interestRatePct, interestType, minimumPaymentCents, dueDayOfMonth, counterparty)
            }
        }
    }

    fun recordDebtPayment(
        debt: Debt,
        amountCents: Long,
        accountId: String?,
        clientRequestId: String = ""
    ) {
        val userId = sessionState.currentUserId()
        viewModelScope.launch {
            processDebtPaymentUseCase(userId, debt, amountCents, accountId, clientRequestId)
                .onSuccess { outcome ->
                    val msg = when {
                        outcome.willPayOffDebt -> "¡Deuda liquidada: ${debt.name}!"
                        !outcome.coversMonthlyInterest -> "Abono registrado (no cubre el interés mensual)"
                        else -> "Abono registrado en ${debt.name}"
                    }
                    sessionState.emitEvent(FeedbackEvent.Message(msg, haptic = true))
                }
                .onFailure { err ->
                    sessionState.emitEvent(FeedbackEvent.Message(err.localizedMessage ?: "No se pudo registrar el abono."))
                }
        }
    }

    fun deleteDebt(debtId: String) {
        val userId = sessionState.currentUserId()
        viewModelScope.launch {
            sessionState.runMutation("Deuda eliminada") {
                planningRepository.deleteDebt(userId, debtId)
            }
        }
    }

    // --- Recurring Bills ---
    fun saveRecurring(
        recurringId: String?,
        title: String,
        type: TransactionType,
        amountCents: Long,
        categoryKey: String,
        accountId: String,
        frequency: RecurrenceFrequency,
        nextDueMillis: Long,
        active: Boolean,
        unused: Boolean = false
    ) {
        val userId = sessionState.currentUserId()
        val msg = if (recurringId == null) "Recurrente creado" else "Recurrente actualizado"
        viewModelScope.launch {
            sessionState.runMutation(msg) {
                syncRecurringBillsUseCase.save(userId, recurringId, title, type, amountCents, categoryKey, accountId, frequency, nextDueMillis, active, unused)
            }
        }
    }

    fun toggleRecurringUnused(bill: RecurringBill) {
        val userId = sessionState.currentUserId()
        val msg = if (!bill.unused) "Marcada como sin usar" else "Marcada en uso"
        viewModelScope.launch {
            sessionState.runMutation(msg) {
                syncRecurringBillsUseCase.toggleUnused(userId, bill)
            }
        }
    }

    fun payRecurring(bill: RecurringBill, clientRequestId: String = "") {
        val userId = sessionState.currentUserId()
        viewModelScope.launch {
            sessionState.runMutation("Pago registrado: ${bill.title}", haptic = true) {
                syncRecurringBillsUseCase.payBill(userId, bill, clientRequestId)
            }
        }
    }

    fun deleteRecurring(recurringId: String) {
        val userId = sessionState.currentUserId()
        viewModelScope.launch {
            sessionState.runMutation("Recurrente eliminado") {
                syncRecurringBillsUseCase.delete(userId, recurringId)
            }
        }
    }

    // --- Custom Categories ---
    fun saveCustomCategory(
        categoryId: String?,
        name: String,
        type: TransactionType,
        colorHex: String,
        iconKey: String,
        subcategories: List<String>
    ) {
        val userId = sessionState.currentUserId()
        val msg = if (categoryId == null) "Categoría creada" else "Categoría actualizada"
        viewModelScope.launch {
            sessionState.runMutation(msg) {
                planningRepository.saveCustomCategory(userId, categoryId, name, type, colorHex, iconKey, subcategories)
            }
        }
    }

    fun deleteCustomCategory(categoryId: String) {
        val userId = sessionState.currentUserId()
        viewModelScope.launch {
            sessionState.runMutation("Categoría eliminada") {
                planningRepository.deleteCustomCategory(userId, categoryId)
            }
        }
    }
}
