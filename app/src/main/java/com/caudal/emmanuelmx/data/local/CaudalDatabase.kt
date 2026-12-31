package com.caudal.emmanuelmx.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Offline-first local cache (Fase 0 / Tarea 0.1).
 *
 * Versioning policy: schema changes MUST ship with an automatic migration path
 * (`autoMigrations` in `Database` annotation) or an explicit `Migration` object.
 * `fallbackToDestructiveMigration` is intentionally NOT configured: silently
 * dropping a financial cache is acceptable between beta builds, but the habit
 * is not — a destructive fallback in production would wipe unsynced offline
 * transactions (the exact data-loss class the v2.1.0 audit forbids).
 */
@Database(
    entities = [
        TransactionEntity::class,
        AccountEntity::class,
        BudgetEntity::class,
        SavingsGoalEntity::class,
        DebtEntity::class,
        RecurringBillEntity::class,
        CustomCategoryEntity::class,
        UserProfileEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class CaudalDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun accountDao(): AccountDao
    abstract fun budgetDao(): BudgetDao
    abstract fun savingsGoalDao(): SavingsGoalDao
    abstract fun debtDao(): DebtDao
    abstract fun recurringBillDao(): RecurringBillDao
    abstract fun customCategoryDao(): CustomCategoryDao
    abstract fun userProfileDao(): UserProfileDao

    companion object {
        const val NAME = "caudal_offline_cache.db"

        fun build(context: Context): CaudalDatabase =
            Room.databaseBuilder(context, CaudalDatabase::class.java, NAME)
                .build()
    }
}
