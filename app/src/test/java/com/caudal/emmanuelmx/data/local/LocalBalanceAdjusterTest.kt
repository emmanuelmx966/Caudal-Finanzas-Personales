package com.caudal.emmanuelmx.data.local

import com.caudal.emmanuelmx.data.TransactionRecord
import com.caudal.emmanuelmx.data.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * CONTRACT TEST (Tarea 0.1): the optimistic offline balance deltas must be
 * byte-for-byte equivalent to the rules enforced by FinanceRepository's atomic
 * batches (saveTransaction "revert old + apply new" branches and
 * applyRevertBalanceDeltas). Any divergence shows as an account balance mismatch
 * while offline.
 */
class LocalBalanceAdjusterTest {

    private fun tx(
        type: TransactionType,
        amount: Long,
        from: String = "acc_a",
        to: String? = null,
        fee: Long? = null,
        deleted: Boolean = false
    ): TransactionRecord = TransactionRecord(
        id = "tx1",
        type = type.name,
        amountCents = amount,
        categoryKey = "FOOD",
        accountId = from,
        toAccountId = to,
        note = "n",
        dateMillis = 0L,
        feeCents = fee,
        deleted = deleted
    )

    // ── Creates (mirror of the "apply new" branch) ──────────────────────────────

    @Test
    fun `create expense subtracts from account`() {
        val deltas = LocalBalanceAdjuster.deltasForCreate(TransactionType.EXPENSE, 5_000L, "acc_a", null, null)
        assertEquals(mapOf("acc_a" to -5_000L), deltas)
    }

    @Test
    fun `create income adds to account`() {
        val deltas = LocalBalanceAdjuster.deltasForCreate(TransactionType.INCOME, 12_000L, "acc_a", null, null)
        assertEquals(mapOf("acc_a" to 12_000L), deltas)
    }

    @Test
    fun `create transfer subtracts amount plus fee from source and adds amount to target`() {
        val deltas = LocalBalanceAdjuster.deltasForCreate(
            TransactionType.TRANSFER, 10_000L, "acc_a", "acc_b", 300L
        )
        assertEquals(mapOf("acc_a" to -10_300L, "acc_b" to 10_000L), deltas)
    }

    @Test
    fun `create transfer without fee subtracts only amount`() {
        val deltas = LocalBalanceAdjuster.deltasForCreate(
            TransactionType.TRANSFER, 10_000L, "acc_a", "acc_b", null
        )
        assertEquals(mapOf("acc_a" to -10_000L, "acc_b" to 10_000L), deltas)
    }

    // ── Reverts (mirror of applyRevertBalanceDeltas(revert = true)) ─────────────

    @Test
    fun `revert expense adds back to account`() {
        val deltas = LocalBalanceAdjuster.deltasToRevert(tx(TransactionType.EXPENSE, 5_000L))
        assertEquals(mapOf("acc_a" to 5_000L), deltas)
    }

    @Test
    fun `revert income subtracts from account`() {
        val deltas = LocalBalanceAdjuster.deltasToRevert(tx(TransactionType.INCOME, 7_000L))
        assertEquals(mapOf("acc_a" to -7_000L), deltas)
    }

    @Test
    fun `revert transfer restores both accounts including fee`() {
        val deltas = LocalBalanceAdjuster.deltasToRevert(
            tx(TransactionType.TRANSFER, 10_000L, from = "acc_a", to = "acc_b", fee = 300L)
        )
        assertEquals(mapOf("acc_a" to 10_300L, "acc_b" to -10_000L), deltas)
    }

    @Test
    fun `revert of already deleted transaction is a no-op`() {
        val deltas = LocalBalanceAdjuster.deltasToRevert(
            tx(TransactionType.EXPENSE, 5_000L, deleted = true)
        )
        assertEquals(emptyMap<String, Long>(), deltas)
    }

    // ── Reapply (mirror of restore) ─────────────────────────────────────────────

    @Test
    fun `reapply expense equals create expense`() {
        val record = tx(TransactionType.EXPENSE, 5_000L, deleted = true)
        assertEquals(
            LocalBalanceAdjuster.deltasForCreate(TransactionType.EXPENSE, 5_000L, "acc_a", null, null),
            LocalBalanceAdjuster.deltasToReapply(record)
        )
    }

    @Test
    fun `reapply transfer equals create transfer`() {
        val record = tx(TransactionType.TRANSFER, 8_000L, from = "acc_a", to = "acc_b", fee = 150L, deleted = true)
        assertEquals(
            LocalBalanceAdjuster.deltasForCreate(TransactionType.TRANSFER, 8_000L, "acc_a", "acc_b", 150L),
            LocalBalanceAdjuster.deltasToReapply(record)
        )
    }

    // ── Edits (revert old + apply new, combined) ────────────────────────────────

    @Test
    fun `edit expense changes only the difference`() {
        val original = tx(TransactionType.EXPENSE, 5_000L)
        val deltas = LocalBalanceAdjuster.deltasForEdit(
            existing = original,
            type = TransactionType.EXPENSE,
            amountCents = 8_000L,
            accountId = "acc_a",
            toAccountId = null,
            feeCents = null
        )
        // revert old (+5000) then apply new (−8000) → net −3000
        assertEquals(mapOf("acc_a" to -3_000L), deltas)
    }

    @Test
    fun `edit that moves account reverts old account and applies new one`() {
        val original = tx(TransactionType.EXPENSE, 5_000L, from = "acc_a")
        val deltas = LocalBalanceAdjuster.deltasForEdit(
            existing = original,
            type = TransactionType.EXPENSE,
            amountCents = 5_000L,
            accountId = "acc_b",
            toAccountId = null,
            feeCents = null
        )
        assertEquals(mapOf("acc_a" to 5_000L, "acc_b" to -5_000L), deltas)
    }

    @Test
    fun `edit of a deleted transaction only applies the new effect`() {
        val original = tx(TransactionType.INCOME, 9_000L, deleted = true)
        val deltas = LocalBalanceAdjuster.deltasForEdit(
            existing = original,
            type = TransactionType.INCOME,
            amountCents = 9_000L,
            accountId = "acc_a",
            toAccountId = null,
            feeCents = null
        )
        // no revert (was deleted), apply income → +9000
        assertEquals(mapOf("acc_a" to 9_000L), deltas)
    }

    // ── Composition: offline create then offline edit then offline delete ──────

    @Test
    fun `chained offline ops compose to the net effect vs server`() {
        // Server: nothing applied. User creates an expense of 50, edits it to 80,
        // then soft-deletes it — all while offline.
        val created = LocalBalanceAdjuster.deltasForCreate(TransactionType.EXPENSE, 5_000L, "acc_a", null, null)
        val firstEdit = LocalBalanceAdjuster.sum(created, LocalBalanceAdjuster.deltasForEdit(
            existing = tx(TransactionType.EXPENSE, 5_000L),
            type = TransactionType.EXPENSE,
            amountCents = 8_000L,
            accountId = "acc_a",
            toAccountId = null,
            feeCents = null
        ))
        // after edit: −8000 (net of create+edit)
        assertEquals(mapOf("acc_a" to -8_000L), firstEdit)

        val renderedAfterEdit = tx(TransactionType.EXPENSE, 8_000L)
        val afterDelete = LocalBalanceAdjuster.sum(
            firstEdit,
            LocalBalanceAdjuster.deltasToRevert(renderedAfterEdit)
        )
        // after delete of the 80 expense: nothing applied → 0 net vs server
        assertEquals(emptyMap<String, Long>(), afterDelete)
    }

    @Test
    fun `zero deltas are filtered out`() {
        val deltas = LocalBalanceAdjuster.sum(
            mapOf("acc_a" to 5_000L),
            mapOf("acc_a" to -5_000L)
        )
        assertEquals(emptyMap<String, Long>(), deltas)
    }
}
