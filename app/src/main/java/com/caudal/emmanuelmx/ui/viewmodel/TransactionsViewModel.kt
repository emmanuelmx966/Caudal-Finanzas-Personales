package com.caudal.emmanuelmx.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.caudal.emmanuelmx.data.ParsedCsvRow
import com.caudal.emmanuelmx.data.PendingOfflineTransaction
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
 * Orchestrates transaction CRUD, offline-first queueing, undo soft-delete, restore, archive, and CSV batch imports.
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
            if (existing == null && !sessionState.isOnline.value && userId.isNotBlank() && amountCents > 0L && accountId.isNotBlank()) {
                sessionState.enqueueOfflineTransaction(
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
                        exchangeRate = exchangeRate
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
                if (existing == null && isNetworkError && userId.isNotBlank()) {
                    sessionState.enqueueOfflineTransaction(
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
                            exchangeRate = exchangeRate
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
            sessionState.runMutation("Movimiento restaurado", haptic = true) {
                executeTransactionUseCase.restore(userId, tx)
            }
        }
    }

    fun permanentlyDeleteTransaction(tx: TransactionRecord) {
        val userId = sessionState.currentUserId()
        viewModelScope.launch {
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
