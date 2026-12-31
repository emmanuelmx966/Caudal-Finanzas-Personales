package com.caudal.emmanuelmx.data

import androidx.compose.ui.graphics.Color
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

object FormatUtils {
    private val spanishLocale = Locale.forLanguageTag("es-ES")
    private val SAFE_AMOUNT_REGEX = Regex("^-?\\d{1,10}(\\.\\d{1,2})?$")

    fun formatMoney(
        cents: Long,
        symbol: String = "$",
        hidden: Boolean = false,
        showSign: Boolean = false,
        decimals: Int = 2
    ): String {
        if (hidden) return "$symbol ••••"
        val isNegative = cents < 0
        val amount = abs(cents) / 100.0
        val nf = NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = decimals
            maximumFractionDigits = decimals
        }
        val formatted = nf.format(amount)
        val sign = when {
            isNegative -> "-"
            showSign && cents > 0 -> "+"
            else -> ""
        }
        return "$sign$symbol$formatted"
    }

    fun formatCompactMoney(cents: Long, symbol: String = "$", hidden: Boolean = false): String {
        if (hidden) return "$symbol••"
        val absValue = abs(cents) / 100.0
        val sign = if (cents < 0) "-" else ""
        return when {
            absValue >= 1_000_000 -> String.format(Locale.US, "%s%s%.1fM", sign, symbol, absValue / 1_000_000.0)
            absValue >= 10_000 -> String.format(Locale.US, "%s%s%.1fk", sign, symbol, absValue / 1_000.0)
            else -> formatMoney(cents, symbol, decimals = 0)
        }
    }

    /**
     * Strict money parser: accepts optional leading minus, up to 10 integer digits
     * and up to 2 decimals. Rejects scientific notation ("1e9"), thousands
     * separators with two dots, and any magnitude the Firestore rules (±10^12
     * cents) would silently refuse. Returns null on anything else.
     */
    fun parseAmountToCents(input: String): Long? {
        val cleaned = input.trim()
            .replace(" ", "")
            .replace("$", "")
            .replace("€", "")
            .replace(",", ".")
        if (!SAFE_AMOUNT_REGEX.matches(cleaned)) return null
        val value = cleaned.toDoubleOrNull() ?: return null
        if (!value.isFinite()) return null
        val cents = (value * 100.0).roundToLong()
        if (cents !in -1_000_000_000_000L..1_000_000_000_000L) return null
        return cents
    }

    fun centsToInputString(cents: Long): String {
        val absVal = abs(cents)
        return if (absVal % 100L == 0L) {
            (absVal / 100L).toString()
        } else {
            String.format(Locale.US, "%.2f", absVal / 100.0)
        }
    }

    fun currentMonthKey(): String = monthKeyFromMillis(System.currentTimeMillis())

    fun monthKeyFromMillis(millis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return String.format(Locale.US, "%04d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
    }

    fun shiftMonthKey(monthKey: String, deltaMonths: Int): String {
        val parts = monthKey.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: Calendar.getInstance().get(Calendar.YEAR)
        val month = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, deltaMonths)
        }
        return String.format(Locale.US, "%04d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
    }

    fun formatMonthLabel(monthKey: String): String {
        val parts = monthKey.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: return monthKey
        val month = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val fmt = SimpleDateFormat("MMMM yyyy", spanishLocale)
        return fmt.format(cal.time).replaceFirstChar { it.uppercase(spanishLocale) }
    }

    fun formatShortMonth(monthKey: String): String {
        val parts = monthKey.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: return monthKey
        val month = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return SimpleDateFormat("MMM", spanishLocale).format(cal.time)
            .replace(".", "")
            .replaceFirstChar { it.uppercase(spanishLocale) }
    }

    fun formatDayHeader(millis: Long): String {
        val target = Calendar.getInstance().apply { timeInMillis = millis }
        val today = Calendar.getInstance()
        val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        return when {
            isSameDay(target, today) -> "Hoy"
            isSameDay(target, yesterday) -> "Ayer"
            else -> SimpleDateFormat("d MMM yyyy", spanishLocale).format(Date(millis))
        }
    }

    fun formatShortDate(millis: Long): String {
        return SimpleDateFormat("d MMM yyyy", spanishLocale).format(Date(millis))
    }

    fun dayStartMillis(millis: Long): Long {
        return Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun daysRemainingInMonth(monthKey: String): Int {
        val parts = monthKey.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: return 1
        val month = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val maxDay = target.getActualMaximum(Calendar.DAY_OF_MONTH)
        return if (now.get(Calendar.YEAR) == year && now.get(Calendar.MONTH) == month) {
            (maxDay - now.get(Calendar.DAY_OF_MONTH) + 1).coerceAtLeast(1)
        } else {
            maxDay
        }
    }

    fun nextRecurrenceMillis(currentMillis: Long, frequency: RecurrenceFrequency): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = currentMillis }
        when (frequency) {
            RecurrenceFrequency.WEEKLY -> cal.add(Calendar.WEEK_OF_YEAR, 1)
            RecurrenceFrequency.BIWEEKLY -> cal.add(Calendar.DAY_OF_YEAR, 14)
            RecurrenceFrequency.MONTHLY -> cal.add(Calendar.MONTH, 1)
            RecurrenceFrequency.YEARLY -> cal.add(Calendar.YEAR, 1)
        }
        return cal.timeInMillis
    }

    fun parseHexColor(hex: String, fallback: Color = Color(0xFF0B422D)): Color {
        return try {
            Color(android.graphics.Color.parseColor(hex))
        } catch (_: Exception) {
            fallback
        }
    }

    private fun isSameDay(a: Calendar, b: Calendar): Boolean =
        a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
}
