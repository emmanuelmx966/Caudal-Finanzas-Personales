package com.caudal.emmanuelmx.ui

import android.content.Context
import android.util.Log
import com.caudal.emmanuelmx.data.ConnectivityObserver
import com.caudal.emmanuelmx.data.ExchangeRateStore
import com.caudal.emmanuelmx.data.FormatUtils
import com.caudal.emmanuelmx.data.OfflineSyncQueue
import com.caudal.emmanuelmx.data.PendingOfflineTransaction
import com.caudal.emmanuelmx.data.ProfileRepository
import com.caudal.emmanuelmx.data.SecurityPreferences
import com.caudal.emmanuelmx.data.TransactionType
import com.caudal.emmanuelmx.data.UiState
import com.caudal.emmanuelmx.domain.FxRatesSnapshot
import com.caudal.emmanuelmx.domain.usecases.ExecuteTransactionUseCase
import com.caudal.emmanuelmx.domain.usecases.GetDashboardDataUseCase
import com.caudal.emmanuelmx.notifications.CachedReminderBill
import com.caudal.emmanuelmx.notifications.CachedReminderBudget
import com.caudal.emmanuelmx.notifications.CachedReminderDebt
import com.caudal.emmanuelmx.notifications.CachedReminderGoal
import com.caudal.emmanuelmx.notifications.CachedReminderSnapshot
import com.caudal.emmanuelmx.notifications.NotificationHelper
import com.caudal.emmanuelmx.notifications.NotificationPreferences
import com.caudal.emmanuelmx.notifications.NotificationStore
import com.caudal.emmanuelmx.widget.WidgetDataStore
import com.caudal.emmanuelmx.widget.WidgetSnapshot
import com.caudal.emmanuelmx.widget.WidgetTransactionItem
import com.google.firebase.firestore.FirebaseFirestoreException
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Shared singleton session coordinator backing all per-screen ViewModels so Firestore
 * listeners are never duplicated across Dashboard, Transactions, Planning, Accounts,
 * and Settings ViewModels. Also coordinates offline-first sync, widget snapshots,
 * and local reminder cache refreshes.
 */
@Singleton
class FinanceSessionState @Inject constructor(
    @ApplicationContext private val context: Context,
    private val getDashboardDataUseCase: GetDashboardDataUseCase,
    private val profileRepository: ProfileRepository,
    private val connectivityObserver: ConnectivityObserver,
    private val offlineSyncQueue: OfflineSyncQueue,
    private val executeTransactionUseCase: ExecuteTransactionUseCase,
    private val notificationStore: NotificationStore,
    private val securityPrefs: SecurityPreferences,
    private val exchangeRateStore: ExchangeRateStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val syncMutex = Mutex()
    private var activeUserId: String = ""
    private var observeJob: Job? = null
    private var cacheRefreshJob: Job? = null
    private var cachedPendingItems: List<PendingOfflineTransaction> = emptyList()

    private val _selectedMonthKey = MutableStateFlow(FormatUtils.currentMonthKey())
    val selectedMonthKey: StateFlow<String> = _selectedMonthKey.asStateFlow()

    private val _uiState = MutableStateFlow<UiState<FinanceDashboardData>>(UiState.Loading)
    val uiState: StateFlow<UiState<FinanceDashboardData>> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<FeedbackEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<FeedbackEvent> = _events.asSharedFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _isOnline = MutableStateFlow(connectivityObserver.isCurrentlyOnline())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _pendingSyncCount = MutableStateFlow(0)
    val pendingSyncCount: StateFlow<Int> = _pendingSyncCount.asStateFlow()

    val fxSnapshot: StateFlow<FxRatesSnapshot> = exchangeRateStore.snapshot
    val notificationPreferences: Flow<NotificationPreferences> = notificationStore.preferences

    init {
        scope.launch {
            connectivityObserver.isOnline
                .catch { emit(true) }
                .collect { online ->
                    _isOnline.value = online
                    if (online && activeUserId.isNotBlank()) {
                        syncPendingTransactions(silentIfEmpty = true)
                    }
                }
        }
        scope.launch {
            offlineSyncQueue.pendingItems
                .catch { emit(emptyList()) }
                .collect { items ->
                    cachedPendingItems = items
                    refreshPendingCount()
                }
        }
    }

    private fun refreshPendingCount() {
        _pendingSyncCount.value = if (activeUserId.isBlank()) {
            0
        } else {
            cachedPendingItems.count { it.userId == activeUserId }
        }
    }

    fun currentUserId(): String = activeUserId

    fun bindUser(userId: String, displayName: String, email: String?) {
        if (activeUserId == userId && observeJob?.isActive == true) return
        activeUserId = userId
        refreshPendingCount()
        observeJob?.cancel()
        _uiState.value = UiState.Loading

        scope.launch {
            profileRepository.ensureUserProfile(userId, displayName, email)
        }
        scope.launch(Dispatchers.IO) {
            runCatching {
                val prefs = notificationStore.getPreferences()
                if (prefs.masterEnabled) {
                    NotificationHelper.schedulePeriodicReminders(context)
                }
            }
            runCatching { exchangeRateStore.refreshIfStale() }
        }
        if (_isOnline.value) {
            scope.launch { syncPendingTransactions(silentIfEmpty = true) }
        }

        observeJob = scope.launch {
            combine(
                getDashboardDataUseCase(
                    userId = userId,
                    initialDisplayName = displayName,
                    initialEmail = email,
                    selectedMonthKey = _selectedMonthKey
                ),
                exchangeRateStore.snapshot
            ) { snapshot, fx ->
                snapshot.toUiData(fx)
            }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w(TAG, "Error observing finance data", rootError)
                    _uiState.value = UiState.Error(
                        rootError.localizedMessage ?: "No pudimos sincronizar tus finanzas."
                    )
                }
                .collect { uiData ->
                    _uiState.value = UiState.Success(uiData)
                    scheduleBackgroundCacheRefresh(uiData)
                }
        }
    }

    suspend fun refreshExchangeRates() {
        _isBusy.value = true
        try {
            exchangeRateStore.forceRefresh()
                .onSuccess { snap ->
                    _events.emit(FeedbackEvent.Message("Tipos de cambio actualizados (${snap.usdRates.size} divisas)", haptic = true))
                }
                .onFailure { err ->
                    _events.emit(FeedbackEvent.Message(err.localizedMessage ?: "No se pudieron actualizar las divisas."))
                }
        } finally {
            _isBusy.value = false
        }
    }

    private fun scheduleBackgroundCacheRefresh(data: FinanceDashboardData) {
        cacheRefreshJob?.cancel()
        cacheRefreshJob = scope.launch(Dispatchers.IO) {
            runCatching {
                val now = System.currentTimeMillis()
                val startOfDay = Calendar.getInstance().apply {
                    timeInMillis = now
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                val endOfDay = startOfDay + 86_400_000L - 1L
                val todayTx = data.activeTransactions.filter { it.dateMillis in startOfDay..endOfDay }
                val todayIncome = todayTx.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amountCents }
                val todayExpenseTx = todayTx.filter { it.transactionType == TransactionType.EXPENSE }
                val todayExpense = todayExpenseTx.sumOf { it.amountCents }
                val recentItems = data.activeTransactions
                    .sortedByDescending { it.dateMillis }
                    .take(3)
                    .map { tx ->
                        WidgetTransactionItem(
                            title = tx.note.ifBlank { data.categoryLabel(tx.categoryKey) },
                            amountCents = tx.amountCents,
                            isIncome = tx.transactionType == TransactionType.INCOME,
                            isTransfer = tx.transactionType == TransactionType.TRANSFER
                        )
                    }

                WidgetDataStore.saveAndRefresh(
                    context = context,
                    snapshot = WidgetSnapshot(
                        safeToSpendCents = data.safeToSpendTodayCents(nowMillis = now),
                        todayIncomeCents = todayIncome,
                        todayExpenseCents = todayExpense,
                        monthIncomeCents = data.monthIncomeCents,
                        monthExpenseCents = data.monthExpenseCents,
                        monthNetCents = data.monthNetCents,
                        currencySymbol = data.currencySymbol,
                        hideBalances = data.hideBalances,
                        recentTransactions = recentItems,
                        updatedAtMillis = now
                    )
                )

                val flagSecure = securityPrefs.settings.first().flagSecureEnabled
                val currentMonth = FormatUtils.currentMonthKey()
                val reminderSnapshot = CachedReminderSnapshot(
                    currencySymbol = data.currencySymbol,
                    hideBalances = data.hideBalances,
                    flagSecureEnabled = flagSecure,
                    todayExpenseCount = todayExpenseTx.size,
                    debts = data.debts
                        .filter { !it.deleted && it.remainingAmountCents > 0L && it.dueDayOfMonth in 1L..31L }
                        .map { CachedReminderDebt(it.name, it.remainingAmountCents, it.dueDayOfMonth.toInt()) },
                    bills = data.recurringBills
                        .filter { it.active }
                        .map { CachedReminderBill(it.title, it.amountCents, it.nextDueMillis) },
                    budgets = data.budgets
                        .filter { it.monthKey == currentMonth }
                        .map { b ->
                            CachedReminderBudget(
                                categoryLabel = data.categoryLabel(b.categoryKey),
                                spentCents = data.spentForCategoryInMonth(b.categoryKey, currentMonth),
                                limitCents = data.effectiveBudgetLimitCents(b)
                            )
                        },
                    goals = data.goals.map { g ->
                        CachedReminderGoal(
                            name = g.name,
                            currentCents = g.currentAmountCents,
                            targetCents = g.targetAmountCents,
                            targetDateMillis = g.targetDateMillis
                        )
                    }
                )
                notificationStore.saveSnapshot(reminderSnapshot)
            }.onFailure { err ->
                Log.w(TAG, "Background widget/reminder cache refresh failed", err)
            }
        }
    }

    suspend fun enqueueOfflineTransaction(item: PendingOfflineTransaction) {
        offlineSyncQueue.enqueue(item)
    }

    suspend fun syncPendingTransactions(silentIfEmpty: Boolean = false) {
        val userId = activeUserId
        if (userId.isBlank()) return
        if (!_isOnline.value) {
            if (!silentIfEmpty) {
                _events.emit(FeedbackEvent.Message("Sin conexión. Los cambios se sincronizarán al reconectarte."))
            }
            return
        }
        syncMutex.withLock {
            val pending = offlineSyncQueue.getPending(userId)
            if (pending.isEmpty()) {
                if (!silentIfEmpty) {
                    _events.emit(FeedbackEvent.Message("Todo está sincronizado."))
                }
                return@withLock
            }
            var syncedCount = 0
            var failedCount = 0
            pending.forEach { item ->
                val result = executeTransactionUseCase.save(
                    userId = item.userId,
                    existing = null,
                    type = item.type,
                    amountCents = item.amountCents,
                    categoryKey = item.categoryKey,
                    accountId = item.accountId,
                    toAccountId = item.toAccountId,
                    note = item.note,
                    dateMillis = item.dateMillis,
                    feeCents = item.feeCents,
                    subcategory = item.subcategory,
                    tags = item.tags,
                    clientRequestId = item.clientRequestId,
                    originalCurrencyCode = item.originalCurrencyCode,
                    originalAmountCents = item.originalAmountCents,
                    exchangeRate = item.exchangeRate
                )
                if (result.isSuccess) {
                    offlineSyncQueue.removeByRequestId(item.clientRequestId)
                    syncedCount++
                } else {
                    failedCount++
                    Log.w(TAG, "Deferred offline tx ${item.clientRequestId}", result.exceptionOrNull())
                }
            }
            if (syncedCount > 0) {
                val msg = if (syncedCount == 1) {
                    "1 movimiento pendiente sincronizado"
                } else {
                    "$syncedCount movimientos pendientes sincronizados"
                }
                _events.emit(FeedbackEvent.Message(msg, haptic = true))
            } else if (!silentIfEmpty && failedCount > 0) {
                _events.emit(FeedbackEvent.Message("No pudimos sincronizar $failedCount movimiento(s); reintentaremos pronto."))
            }
        }
    }

    suspend fun updateNotificationPreferences(updated: NotificationPreferences) {
        notificationStore.updatePreferences { updated }
        runCatching {
            if (updated.masterEnabled) {
                NotificationHelper.schedulePeriodicReminders(context)
            } else {
                NotificationHelper.cancelReminders(context)
            }
        }
    }

    fun clearSession() {
        observeJob?.cancel()
        observeJob = null
        cacheRefreshJob?.cancel()
        cacheRefreshJob = null
        activeUserId = ""
        refreshPendingCount()
        _uiState.value = UiState.Loading
        // Cross-session hygiene: the next signed-in user (or a locked device) must
        // never see the previous user's month selection, widget balances, recent
        // transaction notes, or cached reminder data.
        _selectedMonthKey.value = FormatUtils.currentMonthKey()
        scope.launch(Dispatchers.IO) {
            runCatching { WidgetDataStore.clear(context) }
            runCatching { notificationStore.clearSnapshot() }
            runCatching { NotificationHelper.cancelReminders(context) }
        }
    }

    fun shiftMonth(delta: Int) {
        _selectedMonthKey.value = FormatUtils.shiftMonthKey(_selectedMonthKey.value, delta)
    }

    fun selectCurrentMonth() {
        _selectedMonthKey.value = FormatUtils.currentMonthKey()
    }

    suspend fun emitEvent(event: FeedbackEvent) {
        _events.emit(event)
    }

    suspend fun runMutation(
        successMessage: String? = null,
        haptic: Boolean = false,
        block: suspend () -> Result<Unit>
    ) {
        _isBusy.value = true
        try {
            block()
                .onSuccess {
                    if (!successMessage.isNullOrBlank()) {
                        _events.emit(FeedbackEvent.Message(successMessage, haptic = haptic))
                    }
                }
                .onFailure { err ->
                    _events.emit(
                        FeedbackEvent.Message(err.localizedMessage ?: "Ocurrió un error al guardar.")
                    )
                }
        } finally {
            _isBusy.value = false
        }
    }

    private companion object {
        const val TAG = "FinanceSession"
    }
}
