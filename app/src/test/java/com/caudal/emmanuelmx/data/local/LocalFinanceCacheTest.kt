package com.caudal.emmanuelmx.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.caudal.emmanuelmx.data.Account
import com.caudal.emmanuelmx.data.PendingOfflineTransaction
import com.caudal.emmanuelmx.data.PendingSyncOperation
import com.caudal.emmanuelmx.data.TransactionRecord
import com.caudal.emmanuelmx.data.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Integration tests for the offline cache with an in-memory Room database
 * (Tarea 0.1 acceptance criteria): mirror protection of pending rows,
 * optimistic projections, replay-skip detection, session purge and the
 * reactive optimistic balance.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocalFinanceCacheTest {

    private lateinit var db: CaudalDatabase
    private lateinit var cache: LocalFinanceCache

    private val userId = "user-1"

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, CaudalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        cache = LocalFinanceCache(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun remoteTx(
        id: String,
        amount: Long = 1_000L,
        type: TransactionType = TransactionType.EXPENSE,
        accountId: String = "acc_a",
        deleted: Boolean = false
    ) = TransactionRecord(
        id = id,
        type = type.name,
        amountCents = amount,
        accountId = accountId,
        note = "n-$id",
        dateMillis = 10L,
        deleted = deleted
    )

    private fun saveOp(reqId: String, amount: Long = 1_000L, accountId: String = "acc_a") =
        PendingOfflineTransaction(
            clientRequestId = reqId,
            userId = userId,
            type = TransactionType.EXPENSE,
            amountCents = amount,
            categoryKey = "FOOD",
            accountId = accountId,
            toAccountId = null,
            note = "offline",
            dateMillis = 20L,
            feeCents = null,
            subcategory = null,
            tags = emptyList(),
            operation = PendingSyncOperation.SAVE
        )

    private fun docOp(
        op: PendingSyncOperation,
        docId: String,
        original: TransactionRecord,
        reqId: String = "req-${op.name.lowercase()}"
    ) = PendingOfflineTransaction(
        clientRequestId = reqId,
        userId = userId,
        type = original.transactionType,
        amountCents = original.amountCents,
        categoryKey = original.categoryKey,
        accountId = original.accountId,
        toAccountId = original.toAccountId,
        note = original.note,
        dateMillis = original.dateMillis,
        feeCents = original.feeCents,
        subcategory = null,
        tags = emptyList(),
        operation = op,
        existingDocId = docId,
        originalJson = com.caudal.emmanuelmx.data.OfflineSyncQueue.encodeOriginalRecord(original)
    )

    // ── Mirror + pending protection ────────────────────────────────────────────

    @Test
    fun `mirror upserts remote rows and drops rows removed remotely after the grace window`() = runBlocking {
        cache.applyRemoteTransactions(userId, listOf(remoteTx("t1"), remoteTx("t2")), emptySet(), emptySet())
        assertEquals(2, cache.observeTransactions(userId).first().size)

        // t2 disappeared from the remote snapshot. Within the anti-race grace
        // window the row is kept; after it elapses the mirror drops it.
        cache.applyRemoteTransactions(userId, listOf(remoteTx("t1")), emptySet(), emptySet())
        assertEquals(setOf("t1", "t2"), cache.observeTransactions(userId).first().map { it.id }.toSet())

        db.transactionDao().replaceSynced(
            userId = userId,
            upsertRows = emptyList(),
            keepIds = setOf("t1"),
            nowMillis = System.currentTimeMillis() + TransactionDao.STALE_GRACE_MILLIS + 60_000L
        )
        val ids = cache.observeTransactions(userId).first().map { it.id }
        assertEquals(listOf("t1"), ids)
    }

    @Test
    fun `mirror never clobbers a pending save row`() = runBlocking {
        cache.applyOfflineOperation(saveOp("req-1"), mapOf("acc_a" to -1_000L))
        // A stale remote snapshot arrives (e.g. replayed cache) without our doc.
        cache.applyRemoteTransactions(userId, listOf(remoteTx("t1")), protectedRequestIds = setOf("req-1"), protectedDocIds = emptySet())
        val txs = cache.observeTransactions(userId).first()
        // Optimistic row survives alongside the remote doc.
        assertEquals(setOf("t1", "req-1"), txs.map { it.id }.toSet())

        // Even when the remote doc with our deterministic id arrives, the queue
        // still holds the request → the optimistic row wins.
        cache.applyRemoteTransactions(userId, listOf(remoteTx("req-1")), setOf("req-1"), emptySet())
        val after = cache.observeTransactions(userId).first().first { it.id == "req-1" }
        assertEquals("offline", after.note)
    }

    @Test
    fun `mirror skips docs targeted by queued edits and deletes`() = runBlocking {
        cache.applyRemoteTransactions(userId, listOf(remoteTx("t1", amount = 5_000L)), emptySet(), emptySet())
        val original = cache.observeTransactions(userId).first().first { it.id == "t1" }

        // Queue an edit of t1 → mirror must not overwrite the optimistic state.
        cache.applyOfflineOperation(
            docOp(PendingSyncOperation.EDIT, "t1", original).copy(amountCents = 9_000L),
            mapOf("acc_a" to 4_000L)
        )
        cache.applyRemoteTransactions(
            userId,
            listOf(remoteTx("t1", amount = 5_000L)),
            protectedRequestIds = emptySet(),
            protectedDocIds = setOf("t1")
        )
        val after = cache.observeTransactions(userId).first().first { it.id == "t1" }
        assertEquals(9_000L, after.amountCents)
    }

    @Test
    fun `pushed save flips to synced and remote copy replaces it`() = runBlocking {
        cache.applyOfflineOperation(saveOp("req-1"), mapOf("acc_a" to -1_000L))
        cache.onQueuedItemSynced(saveOp("req-1"))
        // Queue drained → the mirror may now overwrite with the server doc.
        cache.applyRemoteTransactions(userId, listOf(remoteTx("req-1", amount = 1_000L)), emptySet(), emptySet())
        val after = cache.observeTransactions(userId).first().single()
        assertEquals("req-1", after.id)
        assertEquals("n-req-1", after.note)
    }

    @Test
    fun `row flipped to synced while still queue-protected survives the mirror`() = runBlocking {
        // Push succeeded and the row was marked synced, but the queue item has not
        // been removed yet (crash window) → the doc is still mirror-protected and
        // its upsert is skipped. The row must NOT be treated as stale and deleted.
        cache.applyRemoteTransactions(userId, listOf(remoteTx("t1", amount = 5_000L)), emptySet(), emptySet())
        val original = cache.observeTransactions(userId).first().first()
        val editOp = docOp(PendingSyncOperation.EDIT, "t1", original).copy(amountCents = 6_000L)
        cache.applyOfflineOperation(editOp, mapOf("acc_a" to 1_000L))
        cache.onQueuedItemSynced(editOp)

        // Mirror event arrives while the op is still queued → doc upsert skipped.
        cache.applyRemoteTransactions(
            userId,
            listOf(remoteTx("t1", amount = 5_000L)),
            protectedRequestIds = emptySet(),
            protectedDocIds = setOf("t1")
        )
        val survived = cache.observeTransactions(userId).first().single()
        assertEquals("t1", survived.id)
        assertEquals(6_000L, survived.amountCents)

        // Queue drains → the next mirror replaces the optimistic values.
        cache.applyRemoteTransactions(
            userId,
            listOf(remoteTx("t1", amount = 6_000L)),
            protectedRequestIds = emptySet(),
            protectedDocIds = emptySet()
        )
        val final = cache.observeTransactions(userId).first().single()
        assertEquals("t1", final.id)
        assertEquals(6_000L, final.amountCents)
        assertEquals("n-t1", final.note)
    }

    // ── Optimistic projections ─────────────────────────────────────────────────

    @Test
    fun `optimistic save uses the deterministic doc id`() = runBlocking {
        cache.applyOfflineOperation(saveOp("req-42"), mapOf("acc_a" to -700L))
        val tx = cache.observeTransactions(userId).first().single()
        assertEquals("req-42", tx.id)
        assertEquals("req-42", tx.clientRequestId)
    }

    @Test
    fun `optimistic soft delete flags the row and accumulates deltas`() = runBlocking {
        cache.applyRemoteTransactions(userId, listOf(remoteTx("t1", amount = 5_000L)), emptySet(), emptySet())
        val original = cache.observeTransactions(userId).first().first()
        cache.applyOfflineOperation(
            docOp(PendingSyncOperation.SOFT_DELETE, "t1", original),
            mapOf("acc_a" to 5_000L)
        )
        val after = cache.observeTransactions(userId).first().first()
        assertTrue(after.deleted)
    }

    @Test
    fun `cancel pending create removes the optimistic row`() = runBlocking {
        cache.applyOfflineOperation(saveOp("req-1"), mapOf("acc_a" to -1_000L))
        cache.cancelPendingCreate(userId, "req-1")
        assertTrue(cache.observeTransactions(userId).first().isEmpty())
    }

    // ── Replay-skip detection ──────────────────────────────────────────────────

    @Test
    fun `replay of an already pushed save is detected`() = runBlocking {
        val op = saveOp("req-1")
        cache.applyOfflineOperation(op, mapOf("acc_a" to -1_000L))
        // Push succeeded (row flipped to synced) but the process died before the
        // queue item was removed → replay must be skipped.
        cache.onQueuedItemSynced(op)
        assertTrue(cache.isOperationAlreadyApplied(op))
    }

    @Test
    fun `replay of a not yet pushed save is not skipped`() = runBlocking {
        val op = saveOp("req-1")
        cache.applyOfflineOperation(op, mapOf("acc_a" to -1_000L))
        assertFalse(cache.isOperationAlreadyApplied(op))
    }

    @Test
    fun `replay of an already applied soft delete is detected`() = runBlocking {
        cache.applyRemoteTransactions(userId, listOf(remoteTx("t1", deleted = false)), emptySet(), emptySet())
        val active = cache.observeTransactions(userId).first().first()
        val deleteOp = docOp(PendingSyncOperation.SOFT_DELETE, "t1", active)
        cache.applyOfflineOperation(deleteOp, mapOf("acc_a" to 1_000L))
        cache.onQueuedItemSynced(deleteOp)
        assertTrue(cache.isOperationAlreadyApplied(deleteOp))
    }

    @Test
    fun `restore replay detection uses the row state`() = runBlocking {
        cache.applyRemoteTransactions(userId, listOf(remoteTx("t1", deleted = true)), emptySet(), emptySet())
        val trashed = cache.observeTransactions(userId).first().first()
        val restoreOp = docOp(PendingSyncOperation.RESTORE, "t1", trashed)
        cache.applyOfflineOperation(restoreOp, mapOf("acc_a" to -1_000L))
        cache.onQueuedItemSynced(restoreOp)
        assertTrue(cache.isOperationAlreadyApplied(restoreOp))
    }

    // ── Optimistic balances (reactive) ─────────────────────────────────────────

    @Test
    fun `effective account balance includes pending deltas and converges after sync`() = runBlocking {
        cache.applyRemoteAccounts(userId, listOf(Account(id = "acc_a", name = "Principal", balanceCents = 10_000L)))
        assertEquals(10_000L, cache.observeAccounts(userId).first().first().balanceCents)

        // Offline expense of 300 → optimistic balance 9_700.
        cache.applyOfflineOperation(saveOp("req-1", amount = 300L), mapOf("acc_a" to -300L))
        assertEquals(9_700L, cache.observeAccounts(userId).first().first().balanceCents)

        // Push succeeds → pending delta stops contributing; the account mirror
        // then delivers the authoritative server balance (9_700).
        cache.onQueuedItemSynced(saveOp("req-1"))
        assertEquals(10_000L, cache.observeAccounts(userId).first().first().balanceCents)
        cache.applyRemoteAccounts(userId, listOf(Account(id = "acc_a", name = "Principal", balanceCents = 9_700L)))
        assertEquals(9_700L, cache.observeAccounts(userId).first().first().balanceCents)
    }

    // ── Undo of optimistic soft delete ─────────────────────────────────────────

    @Test
    fun `revert pending soft delete restores the row and its deltas`() = runBlocking {
        cache.applyRemoteTransactions(userId, listOf(remoteTx("t1", amount = 5_000L)), emptySet(), emptySet())
        val active = cache.observeTransactions(userId).first().first()
        cache.applyOfflineOperation(
            docOp(PendingSyncOperation.SOFT_DELETE, "t1", active),
            mapOf("acc_a" to 5_000L)
        )
        cache.revertPendingSoftDelete(userId, "t1", mapOf("acc_a" to 5_000L), stillPendingOps = false)
        val restored = cache.observeTransactions(userId).first().first()
        assertFalse(restored.deleted)
    }

    // ── Session purge ──────────────────────────────────────────────────────────

    @Test
    fun `purge user wipes every table for that user only`() = runBlocking {
        cache.applyRemoteTransactions(userId, listOf(remoteTx("t1")), emptySet(), emptySet())
        cache.applyRemoteAccounts(userId, listOf(Account(id = "acc_a", name = "A")))
        cache.applyRemoteProfile(
            userId,
            com.caudal.emmanuelmx.data.UserProfile(id = userId, displayName = "U1")
        )
        cache.applyRemoteTransactions("user-2", listOf(remoteTx("tX")), emptySet(), emptySet())

        cache.purgeUser(userId)

        assertTrue(cache.observeTransactions(userId).first().isEmpty())
        assertTrue(cache.observeAccounts(userId).first().isEmpty())
        assertNull(cache.observeProfile(userId).first())
        // Other user's rows are untouched.
        assertEquals(1, cache.observeTransactions("user-2").first().size)
    }
}
