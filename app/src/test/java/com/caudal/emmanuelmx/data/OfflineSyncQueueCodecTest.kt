package com.caudal.emmanuelmx.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Codec tests for the extended offline sync queue (Tarea 0.1):
 * full-CRUD operations, original-record snapshots, v2.1.0 payload backward
 * compatibility, and last-write-wins merging.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OfflineSyncQueueCodecTest {

    private fun saveOp(reqId: String = "req-1", amount: Long = 1_000L) = PendingOfflineTransaction(
        clientRequestId = reqId,
        userId = "user-1",
        type = TransactionType.EXPENSE,
        amountCents = amount,
        categoryKey = "FOOD",
        accountId = "acc_a",
        toAccountId = null,
        note = "café",
        dateMillis = 1_700_000_000_000L,
        feeCents = null,
        subcategory = null,
        tags = listOf("misc", "café"),
        originalCurrencyCode = null,
        originalAmountCents = null,
        exchangeRate = null,
        operation = PendingSyncOperation.SAVE
    )

    @Test
    fun `save op roundtrips through the codec`() {
        val encoded = OfflineSyncQueue.encodeQueue(listOf(saveOp()))
        val decoded = OfflineSyncQueue.decodeQueue(encoded)
        assertEquals(1, decoded.size)
        val item = decoded.first()
        assertEquals("req-1", item.clientRequestId)
        assertEquals(PendingSyncOperation.SAVE, item.operation)
        assertEquals(TransactionType.EXPENSE, item.type)
        assertEquals(listOf("misc", "café"), item.tags)
        assertEquals(1_000L, item.amountCents)
        assertNull(item.existingDocId)
        assertNull(item.originalJson)
    }

    @Test
    fun `edit op with original snapshot roundtrips`() {
        val original = TransactionRecord(
            id = "tx-99",
            type = TransactionType.INCOME.name,
            amountCents = 9_000L,
            categoryKey = "SALARY",
            accountId = "acc_a",
            toAccountId = null,
            note = "sueldo",
            dateMillis = 42L,
            feeCents = null,
            deleted = false,
            tags = listOf("fijo")
        )
        val op = saveOp().copy(
            clientRequestId = "req-2",
            type = TransactionType.INCOME,
            amountCents = 9_500L,
            operation = PendingSyncOperation.EDIT,
            existingDocId = "tx-99",
            originalJson = OfflineSyncQueue.encodeOriginalRecord(original)
        )
        val decoded = OfflineSyncQueue.decodeQueue(OfflineSyncQueue.encodeQueue(listOf(op))).first()
        assertEquals(PendingSyncOperation.EDIT, decoded.operation)
        assertEquals("tx-99", decoded.existingDocId)
        val restored = decoded.toOriginalRecord()
        assertNotNull(restored)
        assertEquals("tx-99", restored!!.id)
        assertEquals(TransactionType.INCOME, restored.transactionType)
        assertEquals(9_000L, restored.amountCents)
        assertEquals(listOf("fijo"), restored.tags)
        assertFalse(restored.deleted)
    }

    @Test
    fun `legacy v2_1_0 payloads without operation field decode as SAVE`() {
        // Exactly the JSON shape written by the v2.1.0 create-only queue.
        val legacy = JSONArray().apply {
            put(
                JSONObject()
                    .put("clientRequestId", "old-req")
                    .put("userId", "user-1")
                    .put("type", "EXPENSE")
                    .put("amountCents", 2_500L)
                    .put("categoryKey", "FOOD")
                    .put("accountId", "acc_a")
                    .put("toAccountId", JSONObject.NULL)
                    .put("note", "legacy")
                    .put("dateMillis", 7L)
                    .put("feeCents", -1L)
                    .put("subcategory", JSONObject.NULL)
                    .put("tags", JSONArray().put("x"))
                    .put("originalCurrencyCode", JSONObject.NULL)
                    .put("originalAmountCents", -1L)
                    .put("exchangeRate", -1.0)
                    .put("enqueuedAtMillis", 11L)
            )
        }.toString()
        val decoded = OfflineSyncQueue.decodeQueue(legacy)
        assertEquals(1, decoded.size)
        val item = decoded.first()
        assertEquals(PendingSyncOperation.SAVE, item.operation)
        assertNull(item.existingDocId)
        assertNull(item.originalJson)
        assertEquals(2_500L, item.amountCents)
        assertEquals(11L, item.enqueuedAtMillis)
    }

    @Test
    fun `soft delete and restore ops roundtrip`() {
        val ops = listOf(
            saveOp().copy(operation = PendingSyncOperation.SOFT_DELETE, existingDocId = "d1", originalJson = "{}"),
            saveOp().copy(operation = PendingSyncOperation.RESTORE, existingDocId = "d2", originalJson = "{}"),
            saveOp().copy(operation = PendingSyncOperation.PERMANENT_DELETE, existingDocId = "d3", originalJson = "{}")
        )
        val decoded = OfflineSyncQueue.decodeQueue(OfflineSyncQueue.encodeQueue(ops))
        assertEquals(
            listOf(
                PendingSyncOperation.SOFT_DELETE,
                PendingSyncOperation.RESTORE,
                PendingSyncOperation.PERMANENT_DELETE
            ),
            decoded.map { it.operation }
        )
        assertEquals(listOf("d1", "d2", "d3"), decoded.map { it.existingDocId })
    }

    @Test
    fun `last write wins keeps newest payload for the same request`() {
        val older = saveOp(reqId = "r", amount = 1_000L).copy(enqueuedAtMillis = 100L)
        val newer = saveOp(reqId = "r", amount = 2_000L).copy(enqueuedAtMillis = 200L)
        val merged = OfflineSyncQueue.mergeWithLastWriteWins(listOf(older), newer)
        assertEquals(1, merged.size)
        assertEquals(2_000L, merged.first().amountCents)

        val stale = saveOp(reqId = "r", amount = 3_000L).copy(enqueuedAtMillis = 50L)
        val kept = OfflineSyncQueue.mergeWithLastWriteWins(merged, stale)
        assertEquals(2_000L, kept.first().amountCents)
    }

    @Test
    fun `original record roundtrip preserves all replay-relevant fields`() {
        val original = TransactionRecord(
            id = "tx-full",
            type = TransactionType.TRANSFER.name,
            amountCents = 3_000L,
            categoryKey = "TRANSFER",
            accountId = "acc_a",
            toAccountId = "acc_b",
            note = "transferencia con acentos",
            dateMillis = 77L,
            recurringId = "rec-1",
            feeCents = 55L,
            subcategory = "sub",
            tags = listOf("a", "b", "c"),
            originalCurrencyCode = "EUR",
            originalAmountCents = 150L,
            exchangeRate = 1.08,
            deleted = true,
            deletedAtMillis = 999L,
            clientRequestId = "req-orig"
        )
        val restored = OfflineSyncQueue.decodeOriginalRecord(
            OfflineSyncQueue.encodeOriginalRecord(original)
        )
        assertNotNull(restored)
        restored!!
        assertEquals(original.id, restored.id)
        assertEquals(original.transactionType, restored.transactionType)
        assertEquals(original.amountCents, restored.amountCents)
        assertEquals(original.accountId, restored.accountId)
        assertEquals(original.toAccountId, restored.toAccountId)
        assertEquals(original.note, restored.note)
        assertEquals(original.dateMillis, restored.dateMillis)
        assertEquals(original.recurringId, restored.recurringId)
        assertEquals(original.feeCents, restored.feeCents)
        assertEquals(original.subcategory, restored.subcategory)
        assertEquals(original.tags, restored.tags)
        assertEquals(original.originalCurrencyCode, restored.originalCurrencyCode)
        assertEquals(original.originalAmountCents, restored.originalAmountCents)
        assertEquals(original.exchangeRate, restored.exchangeRate)
        assertEquals(original.deleted, restored.deleted)
        assertEquals(original.deletedAtMillis, restored.deletedAtMillis)
        assertEquals(original.clientRequestId, restored.clientRequestId)
    }

    @Test
    fun `corrupted payload degrades to empty queue`() {
        assertTrue(OfflineSyncQueue.decodeQueue("not-json{").isEmpty())
        assertTrue(OfflineSyncQueue.decodeQueue("").isEmpty())
    }

    @Test
    fun `unknown operation name degrades to SAVE`() {
        val obj = JSONObject()
            .put("clientRequestId", "r9")
            .put("userId", "u")
            .put("type", "EXPENSE")
            .put("amountCents", 1L)
            .put("categoryKey", "FOOD")
            .put("accountId", "a")
            .put("note", "")
            .put("dateMillis", 0L)
            .put("enqueuedAtMillis", 0L)
            .put("operation", "NOT_A_REAL_OP")
        val decoded = OfflineSyncQueue.decodeQueue(JSONArray().put(obj).toString())
        assertEquals(PendingSyncOperation.SAVE, decoded.first().operation)
    }
}
