package com.caudal.emmanuelmx.ui

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.core.graphics.ColorUtils
import androidx.test.core.app.ApplicationProvider
import com.caudal.emmanuelmx.R
import com.caudal.emmanuelmx.data.Account
import com.caudal.emmanuelmx.data.AccountType
import com.caudal.emmanuelmx.data.Budget
import com.caudal.emmanuelmx.data.FormatUtils
import com.caudal.emmanuelmx.data.TransactionRecord
import com.caudal.emmanuelmx.data.TransactionType
import com.caudal.emmanuelmx.data.UserProfile
import com.caudal.emmanuelmx.ui.screens.AnalyticsScreen
import com.caudal.emmanuelmx.ui.screens.LockScreen
import com.caudal.emmanuelmx.ui.screens.OnboardingScreen
import com.caudal.emmanuelmx.ui.screens.OverviewScreen
import com.caudal.emmanuelmx.ui.screens.TransactionsScreen
import com.caudal.emmanuelmx.ui.sheets.TransactionEditorSheet
import com.caudal.emmanuelmx.ui.theme.CardSurfaceDark
import com.caudal.emmanuelmx.ui.theme.CardSurfaceLight
import com.caudal.emmanuelmx.ui.theme.CaudalTheme
import com.caudal.emmanuelmx.ui.theme.ExpenseCoral
import com.caudal.emmanuelmx.ui.theme.ExpenseCoralContainer
import com.caudal.emmanuelmx.ui.theme.ExpenseCoralDark
import com.caudal.emmanuelmx.ui.theme.IncomeGreen
import com.caudal.emmanuelmx.ui.theme.IncomeGreenContainer
import com.caudal.emmanuelmx.ui.theme.IncomeGreenDark
import com.caudal.emmanuelmx.ui.theme.InkIvory
import com.caudal.emmanuelmx.ui.theme.InkMuted
import com.caudal.emmanuelmx.ui.theme.InkMutedDark
import com.caudal.emmanuelmx.ui.theme.IvoryBackground
import com.caudal.emmanuelmx.ui.theme.PineBackground
import com.caudal.emmanuelmx.ui.theme.WarningAmber
import com.caudal.emmanuelmx.ui.theme.WarningAmberContainer
import com.caudal.emmanuelmx.ui.theme.WarningAmberDark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class CaudalUiJourneyTest {

    private val verticalScrollMatcher =
        SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleData(hideBalances: Boolean = false): FinanceDashboardData {
        val now = System.currentTimeMillis()
        val monthKey = FormatUtils.currentMonthKey()
        val acc = Account(
            id = "acc1",
            name = "Cuenta Principal",
            type = AccountType.CHECKING.name,
            balanceCents = 250_000L
        )
        val txs = listOf(
            TransactionRecord(
                id = "inc1",
                type = TransactionType.INCOME.name,
                amountCents = 200_000L,
                categoryKey = "SALARY",
                accountId = "acc1",
                note = "Nómina",
                dateMillis = now
            ),
            TransactionRecord(
                id = "exp1",
                type = TransactionType.EXPENSE.name,
                amountCents = 9_000L,
                categoryKey = "FOOD",
                accountId = "acc1",
                note = "Tacos Centro",
                dateMillis = now - 60_000L
            )
        )
        val budgets = listOf(
            Budget(id = "b1", categoryKey = "FOOD", monthlyLimitCents = 10_000L, monthKey = monthKey)
        )
        return FinanceDashboardData(
            profile = UserProfile(
                id = "u1",
                displayName = "Emmanuel",
                email = "emmanuel@example.com",
                currencyCode = "MXN",
                currencySymbol = "$",
                hideBalances = hideBalances,
                savingsGoalPct = 20L
            ),
            accounts = listOf(acc),
            transactions = txs,
            budgets = budgets,
            goals = emptyList(),
            debts = emptyList(),
            recurringBills = emptyList(),
            customCategories = emptyList(),
            selectedMonthKey = monthKey
        )
    }

    @Test
    fun overviewScreen_showsHeroInsightAndTogglesBalanceVisibility() {
        var toggled = false
        var analyticsOpened = false
        val data = sampleData()

        composeRule.setContent {
            CaudalTheme(darkTheme = false) {
                OverviewScreen(
                    data = data,
                    onToggleHideBalances = { toggled = true },
                    onOpenProfile = {},
                    onQuickAddTransaction = {},
                    onAddGoal = {},
                    onAddAccount = {},
                    onCreateBasicAccounts = {},
                    onEditAccount = {},
                    onEditTransaction = {},
                    onPayRecurring = {},
                    onNavigateToTransactions = {},
                    onNavigateToAccounts = {},
                    onNavigateToPlan = {},
                    onNavigateToCalendar = {},
                    languageTag = "es",
                    onNavigateToAnalytics = { analyticsOpened = true }
                )
            }
        }

        composeRule.onNodeWithTag("toggle_balance_visibility").assertIsDisplayed().performClick()
        assertTrue(toggled)

        composeRule.onNode(verticalScrollMatcher).performScrollToNode(hasTestTag("overview_top_insight_card"))
        composeRule.onNodeWithTag("overview_top_insight_card").assertIsDisplayed().performClick()
        assertTrue(analyticsOpened)
    }

    @Test
    fun transactionsScreen_filtersBySearchAndFeaturedChip() {
        val now = System.currentTimeMillis()
        val monthKey = FormatUtils.currentMonthKey()
        val base = sampleData()
        // Need >= 6 expenses in FOOD so 1 outlier exceeds mean + 2 * stdDev
        val manyTxs = listOf(
            TransactionRecord(id = "f1", type = TransactionType.EXPENSE.name, amountCents = 1_000L, categoryKey = "FOOD", accountId = "acc1", note = "Desayuno normal", dateMillis = now - 10_000L),
            TransactionRecord(id = "f2", type = TransactionType.EXPENSE.name, amountCents = 1_000L, categoryKey = "FOOD", accountId = "acc1", note = "Comida corrida", dateMillis = now - 20_000L),
            TransactionRecord(id = "f3", type = TransactionType.EXPENSE.name, amountCents = 1_000L, categoryKey = "FOOD", accountId = "acc1", note = "Cena ligera", dateMillis = now - 30_000L),
            TransactionRecord(id = "f4", type = TransactionType.EXPENSE.name, amountCents = 1_000L, categoryKey = "FOOD", accountId = "acc1", note = "Snack tarde", dateMillis = now - 40_000L),
            TransactionRecord(id = "f5", type = TransactionType.EXPENSE.name, amountCents = 1_000L, categoryKey = "FOOD", accountId = "acc1", note = "Café mañana", dateMillis = now - 50_000L),
            TransactionRecord(id = "f_big", type = TransactionType.EXPENSE.name, amountCents = 50_000L, categoryKey = "FOOD", accountId = "acc1", note = "Banquete Familiar Outlier", dateMillis = now)
        )
        val data = base.copy(transactions = manyTxs, selectedMonthKey = monthKey)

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

        composeRule.onNode(verticalScrollMatcher).performScrollToNode(hasTestTag("transactions_search_input"))
        composeRule.onNodeWithTag("transactions_search_input").performTextInput("Banquete")
        // Fase 2 / Tarea 2.3: the search field debounces the filter by 300ms —
        // advance the compose clock past the window before asserting results.
        composeRule.mainClock.advanceTimeBy(350)
        composeRule.waitForIdle()
        composeRule.onNode(verticalScrollMatcher).performScrollToNode(hasText("Banquete Familiar Outlier", substring = true))
        composeRule.onAllNodesWithText("Banquete Familiar Outlier", substring = true).assertCountEquals(1)
        composeRule.onAllNodesWithText("Desayuno normal", substring = true).assertCountEquals(0)

        // Clear search and test featured unusual expense chip (clear applies instantly)
        composeRule.onNode(verticalScrollMatcher).performScrollToNode(hasTestTag("transactions_search_input"))
        composeRule.onNodeWithTag("transactions_search_input").performTextReplacement("")
        composeRule.waitForIdle()
        composeRule.onNode(verticalScrollMatcher).performScrollToNode(hasTestTag("tx_featured_chip"))
        composeRule.onNodeWithTag("tx_featured_chip").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(verticalScrollMatcher).performScrollToNode(hasText("Banquete Familiar Outlier", substring = true))
        composeRule.onAllNodesWithText("Banquete Familiar Outlier", substring = true).assertCountEquals(1)
    }

    @Test
    fun transactionEditorSheet_threeTapKeypadAndSmartSuggestionSaves() {
        var savedCents: Long? = null
        var savedCategory: String? = null
        val acc = Account(id = "acc1", name = "Débito", type = AccountType.CHECKING.name, balanceCents = 100_000L)
        val history = listOf(
            TransactionRecord(
                id = "h1",
                type = TransactionType.EXPENSE.name,
                amountCents = 6_500L,
                categoryKey = "COFFEE",
                accountId = "acc1",
                note = "Starbucks"
            )
        )

        composeRule.setContent {
            CaudalTheme(darkTheme = false) {
                TransactionEditorSheet(
                    existing = null,
                    initialType = TransactionType.EXPENSE,
                    accounts = listOf(acc),
                    customCategories = emptyList(),
                    existingTags = emptyList(),
                    currencySymbol = "$",
                    historyTransactions = history,
                    onSave = { _, amountCents, categoryKey, _, _, _, _, _, _, _, _, _, _, _ ->
                        savedCents = amountCents
                        savedCategory = categoryKey
                    },
                    onDelete = null,
                    onDismiss = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("keypad_key_4").performScrollTo().performClick()
        composeRule.onNodeWithTag("keypad_key_5").performScrollTo().performClick()
        composeRule.onNodeWithText("$ 45", substring = true).assertIsDisplayed()

        composeRule.onNodeWithTag("tx_note_input").performScrollTo().performTextInput("Starbucks")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tx_smart_category_suggestion").performScrollTo().performClick()
        composeRule.onNodeWithTag("tx_save_button").performScrollTo().performClick()

        assertEquals(4_500L, savedCents)
        assertEquals("COFFEE", savedCategory)
    }

    @Test
    fun onboardingScreen_advancesSlidesAndCreatesBasicAccounts() {
        var createdBasics = false
        var finished = false

        composeRule.setContent {
            CaudalTheme(darkTheme = false) {
                OnboardingScreen(
                    hasAccounts = false,
                    onCreateBasicAccounts = { createdBasics = true },
                    onFinish = { finished = true }
                )
            }
        }

        composeRule.onNodeWithTag("onboarding_next_btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_next_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_create_basic_btn").assertIsDisplayed().performClick()

        assertTrue(createdBasics)
        assertTrue(finished)
    }

    @Test
    fun lockScreen_showsErrorOnWrongPinAndUnlocksOnValidPin() {
        var unlocked = false

        composeRule.setContent {
            CaudalTheme(darkTheme = false) {
                LockScreen(
                    biometricEnabled = false,
                    hasPin = true,
                    onVerifyPin = { it == "2580" },
                    onUnlocked = { unlocked = true },
                    onSignOutFallback = {}
                )
            }
        }

        // Enter wrong PIN 1234
        composeRule.onNodeWithTag("lock_key_1").performClick()
        composeRule.onNodeWithTag("lock_key_2").performClick()
        composeRule.onNodeWithTag("lock_key_3").performClick()
        composeRule.onNodeWithTag("lock_key_4").performClick()
        composeRule.onNodeWithTag("lock_pin_error").assertIsDisplayed()
        assertTrue(!unlocked)

        // Enter valid PIN 2580
        composeRule.onNodeWithTag("lock_key_2").performClick()
        composeRule.onNodeWithTag("lock_key_5").performClick()
        composeRule.onNodeWithTag("lock_key_8").performClick()
        composeRule.onNodeWithTag("lock_key_0").performClick()
        assertTrue(unlocked)
    }

    @Test
    fun analyticsScreen_displaysStructuredInsightsAndCharts() {
        val data = sampleData()
        val expectedInsightTag = "analytics_insight_card_${data.buildStructuredInsights("en").first().id}"

        composeRule.setContent {
            CaudalTheme(darkTheme = false) {
                AnalyticsScreen(
                    data = data,
                    onAddTransaction = {},
                    onExportCsv = {},
                    onExportPdf = {},
                    languageTag = "en"
                )
            }
        }

        composeRule.onNodeWithTag("analytics_export_csv_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("analytics_export_pdf_btn").assertIsDisplayed()

        composeRule.onNode(verticalScrollMatcher).performScrollToNode(hasTestTag(expectedInsightTag))
        composeRule.onNodeWithTag(expectedInsightTag).assertIsDisplayed()

        composeRule.onNode(verticalScrollMatcher).performScrollToNode(hasTestTag("analytics_cashflow_vico_chart"))
        composeRule.onNodeWithTag("analytics_cashflow_vico_chart").assertIsDisplayed()

        composeRule.onNode(verticalScrollMatcher).performScrollToNode(hasTestTag("analytics_savings_vico_chart"))
        composeRule.onNodeWithTag("analytics_savings_vico_chart").assertIsDisplayed()
    }

    @Test
    fun localization_resolvesSpanishEnglishPortugueseStrings() {
        val baseContext = ApplicationProvider.getApplicationContext<Context>()

        fun localizedString(lang: String, resId: Int): String {
            val config = Configuration(baseContext.resources.configuration)
            config.setLocale(Locale.forLanguageTag(lang))
            return baseContext.createConfigurationContext(config).getString(resId)
        }

        val esNav = localizedString("es", R.string.nav_transactions)
        val enNav = localizedString("en", R.string.nav_transactions)
        val ptNav = localizedString("pt", R.string.nav_transactions)

        assertNotEquals(esNav, enNav)
        assertNotEquals(esNav, ptNav)
        assertNotEquals(enNav, ptNav)

        assertEquals("Movimientos", esNav)
        assertEquals("Activity", enNav)
        assertEquals("Lançamentos", ptNav)

        assertNotEquals(localizedString("es", R.string.settings_language), localizedString("en", R.string.settings_language))
        assertNotEquals(localizedString("en", R.string.analytics_insights_title), localizedString("pt", R.string.analytics_insights_title))
    }

    @Test
    fun wcagContrast_meetsMinimumAAOnLightAndDarkPalettes() {
        fun ratio(fg: androidx.compose.ui.graphics.Color, bg: androidx.compose.ui.graphics.Color): Double =
            ColorUtils.calculateContrast(fg.toArgb(), bg.toArgb())

        // Light palette semantic & neutral text pairs (>= 4.5:1 WCAG 2.1 AA)
        assertTrue(ratio(IncomeGreen, IvoryBackground) >= 4.5)
        assertTrue(ratio(IncomeGreen, CardSurfaceLight) >= 4.5)
        assertTrue(ratio(IncomeGreen, IncomeGreenContainer) >= 4.5)
        assertTrue(ratio(WarningAmber, CardSurfaceLight) >= 4.5)
        assertTrue(ratio(WarningAmber, WarningAmberContainer) >= 4.5)
        assertTrue(ratio(ExpenseCoral, CardSurfaceLight) >= 4.5)
        assertTrue(ratio(ExpenseCoral, ExpenseCoralContainer) >= 4.5)
        assertTrue(ratio(InkMuted, IvoryBackground) >= 4.5)

        // Dark palette semantic & neutral text pairs (>= 4.5:1 WCAG 2.1 AA)
        assertTrue(ratio(IncomeGreenDark, PineBackground) >= 4.5)
        assertTrue(ratio(IncomeGreenDark, CardSurfaceDark) >= 4.5)
        assertTrue(ratio(ExpenseCoralDark, PineBackground) >= 4.5)
        assertTrue(ratio(ExpenseCoralDark, CardSurfaceDark) >= 4.5)
        assertTrue(ratio(WarningAmberDark, PineBackground) >= 4.5)
        assertTrue(ratio(WarningAmberDark, CardSurfaceDark) >= 4.5)
        assertTrue(ratio(InkIvory, PineBackground) >= 4.5)
        assertTrue(ratio(InkMutedDark, CardSurfaceDark) >= 4.5)
    }
}
