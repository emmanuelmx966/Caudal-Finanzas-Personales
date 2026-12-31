package com.caudal.emmanuelmx.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * ────────────────────────────────────────────────────────────────────────────────────
 * ADR (Fase 0 / Tarea 0.1): Room as the local source of truth for offline-first reads
 * ────────────────────────────────────────────────────────────────────────────────────
 * Every table is scoped by `userId` so a device shared between accounts never leaks
 * rows across sessions, and `purgeUser()` on sign-out preserves the v2.1.0 session
 * purge guarantee (the next signed-in user must never see the previous user's data).
 *
 * Transactions carry an optimistic-write layer:
 *  - `pendingSync = true`  → row reflects a LOCAL mutation not yet pushed to Firestore
 *    (offline queue is the authority for pending-ness; the mirror never overwrites
 *    pending rows).
 *  - `pendingBalanceDeltas` → JSON map `accountId → deltaCents` that this pending
 *    operation contributes on top of the server-side account balances. Effective
 *    balance = server `balanceCents` + Σ(pending deltas), recomputed reactively.
 *
 * Document ids: for optimistic creates the row id IS the deterministic Firestore
 * doc id (`clientRequestId`), so when the pushed document arrives through the
 * mirror it lands on the same primary key — no duplicates, no shadow rows.
 */
@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["userId"]),
        Index(value = ["userId", "dateMillis"]),
        Index(value = ["userId", "categoryKey"]),
        Index(value = ["userId", "pendingSync"])
    ]
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val type: String,
    val amountCents: Long,
    val categoryKey: String,
    val accountId: String,
    val toAccountId: String? = null,
    val note: String = "",
    val dateMillis: Long = 0L,
    val recurringId: String? = null,
    val feeCents: Long? = null,
    val subcategory: String? = null,
    /** JSON array of tags (bounded: ≤10 tags, ≤24 chars each). */
    val tags: String = "[]",
    val originalCurrencyCode: String? = null,
    val originalAmountCents: Long? = null,
    val exchangeRate: Double? = null,
    val deleted: Boolean = false,
    val deletedAtMillis: Long? = null,
    val clientRequestId: String? = null,
    val pendingSync: Boolean = false,
    /** JSON object `{"accountId": deltaCents}` while pendingSync, `"{}"` otherwise. */
    val pendingBalanceDeltas: String = "{}",
    val updatedAtMillis: Long = 0L
)

@Entity(
    tableName = "accounts",
    indices = [Index(value = ["userId"])]
)
data class AccountEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String = "",
    val type: String = "",
    val balanceCents: Long = 0L,
    val creditLimitCents: Long? = null,
    val colorHex: String = "#0B422D",
    val iconKey: String = "bank",
    val includedInNetWorth: Boolean = true,
    val archived: Boolean = false,
    val referenceNumber: String? = null,
    val statementDay: Long? = null,
    val paymentDueDay: Long? = null,
    val investmentKind: String? = null,
    val linkedGoalId: String? = null,
    val currencyCode: String? = null,
    val deleted: Boolean = false,
    val deletedAtMillis: Long? = null,
    val updatedAtMillis: Long = 0L
)

@Entity(
    tableName = "budgets",
    indices = [
        Index(value = ["userId"]),
        Index(value = ["userId", "monthKey"])
    ]
)
data class BudgetEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val categoryKey: String = "FOOD",
    val monthlyLimitCents: Long = 0L,
    val monthKey: String = "",
    val alertThresholdPct: Long = 80L,
    val rollover: Boolean = false,
    val deleted: Boolean = false,
    val deletedAtMillis: Long? = null,
    val updatedAtMillis: Long = 0L
)

@Entity(
    tableName = "goals",
    indices = [Index(value = ["userId"])]
)
data class SavingsGoalEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String = "",
    val targetAmountCents: Long = 0L,
    val currentAmountCents: Long = 0L,
    val targetDateMillis: Long? = null,
    val colorHex: String = "#10B981",
    val iconKey: String = "shield",
    val accountId: String? = null,
    val priority: Long = 3L,
    val deleted: Boolean = false,
    val deletedAtMillis: Long? = null,
    val updatedAtMillis: Long = 0L
)

@Entity(
    tableName = "debts",
    indices = [Index(value = ["userId"])]
)
data class DebtEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String = "",
    val direction: String = "",
    val totalAmountCents: Long = 0L,
    val remainingAmountCents: Long = 0L,
    val interestRatePct: Double = 0.0,
    val interestType: String = "",
    val minimumPaymentCents: Long = 0L,
    val dueDayOfMonth: Long = 1L,
    val counterparty: String = "",
    val deleted: Boolean = false,
    val deletedAtMillis: Long? = null,
    val updatedAtMillis: Long = 0L
)

@Entity(
    tableName = "recurring",
    indices = [Index(value = ["userId"])]
)
data class RecurringBillEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val title: String = "",
    val type: String = "",
    val amountCents: Long = 0L,
    val categoryKey: String = "BILLS",
    val accountId: String = "",
    val frequency: String = "",
    val nextDueMillis: Long = 0L,
    val active: Boolean = true,
    val unused: Boolean = false,
    val deleted: Boolean = false,
    val deletedAtMillis: Long? = null,
    val updatedAtMillis: Long = 0L
)

@Entity(
    tableName = "custom_categories",
    indices = [Index(value = ["userId"])]
)
data class CustomCategoryEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String = "",
    val type: String = "",
    val colorHex: String = "#0B422D",
    val iconKey: String = "star",
    /** JSON array of subcategories. */
    val subcategories: String = "[]",
    val deleted: Boolean = false,
    val deletedAtMillis: Long? = null,
    val updatedAtMillis: Long = 0L
)

/** Single-row-per-user profile cache (PK is the userId itself). */
@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val userId: String,
    val displayName: String = "",
    val email: String = "",
    val currencyCode: String = "USD",
    val currencySymbol: String = "$",
    val monthlyBudgetGoalCents: Long = 0L,
    val themeMode: String = "",
    val hideBalances: Boolean = false,
    val dateFormat: String = "",
    val firstDayOfWeek: String = "",
    val savingsGoalPct: Long = 20L,
    val onboardingDone: Boolean = false,
    val secureScreenEnabled: Boolean = false,
    val updatedAtMillis: Long = 0L
)
