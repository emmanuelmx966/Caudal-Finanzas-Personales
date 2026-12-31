package com.caudal.emmanuelmx.domain.usecases

import com.caudal.emmanuelmx.data.ParsedCsvRow
import com.caudal.emmanuelmx.data.TransactionRecord
import com.caudal.emmanuelmx.data.TransactionRepository
import com.caudal.emmanuelmx.data.TransactionType
import java.util.UUID
import javax.inject.Inject

/**
 * Atomic use case encapsulating validation, idempotency key assignment, and execution
 * of transaction mutations (save, soft-delete, restore, archive-delete, CSV batch import).
 */
class ExecuteTransactionUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository
) {
    suspend fun save(
        userId: String,
        existing: TransactionRecord?,
        type: TransactionType,
        amountCents: Long,
        categoryKey: String,
        accountId: String,
        toAccountId: String?,
        note: String,
        dateMillis: Long,
        feeCents: Long? = null,
        subcategory: String? = null,
        tags: List<String> = emptyList(),
        clientRequestId: String? = null,
        originalCurrencyCode: String? = null,
        originalAmountCents: Long? = null,
        exchangeRate: Double? = null
    ): Result<Unit> {
        if (userId.isBlank()) {
            return Result.failure(IllegalArgumentException("Sesión de usuario inválida."))
        }
        if (amountCents <= 0L) {
            return Result.failure(IllegalArgumentException("El monto debe ser mayor a cero."))
        }
        if (accountId.isBlank()) {
            return Result.failure(IllegalArgumentException("Selecciona una cuenta válida."))
        }
        if (type == TransactionType.TRANSFER && (toAccountId.isNullOrBlank() || toAccountId == accountId)) {
            return Result.failure(IllegalArgumentException("Selecciona una cuenta destino diferente."))
        }
        val reqId = clientRequestId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        return transactionRepository.saveTransaction(
            userId = userId,
            existing = existing,
            type = type,
            amountCents = amountCents,
            categoryKey = categoryKey,
            accountId = accountId,
            toAccountId = toAccountId,
            note = note,
            dateMillis = dateMillis,
            feeCents = feeCents,
            subcategory = subcategory,
            tags = tags,
            clientRequestId = reqId,
            originalCurrencyCode = originalCurrencyCode,
            originalAmountCents = originalAmountCents,
            exchangeRate = exchangeRate
        )
    }

    suspend fun softDelete(userId: String, tx: TransactionRecord): Result<Unit> {
        if (userId.isBlank()) return Result.failure(IllegalArgumentException("Sesión de usuario inválida."))
        return transactionRepository.softDeleteTransaction(userId, tx)
    }

    suspend fun restore(userId: String, tx: TransactionRecord): Result<Unit> {
        if (userId.isBlank()) return Result.failure(IllegalArgumentException("Sesión de usuario inválida."))
        return transactionRepository.restoreTransaction(userId, tx)
    }

    suspend fun permanentlyDelete(userId: String, tx: TransactionRecord): Result<Unit> {
        if (userId.isBlank()) return Result.failure(IllegalArgumentException("Sesión de usuario inválida."))
        return transactionRepository.permanentlyDeleteTransaction(userId, tx)
    }

    suspend fun importBatch(
        userId: String,
        accountId: String,
        rows: List<ParsedCsvRow>
    ): Result<Unit> {
        if (userId.isBlank()) return Result.failure(IllegalArgumentException("Sesión de usuario inválida."))
        if (accountId.isBlank()) return Result.failure(IllegalArgumentException("Selecciona una cuenta destino."))
        if (rows.isEmpty()) return Result.failure(IllegalArgumentException("No hay movimientos para importar."))
        // Deduplicate BEFORE delegating: two rows in the same file sharing an
        // idempotency key (repeated FITID, export round-trip) would otherwise both
        // apply their balance delta while the batch writes only one document,
        // silently corrupting the account balance.
        val deduped = rows.distinctBy { row ->
            row.idempotencyKey.ifBlank {
                "sig_${row.dateMillis}_${row.type.name}_${row.amountCents}_${row.note}"
            }
        }
        return transactionRepository.importTransactionsBatch(userId, accountId, deduped)
    }
}
