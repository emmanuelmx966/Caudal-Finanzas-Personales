package com.caudal.emmanuelmx.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.core.content.ContextCompat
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
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Sync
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.caudal.emmanuelmx.domain.ParsedStatementResult
import com.caudal.emmanuelmx.notifications.NotificationPreferences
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
import com.caudal.emmanuelmx.ui.sheets.DriveRestoreSheet
import com.caudal.emmanuelmx.ui.sheets.EncryptedBackupDialog
import com.caudal.emmanuelmx.ui.sheets.EnvelopeTransferSheet
import com.caudal.emmanuelmx.ui.sheets.GoalEditorSheet
import com.caudal.emmanuelmx.ui.sheets.PinSetupDialog
import com.caudal.emmanuelmx.ui.sheets.ProfileSettingsSheet
import com.caudal.emmanuelmx.ui.sheets.QuickAmountActionSheet
import com.caudal.emmanuelmx.ui.sheets.RecurringEditorSheet
import com.caudal.emmanuelmx.ui.sheets.TransactionEditorSheet
import com.caudal.emmanuelmx.ui.viewmodel.AccountsViewModel
import com.caudal.emmanuelmx.ui.viewmodel.DashboardViewModel
import com.caudal.emmanuelmx.ui.viewmodel.PlanningViewModel
import com.caudal.emmanuelmx.ui.viewmodel.SettingsViewModel
import com.caudal.emmanuelmx.ui.viewmodel.TransactionsViewModel
import kotlinx.coroutines.Dispatchers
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

private enum class PendingDriveAction { BACKUP, RESTORE }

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
    data class CsvImport(val result: ParsedStatementResult) : ActiveSheet
    data object PinSetup : ActiveSheet
    data object Profile : ActiveSheet
    data class EncryptedDriveUpload(val accessToken: String) : ActiveSheet
    data class DriveRestore(val accessToken: String) : ActiveSheet
    data object ExportEncryptedLocal : ActiveSheet
    data class ImportEncryptedLocal(val envelopeJson: String) : ActiveSheet
}

@Composable
fun CaudalApp(
    dashboardViewModel: DashboardViewModel,
    transactionsViewModel: TransactionsViewModel,
    planningViewModel: PlanningViewModel,
    accountsViewModel: AccountsViewModel,
    settingsViewModel: SettingsViewModel,
    securitySettings: LocalSecuritySettings,
    onThemeModeChanged: (ThemeMode) -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onSavePin: (String) -> Unit,
    onRemovePin: () -> Unit,
    onVerifyCurrentPin: suspend (String) -> Boolean = { false },
    onUpdateAutoLockMinutes: (Int) -> Unit,
    onToggleFlagSecure: (Boolean) -> Unit,
    onToggleDynamicColor: (Boolean) -> Unit = {},
    /** F3.5: persists the device-wide read-only flag (called after PIN re-auth). */
    onToggleReadOnly: (Boolean) -> Unit = {},
    onUpdateFontScale: (String) -> Unit,
    onUpdateLanguage: (String) -> Unit = {},
    onCompleteOnboarding: () -> Unit
) {
    val uiState by dashboardViewModel.uiState.collectAsStateWithLifecycle()
    val isBusy by dashboardViewModel.isBusy.collectAsStateWithLifecycle()
    val isOnline by dashboardViewModel.isOnline.collectAsStateWithLifecycle()
    val pendingSyncCount by dashboardViewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val notificationPrefs by settingsViewModel.notificationPreferences.collectAsStateWithLifecycle(
        initialValue = NotificationPreferences()
    )
    val fxSnapshot by settingsViewModel.fxSnapshot.collectAsStateWithLifecycle()
    val lastDriveBackupMillis by settingsViewModel.lastDriveBackupMillis.collectAsStateWithLifecycle(
        initialValue = 0L
    )
    val driveBackups by settingsViewModel.driveBackups.collectAsStateWithLifecycle()
    val isDriveBusy by settingsViewModel.isDriveBusy.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            scope.launch {
                snackbarHostState.showSnackbar("Permiso de notificaciones denegado. Puedes activarlo en Ajustes del sistema.")
            }
        }
    }
    val requestNotificationPermission: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    var showConfetti by remember { mutableStateOf(false) }
    var confettiKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        dashboardViewModel.events.collect { event ->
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
                        transactionsViewModel.restoreTransaction(event.tx)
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
                    onCreateBasicAccounts = { accountsViewModel.createBasicAccounts() },
                    onFinish = onCompleteOnboarding
                )
                return
            }

            val navController = rememberNavController()
            val backStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = backStackEntry?.destination?.route ?: Routes.OVERVIEW
            var activeSheet by remember { mutableStateOf<ActiveSheet?>(null) }
            var pendingDriveAction by remember { mutableStateOf<PendingDriveAction?>(null) }

            val handleDriveToken: (String, PendingDriveAction) -> Unit = { token, action ->
                when (action) {
                    PendingDriveAction.BACKUP -> activeSheet = ActiveSheet.EncryptedDriveUpload(token)
                    PendingDriveAction.RESTORE -> {
                        settingsViewModel.loadDriveBackups(token)
                        activeSheet = ActiveSheet.DriveRestore(token)
                    }
                }
            }

            val driveAuthLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartIntentSenderForResult()
            ) { result ->
                val activity = context as? Activity
                val action = pendingDriveAction
                pendingDriveAction = null
                if (activity != null && action != null) {
                    val token = settingsViewModel.extractDriveTokenFromIntent(activity, result.data)
                    if (token != null) {
                        handleDriveToken(token, action)
                    }
                }
            }

            val triggerDriveAuth: (PendingDriveAction) -> Unit = { action ->
                val activity = context as? Activity
                if (activity == null) {
                    scope.launch { snackbarHostState.showSnackbar("No se pudo obtener la actividad para autorizar Drive.") }
                } else {
                    pendingDriveAction = action
                    settingsViewModel.authorizeDrive(
                        activity = activity,
                        onNeedsResolution = { pendingIntent ->
                            driveAuthLauncher.launch(IntentSenderRequest.Builder(pendingIntent).build())
                        },
                        onAuthorized = { token ->
                            pendingDriveAction = null
                            handleDriveToken(token, action)
                        }
                    )
                }
            }

            val csvPickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    // Reading + parsing the statement runs off the main thread.
                    scope.launch(Dispatchers.IO) {
                        readImportFileSafely(context, uri).onSuccess { content ->
                            val parsed = ExportImportUtils.parseStatementForImport(content, data.activeTransactions)
                            if (parsed.rows.isEmpty()) {
                                snackbarHostState.showSnackbar("No se encontraron movimientos válidos en el archivo.")
                            } else {
                                activeSheet = ActiveSheet.CsvImport(parsed)
                            }
                        }.onFailure { err ->
                            snackbarHostState.showSnackbar(importReadErrorMessage(err))
                        }
                    }
                }
            }

            val caudalBackupPickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    scope.launch(Dispatchers.IO) {
                        readImportFileSafely(context, uri).onSuccess { content ->
                            if (content.isBlank()) {
                                snackbarHostState.showSnackbar("El archivo de respaldo está vacío.")
                            } else {
                                activeSheet = ActiveSheet.ImportEncryptedLocal(content)
                            }
                        }.onFailure { err ->
                            snackbarHostState.showSnackbar(importReadErrorMessage(err))
                        }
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
                            // F3.5: read-only mode hides every creation affordance.
                            if (!securitySettings.readOnlyEnabled) {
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
                                        text = { Text(stringResource(R.string.action_register), style = MaterialTheme.typography.labelLarge) },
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

                            Column(
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                AnimatedVisibility(visible = !isOnline || pendingSyncCount > 0) {
                                    Surface(
                                        color = if (!isOnline) {
                                            MaterialTheme.colorScheme.errorContainer
                                        } else {
                                            MaterialTheme.colorScheme.tertiaryContainer
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("offline_sync_banner")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(
                                                    imageVector = if (!isOnline) Icons.Rounded.CloudOff else Icons.Rounded.Sync,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp),
                                                    tint = if (!isOnline) {
                                                        MaterialTheme.colorScheme.onErrorContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onTertiaryContainer
                                                    }
                                                )
                                                val bannerText = when {
                                                    !isOnline && pendingSyncCount > 0 ->
                                                        "Sin conexión · $pendingSyncCount pendientes de sincronizar"
                                                    !isOnline ->
                                                        "Modo sin conexión · Los cambios se guardarán localmente"
                                                    else ->
                                                        "$pendingSyncCount movimientos pendientes de sincronizar"
                                                }
                                                Text(
                                                    text = bannerText,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = if (!isOnline) {
                                                        MaterialTheme.colorScheme.onErrorContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onTertiaryContainer
                                                    }
                                                )
                                            }
                                            if (isOnline && pendingSyncCount > 0) {
                                                TextButton(
                                                    onClick = { dashboardViewModel.syncPendingNow() },
                                                    modifier = Modifier.height(48.dp).testTag("sync_pending_now_btn")
                                                ) {
                                                    Text("Sincronizar")
                                                }
                                            }
                                        }
                                    }
                                }

                                // F3.5 — persistent read-only indicator (all screens).
                                AnimatedVisibility(visible = securitySettings.readOnlyEnabled) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("read_only_banner")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Lock,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                            Text(
                                                text = "Modo solo lectura · Desactívalo en Ajustes para editar",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        }
                                    }
                                }
                                Box(
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    contentAlignment = Alignment.TopCenter
                                ) {
                                    NavHost(
                                        navController = navController,
                                        startDestination = Routes.OVERVIEW,
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .widthIn(max = 760.dp)
                                    ) {
                                    val activeLanguageTag = if (securitySettings.languageTag == "SYSTEM") {
                                        java.util.Locale.getDefault().language.ifBlank { "es" }
                                    } else {
                                        securitySettings.languageTag
                                    }
                                    composable(Routes.OVERVIEW) {
                                        OverviewScreen(
                                            data = data,
                                            languageTag = activeLanguageTag,
                                            onToggleHideBalances = { dashboardViewModel.toggleHideBalances(data.hideBalances) },
                                            onOpenProfile = { activeSheet = ActiveSheet.Profile },
                                            onQuickAddTransaction = { type ->
                                                activeSheet = ActiveSheet.Transaction(null, type)
                                            },
                                            onAddGoal = { activeSheet = ActiveSheet.GoalEdit(null) },
                                            onAddAccount = { activeSheet = ActiveSheet.AccountEdit(null) },
                                            onCreateBasicAccounts = { accountsViewModel.createBasicAccounts() },
                                            onEditAccount = { activeSheet = ActiveSheet.AccountEdit(it) },
                                            onEditTransaction = { activeSheet = ActiveSheet.Transaction(it, it.transactionType) },
                                            onPayRecurring = { dashboardViewModel.payRecurring(it) },
                                            onNavigateToTransactions = { navigateTo(Routes.TRANSACTIONS) },
                                            onNavigateToAccounts = { navigateTo(Routes.ACCOUNTS) },
                                            onNavigateToPlan = { navigateTo(Routes.PLAN) },
                                            onNavigateToCalendar = { navController.navigate(Routes.CALENDAR) },
                                            onNavigateToAnalytics = { navigateTo(Routes.ANALYTICS) }
                                        )
                                    }

                                    composable(Routes.CALENDAR) {
                                        CashFlowCalendarScreen(
                                            data = data,
                                            onShiftMonth = { dashboardViewModel.shiftMonth(it) },
                                            onBack = { navController.popBackStack() },
                                            onPayRecurring = { dashboardViewModel.payRecurring(it) },
                                            onTransactionClick = { activeSheet = ActiveSheet.Transaction(it, it.transactionType) }
                                        )
                                    }

                                    composable(Routes.TRANSACTIONS) {
                                        TransactionsScreen(
                                            data = data,
                                            onPreviousMonth = { transactionsViewModel.shiftMonth(-1) },
                                            onNextMonth = { transactionsViewModel.shiftMonth(1) },
                                            onResetMonth = { transactionsViewModel.selectCurrentMonth() },
                                            onAddTransaction = { activeSheet = ActiveSheet.Transaction(null, TransactionType.EXPENSE) },
                                            onEditTransaction = { activeSheet = ActiveSheet.Transaction(it, it.transactionType) },
                                            onRestoreTransaction = { transactionsViewModel.restoreTransaction(it) },
                                            onPermanentDeleteTransaction = { transactionsViewModel.permanentlyDeleteTransaction(it) },
                                            onOpenProfile = { activeSheet = ActiveSheet.Profile },
                                            onSoftDeleteTransaction = { transactionsViewModel.softDeleteTransactionWithUndo(it) }
                                        )
                                    }

                                    composable(Routes.PLAN) {
                                        PlanScreen(
                                            data = data,
                                            onPreviousMonth = { planningViewModel.shiftMonth(-1) },
                                            onNextMonth = { planningViewModel.shiftMonth(1) },
                                            onResetMonth = { planningViewModel.selectCurrentMonth() },
                                            onAddBudget = { activeSheet = ActiveSheet.BudgetEdit(null) },
                                            onEditBudget = { activeSheet = ActiveSheet.BudgetEdit(it) },
                                            onOpenEnvelopeTransfer = { activeSheet = ActiveSheet.EnvelopeTransfer },
                                            onAddRecurring = { activeSheet = ActiveSheet.RecurringEdit(null) },
                                            onEditRecurring = { activeSheet = ActiveSheet.RecurringEdit(it) },
                                            onPayRecurring = { planningViewModel.payRecurring(it) },
                                            onToggleRecurringUnused = { planningViewModel.toggleRecurringUnused(it) },
                                            onOpenProfile = { activeSheet = ActiveSheet.Profile }
                                        )
                                    }

                                    composable(Routes.ACCOUNTS) {
                                        AccountsScreen(
                                            data = data,
                                            onAddAccount = { activeSheet = ActiveSheet.AccountEdit(null) },
                                            onEditAccount = { activeSheet = ActiveSheet.AccountEdit(it) },
                                            onRestoreAccount = { accountsViewModel.setAccountArchived(it.id, false) },
                                            onCreateBasicAccounts = { accountsViewModel.createBasicAccounts() },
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
                                            languageTag = activeLanguageTag,
                                            onAddTransaction = { activeSheet = ActiveSheet.Transaction(null, TransactionType.EXPENSE) },
                                            onExportCsv = {
                                                scope.launch(Dispatchers.IO) {
                                                    ExportImportUtils.exportTransactionsCsv(context, data).onFailure {
                                                        snackbarHostState.showSnackbar("No se pudo exportar CSV.")
                                                    }
                                                }
                                            },
                                            onExportPdf = {
                                                scope.launch(Dispatchers.IO) {
                                                    ExportImportUtils.exportExecutivePdf(context, data).onFailure {
                                                        snackbarHostState.showSnackbar("No se pudo generar el PDF.")
                                                    }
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
                        profileCurrencyCode = data.profile.currencyCode,
                        fxRates = data.fxSnapshot.usdRates,
                        isBusy = isBusy,
                        historyTransactions = data.activeTransactions,
                        onSave = { type, amountCents, categoryKey, accountId, toAccountId, note, dateMillis, feeCents, subcategory, tags, clientReqId, origCur, origAmt, fxRate ->
                            transactionsViewModel.saveTransaction(
                                sheet.existing, type, amountCents, categoryKey, accountId, toAccountId,
                                note, dateMillis, feeCents, subcategory, tags, clientReqId,
                                origCur, origAmt, fxRate
                            )
                            activeSheet = null
                        },
                        onDelete = sheet.existing?.let { tx ->
                            {
                                transactionsViewModel.softDeleteTransactionWithUndo(tx)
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
                        profileCurrencyCode = data.profile.currencyCode,
                        onSave = { name, type, balanceCents, creditLimitCents, colorHex, iconKey, included, refNum, stmtDay, payDay, invKind, linkedGoal, currencyCode ->
                            accountsViewModel.saveAccount(
                                sheet.existing?.id, name, type, balanceCents, creditLimitCents, colorHex,
                                iconKey, included, refNum, stmtDay, payDay, invKind, linkedGoal, currencyCode
                            )
                            activeSheet = null
                        },
                        onToggleArchive = sheet.existing?.let { acc ->
                            { archive ->
                                accountsViewModel.setAccountArchived(acc.id, archive)
                                activeSheet = null
                            }
                        },
                        onDelete = sheet.existing?.let { acc ->
                            {
                                accountsViewModel.deleteAccount(acc.id)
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
                            planningViewModel.saveBudget(
                                sheet.existing?.id, categoryKey, limitCents,
                                sheet.existing?.monthKey ?: data.selectedMonthKey, thresholdPct, rollover
                            )
                            activeSheet = null
                        },
                        onDelete = sheet.existing?.let { b ->
                            {
                                planningViewModel.deleteBudget(b.id)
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
                            planningViewModel.transferBetweenBudgets(from, to, amountCents)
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
                            planningViewModel.saveRecurring(
                                sheet.existing?.id, title, type, amountCents, categoryKey,
                                accountId, freq, nextDue, active, unused
                            )
                            activeSheet = null
                        },
                        onDelete = sheet.existing?.let { r ->
                            {
                                planningViewModel.deleteRecurring(r.id)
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
                            planningViewModel.saveGoal(sheet.existing?.id, name, target, current, date, color, icon, accountId, priority)
                            activeSheet = null
                        },
                        onDelete = sheet.existing?.let { g ->
                            {
                                planningViewModel.deleteGoal(g.id)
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
                            planningViewModel.contributeToGoal(sheet.goal, amount, accountId)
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
                            planningViewModel.saveDebt(sheet.existing?.id, name, dir, total, remaining, interest, intType, minPay, dueDay, counterparty)
                            activeSheet = null
                        },
                        onDelete = sheet.existing?.let { d ->
                            {
                                planningViewModel.deleteDebt(d.id)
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
                            planningViewModel.recordDebtPayment(sheet.debt, amount, accountId)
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
                            planningViewModel.saveCustomCategory(id, name, type, colorHex, iconKey, subcategories)
                        },
                        onDelete = { planningViewModel.deleteCustomCategory(it) }
                    )
                }

                is ActiveSheet.CsvImport -> {
                    CsvImportSheet(
                        statementResult = sheet.result,
                        accounts = data.activeAccounts,
                        currencySymbol = data.currencySymbol,
                        profileCurrencyCode = data.profile.currencyCode,
                        onDismiss = { activeSheet = null },
                        onConfirmImport = { accountId, rows ->
                            transactionsViewModel.importCsvRows(accountId, rows)
                        }
                    )
                }

                ActiveSheet.PinSetup -> {
                    PinSetupDialog(
                        hasExistingPin = securitySettings.hasPin,
                        verifyCurrentPin = if (securitySettings.hasPin) onVerifyCurrentPin else null,
                        onDismiss = { activeSheet = null },
                        onSavePin = { onSavePin(it) },
                        onRemovePin = { onRemovePin() }
                    )
                }

                ActiveSheet.Profile -> {
                    ProfileSettingsSheet(
                        profile = data.profile,
                        securitySettings = securitySettings,
                        onUpdateDisplayName = { settingsViewModel.updateDisplayName(it) },
                        onUpdateCurrency = { settingsViewModel.updateCurrency(it) },
                        onUpdateTheme = {
                            settingsViewModel.updateThemeMode(it)
                            onThemeModeChanged(it)
                        },
                        onUpdateDateFormat = { settingsViewModel.updateDateFormat(it) },
                        onUpdateFirstDay = { settingsViewModel.updateFirstDay(it) },
                        onUpdateSavingsGoalPct = { settingsViewModel.updateSavingsGoalPct(it) },
                        onUpdateFontScale = onUpdateFontScale,
                        onUpdateLanguage = onUpdateLanguage,
                        onToggleBiometric = onToggleBiometric,
                        onOpenPinSetup = { activeSheet = ActiveSheet.PinSetup },
                        onUpdateAutoLockMinutes = onUpdateAutoLockMinutes,
                        onToggleFlagSecure = onToggleFlagSecure,
                        onToggleDynamicColor = onToggleDynamicColor,
                        onToggleReadOnly = onToggleReadOnly,
                        verifyCurrentPin = if (securitySettings.hasPin) onVerifyCurrentPin else null,
                        onOpenCustomCategories = { activeSheet = ActiveSheet.CustomCategories },
                        onExportCsv = {
                            // File I/O + serialization off the main thread (ANR risk).
                            scope.launch(Dispatchers.IO) {
                                ExportImportUtils.exportTransactionsCsv(context, data).onFailure {
                                    snackbarHostState.showSnackbar("No se pudo exportar CSV.")
                                }
                            }
                        },
                        onExportPdf = {
                            scope.launch(Dispatchers.IO) {
                                ExportImportUtils.exportExecutivePdf(context, data).onFailure {
                                    snackbarHostState.showSnackbar("No se pudo generar el PDF.")
                                }
                            }
                        },
                        onExportJsonBackup = {
                            scope.launch(Dispatchers.IO) {
                                ExportImportUtils.exportFullBackupJson(context, data).onFailure {
                                    snackbarHostState.showSnackbar("No se pudo exportar el respaldo JSON.")
                                }
                            }
                        },
                        onImportCsv = {
                            csvPickerLauncher.launch(arrayOf("*/*"))
                        },
                        onShareReport = {
                            val sendIntent = Intent().apply {
                                action = Intent.ACTION_SEND
                                putExtra(Intent.EXTRA_TEXT, data.buildShareReportText())
                                type = "text/plain"
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Compartir reporte financiero"))
                        },
                        onDeleteAllData = { settingsViewModel.deleteAllUserData() },
                        onSignOut = {
                            signOut(credentialManager = credentialManager, scope = scope)
                        },
                        notificationPrefs = notificationPrefs,
                        onUpdateNotificationPrefs = { settingsViewModel.updateNotificationPreferences(it) },
                        onRequestNotificationPermission = requestNotificationPermission,
                        fxSnapshot = fxSnapshot,
                        lastDriveBackupMillis = lastDriveBackupMillis,
                        isDriveBusy = isDriveBusy,
                        onRefreshExchangeRates = { settingsViewModel.refreshExchangeRates() },
                        onBackupToDrive = {
                            activeSheet = null
                            triggerDriveAuth(PendingDriveAction.BACKUP)
                        },
                        onRestoreFromDrive = {
                            activeSheet = null
                            triggerDriveAuth(PendingDriveAction.RESTORE)
                        },
                        onExportEncryptedFile = {
                            activeSheet = ActiveSheet.ExportEncryptedLocal
                        },
                        onImportEncryptedFile = {
                            activeSheet = null
                            caudalBackupPickerLauncher.launch(arrayOf("*/*"))
                        },
                        onDismiss = { activeSheet = null }
                    )
                }

                is ActiveSheet.EncryptedDriveUpload -> {
                    EncryptedBackupDialog(
                        title = "Respaldar en Google Drive",
                        subtitle = "Cifraremos tus datos con AES-256-GCM antes de subirlos. Usa una contraseña propia de al menos 8 caracteres (nunca tu PIN de 4 dígitos).",
                        confirmLabel = "Cifrar y subir",
                        requireConfirmation = true,
                        onDismiss = { activeSheet = null },
                        onConfirm = { passphrase ->
                            settingsViewModel.uploadEncryptedBackupToDrive(sheet.accessToken, data, passphrase)
                        }
                    )
                }

                is ActiveSheet.DriveRestore -> {
                    DriveRestoreSheet(
                        backups = driveBackups,
                        isBusy = isDriveBusy,
                        onRefresh = { settingsViewModel.loadDriveBackups(sheet.accessToken) },
                        onRestore = { fileId, passphrase ->
                            settingsViewModel.restoreFromDriveBackup(sheet.accessToken, fileId, passphrase)
                        },
                        onDismiss = { activeSheet = null }
                    )
                }

                ActiveSheet.ExportEncryptedLocal -> {
                    EncryptedBackupDialog(
                        title = "Exportar archivo cifrado (.caudal)",
                        subtitle = "Genera una copia local cifrada con AES-256-GCM. Guarda esta contraseña en un lugar seguro; no se puede recuperar.",
                        confirmLabel = "Cifrar y compartir",
                        requireConfirmation = true,
                        onDismiss = { activeSheet = null },
                        onConfirm = { passphrase ->
                            // PBKDF2 (310k iterations) + full JSON serialization:
                            // must run off the main thread to avoid ANRs.
                            scope.launch(Dispatchers.IO) {
                                ExportImportUtils.exportEncryptedBackupFile(context, data, passphrase).onFailure {
                                    snackbarHostState.showSnackbar("No se pudo generar el respaldo cifrado.")
                                }
                            }
                        }
                    )
                }

                is ActiveSheet.ImportEncryptedLocal -> {
                    EncryptedBackupDialog(
                        title = "Restaurar respaldo cifrado",
                        subtitle = "Ingresa la contraseña maestra con la que creaste este archivo .caudal.",
                        confirmLabel = "Descifrar y restaurar",
                        requireConfirmation = false,
                        onDismiss = { activeSheet = null },
                        onConfirm = { passphrase ->
                            settingsViewModel.restoreFromLocalEncryptedEnvelope(sheet.envelopeJson, passphrase)
                        }
                    )
                }

                null -> Unit
            }
        }
    }
}

/** Hard limit for user-selected import files (statements and encrypted backups). */
private const val MAX_IMPORT_FILE_BYTES: Long = 10L * 1024L * 1024L

private class ImportFileTooLargeException : Exception("file exceeds ${MAX_IMPORT_FILE_BYTES} bytes")

/**
 * Reads a picked document fully into memory while enforcing a hard size cap so a
 * huge (or hostile) file cannot trigger an OutOfMemoryError. Exposed size from
 * the content resolver is checked first, then the stream itself is capped.
 */
private fun readImportFileSafely(context: Context, uri: Uri): Result<String> = runCatching {
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0 && !cursor.isNull(idx) && cursor.getLong(idx) > MAX_IMPORT_FILE_BYTES) {
                    throw ImportFileTooLargeException()
                }
            }
        }
    }
    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { reader ->
        val sb = StringBuilder()
        val buffer = CharArray(8192)
        var total = 0L
        while (true) {
            val read = reader.read(buffer)
            if (read < 0) break
            total += read
            if (total > MAX_IMPORT_FILE_BYTES) throw ImportFileTooLargeException()
            sb.append(buffer, 0, read)
        }
        sb.toString()
    } ?: error("No se pudo abrir el archivo seleccionado.")
}

private fun importReadErrorMessage(err: Throwable): String =
    if (err is ImportFileTooLargeException) {
        "El archivo supera el tamaño máximo soportado (10 MB)."
    } else {
        "No se pudo leer el archivo seleccionado."
    }
