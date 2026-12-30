package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FinanceRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUid: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Debes iniciar sesión con Google para continuar.")
        if (uid.isBlank()) throw IllegalStateException("Sesión de usuario inválida.")
        if (expectedUid != null && expectedUid != uid) {
            throw IllegalStateException("La sesión activa cambió; operación cancelada.")
        }
        return uid
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun accountsCol(uid: String) = userDoc(uid).collection("accounts")
    private fun transactionsCol(uid: String) = userDoc(uid).collection("transactions")
    private fun budgetsCol(uid: String) = userDoc(uid).collection("budgets")
    private fun goalsCol(uid: String) = userDoc(uid).collection("goals")
    private fun debtsCol(uid: String) = userDoc(uid).collection("debts")
    private fun recurringCol(uid: String) = userDoc(uid).collection("recurring")

    private fun <T> Flow<T>.logFirestoreErrors(
        uid: String,
        operationType: OperationType,
        path: String
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    // --- Observers ---

    fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        requireUserId(userId)
        val path = "users/$userId"
        emitAll(
            userDoc(userId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .logFirestoreErrors(userId, OperationType.GET, path)
        )
    }

    fun observeAccounts(userId: String): Flow<List<Account>> = flow {
        requireUserId(userId)
        val path = "users/$userId/accounts"
        emitAll(
            accountsCol(userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Account::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.name.lowercase() }
                }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    fun observeTransactions(userId: String): Flow<List<TransactionRecord>> = flow {
        requireUserId(userId)
        val path = "users/$userId/transactions"
        emitAll(
            transactionsCol(userId)
                .orderBy("dateMillis", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(TransactionRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    fun observeBudgets(userId: String): Flow<List<Budget>> = flow {
        requireUserId(userId)
        val path = "users/$userId/budgets"
        emitAll(
            budgetsCol(userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Budget::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    fun observeGoals(userId: String): Flow<List<SavingsGoal>> = flow {
        requireUserId(userId)
        val path = "users/$userId/goals"
        emitAll(
            goalsCol(userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SavingsGoal::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.name.lowercase() }
                }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    fun observeDebts(userId: String): Flow<List<Debt>> = flow {
        requireUserId(userId)
        val path = "users/$userId/debts"
        emitAll(
            debtsCol(userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Debt::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.remainingAmountCents }
                }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    fun observeRecurring(userId: String): Flow<List<RecurringBill>> = flow {
        requireUserId(userId)
        val path = "users/$userId/recurring"
        emitAll(
            recurringCol(userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(RecurringBill::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.nextDueMillis }
                }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    // --- Profile ---

    suspend fun ensureUserProfile(userId: String, displayName: String, email: String?): Result<Unit> {
        val path = "users/$userId"
        return try {
            requireUserId(userId)
            val docRef = userDoc(userId)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val safeName = displayName.trim().ifBlank { "Usuario" }.take(80)
                val payload = mapOf<String, Any?>(
                    "displayName" to safeName,
                    "email" to email?.take(120)?.takeIf { it.isNotBlank() },
                    "currencyCode" to "USD",
                    "currencySymbol" to "$",
                    "monthlyBudgetGoalCents" to 0L,
                    "themeMode" to ThemeMode.SYSTEM.name,
                    "hideBalances" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        userId: String,
        displayName: String? = null,
        currency: CurrencyOption? = null,
        themeMode: ThemeMode? = null,
        hideBalances: Boolean? = null,
        monthlyBudgetGoalCents: Long? = null
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            requireUserId(userId)
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            displayName?.trim()?.takeIf { it.isNotEmpty() }?.let { updates["displayName"] = it.take(80) }
            currency?.let {
                updates["currencyCode"] = it.code
                updates["currencySymbol"] = it.symbol
            }
            themeMode?.let { updates["themeMode"] = it.name }
            hideBalances?.let { updates["hideBalances"] = it }
            monthlyBudgetGoalCents?.let { updates["monthlyBudgetGoalCents"] = it.coerceIn(0L, 1_000_000_000_000L) }
            userDoc(userId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Accounts ---

    suspend fun createBasicAccounts(userId: String): Result<Unit> {
        val path = "users/$userId/accounts"
        return try {
            requireUserId(userId)
            val batch = db.batch()
            val defaults = listOf(
                Triple("Efectivo", AccountType.CASH, "#148259"),
                Triple("Cuenta bancaria", AccountType.CHECKING, "#0B422D"),
                Triple("Ahorros", AccountType.SAVINGS, "#2B6CB0")
            )
            defaults.forEach { (name, type, color) ->
                val ref = accountsCol(userId).document()
                batch.set(
                    ref,
                    mapOf(
                        "name" to name,
                        "type" to type.name,
                        "balanceCents" to 0L,
                        "colorHex" to color,
                        "iconKey" to type.defaultIconKey,
                        "includedInNetWorth" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveAccount(
        userId: String,
        accountId: String?,
        name: String,
        type: AccountType,
        balanceCents: Long,
        creditLimitCents: Long?,
        colorHex: String,
        iconKey: String,
        includedInNetWorth: Boolean
    ): Result<Unit> {
        var path = "users/$userId/accounts"
        return try {
            requireUserId(userId)
            val cleanName = name.trim().take(60)
            require(cleanName.isNotEmpty()) { "Ingresa un nombre para la cuenta." }
            val safeBalance = balanceCents.coerceIn(-1_000_000_000_000L, 1_000_000_000_000L)
            val safeLimit = creditLimitCents?.coerceIn(0L, 1_000_000_000_000L)
            val docRef = if (accountId.isNullOrBlank()) {
                accountsCol(userId).document()
            } else {
                accountsCol(userId).document(accountId)
            }
            path = docRef.path

            val payload = mutableMapOf<String, Any?>(
                "name" to cleanName,
                "type" to type.name,
                "balanceCents" to safeBalance,
                "creditLimitCents" to if (type == AccountType.CREDIT_CARD) safeLimit else null,
                "colorHex" to colorHex,
                "iconKey" to iconKey,
                "includedInNetWorth" to includedInNetWorth,
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            if (accountId.isNullOrBlank()) {
                val createPayload = payload.toMutableMap().apply {
                    put("createdAt", FieldValue.serverTimestamp())
                }
                docRef.set(createPayload).await()
            } else {
                docRef.update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (accountId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAccount(userId: String, accountId: String): Result<Unit> {
        val path = "users/$userId/accounts/$accountId"
        return try {
            requireUserId(userId)
            require(accountId.isNotBlank())
            accountsCol(userId).document(accountId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Transactions (with atomic balance adjustments) ---

    suspend fun saveTransaction(
        userId: String,
        existing: TransactionRecord?,
        type: TransactionType,
        amountCents: Long,
        categoryKey: String,
        accountId: String,
        toAccountId: String?,
        note: String,
        dateMillis: Long,
        recurringId: String? = null
    ): Result<Unit> {
        var path = "users/$userId/transactions"
        return try {
            requireUserId(userId)
            require(amountCents > 0L) { "El monto debe ser mayor que cero." }
            require(accountId.isNotBlank()) { "Selecciona una cuenta." }
            if (type == TransactionType.TRANSFER) {
                require(!toAccountId.isNullOrBlank() && toAccountId != accountId) {
                    "Selecciona una cuenta de destino distinta."
                }
            }

            val batch = db.batch()
            val deltas = mutableMapOf<String, Long>()

            // Revert previous transaction effect if editing
            if (existing != null && existing.id.isNotBlank()) {
                when (existing.transactionType) {
                    TransactionType.EXPENSE -> deltas[existing.accountId] = (deltas[existing.accountId] ?: 0L) + existing.amountCents
                    TransactionType.INCOME -> deltas[existing.accountId] = (deltas[existing.accountId] ?: 0L) - existing.amountCents
                    TransactionType.TRANSFER -> {
                        deltas[existing.accountId] = (deltas[existing.accountId] ?: 0L) + existing.amountCents
                        existing.toAccountId?.let { to ->
                            deltas[to] = (deltas[to] ?: 0L) - existing.amountCents
                        }
                    }
                }
            }

            // Apply new transaction effect
            when (type) {
                TransactionType.EXPENSE -> deltas[accountId] = (deltas[accountId] ?: 0L) - amountCents
                TransactionType.INCOME -> deltas[accountId] = (deltas[accountId] ?: 0L) + amountCents
                TransactionType.TRANSFER -> {
                    deltas[accountId] = (deltas[accountId] ?: 0L) - amountCents
                    toAccountId?.let { to ->
                        deltas[to] = (deltas[to] ?: 0L) + amountCents
                    }
                }
            }

            val docRef = if (existing == null || existing.id.isBlank()) {
                transactionsCol(userId).document()
            } else {
                transactionsCol(userId).document(existing.id)
            }
            path = docRef.path

            val safeNote = note.trim().take(200)
            val safeDate = dateMillis.coerceIn(0L, 4_102_444_800_000L)
            val payload = mapOf<String, Any?>(
                "type" to type.name,
                "amountCents" to amountCents,
                "categoryKey" to if (type == TransactionType.TRANSFER) "TRANSFER" else categoryKey,
                "accountId" to accountId,
                "toAccountId" to if (type == TransactionType.TRANSFER) toAccountId else null,
                "note" to safeNote,
                "dateMillis" to safeDate,
                "recurringId" to recurringId?.takeIf { it.isNotBlank() },
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            if (existing == null || existing.id.isBlank()) {
                val createPayload = payload.toMutableMap().apply {
                    put("createdAt", FieldValue.serverTimestamp())
                }
                batch.set(docRef, createPayload)
            } else {
                batch.update(docRef, payload)
            }

            deltas.forEach { (accId, delta) ->
                if (delta != 0L && accId.isNotBlank()) {
                    batch.update(
                        accountsCol(userId).document(accId),
                        mapOf(
                            "balanceCents" to FieldValue.increment(delta),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existing == null) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTransaction(userId: String, tx: TransactionRecord): Result<Unit> {
        val path = "users/$userId/transactions/${tx.id}"
        return try {
            requireUserId(userId)
            require(tx.id.isNotBlank())
            val batch = db.batch()
            batch.delete(transactionsCol(userId).document(tx.id))

            // Restore account balances if those accounts still exist
            val deltas = mutableMapOf<String, Long>()
            when (tx.transactionType) {
                TransactionType.EXPENSE -> {
                    if (tx.accountId.isNotBlank()) deltas[tx.accountId] = tx.amountCents
                }
                TransactionType.INCOME -> {
                    if (tx.accountId.isNotBlank()) deltas[tx.accountId] = -tx.amountCents
                }
                TransactionType.TRANSFER -> {
                    if (tx.accountId.isNotBlank()) deltas[tx.accountId] = tx.amountCents
                    tx.toAccountId?.takeIf { it.isNotBlank() }?.let { to ->
                        deltas[to] = (deltas[to] ?: 0L) - tx.amountCents
                    }
                }
            }
            deltas.forEach { (accId, delta) ->
                if (delta != 0L) {
                    val accRef = accountsCol(userId).document(accId)
                    if (accRef.get().await().exists()) {
                        batch.update(
                            accRef,
                            mapOf(
                                "balanceCents" to FieldValue.increment(delta),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Budgets ---

    suspend fun saveBudget(
        userId: String,
        budgetId: String?,
        categoryKey: String,
        monthlyLimitCents: Long,
        monthKey: String,
        alertThresholdPct: Long
    ): Result<Unit> {
        var path = "users/$userId/budgets"
        return try {
            requireUserId(userId)
            require(monthlyLimitCents > 0L) { "El límite debe ser mayor que cero." }
            val docRef = if (budgetId.isNullOrBlank()) {
                budgetsCol(userId).document()
            } else {
                budgetsCol(userId).document(budgetId)
            }
            path = docRef.path
            val payload = mapOf(
                "categoryKey" to categoryKey,
                "monthlyLimitCents" to monthlyLimitCents,
                "monthKey" to monthKey,
                "alertThresholdPct" to alertThresholdPct.coerceIn(50L, 100L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (budgetId.isNullOrBlank()) {
                docRef.set(payload + ("createdAt" to FieldValue.serverTimestamp())).await()
            } else {
                docRef.update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (budgetId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteBudget(userId: String, budgetId: String): Result<Unit> {
        val path = "users/$userId/budgets/$budgetId"
        return try {
            requireUserId(userId)
            budgetsCol(userId).document(budgetId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Savings Goals ---

    suspend fun saveGoal(
        userId: String,
        goalId: String?,
        name: String,
        targetAmountCents: Long,
        currentAmountCents: Long,
        targetDateMillis: Long?,
        colorHex: String,
        iconKey: String
    ): Result<Unit> {
        var path = "users/$userId/goals"
        return try {
            requireUserId(userId)
            val cleanName = name.trim().take(60)
            require(cleanName.isNotEmpty()) { "Ingresa un nombre para la meta." }
            require(targetAmountCents > 0L) { "La meta debe ser mayor que cero." }
            val docRef = if (goalId.isNullOrBlank()) goalsCol(userId).document() else goalsCol(userId).document(goalId)
            path = docRef.path
            val payload = mapOf<String, Any?>(
                "name" to cleanName,
                "targetAmountCents" to targetAmountCents,
                "currentAmountCents" to currentAmountCents.coerceAtLeast(0L),
                "targetDateMillis" to targetDateMillis,
                "colorHex" to colorHex,
                "iconKey" to iconKey,
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            if (goalId.isNullOrBlank()) {
                docRef.set(payload + ("createdAt" to FieldValue.serverTimestamp())).await()
            } else {
                docRef.update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (goalId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun contributeToGoal(
        userId: String,
        goal: SavingsGoal,
        amountCents: Long,
        sourceAccountId: String?
    ): Result<Unit> {
        val path = "users/$userId/goals/${goal.id}"
        return try {
            requireUserId(userId)
            require(amountCents > 0L) { "El aporte debe ser mayor que cero." }
            val batch = db.batch()
            batch.update(
                goalsCol(userId).document(goal.id),
                mapOf(
                    "currentAmountCents" to FieldValue.increment(amountCents),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (!sourceAccountId.isNullOrBlank()) {
                val txRef = transactionsCol(userId).document()
                batch.set(
                    txRef,
                    mapOf(
                        "type" to TransactionType.EXPENSE.name,
                        "amountCents" to amountCents,
                        "categoryKey" to "OTHER_EXPENSE",
                        "accountId" to sourceAccountId,
                        "note" to "Aporte: ${goal.name}".take(200),
                        "dateMillis" to System.currentTimeMillis(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    accountsCol(userId).document(sourceAccountId),
                    mapOf(
                        "balanceCents" to FieldValue.increment(-amountCents),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteGoal(userId: String, goalId: String): Result<Unit> {
        val path = "users/$userId/goals/$goalId"
        return try {
            requireUserId(userId)
            goalsCol(userId).document(goalId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Debts & Loans ---

    suspend fun saveDebt(
        userId: String,
        debtId: String?,
        name: String,
        direction: DebtDirection,
        totalAmountCents: Long,
        remainingAmountCents: Long,
        interestRatePct: Double,
        minimumPaymentCents: Long,
        dueDayOfMonth: Long,
        counterparty: String
    ): Result<Unit> {
        var path = "users/$userId/debts"
        return try {
            requireUserId(userId)
            val cleanName = name.trim().take(60)
            require(cleanName.isNotEmpty()) { "Ingresa un nombre." }
            require(totalAmountCents > 0L) { "El monto total debe ser mayor que cero." }
            val safeRemaining = remainingAmountCents.coerceIn(0L, totalAmountCents)
            val docRef = if (debtId.isNullOrBlank()) debtsCol(userId).document() else debtsCol(userId).document(debtId)
            path = docRef.path
            val payload = mapOf(
                "name" to cleanName,
                "direction" to direction.name,
                "totalAmountCents" to totalAmountCents,
                "remainingAmountCents" to safeRemaining,
                "interestRatePct" to interestRatePct.coerceIn(0.0, 200.0),
                "minimumPaymentCents" to minimumPaymentCents.coerceAtLeast(0L),
                "dueDayOfMonth" to dueDayOfMonth.coerceIn(1L, 31L),
                "counterparty" to counterparty.trim().take(80),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (debtId.isNullOrBlank()) {
                docRef.set(payload + ("createdAt" to FieldValue.serverTimestamp())).await()
            } else {
                docRef.update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (debtId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordDebtPayment(
        userId: String,
        debt: Debt,
        amountCents: Long,
        accountId: String?
    ): Result<Unit> {
        val path = "users/$userId/debts/${debt.id}"
        return try {
            requireUserId(userId)
            require(amountCents > 0L) { "El abono debe ser mayor que cero." }
            val applied = amountCents.coerceAtMost(debt.remainingAmountCents)
            val newRemaining = (debt.remainingAmountCents - applied).coerceAtLeast(0L)
            val batch = db.batch()
            batch.update(
                debtsCol(userId).document(debt.id),
                mapOf(
                    "remainingAmountCents" to newRemaining,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (!accountId.isNullOrBlank() && applied > 0L) {
                val txType = if (debt.debtDirection == DebtDirection.OWED_BY_ME) {
                    TransactionType.EXPENSE
                } else {
                    TransactionType.INCOME
                }
                val categoryKey = if (txType == TransactionType.EXPENSE) "DEBT" else "REFUND"
                val delta = if (txType == TransactionType.EXPENSE) -applied else applied
                batch.set(
                    transactionsCol(userId).document(),
                    mapOf(
                        "type" to txType.name,
                        "amountCents" to applied,
                        "categoryKey" to categoryKey,
                        "accountId" to accountId,
                        "note" to "Abono: ${debt.name}".take(200),
                        "dateMillis" to System.currentTimeMillis(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    accountsCol(userId).document(accountId),
                    mapOf(
                        "balanceCents" to FieldValue.increment(delta),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteDebt(userId: String, debtId: String): Result<Unit> {
        val path = "users/$userId/debts/$debtId"
        return try {
            requireUserId(userId)
            debtsCol(userId).document(debtId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Recurring Bills & Income ---

    suspend fun saveRecurring(
        userId: String,
        recurringId: String?,
        title: String,
        type: TransactionType,
        amountCents: Long,
        categoryKey: String,
        accountId: String,
        frequency: RecurrenceFrequency,
        nextDueMillis: Long,
        active: Boolean
    ): Result<Unit> {
        var path = "users/$userId/recurring"
        return try {
            requireUserId(userId)
            val cleanTitle = title.trim().take(60)
            require(cleanTitle.isNotEmpty()) { "Ingresa un nombre." }
            require(amountCents > 0L) { "El monto debe ser mayor que cero." }
            require(accountId.isNotBlank()) { "Selecciona una cuenta." }
            val safeType = if (type == TransactionType.INCOME) TransactionType.INCOME else TransactionType.EXPENSE
            val docRef = if (recurringId.isNullOrBlank()) recurringCol(userId).document() else recurringCol(userId).document(recurringId)
            path = docRef.path
            val payload = mapOf(
                "title" to cleanTitle,
                "type" to safeType.name,
                "amountCents" to amountCents,
                "categoryKey" to categoryKey,
                "accountId" to accountId,
                "frequency" to frequency.name,
                "nextDueMillis" to nextDueMillis.coerceIn(0L, 4_102_444_800_000L),
                "active" to active,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (recurringId.isNullOrBlank()) {
                docRef.set(payload + ("createdAt" to FieldValue.serverTimestamp())).await()
            } else {
                docRef.update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (recurringId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun payRecurring(userId: String, bill: RecurringBill): Result<Unit> {
        val path = "users/$userId/recurring/${bill.id}"
        return try {
            requireUserId(userId)
            val batch = db.batch()
            val txType = if (bill.transactionType == TransactionType.INCOME) {
                TransactionType.INCOME
            } else {
                TransactionType.EXPENSE
            }
            val delta = if (txType == TransactionType.INCOME) bill.amountCents else -bill.amountCents
            batch.set(
                transactionsCol(userId).document(),
                mapOf(
                    "type" to txType.name,
                    "amountCents" to bill.amountCents,
                    "categoryKey" to bill.categoryKey,
                    "accountId" to bill.accountId,
                    "note" to bill.title.take(200),
                    "dateMillis" to System.currentTimeMillis(),
                    "recurringId" to bill.id,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                accountsCol(userId).document(bill.accountId),
                mapOf(
                    "balanceCents" to FieldValue.increment(delta),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val nextDue = FormatUtils.nextRecurrenceMillis(bill.nextDueMillis, bill.recurrenceFrequency)
            batch.update(
                recurringCol(userId).document(bill.id),
                mapOf(
                    "nextDueMillis" to nextDue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteRecurring(userId: String, recurringId: String): Result<Unit> {
        val path = "users/$userId/recurring/$recurringId"
        return try {
            requireUserId(userId)
            recurringCol(userId).document(recurringId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
