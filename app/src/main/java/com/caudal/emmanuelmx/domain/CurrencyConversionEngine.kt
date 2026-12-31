package com.caudal.emmanuelmx.domain

import com.caudal.emmanuelmx.data.Account
import com.caudal.emmanuelmx.data.Debt
import com.caudal.emmanuelmx.data.DebtDirection
import com.caudal.emmanuelmx.data.SupportedCurrencies
import kotlin.math.roundToLong

/**
 * Snapshot of cached or live foreign exchange rates relative to USD (USD = 1.0).
 */
data class FxRatesSnapshot(
    val baseCurrency: String = "USD",
    val usdRates: Map<String, Double> = emptyMap(),
    val updatedAtMillis: Long = 0L,
    val source: String = "UNAVAILABLE",
    val lastError: String? = null
) {
    val hasRates: Boolean get() = usdRates.isNotEmpty()
}

data class ConsolidatedNetWorth(
    val assetsCents: Long,
    val liabilitiesCents: Long,
    val netWorthCents: Long,
    val convertedAccountsCount: Int,
    val missingRateCurrencies: Set<String>
)

/**
 * Pure-JVM multi-currency conversion & exchange-rate parser (EPIC-002 Task 2.5).
 */
object CurrencyConversionEngine {

    private val symbolMap: Map<String, String> = SupportedCurrencies.associate { it.code to it.symbol }

    /**
     * Sane range for a USD-relative FX rate: anything outside [1e-4, 1e4] is
     * treated as corrupt data (real-world rates span roughly 0.0005 – 150,000
     * only for hyper-inflated currencies; 1e4 keeps a wide margin while still
     * rejecting exponent-notation garbage like 1e300 from a tampered cache).
     */
    private const val MIN_FX_RATE = 1e-4
    private const val MAX_FX_RATE = 1e4

    /** Converted cent amounts beyond this magnitude are clamped, not saturated. */
    private const val MAX_CONVERTIBLE_UNITS = 4.6e18 / 4.0

    fun symbolForCode(code: String?): String {
        val clean = code?.trim()?.uppercase().orEmpty()
        if (clean.isEmpty()) return "$"
        return symbolMap[clean] ?: clean
    }

    /**
     * Returns the conversion factor such that `amountInTo = amountInFrom * rate`.
     * Returns null when rates are unavailable for either currency.
     */
    fun computeRate(
        fromCurrency: String,
        toCurrency: String,
        usdRates: Map<String, Double>
    ): Double? {
        val from = fromCurrency.trim().uppercase()
        val to = toCurrency.trim().uppercase()
        if (from.isEmpty() || to.isEmpty()) return null
        if (from == to) return 1.0

        val rateFrom = if (from == "USD") 1.0 else usdRates[from]
        val rateTo = if (to == "USD") 1.0 else usdRates[to]
        if (rateFrom == null || rateTo == null || !rateFrom.isFinite() || !rateTo.isFinite() ||
            rateFrom <= 0.0 || rateTo <= 0.0 || rateFrom < MIN_FX_RATE || rateFrom > MAX_FX_RATE ||
            rateTo < MIN_FX_RATE || rateTo > MAX_FX_RATE
        ) {
            return null
        }
        return rateTo / rateFrom
    }

    fun convertCents(
        amountCents: Long,
        fromCurrency: String,
        toCurrency: String,
        usdRates: Map<String, Double>
    ): Long? {
        val rate = computeRate(fromCurrency, toCurrency, usdRates) ?: return null
        val converted = (amountCents.toDouble() * rate)
        if (!converted.isFinite()) return null
        // Clamp instead of letting roundToLong() saturate at Long.MAX_VALUE:
        // a corrupted/tampered rate cache must not poison net-worth sums with
        // astronomical values that later wrap around on Long addition.
        if (converted >= MAX_CONVERTIBLE_UNITS) return Long.MAX_VALUE / 4
        if (converted <= -MAX_CONVERTIBLE_UNITS) return Long.MIN_VALUE / 4
        return converted.roundToLong()
    }

    fun computeConsolidatedNetWorth(
        accounts: List<Account>,
        debts: List<Debt>,
        baseCurrency: String,
        usdRates: Map<String, Double>
    ): ConsolidatedNetWorth {
        val normalizedBase = baseCurrency.trim().uppercase().ifBlank { "USD" }
        val activeIncluded = accounts.filter { !it.archived && !it.deleted && it.includedInNetWorth }
        val activeDebts = debts.filter { !it.deleted }

        var assets = 0L
        var liabilities = 0L
        var convertedCount = 0
        val missingCurrencies = linkedSetOf<String>()

        activeIncluded.forEach { acc ->
            val accCur = acc.effectiveCurrencyCode(normalizedBase)
            val convertedBalance = if (accCur == normalizedBase) {
                acc.balanceCents
            } else {
                val c = convertCents(acc.balanceCents, accCur, normalizedBase, usdRates)
                if (c != null) {
                    convertedCount++
                    c
                } else {
                    missingCurrencies.add(accCur)
                    acc.balanceCents
                }
            }
            if (convertedBalance > 0L) assets += convertedBalance
            else if (convertedBalance < 0L) liabilities += -convertedBalance
        }

        assets += activeDebts.filter { it.debtDirection == DebtDirection.OWED_TO_ME }.sumOf { it.remainingAmountCents }
        liabilities += activeDebts.filter { it.debtDirection == DebtDirection.OWED_BY_ME }.sumOf { it.remainingAmountCents }

        return ConsolidatedNetWorth(
            assetsCents = assets,
            liabilitiesCents = liabilities,
            netWorthCents = assets - liabilities,
            convertedAccountsCount = convertedCount,
            missingRateCurrencies = missingCurrencies
        )
    }

    private val ratesObjectRegex = Regex(""""rates"\s*:\s*\{([^}]*)\}""")
    private val rateEntryRegex = Regex(""""([A-Za-z0-9_]+)"\s*:\s*(-?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?)""")

    /**
     * Parses responses from `https://open.er-api.com/v6/latest/USD` or `https://api.frankfurter.dev/v1/latest?base=USD`.
     */
    fun parseFxRatesJson(jsonString: String): Map<String, Double> {
        if (jsonString.isBlank()) return emptyMap()
        val match = ratesObjectRegex.find(jsonString) ?: return emptyMap()
        val ratesBody = match.groupValues[1]
        val out = linkedMapOf("USD" to 1.0)
        rateEntryRegex.findAll(ratesBody).forEach { entry ->
            val k = entry.groupValues[1].trim().uppercase()
            val v = entry.groupValues[2].toDoubleOrNull() ?: Double.NaN
            if (k.length == 3 && v.isFinite() && v > 0.0) {
                out[k] = v
            }
        }
        return if (out.size <= 1) emptyMap() else out
    }

    fun encodeRatesMap(rates: Map<String, Double>): String {
        return rates.entries
            .filter { (_, v) -> v.isFinite() && v > 0.0 }
            .joinToString(separator = ",", prefix = "{", postfix = "}") { (k, v) ->
                "\"$k\":$v"
            }
    }

    fun decodeRatesMap(rawJson: String): Map<String, Double> {
        val trimmed = rawJson.trim()
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return emptyMap()
        val out = linkedMapOf<String, Double>()
        rateEntryRegex.findAll(trimmed).forEach { entry ->
            val k = entry.groupValues[1].trim().uppercase()
            val v = entry.groupValues[2].toDoubleOrNull() ?: Double.NaN
            if (k.length == 3 && v.isFinite() && v > 0.0) {
                out[k] = v
            }
        }
        return out
    }
}
