package com.caudal.emmanuelmx.ui.screens

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.caudal.emmanuelmx.data.FormatUtils
import com.caudal.emmanuelmx.data.TransactionRecord
import com.caudal.emmanuelmx.data.TransactionType
import com.caudal.emmanuelmx.ui.FinanceDashboardData
import com.caudal.emmanuelmx.ui.theme.CaudalTheme
import com.caudal.emmanuelmx.ui.theme.CaudalIllustration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Fase 2 UI journey tests: onboarding with editorial illustrations,
 * swipe-to-delete on transactions, and vector empty states.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Fase2ScreensTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleData(txs: List<TransactionRecord> = emptyList()): FinanceDashboardData =
        FinanceDashboardData(
            profile = com.caudal.emmanuelmx.data.UserProfile(
                id = "u1", displayName = "Emmanuel", email = "e@x.com",
                currencyCode = "MXN", currencySymbol = "$"
            ),
            accounts = listOf(
                com.caudal.emmanuelmx.data.Account(id = "acc1", name = "Efectivo", balanceCents = 50_000L)
            ),
            transactions = txs,
            budgets = emptyList(),
            goals = emptyList(),
            debts = emptyList(),
            recurringBills = emptyList(),
            customCategories = emptyList(),
            selectedMonthKey = FormatUtils.currentMonthKey()
        )

    // ── Tarea 2.1: Onboarding with vector illustrations ───────────────────────

    @Test
    fun onboarding_rendersVectorIllustrationsWithSemantics() {
        composeRule.setContent {
            CaudalTheme(darkTheme = false) {
                OnboardingScreen(hasAccounts = false, onCreateBasicAccounts = {}, onFinish = {})
            }
        }
        // First slide exposes the illustration's semantic description (TalkBack).
        composeRule.onNodeWithText(CaudalIllustration.ONBOARDING_WELCOME.description)
            .assertIsDisplayed()
        // Advance: slide 2 illustration becomes visible.
        composeRule.onNodeWithTag("onboarding_next_btn").performClick()
        composeRule.runOnIdle { }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(CaudalIllustration.ONBOARDING_ORGANIZE.description).assertIsDisplayed()
    }

    @Test
    fun onboarding_lastSlideShowsBothActions() {
        var created = false
        var finished = false
        composeRule.setContent {
            CaudalTheme(darkTheme = false) {
                OnboardingScreen(
                    hasAccounts = false,
                    onCreateBasicAccounts = { created = true },
                    onFinish = { finished = true }
                )
            }
        }
        composeRule.onNodeWithTag("onboarding_next_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_next_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_create_basic_btn").assertIsDisplayed().performClick()
        assertTrue(created)
        assertTrue(finished)
    }

    // ── Tarea 2.3: swipe-to-delete + vector empty states ───────────────────────

    @Test
    fun transactions_swipeLeftSoftDeletesWithUndoCallback() {
        val now = System.currentTimeMillis()
        val txs = listOf(
            TransactionRecord(
                id = "t1", type = TransactionType.EXPENSE.name, amountCents = 2_500L,
                categoryKey = "FOOD", accountId = "acc1", note = "Tacos", dateMillis = now
            ),
            TransactionRecord(
                id = "t2", type = TransactionType.EXPENSE.name, amountCents = 1_200L,
                categoryKey = "FOOD", accountId = "acc1", note = "Café", dateMillis = now - 3_600_000L
            )
        )
        val data = sampleData(txs)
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
        // Swipe the first transaction row to the left → soft delete callback.
        composeRule.onNodeWithText("Tacos", substring = true).performTouchInput { swipeLeft() }
        composeRule.waitForIdle()
        assertEquals("t1", softDeleted?.id)
    }

    @Test
    fun transactions_emptyMonthShowsVectorEmptyState() {
        val data = sampleData(emptyList())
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
                    onPermanentDeleteTransaction = {}
                )
            }
        }
        composeRule.onNodeWithText(CaudalIllustration.EMPTY_TRANSACTIONS.description)
            .assertIsDisplayed()
        composeRule.onNodeWithTag("tx_empty_state").assertIsDisplayed()
    }

    @Test
    fun transactions_filteredEmptyShowsSearchIllustration() {
        val now = System.currentTimeMillis()
        val txs = listOf(
            TransactionRecord(
                id = "t1", type = TransactionType.EXPENSE.name, amountCents = 100L,
                categoryKey = "FOOD", accountId = "acc1", note = "Café", dateMillis = now
            )
        )
        val data = sampleData(txs)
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
                    onPermanentDeleteTransaction = {}
                )
            }
        }
        composeRule.onNodeWithTag("transactions_search_input").performTextInput("zzz-inexistente")
        composeRule.mainClock.advanceTimeBy(350)
        composeRule.waitForIdle()
        // Filtered-empty state uses the SEARCH illustration (distinct from the
        // empty-month one) per Tarea 2.3.
        composeRule.onNodeWithText(CaudalIllustration.EMPTY_SEARCH.description).assertIsDisplayed()
        composeRule.onAllNodesWithText("Café", substring = true).assertCountEquals(0)
    }
}
