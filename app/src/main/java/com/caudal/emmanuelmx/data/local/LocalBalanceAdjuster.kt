package com.caudal.emmanuelmx.data.local

import com.caudal.emmanuelmx.data.TransactionRecord
import com.caudal.emmanuelmx.data.TransactionType

/**
 * Pure, JVM-testable replica of the balance-delta rules enforced server-side by
 * `FinanceRepository.saveTransaction` / `applyRevertBalanceDeltas`.
 *
 * The offline layer uses these deltas for OPTIMISTIC local balance adjustment:
 * effective balance = mirrored server balance + Σ(deltas of pending operations).
 * When the queued operation is pushed, Firestore recomputes the authoritative
 * balance inside the same atomic batch, and the mirror overwrites the local copy.
 *
 * INVARIANT: the rules below must stay byte-for-byte equivalent to the repository
 * rules — any divergence shows as a balance mismatch while offline.
 */
object LocalBalanceAdjuster {

    /** Delta contributed by a brand-new transaction (equivalent to the "apply new" branch). */
    fun deltasForCreate(
        type: TransactionType,
        amountCents: Long,
        accountId: String,
        toAccountId: String?,
        feeCents: Long?
    ): Map<String, Long> {
        val deltas = mutableMapOf<String, Long>()
        when (type) {
            TransactionType.EXPENSE -> deltas[accountId] = (deltas[accountId] ?: 0L) - amountCents
            TransactionType.INCOME -> deltas[accountId] = (deltas[accountId] ?: 0L) + amountCents
            TransactionType.TRANSFER -> {
                deltas[accountId] = (deltas[accountId] ?: 0L) - (amountCents + (feeCents ?: 0L))
                toAccountId?.takeIf { it.isNotBlank() }?.let { to ->
                    deltas[to] = (deltas[to] ?: 0L) + amountCents
                }
            }
        }
        return deltas.filterValues { it != 0L }
    }

    /** Delta that reverses an ACTIVE transaction (equivalent to `applyRevertBalanceDeltas(revert = true)`). */
    fun deltasToRevert(tx: TransactionRecord): Map<String, Long> {
        if (tx.deleted) return emptyMap()
        val deltas = mutableMapOf<String, Long>()
        val fee = tx.feeCents ?: 0L
        when (tx.transactionType) {
            TransactionType.EXPENSE -> if (tx.accountId.isNotBlank()) {
                deltas[tx.accountId] = (deltas[tx.accountId] ?: 0L) + tx.amountCents
            }
            TransactionType.INCOME -> if (tx.accountId.isNotBlank()) {
                deltas[tx.accountId] = (deltas[tx.accountId] ?: 0L) - tx.amountCents
            }
            TransactionType.TRANSFER -> {
                if (tx.accountId.isNotBlank()) {
                    deltas[tx.accountId] = (deltas[tx.accountId] ?: 0L) + tx.amountCents + fee
                }
                tx.toAccountId?.takeIf { it.isNotBlank() }?.let { to ->
                    deltas[to] = (deltas[to] ?: 0L) - tx.amountCents
                }
            }
        }
        return deltas.filterValues { it != 0L }
    }

    /** Delta that re-applies a previously reverted (soft-deleted) transaction. */
    fun deltasToReapply(tx: TransactionRecord): Map<String, Long> = negate(deltasToRevert(tx.copy(deleted = false)))

    /** Net delta of editing `existing` into the new values (revert old + apply new). */
    fun deltasForEdit(
        existing: TransactionRecord,
        type: TransactionType,
        amountCents: Long,
        accountId: String,
        toAccountId: String?,
        feeCents: Long?
    ): Map<String, Long> = sum(
        deltasToRevert(existing),
        deltasForCreate(type, amountCents, accountId, toAccountId, feeCents)
    )

    fun sum(a: Map<String, Long>, b: Map<String, Long>): Map<String, Long> {
        val out = mutableMapOf<String, Long>()
        (a.keys + b.keys).forEach { key ->
            val total = (a[key] ?: 0L) + (b[key] ?: 0L)
            if (total != 0L) out[key] = total
        }
        return out
    }

    fun negate(deltas: Map<String, Long>): Map<String, Long> =
        deltas.mapValues { -it.value }.filterValues { it != 0L }
}
