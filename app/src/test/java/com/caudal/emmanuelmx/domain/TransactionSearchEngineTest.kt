package com.caudal.emmanuelmx.domain

import com.caudal.emmanuelmx.data.TransactionRecord
import com.caudal.emmanuelmx.data.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.system.measureTimeMillis

class TransactionSearchEngineTest {

    private val categories = mapOf(
        "FOOD" to "Alimentación",
        "TRANSPORT" to "Transporte",
        "ENTERTAINMENT" to "Entretenimiento",
        "SALARY" to "Salario",
        "HOME" to "Hogar"
    )
    private val accounts = mapOf(
        "a1" to "Banco Principal",
        "a2" to "Efectivo",
        "a3" to "Tarjeta Crédito"
    )

    private fun tx(
        id: String,
        type: TransactionType = TransactionType.EXPENSE,
        amountCents: Long,
        categoryKey: String = "FOOD",
        accountId: String = "a1",
        toAccountId: String? = null,
        note: String = "",
        subcategory: String? = null,
        tags: List<String> = emptyList(),
        dateMillis: Long = 1_760_000_000_000L,
        deleted: Boolean = false
    ) = TransactionRecord(
        id = id,
        type = type.name,
        amountCents = amountCents,
        categoryKey = categoryKey,
        accountId = accountId,
        toAccountId = toAccountId,
        note = note,
        subcategory = subcategory,
        tags = tags,
        dateMillis = dateMillis,
        deleted = deleted
    )

    @Test
    fun filter_fullTextMatchesAcrossNoteCategorySubcategoryAccountAmountAndTags() {
        val items = listOf(
            tx(
                id = "1",
                amountCents = 12_550L,
                categoryKey = "FOOD",
                accountId = "a1",
                note = "Café Starbucks Reforma",
                subcategory = "Cafetería",
                tags = listOf("trabajo", "mañana")
            ),
            tx(
                id = "2",
                amountCents = 45_000L,
                categoryKey = "TRANSPORT",
                accountId = "a3",
                note = "Uber aeropuerto",
                tags = listOf("viaje")
            ),
            tx(
                id = "3",
                amountCents = 12_550L,
                categoryKey = "FOOD",
                note = "Deleted item",
                deleted = true
            )
        )

        val byNote = TransactionSearchEngine.filter(
            items, TransactionFilterCriteria(query = "starbucks"), { categories[it] ?: it }, { accounts[it] ?: it }
        )
        assertEquals(listOf("1"), byNote.map { it.id })

        val byCategoryAndAccount = TransactionSearchEngine.filter(
            items, TransactionFilterCriteria(query = "transporte tarjeta"), { categories[it] ?: it }, { accounts[it] ?: it }
        )
        assertEquals(listOf("2"), byCategoryAndAccount.map { it.id })

        val bySubcategory = TransactionSearchEngine.filter(
            items, TransactionFilterCriteria(query = "cafetería"), { categories[it] ?: it }, { accounts[it] ?: it }
        )
        assertEquals(listOf("1"), bySubcategory.map { it.id })

        val byTag = TransactionSearchEngine.filter(
            items, TransactionFilterCriteria(query = "#viaje"), { categories[it] ?: it }, { accounts[it] ?: it }
        )
        assertEquals(listOf("2"), byTag.map { it.id })

        val byAmount = TransactionSearchEngine.filter(
            items, TransactionFilterCriteria(query = "125.50"), { categories[it] ?: it }, { accounts[it] ?: it }
        )
        assertEquals(listOf("1"), byAmount.map { it.id })
    }

    @Test
    fun filter_combinesMultipleCriteriaAndTransferDestinationAccount() {
        val items = listOf(
            tx("1", TransactionType.EXPENSE, 5_000L, "FOOD", "a1", note = "Tacos", tags = listOf("cena"), dateMillis = 100L),
            tx("2", TransactionType.EXPENSE, 15_000L, "FOOD", "a1", note = "Sushi", tags = listOf("cena"), dateMillis = 200L),
            tx("3", TransactionType.EXPENSE, 50_000L, "FOOD", "a1", note = "Banquete", tags = listOf("cena"), dateMillis = 250L),
            tx("4", TransactionType.TRANSFER, 20_000L, "HOME", "a1", toAccountId = "a2", note = "Retiro", dateMillis = 200L)
        )

        val criteria = TransactionFilterCriteria(
            type = TransactionType.EXPENSE,
            accountId = "a1",
            categoryKey = "FOOD",
            tag = "CENA",
            fromDateMillis = 150L,
            toDateMillis = 300L,
            minAmountCents = 10_000L,
            maxAmountCents = 30_000L
        )
        assertEquals(6, criteria.activeFilterCount)
        assertTrue(criteria.hasAnyFilter)

        val result = TransactionSearchEngine.filter(items, criteria, { categories[it] ?: it }, { accounts[it] ?: it })
        assertEquals(listOf("2"), result.map { it.id })

        val transferToCash = TransactionSearchEngine.filter(
            items, TransactionFilterCriteria(accountId = "a2"), { categories[it] ?: it }, { accounts[it] ?: it }
        )
        assertEquals(listOf("4"), transferToCash.map { it.id })
    }

    @Test
    fun findUnusualTransactionIds_detectsExpensesAboveTwoStdDev() {
        val items = listOf(
            tx("f1", amountCents = 10_000L, categoryKey = "FOOD"),
            tx("f2", amountCents = 10_500L, categoryKey = "FOOD"),
            tx("f3", amountCents = 9_800L, categoryKey = "FOOD"),
            tx("f4", amountCents = 10_200L, categoryKey = "FOOD"),
            tx("f5", amountCents = 9_900L, categoryKey = "FOOD"),
            tx("f6", amountCents = 10_100L, categoryKey = "FOOD"),
            tx("f_big", amountCents = 95_000L, categoryKey = "FOOD"),
            // Category with <3 items should not flag anything
            tx("t1", amountCents = 1_000L, categoryKey = "TRANSPORT"),
            tx("t2", amountCents = 100_000L, categoryKey = "TRANSPORT"),
            // Identical amounts -> stdDev = 0 -> should not flag anything
            tx("h1", amountCents = 50_000L, categoryKey = "HOME"),
            tx("h2", amountCents = 50_000L, categoryKey = "HOME"),
            tx("h3", amountCents = 50_000L, categoryKey = "HOME")
        )

        val unusual = TransactionSearchEngine.findUnusualTransactionIds(items)
        assertEquals(setOf("f_big"), unusual)

        val featuredOnly = TransactionSearchEngine.filter(
            items,
            TransactionFilterCriteria(featuredOnly = true),
            { categories[it] ?: it },
            { accounts[it] ?: it }
        )
        assertEquals(listOf("f_big"), featuredOnly.map { it.id })
    }

    @Test
    fun filter_completesUnder200msFor1500Transactions() {
        val dataset = (1..1500).map { i ->
            val cat = when (i % 5) {
                0 -> "FOOD"
                1 -> "TRANSPORT"
                2 -> "ENTERTAINMENT"
                3 -> "SALARY"
                else -> "HOME"
            }
            tx(
                id = "tx_$i",
                type = if (cat == "SALARY") TransactionType.INCOME else TransactionType.EXPENSE,
                amountCents = (i * 100L),
                categoryKey = cat,
                accountId = if (i % 2 == 0) "a1" else "a2",
                note = if (i % 10 == 0) "Compra Starbucks sucursal $i" else "Movimiento regular $i",
                tags = if (i % 3 == 0) listOf("mensual", "fijo") else listOf("diario"),
                dateMillis = 1_760_000_000_000L + i * 60_000L
            )
        }

        val criteria = TransactionFilterCriteria(
            query = "starbucks banco",
            type = TransactionType.EXPENSE,
            categoryKey = "FOOD",
            minAmountCents = 10_000L
        )
        var resultSize = 0
        val elapsedMs = measureTimeMillis {
            resultSize = TransactionSearchEngine.filter(
                dataset,
                criteria,
                { categories[it] ?: it },
                { accounts[it] ?: it }
            ).size
        }

        assertTrue("Expected matching items, got $resultSize", resultSize > 0)
        assertTrue("Search took ${elapsedMs}ms (>200ms budget)", elapsedMs < 200L)
    }

    @Test
    fun suggestCategoryForNote_achievesHighAccuracyOnMerchantHistory() {
        val history = listOf(
            tx("h1", amountCents = 8_500L, categoryKey = "FOOD", note = "Starbucks Plaza Carso"),
            tx("h2", amountCents = 7_900L, categoryKey = "FOOD", note = "Starbucks Reforma"),
            tx("h3", amountCents = 120_000L, categoryKey = "FOOD", note = "Walmart Supercenter despensa"),
            tx("h4", amountCents = 18_000L, categoryKey = "TRANSPORT", note = "Uber viaje oficina"),
            tx("h5", amountCents = 22_000L, categoryKey = "TRANSPORT", note = "Uber Eats? no, Uber centro"),
            tx("h6", amountCents = 29_900L, categoryKey = "ENTERTAINMENT", note = "Netflix mensual"),
            tx("h7", amountCents = 19_900L, categoryKey = "ENTERTAINMENT", note = "Spotify Premium"),
            tx("h8", amountCents = 450_000L, categoryKey = "HOME", note = "Renta departamento"),
            tx("h9", type = TransactionType.INCOME, amountCents = 2_500_000L, categoryKey = "SALARY", note = "Nómina quincenal")
        )

        val cases = listOf(
            Triple("Starbucks Insurgentes", TransactionType.EXPENSE, "FOOD"),
            Triple("Walmart Express", TransactionType.EXPENSE, "FOOD"),
            Triple("Uber casa", TransactionType.EXPENSE, "TRANSPORT"),
            Triple("Netflix", TransactionType.EXPENSE, "ENTERTAINMENT"),
            Triple("Spotify", TransactionType.EXPENSE, "ENTERTAINMENT"),
            Triple("Pago renta mensual", TransactionType.EXPENSE, "HOME"),
            Triple("Nómina empresa", TransactionType.INCOME, "SALARY")
        )

        val hits = cases.count { (note, type, expected) ->
            TransactionSearchEngine.suggestCategoryForNote(note, type, history) == expected
        }
        val accuracy = hits.toDouble() / cases.size.toDouble()
        assertTrue("Expected accuracy >= 70%, got ${(accuracy * 100).toInt()}%", accuracy >= 0.70)

        assertNull(TransactionSearchEngine.suggestCategoryForNote("x", TransactionType.EXPENSE, history))
        assertNull(TransactionSearchEngine.suggestCategoryForNote("Starbucks", TransactionType.TRANSFER, history))
        assertFalse(TransactionFilterCriteria().hasAnyFilter)
    }
}
