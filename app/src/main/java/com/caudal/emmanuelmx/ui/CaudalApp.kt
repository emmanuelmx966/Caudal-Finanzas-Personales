package com.caudal.emmanuelmx.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.caudal.emmanuelmx.R
import com.caudal.emmanuelmx.data.Account
import com.caudal.emmanuelmx.data.Budget
import com.caudal.emmanuelmx.data.Debt
import com.caudal.emmanuelmx.data.ExportImportUtils
import com.caudal.emmanuelmx.data.LocalSecuritySettings
import com.caudal.emmanuelmx.data.ParsedCsvRow
import com.caudal.emmanuelmx.data.RecurringBill
import com.caudal.emmanuelmx.data.SavingsGoal
import com.caudal.emmanuelmx.data.ThemeMode
import com.caudal.emmanuelmx.data.TransactionRecord
import com.caudal.emmanuelmx.data.TransactionType
import com.caudal.emmanuelmx.data.UiState
import com.caudal.emmanuelmx.data.signOut
import com.caudal.emmanuelmx.ui.components.DashboardSkeletonLoader
import com.caudal.emmanuelmx.ui.components.GoalConfettiOverlay
import com.caudal.emmanuelmx.ui.screens.AccountsScreen
import com.caudal.emmanuelmx.ui.screens.AnalyticsScreen
import com.caudal.emmanuelmx.ui.screens.CashFlowCalendarScreen
import com.caudal.emmanuelmx.ui.screens.OnboardingScreen
import com.caudal.emmanuelmx.ui.screens.OverviewScreen
import com.caudal.emmanuelmx.ui.screens.PlanScreen
import com.caudal.emmanuelmx.ui.screens.TransactionsScreen
import com.caudal.emmanuelmx.ui.sheets.AccountEditorSheet
import com.caudal.emmanuelmx.ui.sheets.BudgetEditorSheet
import com.caudal.emmanuelmx.ui.sheets.CsvImportSheet
import com.caudal.emmanuelmx.ui.sheets.CustomCategoryEditorSheet
import com.caudal.emmanuelmx.ui.sheets.DebtEditorSheet
import com.caudal.emmanuelmx.ui.sheets.EnvelopeTransferSheet
import com.caudal.emmanuelmx.ui.sheets.GoalEditorSheet
import com.caudal.emmanuelmx.ui.sheets.PinSetupDialog
import com.caudal.emmanuelmx.ui.sheets.ProfileSettingsSheet
import com.caudal.emmanuelmx.ui.sheets.QuickAmountActionSheet
import com.caudal.emmanuelmx.ui.sheets.RecurringEditorSheet
import com.caudal.emmanuelmx.ui.sheets.TransactionEditorSheet
import kotlinx.coroutines.launch

private object Routes {
    const val OVERVIEW = "overview"
    const val TRANSACTIONS = "transactions"
    const val PLAN = "plan"
    const val ACCOUNTS = "accounts"
    const val ANALYTICS = "analytics"
    const val CALENDAR = "calendar"
}

private data class NavDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val TopDestinations = listOf(
    NavDestination(Routes.OVERVIEW, R.string.nav_overview, Icons.Rounded.Home, Icons.Outlined.Home),
    NavDestination(Routes.TRANSACTIONS, R.string.nav_transactions, Icons.Rounded.ReceiptLong, Icons.Outlined.ReceiptLong),
    NavDestination(Routes.PLAN, R.string.nav_plan, Icons.Rounded.CalendarMonth, Icons.Outlined.CalendarMonth),
    NavDestination(Routes.ACCOUNTS, R.string.nav_accounts, Icons.Rounded.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet),
    NavDestination(Routes.ANALYTICS, R.string.nav_analytics, Icons.Rounded.Analytics, Icons.Outlined.Analytics)
)

private sealed interface ActiveSheet {
    data class Transaction(val existing: TransactionRecord?, val initialType: TransactionType) : ActiveSheet
    data class AccountEdit(val existing: Account?) : ActiveSheet
    data class BudgetEdit(val existing: Budget?) : ActiveSheet
    data object EnvelopeTransfer : ActiveSheet
    data class RecurringEdit(val existing: RecurringBill?) : ActiveSheet
    data class GoalEdit(val existing: SavingsGoal?) : ActiveSheet
    data class GoalContribute(val goal: SavingsGoal) : ActiveSheet
    data class DebtEdit(val existing: Debt?) : ActiveSheet
    data class DebtPay(val debt: Debt) : ActiveSheet
    data object CustomCategories : ActiveSheet
    data class CsvImport(val rows: List<ParsedCsvRow>) : ActiveSheet
    data object PinSetup : ActiveSheet
    data object Profile : ActiveSheet
}

@Composable
fun CaudalApp(
    viewModel: FinanceViewModel,
    securitySettings: LocalSecuritySettings,
    onThemeModeChanged: (ThemeMode) -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onSavePin: (String) -> Unit,
    onRemovePin: () -> Unit,
    onUpdateAutoLockMinutes: (Int) -> Unit,
    onToggleFlagSecure: (Boolean) -> Unit,
    onUpdateFontScale: (String) -> Unit,
    onCompleteOnboarding: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var showConfetti by remember { mutableStateOf(false) }
    var confettiKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is FeedbackEvent.Message -> {
                    if (event.haptic) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    snackbarHostState.showSnackbar(event.text)
                }
                is FeedbackEvent.UndoDelete -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    val res = snackbarHostState.showSnackbar(
                        message = event.text,
                        actionLabel = "Deshacer",
                        duration = SnackbarDuration.Long
                    )
                    if (res == SnackbarResult.ActionPerformed) {
                        viewModel.restoreTransaction(event.tx)
                    }
                }
                is FeedbackEvent.GoalCompleted -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    confettiKey++
                    showConfetti = true
                    snackbarHostState.showSnackbar("¡Meta completada: ${event.goalName}! 🎉")
                }
            }
        }
    }

    when (val state = uiState) {
        is UiState.Loading -> {
            DashboardSkeletonLoader(
                modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
            )
        }

        is UiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "No pudimos cargar tus datos",
                        style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        is UiState.Success -> {
            val data = state.data
            LaunchedEffect(data.themeMode) {
                onThemeModeChanged(data.themeMode)
            }

            if (!securitySettings.onboardingCompleted) {
                OnboardingScreen(
                    hasAccounts = data.accounts.isNotEmpty(),
                    onCreateBasicAccounts = { viewModel.createBasicAccounts() },
                    onFinish = onCompleteOnboarding
                )
                return
            }

            val navController = rememberNavController()
            val backStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = backStackEntry?.destination?.route ?: Routes.OVERVIEW
            var activeSheet by remember { mutableStateOf<ActiveSheet?>(null) }

            val csvPickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                    }.onSuccess { content ->
                        val parsed = ExportImportUtils.parseCsvForImport(content, data.activeTransactions)
                        if (parsed.isEmpty()) {
                            scope.launch { snackbarHostState.showSnackbar("No se encontraron filas válidas en el CSV.") }
                        } else {
                            activeSheet = ActiveSheet.CsvImport(parsed)
                        }
                    }.onFailure {
                        scope.launch { snackbarHostState.showSnackbar("No se pudo leer el archivo CSV.") }
                    }
                }
            }

            val navigateTo: (String) -> Unit = { route ->
                navController.navigate(route) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useRail = maxWidth >= 600.dp

                    Scaffold(
                        containerColor = MaterialTheme.colorScheme.background,
                        contentWindowInsets = WindowInsets.safeDrawing,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        bottomBar = {
                            if (!useRail) {
                                Column {
                                    HorizontalDivider(
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                    )
                                    NavigationBar(
                                        windowInsets = WindowInsets.navigationBars,
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                        tonalElevation = 0.dp
                                    ) {
                                        TopDestinations.forEach { dest ->
                                            val selected = currentRoute == dest.route
                                            NavigationBarItem(
                                                selected = selected,
                                                onClick = { navigateTo(dest.route) },
                                                icon = {
                                                    Icon(
                                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                        contentDescription = stringResource(dest.labelRes)
                                                    )
                                                },
                                                label = { Text(stringResource(dest.labelRes), maxLines = 1) },
                                                colors = NavigationBarItemDefaults.colors(
                                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                                ),
                                                modifier = Modifier.testTag("nav_${dest.route}")
                                            )
                                        }
                                    }
                                }
                            }
                        },
                        floatingActionButton = {
                            if (currentRoute == Routes.OVERVIEW) {
                                ExtendedFloatingActionButton(
                                    onClick = {
                                        activeSheet = ActiveSheet.Transaction(null, TransactionType.EXPENSE)
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = null
                                        )
                                    },
                                    text = { Text("Registrar", style = MaterialTheme.typography.labelLarge) },
                                    shape = CircleShape,
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.testTag("fab_add_transaction")
                                )
                            } else if (currentRoute != Routes.ANALYTICS && currentRoute != Routes.CALENDAR) {
                                FloatingActionButton(
                                    onClick = {
                                        activeSheet = ActiveSheet.Transaction(null, TransactionType.EXPENSE)
                                    },
                                    shape = CircleShape,
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.testTag("fab_add_transaction")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = stringResource(R.string.cd_add_transaction)
                                    )
                                }
                            }
                        }
                    ) { innerPadding ->
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            if (useRail) {
                                NavigationRail(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    modifier = Modifier.fillMaxHeight()
                                ) {
                                    Spacer(Modifier.height(12.dp))
                                    TopDestinations.forEach { dest ->
                                        val selected = currentRoute == dest.route
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = { navigateTo(dest.route) },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                    contentDescription = stringResource(dest.labelRes)
                                                )
                                            },
                                            label = { Text(stringResource(dest.labelRes)) },
                                            colors = NavigationRailItemDefaults.colors(
                                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                                indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        )
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                NavHost(
                                    navController = navController,
                                    startDestination = Routes.OVERVIEW,
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .widthIn(max = 760.dp)
                                ) {
                                    composable(Routes.OVERVIEW) {
                                        OverviewScreen(
                                            data = data,
                                            onToggleHideBalances = { viewModel.toggleHideBalances(data.hideBalances) },
                                            onOpenProfile = { activeSheet = ActiveSheet.Profile },
                                            onQuickAddTransaction = { type ->
                                                activeSheet = ActiveSheet.Transaction(null, type)
                                            },
                                            onAddGoal = { activeSheet = ActiveSheet.GoalEdit(null) },
                                            onAddAccount = { activeSheet = ActiveSheet.AccountEdit(null) },
                                            onCreateBasicAccounts = { viewModel.createBasicAccounts() },
                                            onEditAccount = { activeSheet = ActiveSheet.AccountEdit(it) },
                                            onEditTransaction = { activeSheet = ActiveSheet.Transaction(it, it.transactionType) },
                                            onPayRecurring = { viewModel.payRecurring(it) },
                                            onNavigateToTransactions = { navigateTo(Routes.TRANSACTIONS) },
                                            onNavigateToAccounts = { navigateTo(Routes.ACCOUNTS) },
                                            onNavigateToPlan = { navigateTo(Routes.PLAN) },
                                            onNavigateToCalendar = { navController.navigate(Routes.CALENDAR) }
                                        )
                                    }

                                    composable(Routes.CALENDAR) {
                                        CashFlowCalendarScreen(
                                            data = data,
                                            onShiftMonth = { viewModel.shiftMonth(it) },
                                            onBack = { navController.popBackStack() },
                                            onPayRecurring = { viewModel.payRecurring(it) },
                                            onTransactionClick = { activeSheet = ActiveSheet.Transaction(it, it.transactionType) }
                                        )
                                    }

                                    composable(Routes.TRANSACTIONS) {
                                        TransactionsScreen(
                                            data = data,
                                            onPreviousMonth = { viewModel.shiftMonth(-1) },
                                            onNextMonth = { viewModel.shiftMonth(1) },
                                            onResetMonth = { viewModel.selectCurrentMonth() },
                                            onAddTransaction = { activeSheet = ActiveSheet.Transaction(null, TransactionType.EXPENSE) },
                                            onEditTransaction = { activeSheet = ActiveSheet.Transaction(it, it.transactionType) },
                                            onRestoreTransaction = { viewModel.restoreTransaction(it) },
                                            onPermanentDeleteTransaction = { viewModel.permanentlyDeleteTransaction(it) },
                                            onOpenProfile = { activeSheet = ActiveSheet.Profile }
                                        )
                                    }

                                    composable(Routes.PLAN) {
                                        PlanScreen(
                                            data = data,
                                            onPreviousMonth = { viewModel.shiftMonth(-1) },
                                            onNextMonth = { viewModel.shiftMonth(1) },
                                            onResetMonth = { viewModel.selectCurrentMonth() },
                                            onAddBudget = { activeSheet = ActiveSheet.BudgetEdit(null) },
                                            onEditBudget = { activeSheet = ActiveSheet.BudgetEdit(it) },
                                            onOpenEnvelopeTransfer = { activeSheet = ActiveSheet.EnvelopeTransfer },
                                            onAddRecurring = { activeSheet = ActiveSheet.RecurringEdit(null) },
                                            onEditRecurring = { activeSheet = ActiveSheet.RecurringEdit(it) },
                                            onPayRecurring = { viewModel.payRecurring(it) },
                                            onToggleRecurringUnused = { viewModel.toggleRecurringUnused(it) },
                                            onOpenProfile = { activeSheet = ActiveSheet.Profile }
                                        )
                                    }

                                    composable(Routes.ACCOUNTS) {
                                        AccountsScreen(
                                            data = data,
                                            onAddAccount = { activeSheet = ActiveSheet.AccountEdit(null) },
                                            onEditAccount = { activeSheet = ActiveSheet.AccountEdit(it) },
                                            onRestoreAccount = { viewModel.setAccountArchived(it.id, false) },
                                            onCreateBasicAccounts = { viewModel.createBasicAccounts() },
                                            onAddGoal = { activeSheet = ActiveSheet.GoalEdit(null) },
                                            onEditGoal = { activeSheet = ActiveSheet.GoalEdit(it) },
                                            onContributeGoal = { activeSheet = ActiveSheet.GoalContribute(it) },
                                            onAddDebt = { activeSheet = ActiveSheet.DebtEdit(null) },
                                            onEditDebt = { activeSheet = ActiveSheet.DebtEdit(it) },
                                            onPayDebt = { activeSheet = ActiveSheet.DebtPay(it) },
                                            onOpenProfile = { activeSheet = ActiveSheet.Profile }
                                        )
                                    }

                                    composable(Routes.ANALYTICS) {
                                        AnalyticsScreen(
                                            data = data,
                                            onAddTransaction = { activeSheet = ActiveSheet.Transaction(null, TransactionType.EXPENSE) },
                                            onExportCsv = {
                                                ExportImportUtils.exportTransactionsCsv(context, data).onFailure {
                                                    scope.launch { snackbarHostState.showSnackbar("No se pudo exportar CSV.") }
                                                }
                                            },
                                            onExportPdf = {
                                                ExportImportUtils.exportExecutivePdf(context, data).onFailure {
                                                    scope.launch { snackbarHostState.showSnackbar("No se pudo generar el PDF.") }
                                                }
                                            },
                                            onOpenProfile = { activeSheet = ActiveSheet.Profile }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (showConfetti) {
                    GoalConfettiOverlay(
                        triggerKey = confettiKey,
                        onFinished = { showConfetti = false }
                    )
                }
            }

            // Modal Sheets Orchestration
            when (val sheet = activeSheet) {
                is ActiveSheet.Transaction -> {
                    TransactionEditorSheet(
                        existing = sheet.existing,
                        initialType = sheet.initialType,
                        accounts = data.activeAccounts,
                        customCategories = data.customCategories,
                        existingTags = data.allAvailableTags,
                        currencySymbol = data.currencySymbol,
                        isBusy = isBusy,
                        onSave = { type, amountCents, categoryKey, accountId, toAccountId, note, dateMillis, feeCents, subcategory, tags, clientReqId ->
                            viewModel.saveTransaction(
                                sheet.existing, type, amountCents, categoryKey, accountId, toAccountId,
                                note, dateMillis, feeCents, subcategory, tags, clientReqId
                            )
                            activeSheet = null
                        },
                        onDelete = sheet.existing?.let { tx ->
                            {
                                viewModel.softDeleteTransactionWithUndo(tx)
                                activeSheet = null
                            }
                        },
                        onDismiss = { activeSheet = null }
                    )
                }

                is ActiveSheet.AccountEdit -> {
                    val hasTx = sheet.existing?.let { data.hasTransactionsForAccount(it.id) } ?: false
                    AccountEditorSheet(
                        existing = sheet.existing,
                        hasTransactions = hasTx,
                        goals = data.goals,
                        currencySymbol = data.currencySymbol,
                        onSave = { name, type, balanceCents, creditLimitCents, colorHex, iconKey, included, refNum, stmtDay, payDay, invKind, linkedGoal ->
                            viewModel.saveAccount(
                                sheet.existing?.id, name, type, balanceCents, creditLimitCents, colorHex,
                                iconKey, included, refNum, stmtDay, payDay, invKind, linkedGoal
                            )
                            activeSheet = null
                        },
                        onToggleArchive = sheet.existing?.let { acc ->
                            { archive ->
                                viewModel.setAccountArchived(acc.id, archive)
                                activeSheet = null
                            }
                        },
                        onDelete = sheet.existing?.let { acc ->
                            {
                                viewModel.deleteAccount(acc.id)
                                activeSheet = null
                            }
                        },
                        onDismiss = { activeSheet = null }
                    )
                }

                is ActiveSheet.BudgetEdit -> {
                    BudgetEditorSheet(
                        existing = sheet.existing,
                        monthKey = sheet.existing?.monthKey ?: data.selectedMonthKey,
                        customCategories = data.customCategories,
                        currencySymbol = data.currencySymbol,
                        onSave = { categoryKey, limitCents, thresholdPct, rollover ->
                            viewModel.saveBudget(
                                sheet.existing?.id, categoryKey, limitCents,
                                sheet.existing?.monthKey ?: data.selectedMonthKey, thresholdPct, rollover
                            )
                            activeSheet = null
                        },
                        onDelete = sheet.existing?.let { b ->
                            {
                                viewModel.deleteBudget(b.id)
                                activeSheet = null
                            }
                        },
                        onDismiss = { activeSheet = null }
                    )
                }

                ActiveSheet.EnvelopeTransfer -> {
                    EnvelopeTransferSheet(
                        data = data,
                        onDismiss = { activeSheet = null },
                        onTransfer = { from, to, amountCents ->
                            viewModel.transferBetweenBudgets(from, to, amountCents)
                        }
                    )
                }

                is ActiveSheet.RecurringEdit -> {
                    RecurringEditorSheet(
                        existing = sheet.existing,
                        accounts = data.activeAccounts,
                        customCategories = data.customCategories,
                        currencySymbol = data.currencySymbol,
                        onSave = { title, type, amountCents, categoryKey, accountId, freq, nextDue, active, unused ->
                            viewModel.saveRecurring(
                                sheet.existing?.id, title, type, amountCents, categoryKey,
                                accountId, freq, nextDue, active, unused
                            )
                            activeSheet = null
                        },
                        onDelete = sheet.existing?.let { r ->
                            {
                                viewModel.deleteRecurring(r.id)
                                activeSheet = null
                            }
                        },
                        onDismiss = { activeSheet = null }
                    )
                }

                is ActiveSheet.GoalEdit -> {
                    GoalEditorSheet(
                        existing = sheet.existing,
                        accounts = data.activeAccounts,
                        currencySymbol = data.currencySymbol,
                        onSave = { name, target, current, date, color, icon, accountId, priority ->
                            viewModel.saveGoal(sheet.existing?.id, name, target, current, date, color, icon, accountId, priority)
                            activeSheet = null
                        },
                        onDelete = sheet.existing?.let { g ->
                            {
                                viewModel.deleteGoal(g.id)
                                activeSheet = null
                            }
                        },
                        onDismiss = { activeSheet = null }
                    )
                }

                is ActiveSheet.GoalContribute -> {
                    QuickAmountActionSheet(
                        title = "Aportar a ${sheet.goal.name}",
                        subtitle = "Opcionalmente descuenta el aporte de una cuenta y crea el movimiento.",
                        confirmLabel = "Confirmar aporte",
                        accounts = data.activeAccounts,
                        currencySymbol = data.currencySymbol,
                        accountLabel = "Cuenta de origen",
                        onConfirm = { amount, accountId ->
                            viewModel.contributeToGoal(sheet.goal, amount, accountId)
                            activeSheet = null
                        },
                        onDismiss = { activeSheet = null }
                    )
                }

                is ActiveSheet.DebtEdit -> {
                    DebtEditorSheet(
                        existing = sheet.existing,
                        currencySymbol = data.currencySymbol,
                        onSave = { name, dir, total, remaining, interest, intType, minPay, dueDay, counterparty ->
                            viewModel.saveDebt(sheet.existing?.id, name, dir, total, remaining, interest, intType, minPay, dueDay, counterparty)
                            activeSheet = null
                        },
                        onDelete = sheet.existing?.let { d ->
                            {
                                viewModel.deleteDebt(d.id)
                                activeSheet = null
                            }
                        },
                        onDismiss = { activeSheet = null }
                    )
                }

                is ActiveSheet.DebtPay -> {
                    QuickAmountActionSheet(
                        title = "Registrar abono: ${sheet.debt.name}",
                        subtitle = "Opcionalmente refleja este abono en una de tus cuentas.",
                        confirmLabel = "Confirmar abono",
                        accounts = data.activeAccounts,
                        currencySymbol = data.currencySymbol,
                        accountLabel = "Cuenta vinculada",
                        onConfirm = { amount, accountId ->
                            viewModel.recordDebtPayment(sheet.debt, amount, accountId)
                            activeSheet = null
                        },
                        onDismiss = { activeSheet = null }
                    )
                }

                ActiveSheet.CustomCategories -> {
                    CustomCategoryEditorSheet(
                        customCategories = data.customCategories,
                        onDismiss = { activeSheet = null },
                        onSave = { id, name, type, colorHex, iconKey, subcategories ->
                            viewModel.saveCustomCategory(id, name, type, colorHex, iconKey, subcategories)
                        },
                        onDelete = { viewModel.deleteCustomCategory(it) }
                    )
                }

                is ActiveSheet.CsvImport -> {
                    CsvImportSheet(
                        rows = sheet.rows,
                        accounts = data.activeAccounts,
                        currencySymbol = data.currencySymbol,
                        onDismiss = { activeSheet = null },
                        onConfirmImport = { accountId, rows ->
                            viewModel.importCsvRows(accountId, rows)
                        }
                    )
                }

                ActiveSheet.PinSetup -> {
                    PinSetupDialog(
                        hasExistingPin = securitySettings.hasPin,
                        onDismiss = { activeSheet = null },
                        onSavePin = { onSavePin(it) },
                        onRemovePin = { onRemovePin() }
                    )
                }

                ActiveSheet.Profile -> {
                    ProfileSettingsSheet(
                        profile = data.profile,
                        securitySettings = securitySettings,
                        onUpdateDisplayName = { viewModel.updateDisplayName(it) },
                        onUpdateCurrency = { viewModel.updateCurrency(it) },
                        onUpdateTheme = {
                            viewModel.updateThemeMode(it)
                            onThemeModeChanged(it)
                        },
                        onUpdateDateFormat = { viewModel.updateDateFormat(it) },
                        onUpdateFirstDay = { viewModel.updateFirstDay(it) },
                        onUpdateSavingsGoalPct = { viewModel.updateSavingsGoalPct(it) },
                        onUpdateFontScale = onUpdateFontScale,
                        onToggleBiometric = onToggleBiometric,
                        onOpenPinSetup = { activeSheet = ActiveSheet.PinSetup },
                        onUpdateAutoLockMinutes = onUpdateAutoLockMinutes,
                        onToggleFlagSecure = onToggleFlagSecure,
                        onOpenCustomCategories = { activeSheet = ActiveSheet.CustomCategories },
                        onExportCsv = {
                            ExportImportUtils.exportTransactionsCsv(context, data).onFailure {
                                scope.launch { snackbarHostState.showSnackbar("No se pudo exportar CSV.") }
                            }
                        },
                        onExportPdf = {
                            ExportImportUtils.exportExecutivePdf(context, data).onFailure {
                                scope.launch { snackbarHostState.showSnackbar("No se pudo generar el PDF.") }
                            }
                        },
                        onExportJsonBackup = {
                            ExportImportUtils.exportFullBackupJson(context, data).onFailure {
                                scope.launch { snackbarHostState.showSnackbar("No se pudo exportar el respaldo JSON.") }
                            }
                        },
                        onImportCsv = {
                            csvPickerLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain"))
                        },
                        onShareReport = {
                            val sendIntent = Intent().apply {
                                action = Intent.ACTION_SEND
                                putExtra(Intent.EXTRA_TEXT, data.buildShareReportText())
                                type = "text/plain"
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Compartir reporte financiero"))
                        },
                        onDeleteAllData = { viewModel.deleteAllUserData() },
                        onSignOut = {
                            signOut(credentialManager = credentialManager, scope = scope)
                        },
                        onDismiss = { activeSheet = null }
                    )
                }

                null -> Unit
            }
        }
    }
}
