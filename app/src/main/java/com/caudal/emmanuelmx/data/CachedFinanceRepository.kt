package com.caudal.emmanuelmx.data

import com.caudal.emmanuelmx.data.local.LocalFinanceCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * F3.5 — Read-only enforcement policy (pure, JVM-testable).
 *
 * When the device-wide read-only flag is on, EVERY financial mutation through the
 * repository layer fails fast with a user-actionable message. Reads are never
 * affected. `ensureUserProfile` is intentionally EXEMPT: it is an idempotent
 * bootstrap write (creates the user document on first sign-in), not a
 * user-initiated financial mutation — without the exemption a fresh read-only
 * sign-in could never render a profile.
 *
 * Offline queue note: queued offline operations replay through the same guarded
 * repository, so they simply stay encrypted in the queue until read-only is
 * turned off — nothing is lost, nothing is pushed.
 */
object ReadOnlyPolicy {
    const val READ_ONLY_MESSAGE =
        "Modo solo lectura activado: desactívalo en Ajustes → Seguridad y privacidad para editar."

    /** Returns a failure result when read-only blocks the operation, else null. */
    fun <T> guard(readOnlyEnabled: Boolean): Result<T>? =
        if (readOnlyEnabled) Result.failure(IllegalStateException(READ_ONLY_MESSAGE)) else null
}

/**
 * ────────────────────────────────────────────────────────────────────────────────────
 * ADR (Fase 0 / Tarea 0.1): Offline-first repository decorator
 * ────────────────────────────────────────────────────────────────────────────────────
 * READS come from Room (instant, 100% offline-capable) while a background mirror
 * keeps Room in sync with the Firestore snapshot listeners. WRITES are delegated
 * unchanged to [FinanceRepository], preserving every v2.1.0 guarantee (deterministic
 * idempotency keys, atomic balance batches, per-UID validation, Firestore rules).
 *
 * The repository contract (RepositoryInterfaces) is untouched, so ViewModels and
 * use cases are unaware of the caching layer (Dependency Inversion).
 *
 * Pending-protection: the offline queue drives which local optimistic rows the
 * mirror must NOT overwrite. The queue's active request/doc ids are tracked in
 * [ActiveQueueOps] and combined into the transaction mirror stream, so ordering
 * between "queue drains" and "mirror writes" can never clobber local edits.
 */
@Singleton
class CachedFinanceRepository @Inject constructor(
    private val remote: FinanceRepository,
    private val cache: LocalFinanceCache,
    private val offlineSyncQueue: OfflineSyncQueue,
    private val securityPrefs: SecurityPreferences
) : ProfileRepository, AccountRepository, TransactionRepository, BudgetRepository, PlanningRepository {

    /**
     * F3.5: fails fast when the device is in read-only mode. See [ReadOnlyPolicy]
     * for scope and exemptions.
     */
    private suspend fun <T> readOnlyGuard(): Result<T>? =
        ReadOnlyPolicy.guard(securityPrefs.settings.first().readOnlyEnabled)

    private suspend fun <T> guarded(block: suspend () -> Result<T>): Result<T> {
        readOnlyGuard<T>()?.let { return it }
        return block()
    }

    /** Request ids / doc ids currently queued for sync (authority for pending-ness). */
    private data class ActiveQueueOps(
        val requestIds: Set<String> = emptySet(),
        val docIds: Set<String> = emptySet()
    )

    private val mirrorScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var mirrorJob: Job? = null
    private var queueWatchJob: Job? = null
    private var attachedUserId: String = ""

    private val _activeOps = MutableStateFlow(ActiveQueueOps())
    private val activeOps: StateFlow<ActiveQueueOps> = _activeOps.asStateFlow()

    init {
        // Track the queue globally (it survives attach/detach cycles; sign-out
        // clears it) so the mirror always knows which local rows are optimistic.
        queueWatchJob = mirrorScope.launch {
            offlineSyncQueue.pendingItems
                .catch { emit(emptyList()) }
                .collect { items ->
                    _activeOps.value = ActiveQueueOps(
                        requestIds = items.map { it.clientRequestId }.toSet(),
                        docIds = items.mapNotNull { it.existingDocId }.toSet()
                    )
                }
        }
    }

    /**
     * Starts the Firestore → Room mirrors for [userId]. Idempotent per user.
     * Called from FinanceSessionState.bindUser().
     */
    fun attach(userId: String) {
        if (userId.isBlank()) return
        if (attachedUserId == userId && mirrorJob?.isActive == true) return
        detach()
        attachedUserId = userId
        mirrorJob = mirrorScope.launch {
            launch {
                remote.observeProfile(userId)
                    .catch { if (it is kotlinx.coroutines.CancellationException) throw it }
                    .collect { cache.applyRemoteProfile(userId, it) }
            }
            launch {
                remote.observeAccounts(userId)
                    .catch { if (it is kotlinx.coroutines.CancellationException) throw it }
                    .collect { cache.applyRemoteAccounts(userId, it) }
            }
            launch {
                combine(
                    remote.observeTransactions(userId),
                    activeOps
                ) { txs, ops -> txs to ops }
                    .catch { if (it is kotlinx.coroutines.CancellationException) throw it }
                    .collect { (txs, ops) ->
                        cache.applyRemoteTransactions(userId, txs, ops.requestIds, ops.docIds)
                    }
            }
            launch {
                remote.observeBudgets(userId)
                    .catch { if (it is kotlinx.coroutines.CancellationException) throw it }
                    .collect { cache.applyRemoteBudgets(userId, it) }
            }
            launch {
                remote.observeGoals(userId)
                    .catch { if (it is kotlinx.coroutines.CancellationException) throw it }
                    .collect { cache.applyRemoteGoals(userId, it) }
            }
            launch {
                remote.observeDebts(userId)
                    .catch { if (it is kotlinx.coroutines.CancellationException) throw it }
                    .collect { cache.applyRemoteDebts(userId, it) }
            }
            launch {
                remote.observeRecurring(userId)
                    .catch { if (it is kotlinx.coroutines.CancellationException) throw it }
                    .collect { cache.applyRemoteRecurring(userId, it) }
            }
            launch {
                remote.observeCustomCategories(userId)
                    .catch { if (it is kotlinx.coroutines.CancellationException) throw it }
                    .collect { cache.applyRemoteCategories(userId, it) }
            }
        }
    }

    /** Stops the mirrors (sign-out / user switch). Room data is purged separately. */
    fun detach() {
        mirrorJob?.cancel()
        mirrorJob = null
        attachedUserId = ""
    }

    // ── Reads: Room-first (instant, offline) ───────────────────────────────────

    override fun observeProfile(userId: String): Flow<UserProfile?> = cache.observeProfile(userId)

    override fun observeAccounts(userId: String): Flow<List<Account>> = cache.observeAccounts(userId)

    override fun observeTransactions(userId: String): Flow<List<TransactionRecord>> =
        cache.observeTransactions(userId)

    override fun observeBudgets(userId: String): Flow<List<Budget>> = cache.observeBudgets(userId)

    override fun observeGoals(userId: String): Flow<List<SavingsGoal>> = cache.observeGoals(userId)

    override fun observeDebts(userId: String): Flow<List<Debt>> = cache.observeDebts(userId)

    override fun observeRecurring(userId: String): Flow<List<RecurringBill>> = cache.observeRecurring(userId)

    override fun observeCustomCategories(userId: String): Flow<List<CustomCategory>> =
        cache.observeCustomCategories(userId)

    // ── Writes: delegated to the hardened remote repository ────────────────────

    override suspend fun ensureUserProfile(userId: String, displayName: String, email: String?): Result<Unit> =
        remote.ensureUserProfile(userId, displayName, email)

    override suspend fun updateProfile(
        userId: String,
        displayName: String?,
        currency: CurrencyOption?,
        themeMode: ThemeMode?,
        hideBalances: Boolean?,
        monthlyBudgetGoalCents: Long?,
        dateFormat: DateFormatPref?,
        firstDayOfWeek: FirstDayPref?,
        savingsGoalPct: Long?,
        onboardingDone: Boolean?,
        secureScreenEnabled: Boolean?
    ): Result<Unit> = guarded {
        remote.updateProfile(
        userId, displayName, currency, themeMode, hideBalances, monthlyBudgetGoalCents,
        dateFormat, firstDayOfWeek, savingsGoalPct, onboardingDone, secureScreenEnabled
    )
    }

    override suspend fun createBasicAccounts(userId: String): Result<Unit> = guarded {
        remote.createBasicAccounts(userId)
    }

    override suspend fun saveAccount(
        userId: String,
        accountId: String?,
        name: String,
        type: AccountType,
        balanceCents: Long,
        creditLimitCents: Long?,
        colorHex: String,
        iconKey: String,
        includedInNetWorth: Boolean,
        referenceNumber: String?,
        statementDay: Long?,
        paymentDueDay: Long?,
        investmentKind: String?,
        linkedGoalId: String?,
        currencyCode: String?
    ): Result<Unit> = guarded {
        remote.saveAccount(
        userId, accountId, name, type, balanceCents, creditLimitCents, colorHex, iconKey,
        includedInNetWorth, referenceNumber, statementDay, paymentDueDay, investmentKind,
        linkedGoalId, currencyCode
    )
    }

    override suspend fun setAccountArchived(userId: String, accountId: String, archived: Boolean): Result<Unit> = guarded {
        remote.setAccountArchived(userId, accountId, archived)
    }

    override suspend fun deleteAccount(userId: String, accountId: String): Result<Unit> = guarded {
        remote.deleteAccount(userId, accountId)
    }

    override suspend fun saveTransaction(
        userId: String,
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
        recurringId: String?,
        clientRequestId: String,
        originalCurrencyCode: String?,
        originalAmountCents: Long?,
        exchangeRate: Double?
    ): Result<Unit> = guarded {
        remote.saveTransaction(
        userId, existing, type, amountCents, categoryKey, accountId, toAccountId, note,
        dateMillis, feeCents, subcategory, tags, recurringId, clientRequestId,
        originalCurrencyCode, originalAmountCents, exchangeRate
    )
    }

    override suspend fun softDeleteTransaction(userId: String, tx: TransactionRecord): Result<Unit> = guarded {
        remote.softDeleteTransaction(userId, tx)
    }

    override suspend fun restoreTransaction(userId: String, tx: TransactionRecord): Result<Unit> = guarded {
        remote.restoreTransaction(userId, tx)
    }

    override suspend fun permanentlyDeleteTransaction(userId: String, tx: TransactionRecord): Result<Unit> = guarded {
        remote.permanentlyDeleteTransaction(userId, tx)
    }

    override suspend fun importTransactionsBatch(
        userId: String,
        accountId: String,
        rows: List<ParsedCsvRow>
    ): Result<Unit> = guarded {
        remote.importTransactionsBatch(userId, accountId, rows)
    }

    override suspend fun saveBudget(
        userId: String,
        budgetId: String?,
        categoryKey: String,
        monthlyLimitCents: Long,
        monthKey: String,
        alertThresholdPct: Long,
        rollover: Boolean
    ): Result<Unit> = guarded {
        remote.saveBudget(userId, budgetId, categoryKey, monthlyLimitCents, monthKey, alertThresholdPct, rollover)
    }

    override suspend fun transferBetweenBudgets(
        userId: String,
        fromBudget: Budget,
        toBudget: Budget,
        amountCents: Long
    ): Result<Unit> = guarded {
        remote.transferBetweenBudgets(userId, fromBudget, toBudget, amountCents)
    }

    override suspend fun deleteBudget(userId: String, budgetId: String): Result<Unit> = guarded {
        remote.deleteBudget(userId, budgetId)
    }

    override suspend fun saveGoal(
        userId: String,
        goalId: String?,
        name: String,
        targetAmountCents: Long,
        currentAmountCents: Long,
        targetDateMillis: Long?,
        colorHex: String,
        iconKey: String,
        accountId: String?,
        priority: Long
    ): Result<Unit> = guarded {
        remote.saveGoal(userId, goalId, name, targetAmountCents, currentAmountCents, targetDateMillis, colorHex, iconKey, accountId, priority)
    }

    override suspend fun contributeToGoal(
        userId: String,
        goal: SavingsGoal,
        amountCents: Long,
        sourceAccountId: String?,
        clientRequestId: String
    ): Result<Unit> = guarded {
        remote.contributeToGoal(userId, goal, amountCents, sourceAccountId, clientRequestId)
    }

    override suspend fun deleteGoal(userId: String, goalId: String): Result<Unit> = guarded {
        remote.deleteGoal(userId, goalId)
    }

    override suspend fun saveDebt(
        userId: String,
        debtId: String?,
        name: String,
        direction: DebtDirection,
        totalAmountCents: Long,
        remainingAmountCents: Long,
        interestRatePct: Double,
        interestType: InterestType,
        minimumPaymentCents: Long,
        dueDayOfMonth: Long,
        counterparty: String
    ): Result<Unit> = guarded {
        remote.saveDebt(userId, debtId, name, direction, totalAmountCents, remainingAmountCents, interestRatePct, interestType, minimumPaymentCents, dueDayOfMonth, counterparty)
    }

    override suspend fun recordDebtPayment(
        userId: String,
        debt: Debt,
        amountCents: Long,
        accountId: String?,
        clientRequestId: String
    ): Result<Unit> = guarded {
        remote.recordDebtPayment(userId, debt, amountCents, accountId, clientRequestId)
    }

    override suspend fun deleteDebt(userId: String, debtId: String): Result<Unit> = guarded {
        remote.deleteDebt(userId, debtId)
    }

    override suspend fun saveRecurring(
        userId: String,
        recurringId: String?,
        title: String,
        type: TransactionType,
        amountCents: Long,
        categoryKey: String,
        accountId: String,
        frequency: RecurrenceFrequency,
        nextDueMillis: Long,
        active: Boolean,
        unused: Boolean
    ): Result<Unit> = guarded {
        remote.saveRecurring(userId, recurringId, title, type, amountCents, categoryKey, accountId, frequency, nextDueMillis, active, unused)
    }

    override suspend fun toggleRecurringUnused(userId: String, bill: RecurringBill): Result<Unit> = guarded {
        remote.toggleRecurringUnused(userId, bill)
    }

    override suspend fun payRecurring(
        userId: String,
        bill: RecurringBill,
        clientRequestId: String
    ): Result<Unit> = guarded {
        remote.payRecurring(userId, bill, clientRequestId)
    }

    override suspend fun deleteRecurring(userId: String, recurringId: String): Result<Unit> = guarded {
        remote.deleteRecurring(userId, recurringId)
    }

    override suspend fun saveCustomCategory(
        userId: String,
        categoryId: String?,
        name: String,
        type: TransactionType,
        colorHex: String,
        iconKey: String,
        subcategories: List<String>
    ): Result<Unit> = guarded {
        remote.saveCustomCategory(userId, categoryId, name, type, colorHex, iconKey, subcategories)
    }

    override suspend fun deleteCustomCategory(userId: String, categoryId: String): Result<Unit> = guarded {
        remote.deleteCustomCategory(userId, categoryId)
    }

    override suspend fun deleteAllUserData(userId: String): Result<Unit> = guarded {
        remote.deleteAllUserData(userId)
    }

    override suspend fun restoreBackupJson(userId: String, plainJson: String): Result<Int> = guarded {
        remote.restoreBackupJson(userId, plainJson)
    }
}
