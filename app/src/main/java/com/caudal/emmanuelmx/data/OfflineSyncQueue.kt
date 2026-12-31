package com.caudal.emmanuelmx.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.offlineQueueDataStore: DataStore<Preferences> by preferencesDataStore(name = "caudal_offline_queue")

/**
 * Kind of transaction mutation captured by the offline queue (Fase 0 / Tarea 0.1:
 * the queue now supports the full critical CRUD set, not only creates).
 */
enum class PendingSyncOperation {
    SAVE,
    EDIT,
    SOFT_DELETE,
    RESTORE,
    PERMANENT_DELETE
}

data class PendingOfflineTransaction(
    val clientRequestId: String,
    val userId: String,
    val type: TransactionType,
    val amountCents: Long,
    val categoryKey: String,
    val accountId: String,
    val toAccountId: String?,
    val note: String,
    val dateMillis: Long,
    val feeCents: Long?,
    val subcategory: String?,
    val tags: List<String>,
    val originalCurrencyCode: String? = null,
    val originalAmountCents: Long? = null,
    val exchangeRate: Double? = null,
    val enqueuedAtMillis: Long = System.currentTimeMillis(),
    /** Which server-side mutation to replay when connectivity returns. */
    val operation: PendingSyncOperation = PendingSyncOperation.SAVE,
    /** Target Firestore doc id for EDIT / DELETE / RESTORE ops (null for SAVE). */
    val existingDocId: String? = null,
    /**
     * JSON snapshot of the ORIGINAL document for EDIT / DELETE / RESTORE ops.
     * The sync engine replays the mutation against this snapshot so the
     * repository can revert old balance effects exactly as it does online.
     */
    val originalJson: String? = null
) {
    /** Reconstructs the original document snapshot (null for SAVE ops). */
    fun toOriginalRecord(): TransactionRecord? =
        originalJson?.let { OfflineSyncQueue.decodeOriginalRecord(it) }
}

/**
 * Durable local FIFO queue persisted in Jetpack DataStore for offline-first transaction
 * recording. Guarantees zero data loss on disconnect, deduplicates by `clientRequestId`,
 * and applies last-write-wins timestamp conflict resolution if the same request is updated.
 *
 * SECURITY: the serialized queue (full financial transactions: amounts, notes,
 * categories, account references) is encrypted at rest with AES-256-GCM through a
 * non-exportable Android Keystore key before it ever touches the DataStore file.
 * Values written before this hardening (plaintext JSON) are still readable and are
 * transparently re-encrypted on the next write (automatic migration).
 *
 * SCHEMA COMPATIBILITY (Fase 0): payloads written by v2.1.0 (create-only queue,
 * no `operation`/`originalJson` fields) decode transparently as SAVE operations.
 */
class OfflineSyncQueue(private val context: Context) {

    private val keyQueue = stringPreferencesKey("pending_transactions_json")

    val pendingItems: Flow<List<PendingOfflineTransaction>> =
        context.offlineQueueDataStore.data.map { prefs ->
            decodeStoredPayload(prefs[keyQueue].orEmpty())
        }.flowOn(Dispatchers.Default)

    suspend fun getPending(userId: String? = null): List<PendingOfflineTransaction> {
        val all = pendingItems.first()
        return if (userId.isNullOrBlank()) all else all.filter { it.userId == userId }
    }

    suspend fun enqueue(item: PendingOfflineTransaction) {
        context.offlineQueueDataStore.edit { prefs ->
            val current = decodeStoredPayload(prefs[keyQueue].orEmpty())
            val merged = mergeWithLastWriteWins(current, item)
            prefs[keyQueue] = encryptStoredPayload(encodeQueue(merged))
        }
    }

    suspend fun removeByRequestId(clientRequestId: String) {
        context.offlineQueueDataStore.edit { prefs ->
            val current = decodeStoredPayload(prefs[keyQueue].orEmpty())
            prefs[keyQueue] = encryptStoredPayload(
                encodeQueue(current.filterNot { it.clientRequestId == clientRequestId })
            )
        }
    }

    /** Clears every pending transaction (used on secure sign-out). */
    suspend fun clearAll() {
        context.offlineQueueDataStore.edit { prefs -> prefs.remove(keyQueue) }
    }

    /**
     * Reads either the current Keystore-wrapped envelope or a legacy plaintext payload.
     * Never throws: unreadable/corrupted records degrade to an empty queue instead of
     * crashing the sync layer.
     */
    private fun decodeStoredPayload(stored: String): List<PendingOfflineTransaction> {
        if (stored.isBlank()) return emptyList()
        if (stored.startsWith(ENVELOPE_PREFIX_V1)) {
            val wrapped = stored.removePrefix(ENVELOPE_PREFIX_V1)
            val plain = runCatching { KeystoreCipher.unwrap(KEY_ALIAS, wrapped) }.getOrNull()
                ?: return emptyList()
            return runCatching { decodeQueue(String(plain, Charsets.UTF_8)) }.getOrDefault(emptyList())
        }
        return decodeQueue(stored)
    }

    private fun encryptStoredPayload(plainJson: String): String =
        "$ENVELOPE_PREFIX_V1${KeystoreCipher.wrap(KEY_ALIAS, plainJson.toByteArray(Charsets.UTF_8))}"

    companion object {
        private const val ENVELOPE_PREFIX_V1 = "ks_v1:"

        /**
         * Dedicated key alias so that rotating the PIN master key never invalidates
         * queued transactions (and vice versa).
         */
        private const val KEY_ALIAS = "caudal_offline_queue_master_key_v1"

        /**
         * Pure-JVM last-write-wins merge keyed by `clientRequestId`.
         * Preserves FIFO ordering for distinct requests.
         */
        fun mergeWithLastWriteWins(
            existing: List<PendingOfflineTransaction>,
            incoming: PendingOfflineTransaction
        ): List<PendingOfflineTransaction> {
            val idx = existing.indexOfFirst { it.clientRequestId == incoming.clientRequestId }
            if (idx < 0) return existing + incoming
            val prev = existing[idx]
            return if (incoming.enqueuedAtMillis >= prev.enqueuedAtMillis) {
                existing.toMutableList().apply { set(idx, incoming) }
            } else {
                existing
            }
        }

        fun encodeQueue(items: List<PendingOfflineTransaction>): String {
            val arr = JSONArray()
            items.forEach { item ->
                val tagsArr = JSONArray().apply { item.tags.forEach { put(it) } }
                val obj = JSONObject()
                    .put("clientRequestId", item.clientRequestId)
                    .put("userId", item.userId)
                    .put("type", item.type.name)
                    .put("amountCents", item.amountCents)
                    .put("categoryKey", item.categoryKey)
                    .put("accountId", item.accountId)
                    .put("toAccountId", item.toAccountId ?: JSONObject.NULL)
                    .put("note", item.note)
                    .put("dateMillis", item.dateMillis)
                    .put("feeCents", item.feeCents ?: -1L)
                    .put("subcategory", item.subcategory ?: JSONObject.NULL)
                    .put("tags", tagsArr)
                    .put("originalCurrencyCode", item.originalCurrencyCode ?: JSONObject.NULL)
                    .put("originalAmountCents", item.originalAmountCents ?: -1L)
                    .put("exchangeRate", item.exchangeRate ?: -1.0)
                    .put("enqueuedAtMillis", item.enqueuedAtMillis)
                    .put("operation", item.operation.name)
                    .put("existingDocId", item.existingDocId ?: JSONObject.NULL)
                    .put("originalJson", item.originalJson ?: JSONObject.NULL)
                arr.put(obj)
            }
            return arr.toString()
        }

        fun decodeQueue(raw: String): List<PendingOfflineTransaction> {
            if (raw.isBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                val out = mutableListOf<PendingOfflineTransaction>()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val tagsJson = obj.optJSONArray("tags") ?: JSONArray()
                    val tags = mutableListOf<String>()
                    for (t in 0 until tagsJson.length()) tags.add(tagsJson.optString(t))
                    val toAcc = if (obj.isNull("toAccountId")) null else obj.optString("toAccountId").takeIf { it.isNotBlank() }
                    val sub = if (obj.isNull("subcategory")) null else obj.optString("subcategory").takeIf { it.isNotBlank() }
                    val fee = obj.optLong("feeCents", -1L).takeIf { it >= 0L }
                    val origCur = if (obj.isNull("originalCurrencyCode")) null else obj.optString("originalCurrencyCode").takeIf { it.isNotBlank() }
                    val origAmt = obj.optLong("originalAmountCents", -1L).takeIf { it > 0L }
                    val fx = obj.optDouble("exchangeRate", -1.0).takeIf { it.isFinite() && it > 0.0 }
                    // v2.1.0 payloads (create-only queue) carry none of these fields → SAVE.
                    val operation = runCatching {
                        PendingSyncOperation.valueOf(obj.optString("operation", PendingSyncOperation.SAVE.name))
                    }.getOrDefault(PendingSyncOperation.SAVE)
                    val existingDocId = if (obj.isNull("existingDocId")) null else obj.optString("existingDocId").takeIf { it.isNotBlank() }
                    val originalJson = if (obj.isNull("originalJson")) null else obj.optString("originalJson").takeIf { it.isNotBlank() }
                    out.add(
                        PendingOfflineTransaction(
                            clientRequestId = obj.optString("clientRequestId"),
                            userId = obj.optString("userId"),
                            type = TransactionType.fromRaw(obj.optString("type")),
                            amountCents = obj.optLong("amountCents"),
                            categoryKey = obj.optString("categoryKey"),
                            accountId = obj.optString("accountId"),
                            toAccountId = toAcc,
                            note = obj.optString("note"),
                            dateMillis = obj.optLong("dateMillis"),
                            feeCents = fee,
                            subcategory = sub,
                            tags = tags,
                            originalCurrencyCode = origCur,
                            originalAmountCents = origAmt,
                            exchangeRate = fx,
                            enqueuedAtMillis = obj.optLong("enqueuedAtMillis"),
                            operation = operation,
                            existingDocId = existingDocId,
                            originalJson = originalJson
                        )
                    )
                }
                out
            }.getOrDefault(emptyList())
        }

        // ── Original-record snapshot codec (for EDIT / DELETE / RESTORE replays) ──

        fun encodeOriginalRecord(tx: TransactionRecord): String = JSONObject()
            .put("id", tx.id)
            .put("type", tx.type)
            .put("amountCents", tx.amountCents)
            .put("categoryKey", tx.categoryKey)
            .put("accountId", tx.accountId)
            .put("toAccountId", tx.toAccountId ?: JSONObject.NULL)
            .put("note", tx.note)
            .put("dateMillis", tx.dateMillis)
            .put("recurringId", tx.recurringId ?: JSONObject.NULL)
            .put("feeCents", tx.feeCents ?: -1L)
            .put("subcategory", tx.subcategory ?: JSONObject.NULL)
            .put("tags", JSONArray().apply { tx.tags.forEach { put(it) } })
            .put("originalCurrencyCode", tx.originalCurrencyCode ?: JSONObject.NULL)
            .put("originalAmountCents", tx.originalAmountCents ?: -1L)
            .put("exchangeRate", tx.exchangeRate ?: -1.0)
            .put("deleted", tx.deleted)
            .put("deletedAtMillis", tx.deletedAtMillis ?: -1L)
            .put("clientRequestId", tx.clientRequestId ?: JSONObject.NULL)
            .toString()

        fun decodeOriginalRecord(raw: String): TransactionRecord? = runCatching {
            val obj = JSONObject(raw)
            val tagsJson = obj.optJSONArray("tags") ?: JSONArray()
            val tags = List(tagsJson.length()) { tagsJson.optString(it) }.filter { it.isNotEmpty() }
            TransactionRecord(
                id = obj.optString("id"),
                type = obj.optString("type", TransactionType.EXPENSE.name),
                amountCents = obj.optLong("amountCents"),
                categoryKey = obj.optString("categoryKey", "FOOD"),
                accountId = obj.optString("accountId"),
                toAccountId = if (obj.isNull("toAccountId")) null else obj.optString("toAccountId").takeIf { it.isNotBlank() },
                note = obj.optString("note", ""),
                dateMillis = obj.optLong("dateMillis"),
                recurringId = if (obj.isNull("recurringId")) null else obj.optString("recurringId").takeIf { it.isNotBlank() },
                feeCents = obj.optLong("feeCents", -1L).takeIf { it >= 0L },
                subcategory = if (obj.isNull("subcategory")) null else obj.optString("subcategory").takeIf { it.isNotBlank() },
                tags = tags,
                originalCurrencyCode = if (obj.isNull("originalCurrencyCode")) null else obj.optString("originalCurrencyCode").takeIf { it.isNotBlank() },
                originalAmountCents = obj.optLong("originalAmountCents", -1L).takeIf { it > 0L },
                exchangeRate = obj.optDouble("exchangeRate", -1.0).takeIf { it.isFinite() && it > 0.0 },
                deleted = obj.optBoolean("deleted", false),
                deletedAtMillis = obj.optLong("deletedAtMillis", -1L).takeIf { it >= 0L },
                clientRequestId = if (obj.isNull("clientRequestId")) null else obj.optString("clientRequestId").takeIf { it.isNotBlank() }
            )
        }.getOrNull()
    }
}
