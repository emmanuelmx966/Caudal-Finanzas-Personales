package com.caudal.emmanuelmx.domain

import com.caudal.emmanuelmx.data.FormatUtils
import com.caudal.emmanuelmx.data.TransactionRecord
import com.caudal.emmanuelmx.data.TransactionType
import java.util.Locale
import kotlin.math.sqrt

data class TransactionFilterCriteria(
    val query: String = "",
    val type: TransactionType? = null,
    val accountId: String? = null,
    val categoryKey: String? = null,
    val tag: String? = null,
    val fromDateMillis: Long? = null,
    val toDateMillis: Long? = null,
    val minAmountCents: Long? = null,
    val maxAmountCents: Long? = null,
    val featuredOnly: Boolean = false
) {
    val activeFilterCount: Int
        get() = listOf(
            type != null,
            accountId != null,
            categoryKey != null,
            tag != null,
            fromDateMillis != null || toDateMillis != null,
            minAmountCents != null || maxAmountCents != null,
            featuredOnly
        ).count { it }

    val hasAnyFilter: Boolean get() = query.isNotBlank() || activeFilterCount > 0
}

/**
 * Pure domain full-text search, multi-filter combinator, merchant category auto-suggester,
 * and unusual-expense detector (EPIC-002 Task 2.4).
 */
object TransactionSearchEngine {

    private val NON_ALNUM_REGEX = Regex("[^\\p{L}\\p{N}\\s]+")
    private val STOP_WORDS = setOf("de", "la", "el", "en", "con", "por", "para", "del", "las", "los", "un", "una", "y", "a")

    /**
     * Computes IDs of expense transactions exceeding `mean + 2 * stdDev` within their category
     * (only evaluated for categories with at least 3 historical expense records).
     */
    fun findUnusualTransactionIds(transactions: List<TransactionRecord>): Set<String> {
        val expenses = transactions.filter { !it.deleted && it.transactionType == TransactionType.EXPENSE && it.amountCents > 0L }
        val unusual = mutableSetOf<String>()
        expenses.groupBy { it.categoryKey }.forEach { (_, list) ->
            if (list.size < 3) return@forEach
            val mean = list.map { it.amountCents.toDouble() }.average()
            val variance = list.map { val d = it.amountCents - mean; d * d }.average()
            val stdDev = sqrt(variance)
            if (stdDev <= 0.0) return@forEach
            val threshold = mean + (2.0 * stdDev)
            list.forEach { tx ->
                if (tx.amountCents.toDouble() > threshold) {
                    unusual.add(tx.id)
                }
            }
        }
        return unusual
    }

    /**
     * Fast single-pass filter optimized for 1,000+ transactions (<200ms on JVM).
     */
    fun filter(
        transactions: List<TransactionRecord>,
        criteria: TransactionFilterCriteria,
        categoryLabelProvider: (String) -> String,
        accountNameProvider: (String) -> String,
        unusualIds: Set<String> = if (criteria.featuredOnly) findUnusualTransactionIds(transactions) else emptySet()
    ): List<TransactionRecord> {
        val q = criteria.query.trim().lowercase(Locale.ROOT)
        val tokens = if (q.isEmpty()) emptyList() else q.split(' ').filter { it.isNotBlank() }
        val catLabelCache = HashMap<String, String>()
        val accNameCache = HashMap<String, String>()

        return transactions.filter { tx ->
            if (tx.deleted) return@filter false
            if (criteria.type != null && tx.transactionType != criteria.type) return@filter false
            if (criteria.accountId != null && tx.accountId != criteria.accountId && tx.toAccountId != criteria.accountId) return@filter false
            if (criteria.categoryKey != null && tx.categoryKey != criteria.categoryKey) return@filter false
            if (criteria.tag != null && tx.tags.none { it.equals(criteria.tag, ignoreCase = true) }) return@filter false
            if (criteria.fromDateMillis != null && tx.dateMillis < criteria.fromDateMillis) return@filter false
            if (criteria.toDateMillis != null && tx.dateMillis > criteria.toDateMillis) return@filter false
            if (criteria.minAmountCents != null && tx.amountCents < criteria.minAmountCents) return@filter false
            if (criteria.maxAmountCents != null && tx.amountCents > criteria.maxAmountCents) return@filter false
            if (criteria.featuredOnly && tx.id !in unusualIds) return@filter false

            if (tokens.isNotEmpty()) {
                val catLabel = catLabelCache.getOrPut(tx.categoryKey) { categoryLabelProvider(tx.categoryKey).lowercase(Locale.ROOT) }
                val accName = accNameCache.getOrPut(tx.accountId) { accountNameProvider(tx.accountId).lowercase(Locale.ROOT) }
                val noteLower = tx.note.lowercase(Locale.ROOT)
                val subLower = tx.subcategory.orEmpty().lowercase(Locale.ROOT)
                val amountStr = FormatUtils.centsToInputString(tx.amountCents)
                val tagsJoined = tx.tags.joinToString(" ") { it.lowercase(Locale.ROOT) }

                val matchesAllTokens = tokens.all { token ->
                    val cleaned = token.removePrefix("#")
                    noteLower.contains(cleaned) ||
                        catLabel.contains(cleaned) ||
                        subLower.contains(cleaned) ||
                        accName.contains(cleaned) ||
                        amountStr.contains(cleaned) ||
                        tagsJoined.contains(cleaned)
                }
                if (!matchesAllTokens) return@filter false
            }
            true
        }
    }

    /**
     * Suggests the most likely category key for a free-text note based on the user's
     * historical transactions (exact phrase match boosted over token overlap).
     */
    fun suggestCategoryForNote(
        note: String,
        type: TransactionType,
        history: List<TransactionRecord>
    ): String? {
        if (type == TransactionType.TRANSFER) return null
        val normalizedNote = normalizeText(note)
        if (normalizedNote.length < 2) return null
        val noteTokens = tokenize(normalizedNote)
        if (noteTokens.isEmpty()) return null

        val scores = mutableMapOf<String, Double>()
        history
            .filter { !it.deleted && it.transactionType == type && it.note.isNotBlank() && it.categoryKey.isNotBlank() }
            .forEach { tx ->
                val histNorm = normalizeText(tx.note)
                val score = when {
                    histNorm == normalizedNote -> 10.0
                    histNorm.contains(normalizedNote) || normalizedNote.contains(histNorm) -> 4.0
                    else -> {
                        val histTokens = tokenize(histNorm)
                        val overlap = noteTokens.count { it in histTokens }
                        if (overlap > 0) overlap.toDouble() / noteTokens.size.toDouble() * 2.5 else 0.0
                    }
                }
                if (score > 0.0) {
                    scores[tx.categoryKey] = (scores[tx.categoryKey] ?: 0.0) + score
                }
            }
        return scores.maxByOrNull { it.value }?.key
    }

    private fun normalizeText(input: String): String =
        input.lowercase(Locale.ROOT)
            .replace(NON_ALNUM_REGEX, " ")
            .trim()
            .replace(Regex("\\s+"), " ")

    private fun tokenize(normalized: String): Set<String> =
        normalized.split(' ')
            .filter { it.length >= 2 && it !in STOP_WORDS }
            .toSet()
}
