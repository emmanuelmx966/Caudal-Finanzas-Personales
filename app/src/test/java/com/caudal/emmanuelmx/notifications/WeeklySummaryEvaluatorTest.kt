package com.caudal.emmanuelmx.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/**
 * F3.1 — weekly Sunday summary evaluator tests (pure JVM):
 * delivery window, dedup via last-delivered week key, privacy masking,
 * toggle, and week-key stability across the same week.
 */
class WeeklySummaryEvaluatorTest {

    /** Builds a timestamp for the given weekday/hour (0=Sunday per Calendar). */
    private fun at(weekDay: Int, hour: Int): Long = Calendar.getInstance().apply {
        set(2027, Calendar.JANUARY, 1, hour, 0, 0) // 2027-01-01 is a Friday
        set(Calendar.MILLISECOND, 0)
        // Walk to the requested weekday within the following two weeks.
        var guard = 0
        while (get(Calendar.DAY_OF_WEEK) != weekDay && guard < 14) {
            add(Calendar.DAY_OF_MONTH, 1); guard++
        }
    }.timeInMillis

    private fun snapshot(weekIncome: Long = 10_000L, weekExpense: Long = 6_000L, mask: Boolean = false) =
        CachedReminderSnapshot(
            currencySymbol = "$",
            hideBalances = mask,
            weekIncomeCents = weekIncome,
            weekExpenseCents = weekExpense
        )

    @Test
    fun `fires on sunday evening with week activity`() {
        val now = at(Calendar.SUNDAY, 18)
        val alerts = NotificationStore.evaluateReminders(
            snapshot(), NotificationPreferences(), now, lastWeeklySummaryWeek = null
        )
        val weekly = alerts.firstOrNull { it.channel == ReminderChannel.WEEKLY }
        assertNotNull("Debió emitir el resumen dominical", weekly)
        assertTrue(weekly!!.body.contains("ingresos"))
        assertTrue(weekly.body.contains("gastos"))
        assertTrue(weekly.body.contains("superávit")) // 10,000 − 6,000 ≥ 0
    }

    @Test
    fun `does not fire before sunday evening`() {
        // Sunday 10:00 — too early.
        val morning = NotificationStore.evaluateReminders(
            snapshot(), NotificationPreferences(), at(Calendar.SUNDAY, 10), null
        )
        assertTrue(morning.none { it.channel == ReminderChannel.WEEKLY })
        // Saturday — wrong day.
        val saturday = NotificationStore.evaluateReminders(
            snapshot(), NotificationPreferences(), at(Calendar.SATURDAY, 18), null
        )
        assertTrue(saturday.none { it.channel == ReminderChannel.WEEKLY })
    }

    @Test
    fun `dedups via last delivered week key`() {
        val now = at(Calendar.SUNDAY, 18)
        val thisWeek = NotificationStore.weekKeyFor(now)
        val alerts = NotificationStore.evaluateReminders(
            snapshot(), NotificationPreferences(), now, lastWeeklySummaryWeek = thisWeek
        )
        assertTrue("Ya se entregó esta semana → no re-emitir", alerts.none { it.channel == ReminderChannel.WEEKLY })
    }

    @Test
    fun `respects the weekly toggle and empty week`() {
        val now = at(Calendar.SUNDAY, 18)
        val off = NotificationStore.evaluateReminders(
            snapshot(), NotificationPreferences(weeklySummary = false), now, null
        )
        assertTrue(off.none { it.channel == ReminderChannel.WEEKLY })

        val noActivity = NotificationStore.evaluateReminders(
            snapshot(weekIncome = 0L, weekExpense = 0L), NotificationPreferences(), now, null
        )
        assertTrue(noActivity.none { it.channel == ReminderChannel.WEEKLY })
    }

    @Test
    fun `masks amounts under privacy mode`() {
        val now = at(Calendar.SUNDAY, 18)
        val alerts = NotificationStore.evaluateReminders(
            snapshot(mask = true), NotificationPreferences(), now, null
        )
        val weekly = alerts.first { it.channel == ReminderChannel.WEEKLY }
        assertTrue(weekly.body.contains("••••").not() || weekly.body.contains("Abre Caudal"))
        assertTrue(!weekly.body.contains("10,000") && !weekly.body.contains("$"))
    }

    @Test
    fun `week key is stable within the same iso week`() {
        val sundayEvening = at(Calendar.SUNDAY, 18)
        val sameWeekEarlier = sundayEvening - 3L * 86_400_000L // Thursday same week
        assertEquals(
            NotificationStore.weekKeyFor(sundayEvening),
            NotificationStore.weekKeyFor(sameWeekEarlier)
        )
    }

    @Test
    fun `deficit week mentions deficit`() {
        val now = at(Calendar.SUNDAY, 18)
        val alerts = NotificationStore.evaluateReminders(
            snapshot(weekIncome = 1_000L, weekExpense = 9_000L), NotificationPreferences(), now, null
        )
        val weekly = alerts.first { it.channel == ReminderChannel.WEEKLY }
        assertTrue(weekly.body.contains("déficit"))
    }
}
