package com.caudal.emmanuelmx.domain.usecases

import com.caudal.emmanuelmx.data.PlanningRepository
import com.caudal.emmanuelmx.data.RecurrenceFrequency
import com.caudal.emmanuelmx.data.RecurringBill
import com.caudal.emmanuelmx.data.TransactionType
import com.caudal.emmanuelmx.domain.FinanceCalculations
import javax.inject.Inject

/**
 * Coordinates recurring bill lookup, upcoming/overdue detection, and idempotent payment
 * execution via [PlanningRepository].
 */
class SyncRecurringBillsUseCase @Inject constructor(
    private val planningRepository: PlanningRepository
) {
    fun dueBills(
        bills: List<RecurringBill>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<RecurringBill> = bills
        .filter { it.active && !it.deleted && it.nextDueMillis in 1L..nowMillis }
        .sortedBy { it.nextDueMillis }

    fun upcomingOccurrences(
        bills: List<RecurringBill>,
        nowMillis: Long = System.currentTimeMillis(),
        windowDays: Int = 7
    ): List<Pair<Long, RecurringBill>> {
        val windowMs = windowDays.coerceAtLeast(1) * 86_400_000L
        return FinanceCalculations.expandRecurringOccurrencesInRange(
            bills = bills,
            startMillis = nowMillis - 86_400_000L,
            endMillis = nowMillis + windowMs
        ).sortedBy { it.first }
    }

    suspend fun payBill(
        userId: String,
        bill: RecurringBill,
        clientRequestId: String = ""
    ): Result<Unit> {
        if (userId.isBlank()) return Result.failure(IllegalArgumentException("Sesión de usuario inválida."))
        if (!bill.active || bill.deleted) {
            return Result.failure(IllegalStateException("Este pago recurrente no está activo."))
        }
        // DETERMINISTIC IDEMPOTENCY: paying the same recurring period twice (double
        // tap, network retry, or a restored duplicate action) is rejected by the
        // repository because the document id "rec_<billId>_<dueMillis>" already
        // exists. A random key per invocation would defeat the dedup guard and
        // allow double-spend. The key is derived from the SAME charset that
        // FinanceRepository.sanitizeRequestId keeps ([A-Za-z0-9_-], ≤64).
        val reqId = clientRequestId.ifBlank { "rec_${bill.id}_${bill.nextDueMillis}" }
        return planningRepository.payRecurring(
            userId = userId,
            bill = bill,
            clientRequestId = reqId
        )
    }

    suspend fun toggleUnused(userId: String, bill: RecurringBill): Result<Unit> {
        if (userId.isBlank()) return Result.failure(IllegalArgumentException("Sesión de usuario inválida."))
        return planningRepository.toggleRecurringUnused(userId, bill)
    }

    suspend fun save(
        userId: String,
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
    ): Result<Unit> {
        if (userId.isBlank()) return Result.failure(IllegalArgumentException("Sesión de usuario inválida."))
        if (title.isBlank()) return Result.failure(IllegalArgumentException("Ingresa un título para el recurrente."))
        if (amountCents <= 0L) return Result.failure(IllegalArgumentException("El monto debe ser mayor a cero."))
        if (accountId.isBlank()) return Result.failure(IllegalArgumentException("Selecciona una cuenta."))
        return planningRepository.saveRecurring(
            userId, recurringId, title.trim(), type, amountCents, categoryKey,
            accountId, frequency, nextDueMillis, active, unused
        )
    }

    suspend fun delete(userId: String, recurringId: String): Result<Unit> {
        if (userId.isBlank()) return Result.failure(IllegalArgumentException("Sesión de usuario inválida."))
        return planningRepository.deleteRecurring(userId, recurringId)
    }
}
