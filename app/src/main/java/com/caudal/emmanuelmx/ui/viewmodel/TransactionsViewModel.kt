package com.caudal.emmanuelmx.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.caudal.emmanuelmx.data.OfflineSyncQueue
import com.caudal.emmanuelmx.data.ParsedCsvRow
import com.caudal.emmanuelmx.data.PendingOfflineTransaction
import com.caudal.emmanuelmx.data.PendingSyncOperation
import com.caudal.emmanuelmx.data.TransactionRecord
import com.caudal.emmanuelmx.data.TransactionType
import com.caudal.emmanuelmx.domain.usecases.ExecuteTransactionUseCase
import com.caudal.emmanuelmx.ui.FeedbackEvent
import com.caudal.emmanuelmx.ui.FinanceSessionState
import com.google.firebase.firestore.FirebaseFirestoreException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.UUID
import javax.inject.Inject

/**
 * Orchestrates transaction CRUD with full offline-first coverage (Fase 0 / Tarea 0.1):
 * create, edit, soft-delete (undo), restore and permanent-delete all work without
 * connectivity — the mutation is projected optimistically into the Room cache and
 * replayed against Firestore by the sync queue when the connection returns.
 */
@HiltViewModel
class TransactionsViewModel @Inject constructor(
    private val sessionState: FinanceSessionState,
    private val executeTransactionUseCase: ExecuteTransactionUseCase
) : ViewModel() {

    fun shiftMonth(delta: Int) = sessionState.shiftMonth(delta)

    fun selectCurrentMonth() = sessionState.selectCurrentMonth()

    fun saveTransaction(
        existing: TransactionRecord?,
        type: TransactionType,
        amountCents: Long,
        categoryKey: String,
        accountId: String,
        toAccountId: String?,
        note: String,
        dateMillis: Long,
        feeCents: Long?,
        subcategory: String?,
        tags: List<String>,
        clientRequestId: String?,
        originalCurrencyCode: String? = null,
        originalAmountCents: Long? = null,
        exchangeRate: Double? = null
    ) {
        val userId = sessionState.currentUserId()
        val reqId = clientRequestId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        val message = if (existing == null) "Movimiento registrado" else "Movimiento actualizado"
        viewModelScope.launch {
            val offlineEligible = userId.isNotBlank() &&
                amountCents > 0L &&
                accountId.isNotBlank() &&
                (type != TransactionType.TRANSFER || (!toAccountId.isNullOrBlank() && toAccountId != accountId))

            if (!sessionState.isOnline.value && offlineEligible) {
                sessionState.applyOfflineOperation(
                    PendingOfflineTransaction(
                        clientRequestId = reqId,
                        userId = userId,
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
                        originalCurrencyCode = originalCurrencyCode,
                        originalAmountCents = originalAmountCents,
                        exchangeRate = exchangeRate,
                        operation = if (existing == null) PendingSyncOperation.SAVE else PendingSyncOperation.EDIT,
                        existingDocId = existing?.id,
                        originalJson = existing?.let { OfflineSyncQueue.encodeOriginalRecord(it) }
                    )
                )
                sessionState.emitEvent(
                    FeedbackEvent.Message("Guardado sin conexión (pendiente de sincronizar)", haptic = true)
                )
                return@launch
            }

            val result = executeTransactionUseCase.save(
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
            result.onSuccess {
                sessionState.emitEvent(FeedbackEvent.Message(message, haptic = true))
            }.onFailure { err ->
                val isNetworkError = err is IOException ||
                    (err as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
                    (err as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
                if (isNetworkError && offlineEligible) {
                    sessionState.applyOfflineOperation(
                        PendingOfflineTransaction(
                            clientRequestId = reqId,
                            userId = userId,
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
                            originalCurrencyCode = originalCurrencyCode,
                            originalAmountCents = originalAmountCents,
                            exchangeRate = exchangeRate,
                            operation = if (existing == null) PendingSyncOperation.SAVE else PendingSyncOperation.EDIT,
                            existingDocId = existing?.id,
                            originalJson = existing?.let { OfflineSyncQueue.encodeOriginalRecord(it) }
                        )
                    )
                    sessionState.emitEvent(
                        FeedbackEvent.Message("Guardado sin conexión (pendiente de sincronizar)", haptic = true)
                    )
                } else {
                    sessionState.emitEvent(
                        FeedbackEvent.Message(err.localizedMessage ?: "Ocurrió un error al guardar.")
                    )
                }
            }
        }
    }

    fun softDeleteTransactionWithUndo(tx: TransactionRecord) {
        val userId = sessionState.currentUserId()
        viewModelScope.launch {
            if (!sessionState.isOnline.value) {
                // Deleting an offline-created transaction that was never pushed:
                // cancel the queued create instead of queueing a delete for a
                // document that does not exist server-side.
                if (sessionState.isPendingCreate(tx)) {
                    sessionState.cancelOfflineCreate(tx)
                    sessionState.emitEvent(
                        FeedbackEvent.UndoDelete("Movimiento eliminado", tx)
                    )
                    return@launch
                }
                if (userId.isNotBlank() && tx.id.isNotBlank() && !tx.deleted) {
                    sessionState.applyOfflineOperation(
                        PendingOfflineTransaction(
                            clientRequestId = UUID.randomUUID().toString(),
                            userId = userId,
                            type = tx.transactionType,
                            amountCents = tx.amountCents,
                            categoryKey = tx.categoryKey,
                            accountId = tx.accountId,
                            toAccountId = tx.toAccountId,
                            note = tx.note,
                            dateMillis = tx.dateMillis,
                            feeCents = tx.feeCents,
                            subcategory = tx.subcategory,
                            tags = tx.tags,
                            operation = PendingSyncOperation.SOFT_DELETE,
                            existingDocId = tx.id,
                            originalJson = OfflineSyncQueue.encodeOriginalRecord(tx)
                        )
                    )
                    sessionState.emitEvent(
                        FeedbackEvent.UndoDelete("Movimiento enviado a la papelera (se sincronizará al reconectarte)", tx)
                    )
                    return@launch
                }
            }
            executeTransactionUseCase.softDelete(userId, tx)
                .onSuccess {
                    sessionState.emitEvent(
                        FeedbackEvent.UndoDelete("Movimiento enviado a la papelera", tx)
                    )
                }
                .onFailure { err ->
                    sessionState.emitEvent(
                        FeedbackEvent.Message(err.localizedMessage ?: "No se pudo eliminar.")
                    )
                }
        }
    }

    fun restoreTransaction(tx: TransactionRecord) {
        val userId = sessionState.currentUserId()
        viewModelScope.launch {
            if (!sessionState.isOnline.value && userId.isNotBlank() && tx.id.isNotBlank()) {
                // UNDO of an optimistic offline soft-delete: cancel the queued
                // delete instead of queueing a restore for a still-active doc.
                if (sessionState.cancelPendingSoftDelete(tx)) {
                    sessionState.emitEvent(FeedbackEvent.Message("Movimiento restaurado", haptic = true))
                    return@launch
                }
                // Restoring a transaction that was already deleted server-side:
                // queue a RESTORE replay (the tx is rendered from the trash view,
                // so it carries deleted = true).
                if (tx.deleted) {
                    sessionState.applyOfflineOperation(
                        PendingOfflineTransaction(
                            clientRequestId = UUID.randomUUID().toString(),
                            userId = userId,
                            type = tx.transactionType,
                            amountCents = tx.amountCents,
                            categoryKey = tx.categoryKey,
                            accountId = tx.accountId,
                            toAccountId = tx.toAccountId,
                            note = tx.note,
                            dateMillis = tx.dateMillis,
                            feeCents = tx.feeCents,
                            subcategory = tx.subcategory,
                            tags = tx.tags,
                            operation = PendingSyncOperation.RESTORE,
                            existingDocId = tx.id,
                            originalJson = OfflineSyncQueue.encodeOriginalRecord(tx)
                        )
                    )
                    sessionState.emitEvent(FeedbackEvent.Message("Movimiento restaurado (pendiente de sincronizar)", haptic = true))
                    return@launch
                }
            }
            sessionState.runMutation("Movimiento restaurado", haptic = true) {
                executeTransactionUseCase.restore(userId, tx)
            }
        }
    }

    fun permanentlyDeleteTransaction(tx: TransactionRecord) {
        val userId = sessionState.currentUserId()
        viewModelScope.launch {
            if (!sessionState.isOnline.value && userId.isNotBlank() && tx.id.isNotBlank()) {
                sessionState.applyOfflineOperation(
                    PendingOfflineTransaction(
                        clientRequestId = UUID.randomUUID().toString(),
                        userId = userId,
                        type = tx.transactionType,
                        amountCents = tx.amountCents,
                        categoryKey = tx.categoryKey,
                        accountId = tx.accountId,
                        toAccountId = tx.toAccountId,
                        note = tx.note,
                        dateMillis = tx.dateMillis,
                        feeCents = tx.feeCents,
                        subcategory = tx.subcategory,
                        tags = tx.tags,
                        operation = PendingSyncOperation.PERMANENT_DELETE,
                        existingDocId = tx.id,
                        originalJson = OfflineSyncQueue.encodeOriginalRecord(tx)
                    )
                )
                sessionState.emitEvent(FeedbackEvent.Message("Archivado definitivamente (pendiente de sincronizar)"))
                return@launch
            }
            sessionState.runMutation("Archivado definitivamente") {
                executeTransactionUseCase.permanentlyDelete(userId, tx)
            }
        }
    }

    fun importCsvRows(accountId: String, rows: List<ParsedCsvRow>) {
        val userId = sessionState.currentUserId()
        viewModelScope.launch {
            sessionState.runMutation("Se importaron ${rows.size} movimientos", haptic = true) {
                executeTransactionUseCase.importBatch(userId, accountId, rows)
            }
        }
    }
}
