package com.caudal.emmanuelmx.data.local

import com.caudal.emmanuelmx.data.Account
import com.caudal.emmanuelmx.data.CustomCategory
import com.caudal.emmanuelmx.data.TransactionRecord
import com.caudal.emmanuelmx.data.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Entity ↔ domain mapper roundtrips for the offline cache (Tarea 0.1).
 * Robolectric provides org.json for the tag/subcategory/balance-delta codecs.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocalCacheMappersTest {

    @Test
    fun `transaction roundtrip preserves every user-visible field`() {
        val tx = TransactionRecord(
            id = "tx-1",
            type = "TRANSFER",
            amountCents = 4_500L,
            categoryKey = "TRANSFER",
            accountId = "acc_a",
            toAccountId = "acc_b",
            note = "nota con acentos y símbolos: ¿¡!",
            dateMillis = 123_456L,
            recurringId = "rec-7",
            feeCents = 25L,
            subcategory = "sub-x",
            tags = listOf("uno", "dos", "tres"),
            originalCurrencyCode = "BRL",
            originalAmountCents = 21_000L,
            exchangeRate = 0.19,
            deleted = true,
            deletedAtMillis = 55L,
            clientRequestId = "req-9"
        )
        val entity = LocalCacheMappers.transactionToEntity(tx, userId = "u1")
        val back = LocalCacheMappers.entityToTransaction(entity)
        assertEquals(tx.id, back.id)
        assertEquals(tx.type, back.type)
        assertEquals(tx.amountCents, back.amountCents)
        assertEquals(tx.categoryKey, back.categoryKey)
        assertEquals(tx.accountId, back.accountId)
        assertEquals(tx.toAccountId, back.toAccountId)
        assertEquals(tx.note, back.note)
        assertEquals(tx.dateMillis, back.dateMillis)
        assertEquals(tx.recurringId, back.recurringId)
        assertEquals(tx.feeCents, back.feeCents)
        assertEquals(tx.subcategory, back.subcategory)
        assertEquals(tx.tags, back.tags)
        assertEquals(tx.originalCurrencyCode, back.originalCurrencyCode)
        assertEquals(tx.originalAmountCents, back.originalAmountCents)
        assertEquals(tx.exchangeRate, back.exchangeRate)
        assertEquals(tx.deleted, back.deleted)
        assertEquals(tx.deletedAtMillis, back.deletedAtMillis)
        assertEquals(tx.clientRequestId, back.clientRequestId)
    }

    @Test
    fun `account entity applies optimistic delta on top of server balance`() {
        val acc = Account(id = "acc-1", name = "Efectivo", balanceCents = 10_000L)
        val entity = LocalCacheMappers.accountToEntity(acc, userId = "u1")
        assertEquals(10_000L, LocalCacheMappers.entityToAccount(entity).balanceCents)
        assertEquals(9_000L, LocalCacheMappers.entityToAccount(entity, optimisticDeltaCents = -1_000L).balanceCents)
        // Entity keeps the SERVER balance untouched.
        assertEquals(10_000L, entity.balanceCents)
    }

    @Test
    fun `custom category roundtrip preserves subcategories`() {
        val cat = CustomCategory(
            id = "cat-1",
            name = "Mascotas",
            type = "EXPENSE",
            subcategories = listOf("vacunas", "comida")
        )
        val back = LocalCacheMappers.entityToCategory(LocalCacheMappers.categoryToEntity(cat, "u1"))
        assertEquals(cat.name, back.name)
        assertEquals(cat.subcategories, back.subcategories)
        assertEquals(cat.type, back.type)
    }

    @Test
    fun `profile roundtrip maps id to userId`() {
        val profile = UserProfile(
            id = "ignored",
            displayName = "Emmanuel",
            email = "e@x.com",
            currencyCode = "MXN",
            currencySymbol = "\$",
            hideBalances = true,
            savingsGoalPct = 30L
        )
        val entity = LocalCacheMappers.profileToEntity(profile, userId = "uid-1")
        assertEquals("uid-1", entity.userId)
        val back = LocalCacheMappers.entityToProfile(entity)
        assertEquals("uid-1", back.id)
        assertEquals("Emmanuel", back.displayName)
        assertEquals("MXN", back.currencyCode)
        assertTrue(back.hideBalances)
        assertEquals(30L, back.savingsGoalPct)
    }

    @Test
    fun `string list codec handles empty blank and unicode values`() {
        assertEquals("[]", LocalCacheMappers.encodeStringList(emptyList()))
        assertTrue(LocalCacheMappers.decodeStringList(null).isEmpty())
        assertTrue(LocalCacheMappers.decodeStringList("").isEmpty())
        val values = listOf("a", "ñ", "with space", "emoji-ok")
        assertEquals(values, LocalCacheMappers.decodeStringList(LocalCacheMappers.encodeStringList(values)))
    }

    @Test
    fun `balance deltas codec roundtrips and tolerates garbage`() {
        val deltas = mapOf("acc_a" to -1_250L, "acc_b" to 9_000_000L)
        assertEquals(deltas, LocalCacheMappers.decodeBalanceDeltas(LocalCacheMappers.encodeBalanceDeltas(deltas)))
        assertTrue(LocalCacheMappers.decodeBalanceDeltas(null).isEmpty())
        assertTrue(LocalCacheMappers.decodeBalanceDeltas("{{{").isEmpty())
        assertEquals(emptyMap<String, Long>(), LocalCacheMappers.decodeBalanceDeltas("{}"))
    }
}
