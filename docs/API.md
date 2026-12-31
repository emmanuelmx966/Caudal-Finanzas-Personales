# Documentación de API interna — Caudal

> Plan v0.0.1 / Fase 5 / Tarea 5.5. Contratos públicos de la capa de datos y
> dominio, con ejemplos de uso y diagramas de secuencia de los flujos críticos.

## Índice

1. [Contratos de repositorio](#1-contratos-de-repositorio)
2. [Casos de uso](#2-casos-de-uso)
3. [Caché local y cola offline](#3-caché-local-y-cola-offline)
4. [Seguridad local](#4-seguridad-local)
5. [Diagramas de secuencia](#5-diagramas-de-secuencia)

---

## 1. Contratos de repositorio

Interfaz segregada por dominio (`data/RepositoryInterfaces.kt`). `CachedFinanceRepository`
las implementa todas: **lecturas desde Room, escrituras delegadas** (y bloqueables por
solo-lectura F3.5).

### ProfileRepository

```kotlin
fun observeProfile(userId: String): Flow<UserProfile?>
suspend fun ensureUserProfile(userId: String, displayName: String, email: String?): Result<Unit>
suspend fun updateProfile(userId: String, /* nullable opt-ins */ displayName: String? = null,
    currency: CurrencyOption? = null, themeMode: ThemeMode? = null, hideBalances: Boolean? = null,
    monthlyBudgetGoalCents: Long? = null, dateFormat: DateFormatPref? = null,
    firstDayOfWeek: FirstDayPref? = null, savingsGoalPct: Long? = null,
    onboardingDone: Boolean? = null, secureScreenEnabled: Boolean? = null): Result<Unit>
suspend fun deleteAllUserData(userId: String): Result<Unit>
suspend fun restoreBackupJson(userId: String, plainJson: String): Result<Int>  // nº de documentos
```

### TransactionRepository

```kotlin
fun observeTransactions(userId: String): Flow<List<TransactionRecord>>
suspend fun saveTransaction(userId: String, existing: TransactionRecord?, type: TransactionType,
    amountCents: Long, categoryKey: String, accountId: String, toAccountId: String?, note: String,
    dateMillis: Long, feeCents: Long? = null, subcategory: String? = null, tags: List<String> = emptyList(),
    recurringId: String? = null, clientRequestId: String = UUID,   // ← idempotencia
    originalCurrencyCode: String? = null, originalAmountCents: Long? = null, exchangeRate: Double? = null
): Result<Unit>
suspend fun softDeleteTransaction(userId: String, tx: TransactionRecord): Result<Unit>   // papelera + revert de saldo
suspend fun restoreTransaction(userId: String, tx: TransactionRecord): Result<Unit>
suspend fun permanentlyDeleteTransaction(userId: String, tx: TransactionRecord): Result<Unit> // archivo irreversible
suspend fun importTransactionsBatch(userId: String, accountId: String, rows: List<ParsedCsvRow>): Result<Unit>
```

> **Idempotencia determinista**: al crear, el `clientRequestId` ES el id del
> documento Firestore — reintentos y doble toques convergen sin duplicados.
> Nunca generes uno nuevo en un reintento.

### AccountRepository / BudgetRepository / PlanningRepository

CRUD completo de cuentas (con archivado y borrado con dependencias),
presupuestos (por categoría/mes con transferencia entre sobres), metas
(aportes con idempotencia), deudas (abonos), recurrentes (pago con dedup por
período `rec_<billId>_<dueMillis>`), categorías personalizadas. Ver el código
fuente para firmas exactas.

## 2. Casos de uso

| Caso de uso | Entradas | Efecto | Notas |
|---|---|---|---|
| `GetDashboardDataUseCase` | `userId`, datos iniciales, `Flow<monthKey>` | `Flow<DashboardSnapshot>` combinando las 8 fuentes | Léelo desde Room vía los repos |
| `ExecuteTransactionUseCase.save` | igual que `saveTransaction` | validación + delegación | valida monto>0, cuenta, transferencia≠misma cuenta |
| `ExecuteTransactionUseCase.importBatch` | filas CSV/OFX | dedup por `idempotencyKey` ANTES de delegar | evita doble delta por FITI repetido |
| `CalculateSafeToSpendUseCase` | cuentas, recurrentes, presupuestos, txs, mes | céntimos disponibles a fin de día (cuenta individual o liquidez total) | puro, sin I/O |
| `SyncRecurringBillsUseCase.payBill` | usuario, bill | tx `rec_<id>_<due>` + adelanto de `nextDueMillis` | idempotente por período |

Ejemplo — guardar offline-safe desde un ViewModel:

```kotlin
// El ViewModel no sabe si hay red: la ruta offline es interna.
transactionsViewModel.saveTransaction(
    existing = null,
    type = TransactionType.EXPENSE,
    amountCents = 12_500L,
    categoryKey = "FOOD",
    accountId = "acc_cash",
    toAccountId = null,
    note = "Sábado de tacos",
    dateMillis = System.currentTimeMillis(),
    feeCents = null, subcategory = null, tags = listOf("finde"),
    clientRequestId = null   // se genera uno determinista si es null
)
```

## 3. Caché local y cola offline

### LocalFinanceCache (Room)

```kotlin
// Lecturas reactivas (fuente de verdad local)
fun observeTransactions(userId: String): Flow<List<TransactionRecord>>
fun observeAccounts(userId: String): Flow<List<Account>>  // con saldo optimista aplicado

// Espejo (llamado por CachedFinanceRepository.attach)
suspend fun applyRemoteTransactions(userId: String, remote: List<TransactionRecord>,
    protectedRequestIds: Set<String>, protectedDocIds: Set<String>)

// Proyección optimista de una operación encolada
suspend fun applyOfflineOperation(item: PendingOfflineTransaction, balanceDeltas: Map<String, Long>)

// Soporte de replay idempotente
suspend fun isOperationAlreadyApplied(item: PendingOfflineTransaction): Boolean
suspend fun onQueuedItemSynced(item: PendingOfflineTransaction)

// Higiene de sesión
suspend fun purgeUser(userId: String)
```

### OfflineSyncQueue (DataStore + Keystore)

```kotlin
enum class PendingSyncOperation { SAVE, EDIT, SOFT_DELETE, RESTORE, PERMANENT_DELETE }
data class PendingOfflineTransaction(
    val clientRequestId: String, val userId: String, /* campos de la tx */,
    val operation: PendingSyncOperation = PendingSyncOperation.SAVE,
    val existingDocId: String? = null,          // objetivo de EDIT/DELETE/RESTORE
    val originalJson: String? = null            // snapshot del documento original
)

suspend fun enqueue(item: PendingOfflineTransaction)          // merge último-escritura-gana
suspend fun getPending(userId: String? = null): List<PendingOfflineTransaction>
suspend fun removeByRequestId(clientRequestId: String)
```

Payload cifrado en reposo (`ks_v1:` + AES-256-GCM Keystore). Los payloads
v2.1.0 (sin `operation`) decodifican como `SAVE` — migración transparente.

### LocalBalanceAdjuster (puro, contrato)

```kotlin
deltasForCreate(type, amountCents, accountId, toAccountId, feeCents): Map<String, Long>
deltasToRevert(tx): Map<String, Long>
deltasToReapply(tx): Map<String, Long>
deltasForEdit(existing, /* nuevos valores */): Map<String, Long>  // revert + apply
```

**Contrato**: réplica exacta de las reglas de delta de `FinanceRepository`
(lotes atómicos). Cambiar uno sin el otro desbalancea la vista offline.

## 4. Seguridad local

```kotlin
class SecurityPreferences(context: Context) {
    val settings: Flow<LocalSecuritySettings>   // biometría, PIN blob, auto-lock,
                                                // FLAG_SECURE, idioma, solo-lectura, dynamic color
    suspend fun setPin(pin: String)                       // "" elimina
    suspend fun verifyPinAsync(rawPin: String, storedBlob: String): Boolean  // main-safe
    suspend fun registerFailedPinAttempt() / registerSuccessfulPinUnlock()
    suspend fun setReadOnlyEnabled(enabled: Boolean)      // F3.5 — tras re-auth en UI
    suspend fun setDynamicColorEnabled(enabled: Boolean)  // F3.1/F1
}
```

`verifyPinAsync` ejecuta PBKDF2 (310k iteraciones) en `Dispatchers.Default`,
verifica en tiempo constante (`MessageDigest.isEqual`) y migra `pbkdf2_v2 →
v3` transparentemente. La escalera de lockout es función pura:
`lockoutMillisForAttempts(n)` (5→30s … 10+→15min).

## 5. Diagramas de secuencia

### 5.1 Guardar movimiento sin conexión (offline-first)

```
UI          ViewModel      SessionState     LocalCache      Queue        Firestore
 │ save(tx)    │               │                │              │             │
 │────────────>│ sin conexión  │                │              │             │
 │             │ applyOfflineOp│                │              │             │
 │             │──────────────>│ deltas = Adjuster.create(tx)  │             │
 │             │               │──upsert fila optimista──────> │             │
 │             │               │──enqueue(op cifrada)──────────────────────> │
 │<──(Room Flow emite nueva fila + saldo optimista)──          │             │
 │             │               │                │              │             │
 │ ~ conexión recuperada ~     │                │              │             │
 │             │               │ syncPending(): FIFO, isOperationAlreadyApplied()
 │             │               │────────── save(existing=snapshot o null) ─────>│
 │             │               │<────────────────────── Result.success ────────│
 │             │               │──markSynced(row)──>│  ──remove(reqId)──────>  │
 │<──(espejo de cuentas trae saldo autoritativo)──                             │
```

### 5.2 Desbloqueo por PIN (asíncrono, Fase 0)

```
Keypad       LockScreen      CoroutineScope    SecurityPreferences     DataStore/Keystore
 │ 4.º dígito │                  │                     │                    │
 │───────────>│ isVerifying=true │                     │                    │
 │<──(indicador visible; teclado disabled)             │                    │
 │            │──onVerifyPin(pin) (suspend)──────────> │                    │
 │            │                  │  lockout? ──first()──────────────────>   │
 │            │                  │  PBKDF2(310k) en Dispatchers.Default     │
 │            │                  │  unwrap(Keystore) + compare cte ───────>│
 │            │<── Boolean ──────│                     │                    │
 │ ✓ éxito: haptics.confirm + onUnlocked()  /  ✗ error + contador + lockout │
```

### 5.3 Guard de solo lectura (F3.5)

```
ViewModel    CachedFinanceRepository   SecurityPreferences   FinanceRepository
 │ save()       │                          │                    │
 │─────────────>│ readOnlyGuard(): settings.first().readOnlyEnabled
 │              │─────────────────────────>│                    │
 │              │ true → Result.failure("Modo solo lectura…") ── X (no llega a Firestore)
 │<─────────────│                          │                    │
 │ (la cola offline tampoco empuja: el replay pasa por el mismo guard y reintenta)
```
