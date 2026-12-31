package com.caudal.emmanuelmx.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/**
 * DAOs for the offline-first cache. Reads are reactive (`Flow`) so the UI renders
 * from Room instantly and re-renders whenever the Firestore mirror writes new data.
 * All mutations are `suspend` and run inside Room's own transactional context.
 */
@Dao
interface TransactionDao {

    @Query("SELECT * FROM transactions WHERE userId = :userId ORDER BY dateMillis DESC")
    fun observeByUser(userId: String): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE userId = :userId AND id = :id LIMIT 1")
    suspend fun getById(userId: String, id: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE userId = :userId AND pendingSync = 1")
    suspend fun pendingRows(userId: String): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE userId = :userId AND pendingSync = 1")
    fun observePendingRows(userId: String): Flow<List<TransactionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(rows: List<TransactionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: TransactionEntity)

    @Query(
        "UPDATE transactions SET pendingSync = 0, pendingBalanceDeltas = '{}', updatedAtMillis = :nowMillis " +
            "WHERE userId = :userId AND id = :id"
    )
    suspend fun markSynced(userId: String, id: String, nowMillis: Long)

    @Query("DELETE FROM transactions WHERE userId = :userId AND id IN (:ids)")
    suspend fun deleteByIds(userId: String, ids: List<String>)

    @Query("DELETE FROM transactions WHERE userId = :userId AND id = :id AND pendingSync = 1")
    suspend fun deletePendingById(userId: String, id: String)

    @Query("SELECT id FROM transactions WHERE userId = :userId AND pendingSync = 0 AND updatedAtMillis <= :cutoff")
    suspend fun staleCandidateIds(userId: String, cutoff: Long): List<String>

    @Query("DELETE FROM transactions WHERE userId = :userId")
    suspend fun purgeUser(userId: String)

    /**
     * Diff-replace of the server-mirrored transaction set.
     *
     * `upsertRows` are the non-protected remote documents (pending-protected docs
     * are skipped so their optimistic state survives). `keepIds` is the FULL set of
     * remote document ids: a row whose document still exists remotely must never be
     * treated as stale even when its upsert was skipped.
     *
     * Anti-race grace window: a row flipped from pending → synced less than
     * [STALE_GRACE_MILLIS] ago is never dropped, even if an out-of-order snapshot
     * (generated before the push was applied locally) omits its document. The next
     * snapshot re-includes the document and the row converges.
     *
     * Pending (optimistic) rows are NEVER touched: the offline queue is the
     * authority for pending-ness.
     */
    @Transaction
    suspend fun replaceSynced(
        userId: String,
        upsertRows: List<TransactionEntity>,
        keepIds: Set<String>,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val cutoff = nowMillis - STALE_GRACE_MILLIS
        val stale = staleCandidateIds(userId, cutoff).filter { it !in keepIds }
        // SQLite binds ≤999 parameters per statement; chunk to stay well below.
        stale.chunked(500).forEach { chunk -> deleteByIds(userId, chunk) }
        if (upsertRows.isNotEmpty()) upsertAll(upsertRows)
    }

    companion object {
        /** Grace window before a synced row may be dropped as stale. */
        const val STALE_GRACE_MILLIS = 10_000L
    }
}

@Dao
interface AccountDao {

    @Query("SELECT * FROM accounts WHERE userId = :userId ORDER BY name COLLATE NOCASE")
    fun observeByUser(userId: String): Flow<List<AccountEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(rows: List<AccountEntity>)

    @Query("DELETE FROM accounts WHERE userId = :userId AND id IN (:ids)")
    suspend fun deleteByIds(userId: String, ids: List<String>)

    @Query("SELECT id FROM accounts WHERE userId = :userId")
    suspend fun allIds(userId: String): List<String>

    @Query("DELETE FROM accounts WHERE userId = :userId")
    suspend fun purgeUser(userId: String)

    @Transaction
    suspend fun replace(userId: String, rows: List<AccountEntity>) {
        val remoteIds = rows.map { it.id }.toSet()
        val stale = allIds(userId).filter { it !in remoteIds }
        stale.chunked(500).forEach { chunk -> deleteByIds(userId, chunk) }
        if (rows.isNotEmpty()) upsertAll(rows)
    }
}

@Dao
interface BudgetDao {

    @Query("SELECT * FROM budgets WHERE userId = :userId")
    fun observeByUser(userId: String): Flow<List<BudgetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(rows: List<BudgetEntity>)

    @Query("DELETE FROM budgets WHERE userId = :userId AND id IN (:ids)")
    suspend fun deleteByIds(userId: String, ids: List<String>)

    @Query("SELECT id FROM budgets WHERE userId = :userId")
    suspend fun allIds(userId: String): List<String>

    @Query("DELETE FROM budgets WHERE userId = :userId")
    suspend fun purgeUser(userId: String)

    @Transaction
    suspend fun replace(userId: String, rows: List<BudgetEntity>) {
        val remoteIds = rows.map { it.id }.toSet()
        val stale = allIds(userId).filter { it !in remoteIds }
        stale.chunked(500).forEach { chunk -> deleteByIds(userId, chunk) }
        if (rows.isNotEmpty()) upsertAll(rows)
    }
}

@Dao
interface SavingsGoalDao {

    @Query("SELECT * FROM goals WHERE userId = :userId")
    fun observeByUser(userId: String): Flow<List<SavingsGoalEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(rows: List<SavingsGoalEntity>)

    @Query("DELETE FROM goals WHERE userId = :userId AND id IN (:ids)")
    suspend fun deleteByIds(userId: String, ids: List<String>)

    @Query("SELECT id FROM goals WHERE userId = :userId")
    suspend fun allIds(userId: String): List<String>

    @Query("DELETE FROM goals WHERE userId = :userId")
    suspend fun purgeUser(userId: String)

    @Transaction
    suspend fun replace(userId: String, rows: List<SavingsGoalEntity>) {
        val remoteIds = rows.map { it.id }.toSet()
        val stale = allIds(userId).filter { it !in remoteIds }
        stale.chunked(500).forEach { chunk -> deleteByIds(userId, chunk) }
        if (rows.isNotEmpty()) upsertAll(rows)
    }
}

@Dao
interface DebtDao {

    @Query("SELECT * FROM debts WHERE userId = :userId")
    fun observeByUser(userId: String): Flow<List<DebtEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(rows: List<DebtEntity>)

    @Query("DELETE FROM debts WHERE userId = :userId AND id IN (:ids)")
    suspend fun deleteByIds(userId: String, ids: List<String>)

    @Query("SELECT id FROM debts WHERE userId = :userId")
    suspend fun allIds(userId: String): List<String>

    @Query("DELETE FROM debts WHERE userId = :userId")
    suspend fun purgeUser(userId: String)

    @Transaction
    suspend fun replace(userId: String, rows: List<DebtEntity>) {
        val remoteIds = rows.map { it.id }.toSet()
        val stale = allIds(userId).filter { it !in remoteIds }
        stale.chunked(500).forEach { chunk -> deleteByIds(userId, chunk) }
        if (rows.isNotEmpty()) upsertAll(rows)
    }
}

@Dao
interface RecurringBillDao {

    @Query("SELECT * FROM recurring WHERE userId = :userId ORDER BY nextDueMillis")
    fun observeByUser(userId: String): Flow<List<RecurringBillEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(rows: List<RecurringBillEntity>)

    @Query("DELETE FROM recurring WHERE userId = :userId AND id IN (:ids)")
    suspend fun deleteByIds(userId: String, ids: List<String>)

    @Query("SELECT id FROM recurring WHERE userId = :userId")
    suspend fun allIds(userId: String): List<String>

    @Query("DELETE FROM recurring WHERE userId = :userId")
    suspend fun purgeUser(userId: String)

    @Transaction
    suspend fun replace(userId: String, rows: List<RecurringBillEntity>) {
        val remoteIds = rows.map { it.id }.toSet()
        val stale = allIds(userId).filter { it !in remoteIds }
        stale.chunked(500).forEach { chunk -> deleteByIds(userId, chunk) }
        if (rows.isNotEmpty()) upsertAll(rows)
    }
}

@Dao
interface CustomCategoryDao {

    @Query("SELECT * FROM custom_categories WHERE userId = :userId ORDER BY name COLLATE NOCASE")
    fun observeByUser(userId: String): Flow<List<CustomCategoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(rows: List<CustomCategoryEntity>)

    @Query("DELETE FROM custom_categories WHERE userId = :userId AND id IN (:ids)")
    suspend fun deleteByIds(userId: String, ids: List<String>)

    @Query("SELECT id FROM custom_categories WHERE userId = :userId")
    suspend fun allIds(userId: String): List<String>

    @Query("DELETE FROM custom_categories WHERE userId = :userId")
    suspend fun purgeUser(userId: String)

    @Transaction
    suspend fun replace(userId: String, rows: List<CustomCategoryEntity>) {
        val remoteIds = rows.map { it.id }.toSet()
        val stale = allIds(userId).filter { it !in remoteIds }
        stale.chunked(500).forEach { chunk -> deleteByIds(userId, chunk) }
        if (rows.isNotEmpty()) upsertAll(rows)
    }
}

@Dao
interface UserProfileDao {

    @Query("SELECT * FROM user_profile WHERE userId = :userId LIMIT 1")
    fun observeByUser(userId: String): Flow<UserProfileEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: UserProfileEntity)

    @Query("DELETE FROM user_profile WHERE userId = :userId")
    suspend fun purgeUser(userId: String)
}
