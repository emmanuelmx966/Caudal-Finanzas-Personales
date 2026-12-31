package com.caudal.emmanuelmx.data

import android.content.Context
import com.caudal.emmanuelmx.R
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
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FinanceRepository @Inject constructor(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth
) : ProfileRepository, AccountRepository, TransactionRepository, BudgetRepository, PlanningRepository {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        auth = Firebase.auth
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
    private fun categoriesCol(uid: String) = userDoc(uid).collection("categories")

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

    override fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        requireUserId(userId)
        emitAll(
            userDoc(userId).snapshots()
                .map { snap ->
                    if (snap.exists()) snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    else null
                }
                .logFirestoreErrors(userId, OperationType.GET, "users/$userId")
        )
    }

    override fun observeAccounts(userId: String): Flow<List<Account>> = flow {
        requireUserId(userId)
        emitAll(
            accountsCol(userId).snapshots()
                .map { snap ->
                    snap.toObjects(Account::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { !it.deleted }
                        .sortedBy { it.name.lowercase() }
                }
                .logFirestoreErrors(userId, OperationType.LIST, "users/$userId/accounts")
        )
    }

    override fun observeTransactions(userId: String): Flow<List<TransactionRecord>> = flow {
        requireUserId(userId)
        emitAll(
            transactionsCol(userId)
                .orderBy("dateMillis", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(TransactionRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(userId, OperationType.LIST, "users/$userId/transactions")
        )
    }

    override fun observeBudgets(userId: String): Flow<List<Budget>> = flow {
        requireUserId(userId)
        emitAll(
            budgetsCol(userId).snapshots()
                .map { snap ->
                    snap.toObjects(Budget::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { !it.deleted }
                }
                .logFirestoreErrors(userId, OperationType.LIST, "users/$userId/budgets")
        )
    }

    override fun observeGoals(userId: String): Flow<List<SavingsGoal>> = flow {
        requireUserId(userId)
        emitAll(
            goalsCol(userId).snapshots()
                .map { snap ->
                    snap.toObjects(SavingsGoal::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { !it.deleted }
                        .sortedWith(compareBy<SavingsGoal> { it.priority }.thenBy { it.name.lowercase() })
                }
                .logFirestoreErrors(userId, OperationType.LIST, "users/$userId/goals")
        )
    }

    override fun observeDebts(userId: String): Flow<List<Debt>> = flow {
        requireUserId(userId)
        emitAll(
            debtsCol(userId).snapshots()
                .map { snap ->
                    snap.toObjects(Debt::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { !it.deleted }
                        .sortedByDescending { it.remainingAmountCents }
                }
                .logFirestoreErrors(userId, OperationType.LIST, "users/$userId/debts")
        )
    }

    override fun observeRecurring(userId: String): Flow<List<RecurringBill>> = flow {
        requireUserId(userId)
        emitAll(
            recurringCol(userId).snapshots()
                .map { snap ->
                    snap.toObjects(RecurringBill::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { !it.deleted }
                        .sortedBy { it.nextDueMillis }
                }
                .logFirestoreErrors(userId, OperationType.LIST, "users/$userId/recurring")
        )
    }

    override fun observeCustomCategories(userId: String): Flow<List<CustomCategory>> = flow {
        requireUserId(userId)
        emitAll(
            categoriesCol(userId).snapshots()
                .map { snap ->
                    snap.toObjects(CustomCategory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { !it.deleted }
                        .sortedBy { it.name.lowercase() }
                }
                .logFirestoreErrors(userId, OperationType.LIST, "users/$userId/categories")
        )
    }

    // --- Profile ---

    override suspend fun ensureUserProfile(userId: String, displayName: String, email: String?): Result<Unit> {
        val path = "users/$userId"
        return try {
            requireUserId(userId)
            val docRef = userDoc(userId)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mapOf<String, Any?>(
                    "displayName" to displayName.trim().ifBlank { "Usuario" }.take(80),
                    "email" to email?.take(120)?.takeIf { it.isNotBlank() },
                    "currencyCode" to "USD",
                    "currencySymbol" to "$",
                    "monthlyBudgetGoalCents" to 0L,
                    "themeMode" to ThemeMode.SYSTEM.name,
                    "hideBalances" to false,
                    "dateFormat" to DateFormatPref.DMY.name,
                    "firstDayOfWeek" to FirstDayPref.MONDAY.name,
                    "savingsGoalPct" to 20L,
                    "onboardingDone" to false,
                    "secureScreenEnabled" to false,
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
            dateFormat?.let { updates["dateFormat"] = it.name }
            firstDayOfWeek?.let { updates["firstDayOfWeek"] = it.name }
            savingsGoalPct?.let { updates["savingsGoalPct"] = it.coerceIn(0L, 100L) }
            onboardingDone?.let { updates["onboardingDone"] = it }
            secureScreenEnabled?.let { updates["secureScreenEnabled"] = it }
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

    override suspend fun createBasicAccounts(userId: String): Result<Unit> {
        val path = "users/$userId/accounts"
        return try {
            requireUserId(userId)
            val batch = db.batch()
            val defaults = listOf(
                Triple("Efectivo", AccountType.CASH, "#10B981"),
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
                        "archived" to false,
                        "deleted" to false,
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
    ): Result<Unit> {
        var path = "users/$userId/accounts"
        return try {
            requireUserId(userId)
            val cleanName = name.trim().take(60)
            require(cleanName.isNotEmpty()) { "Ingresa un nombre para la cuenta." }
            val safeBalance = balanceCents.coerceIn(-1_000_000_000_000L, 1_000_000_000_000L)
            val docRef = if (accountId.isNullOrBlank()) accountsCol(userId).document() else accountsCol(userId).document(accountId)
            path = docRef.path
            val safeCurrency = currencyCode?.trim()?.uppercase()?.takeIf { it.length == 3 && it.all(Char::isLetter) }

            val payload = mapOf<String, Any?>(
                "name" to cleanName,
                "type" to type.name,
                "balanceCents" to safeBalance,
                "creditLimitCents" to if (type == AccountType.CREDIT_CARD) creditLimitCents?.coerceIn(0L, 1_000_000_000_000L) else null,
                "colorHex" to colorHex,
                "iconKey" to iconKey,
                "includedInNetWorth" to includedInNetWorth,
                "referenceNumber" to referenceNumber?.trim()?.take(40)?.takeIf { it.isNotEmpty() },
                "statementDay" to if (type == AccountType.CREDIT_CARD) statementDay?.coerceIn(1L, 31L) else null,
                "paymentDueDay" to if (type == AccountType.CREDIT_CARD) paymentDueDay?.coerceIn(1L, 31L) else null,
                "investmentKind" to if (type == AccountType.INVESTMENT) investmentKind?.trim()?.take(40)?.takeIf { it.isNotEmpty() } else null,
                "linkedGoalId" to if (type == AccountType.SAVINGS) linkedGoalId?.takeIf { it.isNotBlank() } else null,
                "currencyCode" to safeCurrency,
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            if (accountId.isNullOrBlank()) {
                val createPayload = payload.toMutableMap().apply {
                    put("archived", false)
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

    override suspend fun setAccountArchived(userId: String, accountId: String, archived: Boolean): Result<Unit> {
        val path = "users/$userId/accounts/$accountId"
        return try {
            requireUserId(userId)
            accountsCol(userId).document(accountId).update(
                mapOf("archived" to archived, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteAccount(userId: String, accountId: String): Result<Unit> {
        val path = "users/$userId/accounts/$accountId"
        return try {
            requireUserId(userId)
            require(accountId.isNotBlank())
            // Soft delete strictly enforced by Firestore rules (allow delete: if false)
            val batch = db.batch()
            batch.update(
                accountsCol(userId).document(accountId),
                mapOf(
                    "archived" to true,
                    "deleted" to true,
                    "deletedAtMillis" to System.currentTimeMillis(),
                    "deletedAt" to FieldValue.serverTimestamp(),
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

    // --- Transactions (atomic balance updates, idempotency, fees, tags, soft delete) ---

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
    ): Result<Unit> {
        var path = "users/$userId/transactions"
        return try {
            requireUserId(userId)
            require(amountCents > 0L) { "El monto debe ser mayor que cero." }
            require(accountId.isNotBlank()) { "Selecciona una cuenta." }
            val safeFee = feeCents?.coerceAtLeast(0L) ?: 0L
            if (type == TransactionType.TRANSFER) {
                require(!toAccountId.isNullOrBlank() && toAccountId != accountId) {
                    "Selecciona una cuenta de destino distinta."
                }
            }

            // Use clientRequestId as deterministic document ID for idempotency on create!
            val safeReqId = sanitizeRequestId(clientRequestId)
            val docRef = when {
                existing != null && existing.id.isNotBlank() -> transactionsCol(userId).document(existing.id)
                safeReqId.isNotBlank() -> transactionsCol(userId).document(safeReqId)
                else -> transactionsCol(userId).document()
            }
            path = docRef.path

            // Idempotency guard: if creating with clientRequestId and it already exists, skip duplicate write
            if (existing == null && safeReqId.isNotBlank()) {
                if (docRef.get().await().exists()) {
                    return Result.success(Unit)
                }
            }

            val batch = db.batch()
            val deltas = mutableMapOf<String, Long>()

            // Revert old balance effect if editing an active (non-deleted) transaction
            if (existing != null && existing.id.isNotBlank() && !existing.deleted) {
                val oldFee = existing.feeCents ?: 0L
                when (existing.transactionType) {
                    TransactionType.EXPENSE -> deltas[existing.accountId] = (deltas[existing.accountId] ?: 0L) + existing.amountCents
                    TransactionType.INCOME -> deltas[existing.accountId] = (deltas[existing.accountId] ?: 0L) - existing.amountCents
                    TransactionType.TRANSFER -> {
                        deltas[existing.accountId] = (deltas[existing.accountId] ?: 0L) + existing.amountCents + oldFee
                        existing.toAccountId?.let { to ->
                            deltas[to] = (deltas[to] ?: 0L) - existing.amountCents
                        }
                    }
                }
            }

            // Apply new balance effect
            when (type) {
                TransactionType.EXPENSE -> deltas[accountId] = (deltas[accountId] ?: 0L) - amountCents
                TransactionType.INCOME -> deltas[accountId] = (deltas[accountId] ?: 0L) + amountCents
                TransactionType.TRANSFER -> {
                    deltas[accountId] = (deltas[accountId] ?: 0L) - (amountCents + safeFee)
                    toAccountId?.let { to ->
                        deltas[to] = (deltas[to] ?: 0L) + amountCents
                    }
                }
            }

            val cleanTags = tags.map { it.trim().take(24) }.filter { it.isNotEmpty() }.distinct().take(10)
            val safeOrigCurrency = originalCurrencyCode?.trim()?.uppercase()?.takeIf { it.length == 3 && it.all(Char::isLetter) }
            val safeOrigAmount = originalAmountCents?.takeIf { it > 0L && safeOrigCurrency != null }
            val safeFxRate = exchangeRate?.takeIf { it.isFinite() && it > 0.0 && it <= 1_000_000.0 && safeOrigCurrency != null }

            val payload = mapOf<String, Any?>(
                "type" to type.name,
                "amountCents" to amountCents,
                "categoryKey" to if (type == TransactionType.TRANSFER) "TRANSFER" else categoryKey,
                "accountId" to accountId,
                "toAccountId" to if (type == TransactionType.TRANSFER) toAccountId else null,
                "note" to note.trim().take(200),
                "dateMillis" to dateMillis.coerceIn(0L, 4_102_444_800_000L),
                "recurringId" to recurringId?.takeIf { it.isNotBlank() },
                "feeCents" to if (type == TransactionType.TRANSFER && safeFee > 0L) safeFee else null,
                "subcategory" to subcategory?.trim()?.take(40)?.takeIf { it.isNotEmpty() },
                "tags" to cleanTags,
                "originalCurrencyCode" to safeOrigCurrency,
                "originalAmountCents" to safeOrigAmount,
                "exchangeRate" to safeFxRate,
                "deleted" to false,
                "clientRequestId" to safeReqId?.takeIf { it.isNotBlank() },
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
                    val accRef = accountsCol(userId).document(accId)
                    if (accRef.get().await().exists()) {
                        batch.update(
                            accRef,
                            mapOf("balanceCents" to FieldValue.increment(delta), "updatedAt" to FieldValue.serverTimestamp())
                        )
                    }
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

    override suspend fun softDeleteTransaction(userId: String, tx: TransactionRecord): Result<Unit> {
        val path = "users/$userId/transactions/${tx.id}"
        return try {
            requireUserId(userId)
            require(tx.id.isNotBlank())
            if (tx.deleted) return Result.success(Unit)
            val batch = db.batch()
            batch.update(
                transactionsCol(userId).document(tx.id),
                mapOf(
                    "deleted" to true,
                    "deletedAtMillis" to System.currentTimeMillis(),
                    "deletedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            applyRevertBalanceDeltas(userId, tx, revert = true, batch = batch)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun restoreTransaction(userId: String, tx: TransactionRecord): Result<Unit> {
        val path = "users/$userId/transactions/${tx.id}"
        return try {
            requireUserId(userId)
            require(tx.id.isNotBlank())
            if (!tx.deleted) return Result.success(Unit)
            val batch = db.batch()
            batch.update(
                transactionsCol(userId).document(tx.id),
                mapOf(
                    "deleted" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            applyRevertBalanceDeltas(userId, tx, revert = false, batch = batch)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun permanentlyDeleteTransaction(userId: String, tx: TransactionRecord): Result<Unit> {
        // Physical delete is forbidden by Firestore rules (allow delete: if false).
        // Mark permanently archived via soft delete and atomically revert balance if not yet reverted.
        val path = "users/$userId/transactions/${tx.id}"
        return try {
            requireUserId(userId)
            require(tx.id.isNotBlank())
            val batch = db.batch()
            batch.update(
                transactionsCol(userId).document(tx.id),
                mapOf(
                    "deleted" to true,
                    "deletedAtMillis" to 1L,
                    "deletedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (!tx.deleted) {
                applyRevertBalanceDeltas(userId, tx, revert = true, batch = batch)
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

    private suspend fun applyRevertBalanceDeltas(
        userId: String,
        tx: TransactionRecord,
        revert: Boolean,
        batch: com.google.firebase.firestore.WriteBatch
    ) {
        val sign = if (revert) 1L else -1L
        val fee = tx.feeCents ?: 0L
        val deltas = mutableMapOf<String, Long>()
        when (tx.transactionType) {
            TransactionType.EXPENSE -> if (tx.accountId.isNotBlank()) deltas[tx.accountId] = sign * tx.amountCents
            TransactionType.INCOME -> if (tx.accountId.isNotBlank()) deltas[tx.accountId] = -sign * tx.amountCents
            TransactionType.TRANSFER -> {
                if (tx.accountId.isNotBlank()) deltas[tx.accountId] = sign * (tx.amountCents + fee)
                tx.toAccountId?.takeIf { it.isNotBlank() }?.let { to ->
                    deltas[to] = (deltas[to] ?: 0L) - sign * tx.amountCents
                }
            }
        }
        deltas.forEach { (accId, delta) ->
            if (delta != 0L) {
                val accRef = accountsCol(userId).document(accId)
                if (accRef.get().await().exists()) {
                    batch.update(
                        accRef,
                        mapOf("balanceCents" to FieldValue.increment(delta), "updatedAt" to FieldValue.serverTimestamp())
                    )
                }
            }
        }
    }

    override suspend fun importTransactionsBatch(
        userId: String,
        accountId: String,
        rows: List<ParsedCsvRow>
    ): Result<Unit> {
        val path = "users/$userId/transactions"
        return try {
            requireUserId(userId)
            require(accountId.isNotBlank())
            if (rows.isEmpty()) return Result.success(Unit)
            var netDelta = 0L
            // Process in Firestore-safe chunks (max 150 writes per batch) instead of
            // silently truncating larger imports; cross-chunk duplicate keys are
            // also guarded since the per-batch get() check cannot see uncommitted
            // writes from the same run.
            val seenReqIds = mutableSetOf<String>()
            val chunks = rows.chunked(150)
            chunks.forEachIndexed { chunkIdx, chunk ->
                val batch = db.batch()
                chunk.forEach { row ->
                    val reqId = sanitizeRequestId(
                        row.idempotencyKey.takeIf { it.isNotBlank() }
                            ?: "imp_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                    )
                    if (seenReqIds.add(reqId)) {
                        val ref = transactionsCol(userId).document(reqId)
                        if (!ref.get().await().exists()) {
                            batch.set(
                                ref,
                                mapOf(
                                    "type" to row.type.name,
                                    "amountCents" to row.amountCents,
                                    "categoryKey" to row.categoryKey,
                                    "accountId" to accountId,
                                    "note" to row.note,
                                    "dateMillis" to row.dateMillis,
                                    "tags" to row.tags,
                                    "deleted" to false,
                                    "clientRequestId" to reqId,
                                    "createdAt" to FieldValue.serverTimestamp(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                            netDelta += if (row.type == TransactionType.INCOME) row.amountCents else -row.amountCents
                        }
                    }
                }
                // Apply the accumulated balance delta atomically with the final chunk.
                if (chunkIdx == chunks.lastIndex && netDelta != 0L) {
                    val accRef = accountsCol(userId).document(accountId)
                    if (accRef.get().await().exists()) {
                        batch.update(
                            accRef,
                            mapOf("balanceCents" to FieldValue.increment(netDelta), "updatedAt" to FieldValue.serverTimestamp())
                        )
                    }
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Budgets (with YNAB envelope transfers & rollover) ---

    override suspend fun saveBudget(
        userId: String,
        budgetId: String?,
        categoryKey: String,
        monthlyLimitCents: Long,
        monthKey: String,
        alertThresholdPct: Long,
        rollover: Boolean
    ): Result<Unit> {
        var path = "users/$userId/budgets"
        return try {
            requireUserId(userId)
            require(monthlyLimitCents > 0L) { "El límite debe ser mayor que cero." }
            val docRef = if (budgetId.isNullOrBlank()) budgetsCol(userId).document() else budgetsCol(userId).document(budgetId)
            path = docRef.path
            val payload = mapOf(
                "categoryKey" to categoryKey,
                "monthlyLimitCents" to monthlyLimitCents,
                "monthKey" to monthKey,
                "alertThresholdPct" to alertThresholdPct.coerceIn(50L, 100L),
                "rollover" to rollover,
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

    override suspend fun transferBetweenBudgets(
        userId: String,
        fromBudget: Budget,
        toBudget: Budget,
        amountCents: Long
    ): Result<Unit> {
        val path = "users/$userId/budgets"
        return try {
            requireUserId(userId)
            require(amountCents > 0L) { "El monto debe ser mayor que cero." }
            require(fromBudget.id != toBudget.id) { "Elige sobres diferentes." }
            require(fromBudget.monthlyLimitCents > amountCents) { "El sobre origen no tiene suficiente margen." }
            val batch = db.batch()
            batch.update(
                budgetsCol(userId).document(fromBudget.id),
                mapOf(
                    "monthlyLimitCents" to fromBudget.monthlyLimitCents - amountCents,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                budgetsCol(userId).document(toBudget.id),
                mapOf(
                    "monthlyLimitCents" to toBudget.monthlyLimitCents + amountCents,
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

    override suspend fun deleteBudget(userId: String, budgetId: String): Result<Unit> {
        return softDeleteDoc(userId, budgetsCol(userId).document(budgetId))
    }

    // --- Savings Goals ---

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
                "accountId" to accountId?.takeIf { it.isNotBlank() },
                "priority" to priority.coerceIn(1L, 10L),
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

    override suspend fun contributeToGoal(
        userId: String,
        goal: SavingsGoal,
        amountCents: Long,
        sourceAccountId: String?,
        clientRequestId: String
    ): Result<Unit> {
        val path = "users/$userId/goals/${goal.id}"
        return try {
            requireUserId(userId)
            require(amountCents > 0L) { "El aporte debe ser mayor que cero." }
            val safeReqId = sanitizeRequestId(clientRequestId).ifBlank { "goal_${UUID.randomUUID().toString().replace("-", "").take(20)}" }
            val txRef = transactionsCol(userId).document(safeReqId)
            // Idempotency guard: silently ignore duplicate requests
            if (txRef.get().await().exists()) {
                return Result.success(Unit)
            }
            val batch = db.batch()
            batch.update(
                goalsCol(userId).document(goal.id),
                mapOf(
                    "currentAmountCents" to FieldValue.increment(amountCents),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (!sourceAccountId.isNullOrBlank()) {
                val accRef = accountsCol(userId).document(sourceAccountId)
                if (accRef.get().await().exists()) {
                    batch.set(
                        txRef,
                        mapOf(
                            "type" to TransactionType.EXPENSE.name,
                            "amountCents" to amountCents,
                            "categoryKey" to "OTHER_EXPENSE",
                            "accountId" to sourceAccountId,
                            "note" to "Aporte: ${goal.name}".take(200),
                            "dateMillis" to System.currentTimeMillis(),
                            "tags" to listOf("meta"),
                            "deleted" to false,
                            "clientRequestId" to safeReqId,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    batch.update(
                        accRef,
                        mapOf("balanceCents" to FieldValue.increment(-amountCents), "updatedAt" to FieldValue.serverTimestamp())
                    )
                }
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

    override suspend fun deleteGoal(userId: String, goalId: String): Result<Unit> {
        return softDeleteDoc(userId, goalsCol(userId).document(goalId))
    }

    // --- Debts & Loans ---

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
                "interestType" to interestType.name,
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

    override suspend fun recordDebtPayment(
        userId: String,
        debt: Debt,
        amountCents: Long,
        accountId: String?,
        clientRequestId: String
    ): Result<Unit> {
        val path = "users/$userId/debts/${debt.id}"
        return try {
            requireUserId(userId)
            require(amountCents > 0L) { "El abono debe ser mayor que cero." }
            val safeReqId = sanitizeRequestId(clientRequestId).ifBlank { "debt_${UUID.randomUUID().toString().replace("-", "").take(20)}" }
            val txRef = transactionsCol(userId).document(safeReqId)
            // Idempotency guard: silently ignore duplicate requests
            if (txRef.get().await().exists()) {
                return Result.success(Unit)
            }
            val applied = amountCents.coerceAtMost(debt.remainingAmountCents)
            val newRemaining = (debt.remainingAmountCents - applied).coerceAtLeast(0L)
            val batch = db.batch()
            batch.update(
                debtsCol(userId).document(debt.id),
                mapOf("remainingAmountCents" to newRemaining, "updatedAt" to FieldValue.serverTimestamp())
            )
            if (!accountId.isNullOrBlank() && applied > 0L) {
                val accRef = accountsCol(userId).document(accountId)
                if (accRef.get().await().exists()) {
                    val txType = if (debt.debtDirection == DebtDirection.OWED_BY_ME) TransactionType.EXPENSE else TransactionType.INCOME
                    val delta = if (txType == TransactionType.EXPENSE) -applied else applied
                    batch.set(
                        txRef,
                        mapOf(
                            "type" to txType.name,
                            "amountCents" to applied,
                            "categoryKey" to if (txType == TransactionType.EXPENSE) "DEBT" else "REFUND",
                            "accountId" to accountId,
                            "note" to "Abono: ${debt.name}".take(200),
                            "dateMillis" to System.currentTimeMillis(),
                            "tags" to listOf("deuda"),
                            "deleted" to false,
                            "clientRequestId" to safeReqId,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    batch.update(
                        accRef,
                        mapOf("balanceCents" to FieldValue.increment(delta), "updatedAt" to FieldValue.serverTimestamp())
                    )
                }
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

    override suspend fun deleteDebt(userId: String, debtId: String): Result<Unit> {
        return softDeleteDoc(userId, debtsCol(userId).document(debtId))
    }

    // --- Recurring Bills & Income ---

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
                "unused" to unused,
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

    override suspend fun toggleRecurringUnused(userId: String, bill: RecurringBill): Result<Unit> {
        return try {
            requireUserId(userId)
            recurringCol(userId).document(bill.id).update(
                mapOf("unused" to !bill.unused, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$userId/recurring/${bill.id}")
            Result.failure(e)
        }
    }

    override suspend fun payRecurring(
        userId: String,
        bill: RecurringBill,
        clientRequestId: String
    ): Result<Unit> {
        val path = "users/$userId/recurring/${bill.id}"
        return try {
            requireUserId(userId)
            val safeReqId = sanitizeRequestId(clientRequestId).ifBlank { "rec_${UUID.randomUUID().toString().replace("-", "").take(20)}" }
            val txRef = transactionsCol(userId).document(safeReqId)
            if (txRef.get().await().exists()) {
                return Result.success(Unit)
            }
            val batch = db.batch()
            val txType = if (bill.transactionType == TransactionType.INCOME) TransactionType.INCOME else TransactionType.EXPENSE
            val delta = if (txType == TransactionType.INCOME) bill.amountCents else -bill.amountCents
            batch.set(
                txRef,
                mapOf(
                    "type" to txType.name,
                    "amountCents" to bill.amountCents,
                    "categoryKey" to bill.categoryKey,
                    "accountId" to bill.accountId,
                    "note" to bill.title.take(200),
                    "dateMillis" to System.currentTimeMillis(),
                    "recurringId" to bill.id,
                    "tags" to listOf("recurrente"),
                    "deleted" to false,
                    "clientRequestId" to safeReqId,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val accRef = accountsCol(userId).document(bill.accountId)
            if (accRef.get().await().exists()) {
                batch.update(
                    accRef,
                    mapOf("balanceCents" to FieldValue.increment(delta), "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            // Catch-up: after paying, jump to the first due date strictly in the
            // future. Without this, a bill left unpaid for N periods would require
            // N manual payments to become current again.
            var nextDue = FormatUtils.nextRecurrenceMillis(bill.nextDueMillis, bill.recurrenceFrequency)
            var catchUpGuard = 0
            while (nextDue <= System.currentTimeMillis() && catchUpGuard < 480) {
                nextDue = FormatUtils.nextRecurrenceMillis(nextDue, bill.recurrenceFrequency)
                catchUpGuard++
            }
            batch.update(
                recurringCol(userId).document(bill.id),
                mapOf("nextDueMillis" to nextDue, "updatedAt" to FieldValue.serverTimestamp())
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

    override suspend fun deleteRecurring(userId: String, recurringId: String): Result<Unit> {
        return softDeleteDoc(userId, recurringCol(userId).document(recurringId))
    }

    // --- Custom Categories ---

    override suspend fun saveCustomCategory(
        userId: String,
        categoryId: String?,
        name: String,
        type: TransactionType,
        colorHex: String,
        iconKey: String,
        subcategories: List<String>
    ): Result<Unit> {
        var path = "users/$userId/categories"
        return try {
            requireUserId(userId)
            val cleanName = name.trim().take(40)
            require(cleanName.isNotEmpty()) { "Ingresa un nombre para la categoría." }
            val safeType = if (type == TransactionType.INCOME) TransactionType.INCOME else TransactionType.EXPENSE
            val cleanSubs = subcategories.map { it.trim().take(24) }.filter { it.isNotEmpty() }.distinct().take(10)
            val docRef = if (categoryId.isNullOrBlank()) categoriesCol(userId).document() else categoriesCol(userId).document(categoryId)
            path = docRef.path
            val payload = mapOf(
                "name" to cleanName,
                "type" to safeType.name,
                "colorHex" to colorHex,
                "iconKey" to iconKey,
                "subcategories" to cleanSubs,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (categoryId.isNullOrBlank()) {
                docRef.set(payload + ("createdAt" to FieldValue.serverTimestamp())).await()
            } else {
                docRef.update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (categoryId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteCustomCategory(userId: String, categoryId: String): Result<Unit> {
        return softDeleteDoc(userId, categoriesCol(userId).document(categoryId))
    }

    // --- Privacy: GDPR/CCPA Nuclear Option (soft-deletes immutable subcollections + deletes user profile) ---

    override suspend fun deleteAllUserData(userId: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            requireUserId(userId)
            val nowMillis = System.currentTimeMillis()
            val cols = listOf(
                accountsCol(userId),
                transactionsCol(userId),
                budgetsCol(userId),
                goalsCol(userId),
                debtsCol(userId),
                recurringCol(userId),
                categoriesCol(userId)
            )
            cols.forEach { col ->
                val docs = col.get().await().documents
                docs.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { doc ->
                        val softUpdate = mutableMapOf<String, Any>(
                            "deleted" to true,
                            "deletedAtMillis" to nowMillis,
                            "deletedAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (col.id == "accounts") softUpdate["archived"] = true
                        if (col.id == "recurring") softUpdate["active"] = false
                        batch.update(doc.reference, softUpdate)
                    }
                    batch.commit().await()
                }
            }
            // User profile doc allows owner delete in firestore.rules
            userDoc(userId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private suspend fun softDeleteDoc(
        userId: String,
        docRef: com.google.firebase.firestore.DocumentReference
    ): Result<Unit> {
        return try {
            requireUserId(userId)
            val batch = db.batch()
            batch.update(
                docRef,
                mapOf(
                    "deleted" to true,
                    "deletedAtMillis" to System.currentTimeMillis(),
                    "deletedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    override suspend fun restoreBackupJson(userId: String, plainJson: String): Result<Int> {
        val path = "users/$userId"
        return try {
            requireUserId(userId)
            val root = org.json.JSONObject(plainJson)
            require(root.optString("app") == "Caudal") { "El archivo no pertenece a un respaldo de Caudal." }
            var restoredCount = 0

            val existingAccounts = accountsCol(userId).get().await().documents.mapNotNull {
                it.toObject(Account::class.java)
            }.filter { !it.deleted }
            val accountNameToId = existingAccounts.associate { it.name.lowercase() to it.id }.toMutableMap()
            val backupAccountIdToTargetId = mutableMapOf<String, String>()

            val accArr = root.optJSONArray("accounts")
            if (accArr != null) {
                for (i in 0 until accArr.length()) {
                    val obj = accArr.getJSONObject(i)
                    val oldId = obj.optString("id")
                    val name = obj.optString("name").trim().take(60)
                    if (name.isEmpty()) continue
                    val existingId = accountNameToId[name.lowercase()]
                    if (existingId != null) {
                        if (oldId.isNotBlank()) backupAccountIdToTargetId[oldId] = existingId
                    } else {
                        val ref = accountsCol(userId).document()
                        val accType = AccountType.fromRaw(obj.optString("type"))
                        val curCode = obj.optString("currencyCode").takeIf { it.length == 3 }
                        val payload = mapOf<String, Any?>(
                            "name" to name,
                            "type" to accType.name,
                            "balanceCents" to obj.optLong("balanceCents", 0L).coerceIn(-1_000_000_000_000L, 1_000_000_000_000L),
                            "colorHex" to obj.optString("colorHex", accType.defaultColorHex).ifBlank { accType.defaultColorHex },
                            "iconKey" to accType.defaultIconKey,
                            "includedInNetWorth" to true,
                            "archived" to obj.optBoolean("archived", false),
                            "currencyCode" to curCode,
                            "deleted" to false,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        ).filterValues { it != null } as Map<String, Any>
                        ref.set(payload).await()
                        accountNameToId[name.lowercase()] = ref.id
                        if (oldId.isNotBlank()) backupAccountIdToTargetId[oldId] = ref.id
                        restoredCount++
                    }
                }
            }

            val fallbackAccountId = accountNameToId.values.firstOrNull().orEmpty()
            val txArr = root.optJSONArray("transactions")
            if (txArr != null && fallbackAccountId.isNotBlank()) {
                val existingTxDocs = transactionsCol(userId).get().await().documents
                val existingIds = existingTxDocs.flatMap { doc ->
                    listOfNotNull(doc.id, doc.getString("clientRequestId"))
                }.toSet()

                for (i in 0 until txArr.length()) {
                    val obj = txArr.getJSONObject(i)
                    if (obj.optBoolean("deleted", false)) continue
                    val rawKey = obj.optString("idempotency_key")
                    val safeReqId = sanitizeRequestId(rawKey.ifBlank { "rst_${UUID.randomUUID().toString().replace("-", "").take(16)}" })
                    if (safeReqId in existingIds) continue
                    val amount = obj.optLong("amountCents", 0L)
                    if (amount <= 0L) continue
                    val origAccId = obj.optString("accountId")
                    val targetAccId = backupAccountIdToTargetId[origAccId] ?: fallbackAccountId
                    val txType = TransactionType.fromRaw(obj.optString("type"))
                    if (txType == TransactionType.TRANSFER) continue
                    val tagsJson = obj.optJSONArray("tags")
                    val tags = buildList {
                        if (tagsJson != null) {
                            for (t in 0 until tagsJson.length()) {
                                val tag = tagsJson.optString(t).trim().take(24)
                                if (tag.isNotEmpty()) add(tag)
                            }
                        }
                    }.distinct().take(10)
                    val origCur = obj.optString("originalCurrencyCode").takeIf { it.length == 3 && it != "null" }
                    val origAmt = obj.optLong("originalAmountCents", -1L).takeIf { it > 0L && origCur != null }
                    val fxRate = obj.optDouble("exchangeRate", -1.0).takeIf { it.isFinite() && it > 0.0 && origCur != null }

                    val payload = mapOf<String, Any?>(
                        "type" to txType.name,
                        "amountCents" to amount,
                        "categoryKey" to obj.optString("categoryKey", "OTHER_EXPENSE").ifBlank { "OTHER_EXPENSE" },
                        "accountId" to targetAccId,
                        "note" to obj.optString("note").take(200),
                        "dateMillis" to obj.optLong("dateMillis", System.currentTimeMillis()).coerceIn(0L, 4_102_444_800_000L),
                        "tags" to tags,
                        "originalCurrencyCode" to origCur,
                        "originalAmountCents" to origAmt,
                        "exchangeRate" to fxRate,
                        "deleted" to false,
                        "clientRequestId" to safeReqId,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null } as Map<String, Any>
                    transactionsCol(userId).document(safeReqId).set(payload).await()
                    restoredCount++
                }
            }

            Result.success(restoredCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private fun sanitizeRequestId(raw: String): String =
        raw.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(64)
}
