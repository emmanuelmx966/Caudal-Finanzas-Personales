package com.example.ui

import android.content.Intent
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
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
import com.example.R
import com.example.data.Account
import com.example.data.Budget
import com.example.data.Debt
import com.example.data.RecurringBill
import com.example.data.SavingsGoal
import com.example.data.ThemeMode
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.data.UiState
import com.example.data.signOut
import com.example.ui.screens.AccountsScreen
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.OverviewScreen
import com.example.ui.screens.PlanScreen
import com.example.ui.screens.TransactionsScreen
import com.example.ui.sheets.AccountEditorSheet
import com.example.ui.sheets.BudgetEditorSheet
import com.example.ui.sheets.DebtEditorSheet
import com.example.ui.sheets.GoalEditorSheet
import com.example.ui.sheets.ProfileSettingsSheet
import com.example.ui.sheets.QuickAmountActionSheet
import com.example.ui.sheets.RecurringEditorSheet
import com.example.ui.sheets.TransactionEditorSheet

private object Routes {
    const val OVERVIEW = "overview"
    const val TRANSACTIONS = "transactions"
    const val PLAN = "plan"
    const val ACCOUNTS = "accounts"
    const val ANALYTICS = "analytics"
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
    data class RecurringEdit(val existing: RecurringBill?) : ActiveSheet
    data class GoalEdit(val existing: SavingsGoal?) : ActiveSheet
    data class GoalContribute(val goal: SavingsGoal) : ActiveSheet
    data class DebtEdit(val existing: Debt?) : ActiveSheet
    data class DebtPay(val debt: Debt) : ActiveSheet
    data object Profile : ActiveSheet
}

@Composable
fun CaudalApp(
    viewModel: FinanceViewModel,
    onThemeModeChanged: (ThemeMode) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    when (val state = uiState) {
        is UiState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "Sincronizando tus finanzas…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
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

            val navController = rememberNavController()
            val backStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = backStackEntry?.destination?.route ?: Routes.OVERVIEW
            var activeSheet by remember { mutableStateOf<ActiveSheet?>(null) }

            val navigateTo: (String) -> Unit = { route ->
                navController.navigate(route) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp

                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        if (!useRail) {
                            NavigationBar(
                                windowInsets = WindowInsets.navigationBars,
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                tonalElevation = 4.dp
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
                                        modifier = Modifier.testTag("nav_${dest.route}")
                                    )
                                }
                            }
                        }
                    },
                    floatingActionButton = {
                        if (currentRoute != Routes.ANALYTICS) {
                            FloatingActionButton(
                                onClick = {
                                    activeSheet = ActiveSheet.Transaction(null, TransactionType.EXPENSE)
                                },
                                shape = RoundedCornerShape(18.dp),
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
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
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
                                        label = { Text(stringResource(dest.labelRes)) }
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
                                        onNavigateToPlan = { navigateTo(Routes.PLAN) }
                                    )
                                }

                                composable(Routes.TRANSACTIONS) {
                                    TransactionsScreen(
                                        data = data,
                                        onPreviousMonth = { viewModel.shiftMonth(-1) },
                                        onNextMonth = { viewModel.shiftMonth(1) },
                                        onResetMonth = { viewModel.selectCurrentMonth() },
                                        onAddTransaction = { activeSheet = ActiveSheet.Transaction(null, TransactionType.EXPENSE) },
                                        onEditTransaction = { activeSheet = ActiveSheet.Transaction(it, it.transactionType) }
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
                                        onAddRecurring = { activeSheet = ActiveSheet.RecurringEdit(null) },
                                        onEditRecurring = { activeSheet = ActiveSheet.RecurringEdit(it) },
                                        onPayRecurring = { viewModel.payRecurring(it) }
                                    )
                                }

                                composable(Routes.ACCOUNTS) {
                                    AccountsScreen(
                                        data = data,
                                        onAddAccount = { activeSheet = ActiveSheet.AccountEdit(null) },
                                        onEditAccount = { activeSheet = ActiveSheet.AccountEdit(it) },
                                        onCreateBasicAccounts = { viewModel.createBasicAccounts() },
                                        onAddGoal = { activeSheet = ActiveSheet.GoalEdit(null) },
                                        onEditGoal = { activeSheet = ActiveSheet.GoalEdit(it) },
                                        onContributeGoal = { activeSheet = ActiveSheet.GoalContribute(it) },
                                        onAddDebt = { activeSheet = ActiveSheet.DebtEdit(null) },
                                        onEditDebt = { activeSheet = ActiveSheet.DebtEdit(it) },
                                        onPayDebt = { activeSheet = ActiveSheet.DebtPay(it) }
                                    )
                                }

                                composable(Routes.ANALYTICS) {
                                    AnalyticsScreen(
                                        data = data,
                                        onAddTransaction = { activeSheet = ActiveSheet.Transaction(null, TransactionType.EXPENSE) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Modal Sheets Orchestration
            when (val sheet = activeSheet) {
                is ActiveSheet.Transaction -> {
                    TransactionEditorSheet(
                        existing = sheet.existing,
                        initialType = sheet.initialType,
                        accounts = data.accounts,
                        currencySymbol = data.currencySymbol,
                        onSave = { type, amountCents, categoryKey, accountId, toAccountId, note, dateMillis ->
                            viewModel.saveTransaction(sheet.existing, type, amountCents, categoryKey, accountId, toAccountId, note, dateMillis)
                            activeSheet = null
                        },
                        onDelete = sheet.existing?.let { tx ->
                            {
                                viewModel.deleteTransaction(tx)
                                activeSheet = null
                            }
                        },
                        onDismiss = { activeSheet = null }
                    )
                }

                is ActiveSheet.AccountEdit -> {
                    AccountEditorSheet(
                        existing = sheet.existing,
                        currencySymbol = data.currencySymbol,
                        onSave = { name, type, balanceCents, creditLimitCents, colorHex, iconKey, included ->
                            viewModel.saveAccount(sheet.existing?.id, name, type, balanceCents, creditLimitCents, colorHex, iconKey, included)
                            activeSheet = null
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
                        currencySymbol = data.currencySymbol,
                        onSave = { categoryKey, limitCents, thresholdPct ->
                            viewModel.saveBudget(sheet.existing?.id, categoryKey, limitCents, sheet.existing?.monthKey ?: data.selectedMonthKey, thresholdPct)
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

                is ActiveSheet.RecurringEdit -> {
                    RecurringEditorSheet(
                        existing = sheet.existing,
                        accounts = data.accounts,
                        currencySymbol = data.currencySymbol,
                        onSave = { title, type, amountCents, categoryKey, accountId, freq, nextDue, active ->
                            viewModel.saveRecurring(sheet.existing?.id, title, type, amountCents, categoryKey, accountId, freq, nextDue, active)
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
                        currencySymbol = data.currencySymbol,
                        onSave = { name, target, current, date, color, icon ->
                            viewModel.saveGoal(sheet.existing?.id, name, target, current, date, color, icon)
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
                        accounts = data.accounts,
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
                        onSave = { name, dir, total, remaining, interest, minPay, dueDay, counterparty ->
                            viewModel.saveDebt(sheet.existing?.id, name, dir, total, remaining, interest, minPay, dueDay, counterparty)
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
                        accounts = data.accounts,
                        currencySymbol = data.currencySymbol,
                        accountLabel = "Cuenta vinculada",
                        onConfirm = { amount, accountId ->
                            viewModel.recordDebtPayment(sheet.debt, amount, accountId)
                            activeSheet = null
                        },
                        onDismiss = { activeSheet = null }
                    )
                }

                ActiveSheet.Profile -> {
                    ProfileSettingsSheet(
                        profile = data.profile,
                        onUpdateCurrency = { viewModel.updateCurrency(it) },
                        onUpdateTheme = {
                            viewModel.updateThemeMode(it)
                            onThemeModeChanged(it)
                        },
                        onShareReport = {
                            val sendIntent = Intent().apply {
                                action = Intent.ACTION_SEND
                                putExtra(Intent.EXTRA_TEXT, data.buildShareReportText())
                                type = "text/plain"
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Compartir reporte financiero"))
                        },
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
