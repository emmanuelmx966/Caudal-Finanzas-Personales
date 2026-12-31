package com.caudal.emmanuelmx

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import com.caudal.emmanuelmx.data.Account
import com.caudal.emmanuelmx.data.FormatUtils
import com.caudal.emmanuelmx.data.TransactionRecord
import com.caudal.emmanuelmx.data.TransactionType
import com.caudal.emmanuelmx.data.UserProfile
import com.caudal.emmanuelmx.ui.FinanceDashboardData
import com.caudal.emmanuelmx.ui.screens.TransactionsScreen
import com.caudal.emmanuelmx.ui.theme.CaudalTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Fase 4 / Tarea 4.2 — INSTRUMENTED critical flow #2: transaction list
 * operations on a device (or Firebase Test Lab). Covers the red-screen path of
 * Fase 2: swipe-to-delete triggers the soft-delete callback, and the editor
 * opens from a row tap.
 *
 * Login (Google/Credential Manager) is intentionally NOT covered here: it
 * requires Google Play Services account interaction that cannot be driven
 * headlessly — see docs/TEST_LAB.md for the manual matrix entry.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class TransactionRegistrationInstrumentedTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val data = FinanceDashboardData(
        profile = UserProfile(
            id = "u1", displayName = "Instrumentación", email = "t@caudal.app",
            currencyCode = "MXN", currencySymbol = "$"
        ),
        accounts = listOf(Account(id = "acc1", name = "Efectivo", balanceCents = 80_000L)),
        transactions = listOf(
            TransactionRecord(
                id = "tx1", type = TransactionType.EXPENSE.name, amountCents = 3_500L,
                categoryKey = "FOOD", accountId = "acc1", note = "Comida corrida",
                dateMillis = System.currentTimeMillis()
            )
        ),
        budgets = emptyList(),
        goals = emptyList(),
        debts = emptyList(),
        recurringBills = emptyList(),
        customCategories = emptyList(),
        selectedMonthKey = FormatUtils.currentMonthKey()
    )

    @Test
    fun rowTap_opensEditorCallback() {
        var edited: TransactionRecord? = null
        composeRule.setContent {
            CaudalTheme(darkTheme = false) {
                TransactionsScreen(
                    data = data,
                    onPreviousMonth = {},
                    onNextMonth = {},
                    onResetMonth = {},
                    onAddTransaction = {},
                    onEditTransaction = { edited = it },
                    onRestoreTransaction = {},
                    onPermanentDeleteTransaction = {}
                )
            }
        }
        composeRule.onNodeWithText("Comida corrida").performClick()
        composeRule.runOnIdle { assertEquals("tx1", edited?.id) }
    }

    @Test
    fun swipeLeft_triggersSoftDeleteCallback() {
        var softDeleted: TransactionRecord? = null
        composeRule.setContent {
            CaudalTheme(darkTheme = false) {
                TransactionsScreen(
                    data = data,
                    onPreviousMonth = {},
                    onNextMonth = {},
                    onResetMonth = {},
                    onAddTransaction = {},
                    onEditTransaction = {},
                    onRestoreTransaction = {},
                    onPermanentDeleteTransaction = {},
                    onSoftDeleteTransaction = { softDeleted = it }
                )
            }
        }
        composeRule.onNodeWithText("Comida corrida").performTouchInput { swipeLeft() }
        composeRule.runOnIdle { assertEquals("tx1", softDeleted?.id) }
    }
}
