package com.caudal.emmanuelmx.domain.usecases

import com.caudal.emmanuelmx.data.Debt
import com.caudal.emmanuelmx.data.PlanningRepository
import com.caudal.emmanuelmx.domain.FinanceCalculations
import java.util.UUID
import javax.inject.Inject

data class DebtPaymentOutcome(
    val coversMonthlyInterest: Boolean,
    val estimatedMonthlyInterestCents: Long,
    val willPayOffDebt: Boolean
)

/**
 * Validates debt payments, calculates interest-coverage warnings, and executes
 * idempotent payment recording via [PlanningRepository].
 */
class ProcessDebtPaymentUseCase @Inject constructor(
    private val planningRepository: PlanningRepository
) {
    suspend operator fun invoke(
        userId: String,
        debt: Debt,
        amountCents: Long,
        accountId: String?,
        clientRequestId: String = UUID.randomUUID().toString()
    ): Result<DebtPaymentOutcome> {
        if (userId.isBlank()) {
            return Result.failure(IllegalArgumentException("Sesión de usuario inválida."))
        }
        if (amountCents <= 0L) {
            return Result.failure(IllegalArgumentException("El abono debe ser mayor a cero."))
        }
        if (debt.remainingAmountCents <= 0L) {
            return Result.failure(IllegalStateException("Esta deuda ya está liquidada."))
        }

        val monthlyInterest = FinanceCalculations.monthlyInterestCents(
            remainingCents = debt.remainingAmountCents,
            annualInterestRatePct = debt.interestRatePct
        )
        val coversInterest = FinanceCalculations.isPaymentCoveringMonthlyInterest(
            remainingCents = debt.remainingAmountCents,
            monthlyPaymentCents = amountCents,
            annualInterestRatePct = debt.interestRatePct
        )
        val willPayOff = amountCents >= debt.remainingAmountCents

        return planningRepository.recordDebtPayment(
            userId = userId,
            debt = debt,
            amountCents = amountCents,
            accountId = accountId,
            clientRequestId = clientRequestId.ifBlank { UUID.randomUUID().toString() }
        ).map {
            DebtPaymentOutcome(
                coversMonthlyInterest = coversInterest,
                estimatedMonthlyInterestCents = monthlyInterest,
                willPayOffDebt = willPayOff
            )
        }
    }
}
