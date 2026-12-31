package com.caudal.emmanuelmx.data.local

import com.caudal.emmanuelmx.data.Account
import com.caudal.emmanuelmx.data.Budget
import com.caudal.emmanuelmx.data.CustomCategory
import com.caudal.emmanuelmx.data.Debt
import com.caudal.emmanuelmx.data.PendingOfflineTransaction
import com.caudal.emmanuelmx.data.PendingSyncOperation
import com.caudal.emmanuelmx.data.RecurringBill
import com.caudal.emmanuelmx.data.SavingsGoal
import com.caudal.emmanuelmx.data.TransactionRecord
import com.caudal.emmanuelmx.data.UserProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reactive facade over the Room cache. Responsibilities:
 *
 *  1. READS: every `observe*` emits from Room — instant and fully functional offline.
 *  2. MIRROR: `applyRemote*` upserts Firestore snapshots into Room. Pending
 *     (optimistic) transaction rows are never clobbered: the offline queue is the
 *     authority for pending-ness (see CachedFinanceRepository for the skip rules).
 *  3. OPTIMISTIC WRITES: `applyOfflineOperation` projects a queued operation into
 *     Room immediately so the user sees the mutation while offline, including
 *     optimistic account balances (server balance + Σ pending deltas).
 *  4. SYNC SUPPORT: replay-skip checks and pending-flag clearing for the sync loop.
 */
@Singleton
class LocalFinanceCache @Inject constructor(
    private val db: CaudalDatabase
) {
    private val transactionDao = db.transactionDao()
    private val accountDao = db.accountDao()
    private val budgetDao = db.budgetDao()
    private val goalDao = db.savingsGoalDao()
    private val debtDao = db.debtDao()
    private val recurringDao = db.recurringBillDao()
    private val categoryDao = db.customCategoryDao()
    private val profileDao = db.userProfileDao()

    // ── Reactive reads ─────────────────────────────────────────────────────────

    fun observeTransactions(userId: String): Flow<List<TransactionRecord>> =
        transactionDao.observeByUser(userId)
            .map { rows -> rows.map(LocalCacheMappers::entityToTransaction) }

    fun observeAccounts(userId: String): Flow<List<Account>> =
        combine(
            accountDao.observeByUser(userId),
            pendingBalanceDeltas(userId)
        ) { rows, deltas ->
            rows.map { LocalCacheMappers.entityToAccount(it, deltas[it.id] ?: 0L) }
        }

    fun observeBudgets(userId: String): Flow<List<Budget>> =
        budgetDao.observeByUser(userId)
            .map { rows -> rows.map(LocalCacheMappers::entityToBudget) }

    fun observeGoals(userId: String): Flow<List<SavingsGoal>> =
        goalDao.observeByUser(userId)
            .map { rows -> rows.map(LocalCacheMappers::entityToGoal) }

    fun observeDebts(userId: String): Flow<List<Debt>> =
        debtDao.observeByUser(userId)
            .map { rows -> rows.map(LocalCacheMappers::entityToDebt) }

    fun observeRecurring(userId: String): Flow<List<RecurringBill>> =
        recurringDao.observeByUser(userId)
            .map { rows -> rows.map(LocalCacheMappers::entityToRecurring) }

    fun observeCustomCategories(userId: String): Flow<List<CustomCategory>> =
        categoryDao.observeByUser(userId)
            .map { rows -> rows.map(LocalCacheMappers::entityToCategory) }

    fun observeProfile(userId: String): Flow<UserProfile?> =
        profileDao.observeByUser(userId)
            .map { it?.let(LocalCacheMappers::entityToProfile) }

    /** Σ per-account deltas contributed by pending (not-yet-pushed) operations. */
    private fun pendingBalanceDeltas(userId: String): Flow<Map<String, Long>> =
        transactionDao.observePendingRows(userId).map { rows ->
            rows.fold(mutableMapOf<String, Long>()) { acc, row ->
                LocalCacheMappers.decodeBalanceDeltas(row.pendingBalanceDeltas).forEach { (accId, delta) ->
                    acc[accId] = (acc[accId] ?: 0L) + delta
                }
                acc
            }.filterValues { it != 0L }
        }

    // ── Mirror application (Firestore → Room) ──────────────────────────────────

    suspend fun applyRemoteTransactions(
        userId: String,
        remote: List<TransactionRecord>,
        protectedRequestIds: Set<String>,
        protectedDocIds: Set<String>
    ) {
        val upsertRows = remote
            .filter { tx ->
                // Skip rules — the offline queue is the authority for pending-ness:
                //  1. A queued SAVE owns the doc id (deterministic id = clientRequestId):
                //     the local optimistic row is the newest state.
                //  2. A queued EDIT / DELETE / RESTORE targets this doc: keep the
                //     optimistic state until the push lands.
                tx.id !in protectedRequestIds && tx.id !in protectedDocIds
            }
            .map { LocalCacheMappers.transactionToEntity(it, userId) }
        // keepIds = ALL remote ids (protected or not): documents that still exist
        // remotely are never "stale", even when their upsert was skipped.
        transactionDao.replaceSynced(userId, upsertRows, remote.map { it.id }.toSet())
    }

    suspend fun applyRemoteAccounts(userId: String, remote: List<Account>) {
        accountDao.replace(userId, remote.map { LocalCacheMappers.accountToEntity(it, userId) })
    }

    suspend fun applyRemoteBudgets(userId: String, remote: List<Budget>) {
        budgetDao.replace(userId, remote.map { LocalCacheMappers.budgetToEntity(it, userId) })
    }

    suspend fun applyRemoteGoals(userId: String, remote: List<SavingsGoal>) {
        goalDao.replace(userId, remote.map { LocalCacheMappers.goalToEntity(it, userId) })
    }

    suspend fun applyRemoteDebts(userId: String, remote: List<Debt>) {
        debtDao.replace(userId, remote.map { LocalCacheMappers.debtToEntity(it, userId) })
    }

    suspend fun applyRemoteRecurring(userId: String, remote: List<RecurringBill>) {
        recurringDao.replace(userId, remote.map { LocalCacheMappers.recurringToEntity(it, userId) })
    }

    suspend fun applyRemoteCategories(userId: String, remote: List<CustomCategory>) {
        categoryDao.replace(userId, remote.map { LocalCacheMappers.categoryToEntity(it, userId) })
    }

    suspend fun applyRemoteProfile(userId: String, remote: UserProfile?) {
        // A null profile doc is transient (ensureUserProfile creates it on bind);
        // keep the last known local copy rather than flashing an empty profile.
        if (remote != null) {
            profileDao.upsert(LocalCacheMappers.profileToEntity(remote, userId))
        }
    }

    // ── Optimistic offline mutations (queue → Room projection) ─────────────────

    /**
     * Projects a queued operation into Room so the UI reflects it immediately
     * while offline. When the target row already carries a pending operation
     * (e.g. edit → delete while still offline), the balance deltas ACCUMULATE so
     * the local optimistic balance stays equal to server balance + Σ(all pending
     * deltas for the doc), which is exactly what the FIFO replay will produce.
     */
    suspend fun applyOfflineOperation(item: PendingOfflineTransaction, balanceDeltas: Map<String, Long>) {
        val now = System.currentTimeMillis()
        when (item.operation) {
            PendingSyncOperation.SAVE -> {
                // Deterministic doc id: the future Firestore document will carry
                // this exact id, so the mirror lands on the same primary key.
                transactionDao.upsert(
                    TransactionEntity(
                        id = item.clientRequestId,
                        userId = item.userId,
                        type = item.type.name,
                        amountCents = item.amountCents,
                        categoryKey = item.categoryKey,
                        accountId = item.accountId,
                        toAccountId = item.toAccountId,
                        note = item.note,
                        dateMillis = item.dateMillis,
                        recurringId = null,
                        feeCents = item.feeCents,
                        subcategory = item.subcategory,
                        tags = LocalCacheMappers.encodeStringList(item.tags),
                        originalCurrencyCode = item.originalCurrencyCode,
                        originalAmountCents = item.originalAmountCents,
                        exchangeRate = item.exchangeRate,
                        deleted = false,
                        deletedAtMillis = null,
                        clientRequestId = item.clientRequestId,
                        pendingSync = true,
                        pendingBalanceDeltas = LocalCacheMappers.encodeBalanceDeltas(balanceDeltas),
                        updatedAtMillis = now
                    )
                )
            }
            PendingSyncOperation.EDIT -> {
                val docId = item.existingDocId ?: return
                val existing = transactionDao.getById(item.userId, docId) ?: return
                transactionDao.upsert(
                    existing.copy(
                        type = item.type.name,
                        amountCents = item.amountCents,
                        categoryKey = item.categoryKey,
                        accountId = item.accountId,
                        toAccountId = item.toAccountId,
                        note = item.note,
                        dateMillis = item.dateMillis,
                        feeCents = item.feeCents,
                        subcategory = item.subcategory,
                        tags = LocalCacheMappers.encodeStringList(item.tags),
                        originalCurrencyCode = item.originalCurrencyCode,
                        originalAmountCents = item.originalAmountCents,
                        exchangeRate = item.exchangeRate,
                        deleted = false,
                        deletedAtMillis = null,
                        clientRequestId = item.clientRequestId,
                        pendingSync = true,
                        pendingBalanceDeltas = mergedDeltas(existing, balanceDeltas),
                        updatedAtMillis = now
                    )
                )
            }
            PendingSyncOperation.SOFT_DELETE -> {
                val docId = item.existingDocId ?: return
                val existing = transactionDao.getById(item.userId, docId) ?: return
                transactionDao.upsert(
                    existing.copy(
                        deleted = true,
                        deletedAtMillis = now,
                        clientRequestId = item.clientRequestId,
                        pendingSync = true,
                        pendingBalanceDeltas = mergedDeltas(existing, balanceDeltas),
                        updatedAtMillis = now
                    )
                )
            }
            PendingSyncOperation.RESTORE -> {
                val docId = item.existingDocId ?: return
                val existing = transactionDao.getById(item.userId, docId) ?: return
                transactionDao.upsert(
                    existing.copy(
                        deleted = false,
                        deletedAtMillis = null,
                        clientRequestId = item.clientRequestId,
                        pendingSync = true,
                        pendingBalanceDeltas = mergedDeltas(existing, balanceDeltas),
                        updatedAtMillis = now
                    )
                )
            }
            PendingSyncOperation.PERMANENT_DELETE -> {
                // Soft-archive locally (deletedAtMillis = 1 matches the server-side
                // permanent-archive convention; the trash view filters it out).
                val docId = item.existingDocId ?: return
                val existing = transactionDao.getById(item.userId, docId) ?: return
                transactionDao.upsert(
                    existing.copy(
                        deleted = true,
                        deletedAtMillis = 1L,
                        clientRequestId = item.clientRequestId,
                        pendingSync = true,
                        pendingBalanceDeltas = mergedDeltas(existing, balanceDeltas),
                        updatedAtMillis = now
                    )
                )
            }
        }
    }

    private fun mergedDeltas(existing: TransactionEntity, opDeltas: Map<String, Long>): String {
        val current = if (existing.pendingSync) {
            LocalCacheMappers.decodeBalanceDeltas(existing.pendingBalanceDeltas)
        } else {
            emptyMap()
        }
        return LocalCacheMappers.encodeBalanceDeltas(LocalBalanceAdjuster.sum(current, opDeltas))
    }

    /**
     * Reverts an optimistic soft-delete after the user taps UNDO while offline.
     * [deleteDeltas] is the delta contribution of the canceled operation;
     * [stillPendingOps] tells whether other queued operations still target this
     * document (their deltas remain accumulated) or the row can go back to its
     * mirrored (synced) state.
     */
    suspend fun revertPendingSoftDelete(
        userId: String,
        docId: String,
        deleteDeltas: Map<String, Long>,
        stillPendingOps: Boolean
    ) {
        val row = transactionDao.getById(userId, docId) ?: return
        if (!row.pendingSync) return
        if (stillPendingOps) {
            val remaining = LocalBalanceAdjuster.sum(
                LocalCacheMappers.decodeBalanceDeltas(row.pendingBalanceDeltas),
                LocalBalanceAdjuster.negate(deleteDeltas)
            )
            transactionDao.upsert(
                row.copy(
                    deleted = false,
                    deletedAtMillis = null,
                    pendingSync = true,
                    pendingBalanceDeltas = LocalCacheMappers.encodeBalanceDeltas(remaining)
                )
            )
        } else {
            transactionDao.upsert(
                row.copy(
                    deleted = false,
                    deletedAtMillis = null,
                    pendingSync = false,
                    pendingBalanceDeltas = "{}"
                )
            )
        }
    }

    /**
     * Cancels an offline create that has not been pushed yet (e.g. the user
     * soft-deletes a pending transaction while still offline): removes both the
     * queue item and its optimistic row.
     */
    suspend fun cancelPendingCreate(userId: String, clientRequestId: String) {
        transactionDao.deletePendingById(userId, clientRequestId)
    }

    // ── Sync-loop support ──────────────────────────────────────────────────────

    /**
     * Replay-skip detection: after a crash between "push succeeded" and "queue
     * item removed", the item replays at the next sync. These checks compare the
     * queued operation against the local row state (which the mirror already
     * refreshed from Firestore) and report whether the mutation already landed,
     * making replays idempotent.
     */
    suspend fun isOperationAlreadyApplied(item: PendingOfflineTransaction): Boolean {
        val userId = item.userId
        return when (item.operation) {
            PendingSyncOperation.SAVE -> {
                val row = transactionDao.getById(userId, item.clientRequestId) ?: return false
                !row.pendingSync
            }
            PendingSyncOperation.EDIT -> {
                val docId = item.existingDocId ?: return false
                val row = transactionDao.getById(userId, docId) ?: return false
                !row.pendingSync && row.matches(item)
            }
            PendingSyncOperation.SOFT_DELETE -> {
                val docId = item.existingDocId ?: return false
                val row = transactionDao.getById(userId, docId) ?: return false
                row.deleted && !row.pendingSync
            }
            PendingSyncOperation.RESTORE -> {
                val docId = item.existingDocId ?: return false
                val row = transactionDao.getById(userId, docId) ?: return false
                !row.deleted && !row.pendingSync
            }
            PendingSyncOperation.PERMANENT_DELETE -> {
                val docId = item.existingDocId ?: return false
                val row = transactionDao.getById(userId, docId) ?: return false
                row.deleted && row.deletedAtMillis != null && row.deletedAtMillis <= 1L && !row.pendingSync
            }
        }
    }

    private fun TransactionEntity.matches(item: PendingOfflineTransaction): Boolean =
        type == item.type.name &&
            amountCents == item.amountCents &&
            categoryKey == item.categoryKey &&
            accountId == item.accountId &&
            toAccountId == item.toAccountId &&
            note == item.note &&
            dateMillis == item.dateMillis &&
            feeCents == item.feeCents

    /**
     * Clears the optimistic state of a successfully pushed operation. The row keeps
     * its values (they are exactly what was pushed) and stops contributing pending
     * balance deltas; the Firestore mirror refreshes the authoritative document and
     * account balances within milliseconds.
     */
    suspend fun onQueuedItemSynced(item: PendingOfflineTransaction) {
        val now = System.currentTimeMillis()
        when (item.operation) {
            PendingSyncOperation.SAVE -> transactionDao.markSynced(item.userId, item.clientRequestId, now)
            PendingSyncOperation.EDIT,
            PendingSyncOperation.SOFT_DELETE,
            PendingSyncOperation.RESTORE,
            PendingSyncOperation.PERMANENT_DELETE ->
                item.existingDocId?.let { transactionDao.markSynced(item.userId, it, now) }
        }
    }

    // ── Session lifecycle ──────────────────────────────────────────────────────

    /**
     * Cross-session hygiene (v2.1.0 guarantee): the next signed-in user must never
     * see the previous user's cached data. Called from FinanceSessionState.clearSession().
     */
    suspend fun purgeUser(userId: String) {
        transactionDao.purgeUser(userId)
        accountDao.purgeUser(userId)
        budgetDao.purgeUser(userId)
        goalDao.purgeUser(userId)
        debtDao.purgeUser(userId)
        recurringDao.purgeUser(userId)
        categoryDao.purgeUser(userId)
        profileDao.purgeUser(userId)
    }
}
