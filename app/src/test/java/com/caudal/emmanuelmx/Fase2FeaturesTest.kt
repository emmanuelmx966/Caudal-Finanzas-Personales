package com.caudal.emmanuelmx

import com.caudal.emmanuelmx.data.OfflineSyncQueue
import com.caudal.emmanuelmx.data.PendingOfflineTransaction
import com.caudal.emmanuelmx.data.TransactionType
import com.caudal.emmanuelmx.notifications.CachedReminderBill
import com.caudal.emmanuelmx.notifications.CachedReminderBudget
import com.caudal.emmanuelmx.notifications.CachedReminderDebt
import com.caudal.emmanuelmx.notifications.CachedReminderGoal
import com.caudal.emmanuelmx.notifications.CachedReminderSnapshot
import com.caudal.emmanuelmx.notifications.NotificationPreferences
import com.caudal.emmanuelmx.notifications.NotificationStore
import com.caudal.emmanuelmx.notifications.ReminderChannel
import com.caudal.emmanuelmx.widget.WidgetDataStore
import com.caudal.emmanuelmx.widget.WidgetSnapshot
import com.caudal.emmanuelmx.widget.WidgetTransactionItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Fase2FeaturesTest {

    @Test
    fun notificationSnapshot_roundTripsAndEvaluatesAllFiveAlertTypes() {
        val nowCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 15, 20, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMillis = nowCal.timeInMillis
        val tomorrowDay = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_MONTH, 1)
        }.get(Calendar.DAY_OF_MONTH)

        val snapshot = CachedReminderSnapshot(
            currencySymbol = "$",
            hideBalances = false,
            flagSecureEnabled = false,
            todayExpenseCount = 0,
            debts = listOf(CachedReminderDebt("Tarjeta Oro", 250_000L, tomorrowDay)),
            bills = listOf(CachedReminderBill("Internet", 60_000L, nowMillis + 3_600_000L)),
            budgets = listOf(
                CachedReminderBudget("Alimentación", 85_000L, 100_000L),
                CachedReminderBudget("Ocio", 110_000L, 100_000L)
            ),
            goals = listOf(CachedReminderGoal("Viaje", 500_000L, 800_000L, nowMillis + 3L * 86_400_000L))
        )

        val encoded = NotificationStore.encodeSnapshot(snapshot)
        val decoded = NotificationStore.decodeSnapshot(encoded)
        assertNotNull(decoded)
        assertEquals(snapshot, decoded)

        val alerts = NotificationStore.evaluateReminders(decoded!!, NotificationPreferences(), nowMillis)
        val channels = alerts.map { it.channel }.toSet()
        assertEquals(
            setOf(
                ReminderChannel.DEBTS,
                ReminderChannel.RECURRING,
                ReminderChannel.BUDGETS,
                ReminderChannel.GOALS,
                ReminderChannel.SAFE_DAY
            ),
            channels
        )
        assertEquals(6, alerts.size) // 1 debt + 1 bill + 2 budgets (85% & 110%) + 1 goal + 1 safe day
        assertTrue(alerts.any { it.body.contains("$2,500") })

        // Master toggle off suppresses everything
        assertTrue(
            NotificationStore.evaluateReminders(
                decoded,
                NotificationPreferences(masterEnabled = false),
                nowMillis
            ).isEmpty()
        )
    }

    @Test
    fun notificationReminders_maskCurrencyAmountsWhenHiddenOrFlagSecure() {
        val nowCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 15, 20, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMillis = nowCal.timeInMillis
        val tomorrowDay = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_MONTH, 1)
        }.get(Calendar.DAY_OF_MONTH)

        val base = CachedReminderSnapshot(
            currencySymbol = "$",
            todayExpenseCount = 0,
            debts = listOf(CachedReminderDebt("Auto", 999_900L, tomorrowDay)),
            bills = listOf(CachedReminderBill("Luz", 45_000L, nowMillis + 1_000L)),
            budgets = listOf(CachedReminderBudget("Restaurantes", 95_000L, 100_000L)),
            goals = listOf(CachedReminderGoal("Emergencia", 100_000L, 500_000L, nowMillis + 86_400_000L))
        )

        val hiddenAlerts = NotificationStore.evaluateReminders(base.copy(hideBalances = true), NotificationPreferences(), nowMillis)
        hiddenAlerts.forEach { alert ->
            assertFalse("Leaked amount in hiddenBalances mode: ${alert.body}", alert.body.contains("$"))
            assertFalse("Leaked digit balance in hiddenBalances mode: ${alert.body}", alert.body.contains("9,999"))
        }

        val secureAlerts = NotificationStore.evaluateReminders(base.copy(flagSecureEnabled = true), NotificationPreferences(), nowMillis)
        secureAlerts.forEach { alert ->
            assertFalse("Leaked amount in flagSecure mode: ${alert.body}", alert.body.contains("$"))
            assertFalse("Leaked digit balance in flagSecure mode: ${alert.body}", alert.body.contains("4,000"))
        }
    }

    @Test
    fun offlineSyncQueue_roundTripsAndAppliesLastWriteWinsMerge() {
        val first = PendingOfflineTransaction(
            clientRequestId = "req_1",
            userId = "u1",
            type = TransactionType.EXPENSE,
            amountCents = 10_000L,
            categoryKey = "FOOD",
            accountId = "a1",
            toAccountId = null,
            note = "Inicial",
            dateMillis = 1_000L,
            feeCents = null,
            subcategory = "Café",
            tags = listOf("diario"),
            enqueuedAtMillis = 100L
        )
        val second = first.copy(
            clientRequestId = "req_2",
            amountCents = 25_000L,
            toAccountId = "a2",
            type = TransactionType.TRANSFER,
            feeCents = 500L,
            note = "Traspaso",
            enqueuedAtMillis = 200L
        )

        val queue = OfflineSyncQueue.mergeWithLastWriteWins(listOf(first), second)
        assertEquals(listOf("req_1", "req_2"), queue.map { it.clientRequestId })

        // Newer write with same ID replaces in place preserving FIFO slot
        val newerUpdate = first.copy(amountCents = 12_000L, note = "Actualizado", enqueuedAtMillis = 300L)
        val updatedQueue = OfflineSyncQueue.mergeWithLastWriteWins(queue, newerUpdate)
        assertEquals(listOf("req_1", "req_2"), updatedQueue.map { it.clientRequestId })
        assertEquals(12_000L, updatedQueue[0].amountCents)
        assertEquals("Actualizado", updatedQueue[0].note)

        // Older write with same ID is ignored
        val staleUpdate = first.copy(amountCents = 1_000L, note = "Viejo", enqueuedAtMillis = 50L)
        val ignoredQueue = OfflineSyncQueue.mergeWithLastWriteWins(updatedQueue, staleUpdate)
        assertEquals(12_000L, ignoredQueue[0].amountCents)

        val encoded = OfflineSyncQueue.encodeQueue(ignoredQueue)
        val decoded = OfflineSyncQueue.decodeQueue(encoded)
        assertEquals(ignoredQueue, decoded)
    }

    @Test
    fun widgetSnapshot_roundTripsAndCapsRecentTransactionsAtThree() {
        val snapshot = WidgetSnapshot(
            safeToSpendCents = 345_000L,
            todayIncomeCents = 100_000L,
            todayExpenseCents = 25_000L,
            monthIncomeCents = 2_000_000L,
            monthExpenseCents = 1_200_000L,
            monthNetCents = 800_000L,
            currencySymbol = "€",
            hideBalances = true,
            recentTransactions = listOf(
                WidgetTransactionItem("Tx1", 1000L, isIncome = true, isTransfer = false),
                WidgetTransactionItem("Tx2", 2000L, isIncome = false, isTransfer = false),
                WidgetTransactionItem("Tx3", 3000L, isIncome = false, isTransfer = true),
                WidgetTransactionItem("Tx4", 4000L, isIncome = false, isTransfer = false)
            ),
            updatedAtMillis = 1_760_000_000_000L
        )

        val encoded = WidgetDataStore.encode(snapshot)
        val decoded = WidgetDataStore.decode(encoded)

        assertEquals(345_000L, decoded.safeToSpendCents)
        assertEquals("€", decoded.currencySymbol)
        assertTrue(decoded.hideBalances)
        assertEquals(3, decoded.recentTransactions.size)
        assertEquals(listOf("Tx1", "Tx2", "Tx3"), decoded.recentTransactions.map { it.title })
    }
}
