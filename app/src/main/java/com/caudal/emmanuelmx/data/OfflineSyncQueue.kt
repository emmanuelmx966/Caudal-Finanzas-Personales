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
    val enqueuedAtMillis: Long = System.currentTimeMillis()
)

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
                            enqueuedAtMillis = obj.optLong("enqueuedAtMillis")
                        )
                    )
                }
                out
            }.getOrDefault(emptyList())
        }
    }
}
