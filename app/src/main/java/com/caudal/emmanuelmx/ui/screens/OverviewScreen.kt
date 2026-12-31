package com.caudal.emmanuelmx.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.caudal.emmanuelmx.R
import com.caudal.emmanuelmx.data.Account
import com.caudal.emmanuelmx.data.CategoryCatalog
import com.caudal.emmanuelmx.data.FormatUtils
import com.caudal.emmanuelmx.data.RecurringBill
import com.caudal.emmanuelmx.data.TransactionRecord
import com.caudal.emmanuelmx.data.TransactionType
import com.caudal.emmanuelmx.domain.InsightSeverity
import com.caudal.emmanuelmx.ui.FinanceDashboardData
import com.caudal.emmanuelmx.ui.components.AnimatedLinearMeter
import com.caudal.emmanuelmx.ui.components.CategoryBadge
import com.caudal.emmanuelmx.ui.components.CaudalBrandHeader
import com.caudal.emmanuelmx.ui.components.CaudalStaggeredSection
import com.caudal.emmanuelmx.ui.components.EditorialCard
import com.caudal.emmanuelmx.ui.components.CaudalEmptyState
import com.caudal.emmanuelmx.ui.theme.CaudalIllustration
import com.caudal.emmanuelmx.ui.components.SectionHeader
import com.caudal.emmanuelmx.ui.components.StatusPill
import com.caudal.emmanuelmx.ui.components.TransactionRow
import com.caudal.emmanuelmx.ui.components.rememberCaudalHaptics
import com.caudal.emmanuelmx.ui.components.rememberReducedMotionEnabled
import com.caudal.emmanuelmx.ui.theme.CaudalThemeExtras
import com.caudal.emmanuelmx.ui.theme.HeroEmeraldDeep
import com.caudal.emmanuelmx.ui.theme.HeroEmeraldMid
import com.caudal.emmanuelmx.ui.theme.HeroEmeraldTop
import com.caudal.emmanuelmx.ui.theme.HeroGoldAccent
import com.caudal.emmanuelmx.ui.theme.HeroMintHighlight

@Composable
fun OverviewScreen(
    data: FinanceDashboardData,
    onToggleHideBalances: () -> Unit,
    onOpenProfile: () -> Unit,
    onQuickAddTransaction: (TransactionType) -> Unit,
    onAddGoal: () -> Unit,
    onAddAccount: () -> Unit,
    onCreateBasicAccounts: () -> Unit,
    onEditAccount: (Account) -> Unit,
    onEditTransaction: (TransactionRecord) -> Unit,
    onPayRecurring: (RecurringBill) -> Unit,
    onNavigateToTransactions: () -> Unit,
    onNavigateToAccounts: () -> Unit,
    onNavigateToPlan: () -> Unit,
    onNavigateToCalendar: () -> Unit,
    modifier: Modifier = Modifier,
    languageTag: String = "es",
    onNavigateToAnalytics: () -> Unit = {}
) {
    val welcomeFallback = stringResource(R.string.overview_welcome_fallback)
    val firstName = data.profile.displayName.substringBefore(" ").ifBlank { welcomeFallback }
    val semantics = CaudalThemeExtras.colors
    val haptics = rememberCaudalHaptics()
    val reducedMotion = rememberReducedMotionEnabled()
    val recentTransactions = data.activeTransactions.take(5)
    val upcoming7Days = data.upcomingSevenDaysRecurring()
    val safeToSpend = data.safeToSpendTodayCents()
    val topInsight = remember(data, languageTag) { data.buildStructuredInsights(languageTag).firstOrNull() }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Stitch Brand Header (Logo Caudal + avatar iniciales)
        item {
            CaudalBrandHeader(
                displayName = data.profile.displayName,
                onOpenProfile = onOpenProfile,
                trailingAction = {
                    IconButton(
                        onClick = {
                            haptics.tap()
                            onNavigateToCalendar()
                        },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                            .testTag("header_open_calendar")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarMonth,
                            contentDescription = stringResource(R.string.cd_open_calendar),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            )
        }

        // Greeting + Pill CTA (Stitch InicioDashboard)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.overview_greeting, firstName),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.overview_pulse),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() }
                    )
                }
                Spacer(Modifier.width(12.dp))
                Button(
                    onClick = {
                        haptics.tap()
                        onQuickAddTransaction(TransactionType.EXPENSE)
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("hero_register_pill")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_register), style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // Command Center Hero: Disponible hoy (Safe to Spend) + monthly budget bar
        item {
            val budgetPct = if (data.totalBudgetLimitCents > 0L) {
                ((data.totalBudgetSpentCents.toFloat() / data.totalBudgetLimitCents.toFloat()) * 100f).toInt().coerceIn(0, 999)
            } else null
            NetWorthHeroCard(
                safeToSpendCents = safeToSpend,
                netWorthCents = data.netWorthCents,
                assetsCents = data.totalAssetsCents,
                liabilitiesCents = data.totalLiabilitiesCents,
                monthNetCents = data.monthNetCents,
                monthLabel = FormatUtils.formatMonthLabel(data.selectedMonthKey),
                budgetUsedPct = budgetPct,
                currencySymbol = data.currencySymbol,
                hideBalances = data.hideBalances,
                onToggleHide = onToggleHideBalances,
                onOpenCalendar = onNavigateToCalendar
            )
        }

        // Stitch 2-column Ingresos / Gastos KPI strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                EditorialCard(modifier = Modifier.weight(1f)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.overview_income),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Icon(
                                imageVector = Icons.Rounded.ArrowDownward,
                                contentDescription = null,
                                tint = semantics.income,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = FormatUtils.formatMoney(data.monthIncomeCents, data.currencySymbol, data.hideBalances),
                            style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.overview_savings_pct, data.monthSavingsRatePct),
                            style = MaterialTheme.typography.labelSmall,
                            color = semantics.income
                        )
                    }
                }
                EditorialCard(modifier = Modifier.weight(1f)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.overview_expenses),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Icon(
                                imageVector = Icons.Rounded.ArrowUpward,
                                contentDescription = null,
                                tint = semantics.expense,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = FormatUtils.formatMoney(data.monthExpenseCents, data.currencySymbol, data.hideBalances),
                            style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(
                                if (data.monthNetCents >= 0) R.string.overview_in_balance else R.string.overview_over_income
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (data.monthNetCents >= 0) semantics.income else semantics.expense
                        )
                    }
                }
            }
        }

        if (topInsight != null) {
            item {
                val (badgeContainer, badgeContent, severityLabel) = when (topInsight.severity) {
                    InsightSeverity.ALERT -> Triple(semantics.expenseContainer, semantics.expense, stringResource(R.string.a11y_severity_alert))
                    InsightSeverity.WARNING -> Triple(semantics.warningContainer, semantics.warning, stringResource(R.string.a11y_severity_warning))
                    InsightSeverity.POSITIVE -> Triple(semantics.incomeContainer, semantics.income, stringResource(R.string.a11y_severity_positive))
                    InsightSeverity.INFO -> Triple(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer, stringResource(R.string.a11y_severity_info))
                }
                CaudalStaggeredSection(index = 1, reducedMotion = reducedMotion) {
                    EditorialCard(
                        onClick = onNavigateToAnalytics,
                        modifier = Modifier.testTag("overview_top_insight_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusPill(
                                    text = severityLabel,
                                    containerColor = badgeContainer,
                                    contentColor = badgeContent
                                )
                                topInsight.metricLabel?.let { metric ->
                                    StatusPill(
                                        text = metric,
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            Text(
                                text = topInsight.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = topInsight.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Quick Actions Row
        item {
            CaudalStaggeredSection(index = 2, reducedMotion = reducedMotion) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionTile(
                        icon = Icons.Rounded.ArrowUpward,
                        label = stringResource(R.string.overview_quick_expense),
                        tint = semantics.expense,
                        modifier = Modifier.weight(1f).testTag("quick_add_expense"),
                        onClick = { haptics.tap(); onQuickAddTransaction(TransactionType.EXPENSE) }
                    )
                    QuickActionTile(
                        icon = Icons.Rounded.ArrowDownward,
                        label = stringResource(R.string.overview_quick_income),
                        tint = semantics.income,
                        modifier = Modifier.weight(1f).testTag("quick_add_income"),
                        onClick = { haptics.tap(); onQuickAddTransaction(TransactionType.INCOME) }
                    )
                    QuickActionTile(
                        icon = Icons.Rounded.SwapHoriz,
                        label = stringResource(R.string.overview_quick_transfer),
                        tint = semantics.transfer,
                        modifier = Modifier.weight(1f).testTag("quick_add_transfer"),
                        onClick = { haptics.tap(); onQuickAddTransaction(TransactionType.TRANSFER) }
                    )
                    QuickActionTile(
                        icon = Icons.Rounded.Flag,
                        label = stringResource(R.string.overview_quick_goal),
                        tint = semantics.gold,
                        modifier = Modifier.weight(1f).testTag("quick_add_goal"),
                        onClick = { haptics.tap(); onAddGoal() }
                    )
                }
            }
        }

        // Monthly Cashflow Summary Card
        item {
            EditorialCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.overview_month_flow),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        StatusPill(
                            text = stringResource(R.string.overview_savings_pct, data.monthSavingsRatePct),
                            containerColor = if (data.monthNetCents >= 0) semantics.incomeContainer else semantics.expenseContainer,
                            contentColor = if (data.monthNetCents >= 0) semantics.income else semantics.expense
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(stringResource(R.string.overview_income), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = FormatUtils.formatMoney(data.monthIncomeCents, data.currencySymbol, data.hideBalances),
                                style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                                color = semantics.income
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(stringResource(R.string.overview_expenses), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = FormatUtils.formatMoney(data.monthExpenseCents, data.currencySymbol, data.hideBalances),
                                style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                                color = semantics.expense
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    val totalFlow = (data.monthIncomeCents + data.monthExpenseCents).coerceAtLeast(1L)
                    val incomeRatio = if (data.monthIncomeCents == 0L && data.monthExpenseCents == 0L) 0.5f
                    else data.monthIncomeCents.toFloat() / totalFlow.toFloat()
                    AnimatedLinearMeter(
                        progress = incomeRatio,
                        fillColor = semantics.income,
                        trackColor = if (data.monthExpenseCents > 0L) semantics.expense.copy(alpha = 0.72f) else MaterialTheme.colorScheme.surfaceVariant,
                        height = 10
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.overview_net_balance),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = FormatUtils.formatMoney(data.monthNetCents, data.currencySymbol, data.hideBalances, showSign = true),
                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = if (data.monthNetCents >= 0) semantics.income else semantics.expense
                        )
                    }
                    if (data.totalBudgetLimitCents > 0L) {
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.overview_daily_safe),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = FormatUtils.formatMoney(data.safeDailySpendCents, data.currencySymbol, data.hideBalances),
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        // Accounts Section
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(
                    title = stringResource(R.string.overview_your_accounts),
                    actionLabel = if (data.activeAccounts.isNotEmpty()) stringResource(R.string.action_see_all_fem) else null,
                    onActionClick = onNavigateToAccounts
                )
                if (data.activeAccounts.isEmpty()) {
                    EditorialCard {
                        CaudalEmptyState(
                            illustration = CaudalIllustration.EMPTY_ACCOUNTS,
                            title = "Empieza creando tus cuentas",
                            message = "Agrega efectivo, banco, ahorros o tarjetas para calcular tu patrimonio neto automáticamente."
                        )
                        // Secondary creation paths remain one tap away below the
                        // empty state (CaudalEmptyState exposes a single primary
                        // action by design).
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            TextButton(onClick = onCreateBasicAccounts) {
                                Text(stringResource(R.string.action_create_basic_accounts))
                            }
                            TextButton(onClick = onAddAccount) {
                                Text("Crear cuenta personalizada")
                            }
                        }
                    }
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(data.activeAccounts, key = { it.id }) { account ->
                            AccountMiniCard(
                                account = account,
                                currencySymbol = data.currencySymbol,
                                hideBalances = data.hideBalances,
                                onClick = { onEditAccount(account) }
                            )
                        }
                        item {
                            Surface(
                                modifier = Modifier
                                    .width(124.dp)
                                    .height(116.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable(onClick = onAddAccount),
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = stringResource(R.string.overview_new_account),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Horizontal 7-Day Upcoming Payments Timeline
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(
                    title = stringResource(R.string.overview_next_7_days),
                    actionLabel = stringResource(R.string.overview_see_calendar),
                    onActionClick = onNavigateToCalendar
                )
                if (upcoming7Days.isEmpty()) {
                    EditorialCard(onClick = onNavigateToCalendar) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CategoryBadge(
                                icon = Icons.Rounded.CalendarMonth,
                                tint = MaterialTheme.colorScheme.primary,
                                size = 40.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.overview_no_upcoming),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.overview_explore_calendar),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(upcoming7Days, key = { "${it.second.id}_${it.first}" }) { (dueMillis, bill) ->
                            val isIncome = bill.transactionType == TransactionType.INCOME
                            val accent = if (isIncome) semantics.income else semantics.expense
                            val overdue = dueMillis < System.currentTimeMillis()
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                border = BorderStroke(
                                    1.dp,
                                    if (overdue) semantics.expense.copy(alpha = 0.45f)
                                    else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .width(164.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { onPayRecurring(bill) }
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        StatusPill(
                                            text = if (overdue) "Vencido" else FormatUtils.formatShortDate(dueMillis),
                                            containerColor = if (overdue) semantics.expenseContainer else MaterialTheme.colorScheme.surfaceVariant,
                                            contentColor = if (overdue) semantics.expense else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.EventRepeat,
                                            contentDescription = null,
                                            tint = accent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Text(
                                        text = bill.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = FormatUtils.formatMoney(bill.amountCents, data.currencySymbol, data.hideBalances, showSign = true),
                                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        color = accent,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Recent Transactions
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(
                    title = stringResource(R.string.overview_recent_tx),
                    actionLabel = if (data.activeTransactions.isNotEmpty()) stringResource(R.string.action_see_all) else null,
                    onActionClick = onNavigateToTransactions
                )
                EditorialCard {
                    if (recentTransactions.isEmpty()) {
                        CaudalEmptyState(
                            illustration = CaudalIllustration.EMPTY_TRANSACTIONS,
                            title = stringResource(R.string.overview_empty_tx_title),
                            message = stringResource(R.string.overview_empty_tx_msg),
                            actionLabel = stringResource(R.string.overview_empty_tx_cta),
                            onAction = { onQuickAddTransaction(TransactionType.EXPENSE) },
                            testTag = "overview_empty_tx"
                        )
                    } else {
                        Column {
                            recentTransactions.forEachIndexed { idx, tx ->
                                if (idx > 0) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 72.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant
                                    )
                                }
                                TransactionRow(
                                    tx = tx,
                                    accountName = data.accountById(tx.accountId)?.name ?: "Cuenta",
                                    toAccountName = tx.toAccountId?.let { data.accountById(it)?.name },
                                    currencySymbol = data.currencySymbol,
                                    hideBalances = data.hideBalances,
                                    onClick = { onEditTransaction(tx) },
                                    customCategories = data.customCategories
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NetWorthHeroCard(
    safeToSpendCents: Long,
    netWorthCents: Long,
    assetsCents: Long,
    liabilitiesCents: Long,
    monthNetCents: Long,
    monthLabel: String,
    budgetUsedPct: Int?,
    currencySymbol: String,
    hideBalances: Boolean,
    onToggleHide: () -> Unit,
    onOpenCalendar: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(HeroEmeraldTop, HeroEmeraldMid, HeroEmeraldDeep)
                )
            )
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val path1 = Path().apply {
                moveTo(w * 0.45f, h * 1.05f)
                cubicTo(w * 0.65f, h * 0.35f, w * 0.82f, h * 0.85f, w * 1.05f, h * 0.12f)
            }
            val path2 = Path().apply {
                moveTo(w * 0.58f, h * 1.08f)
                cubicTo(w * 0.78f, h * 0.5f, w * 0.9f, h * 0.92f, w * 1.08f, h * 0.32f)
            }
            drawPath(path1, color = HeroGoldAccent.copy(alpha = 0.16f), style = Stroke(width = 2.dp.toPx()))
            drawPath(path2, color = HeroMintHighlight.copy(alpha = 0.12f), style = Stroke(width = 1.5.dp.toPx()))
        }

        val haptics = rememberCaudalHaptics()
        val reducedMotion = rememberReducedMotionEnabled()
        val hiddenLabel = stringResource(R.string.a11y_balances_hidden)
        val safeTitle = stringResource(R.string.overview_safe_to_spend)
        Column(modifier = Modifier.padding(22.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = safeTitle,
                    style = MaterialTheme.typography.labelLarge,
                    color = HeroMintHighlight
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = monthLabel.substringBefore(" "),
                            style = MaterialTheme.typography.labelSmall,
                            color = HeroMintHighlight,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            haptics.tap()
                            onToggleHide()
                        },
                        modifier = Modifier.testTag("toggle_balance_visibility")
                    ) {
                        Icon(
                            imageVector = if (hideBalances) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                            contentDescription = stringResource(R.string.cd_toggle_visibility),
                            tint = Color.White.copy(alpha = 0.88f)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val formattedSafe = FormatUtils.formatMoney(safeToSpendCents, currencySymbol, hidden = hideBalances)
                AnimatedContent(
                    targetState = hideBalances to formattedSafe,
                    transitionSpec = {
                        val ms = if (reducedMotion) 0 else 180
                        fadeIn(tween(ms)) togetherWith fadeOut(tween(ms))
                    },
                    label = "hero_balance_visibility",
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clickable {
                            haptics.tap()
                            onToggleHide()
                        }
                        .semantics {
                            contentDescription = if (hideBalances) "$safeTitle: $hiddenLabel" else "$safeTitle: $formattedSafe"
                        }
                ) { (_, displayText) ->
                    Text(
                        text = displayText,
                        style = MaterialTheme.typography.displayMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (budgetUsedPct != null) {
                Spacer(Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth((budgetUsedPct / 100f).coerceIn(0f, 1f))
                            .height(8.dp)
                            .clip(CircleShape)
                            .background(HeroGoldAccent)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.overview_budget_used_pct, budgetUsedPct),
                        style = MaterialTheme.typography.labelSmall,
                        color = HeroMintHighlight
                    )
                    Text(
                        text = stringResource(
                            R.string.overview_net_worth_label,
                            FormatUtils.formatMoney(netWorthCents, currencySymbol, hidden = hideBalances)
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            } else {
                Spacer(Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = stringResource(
                                R.string.overview_net_worth_label,
                                FormatUtils.formatMoney(netWorthCents, currencySymbol, hidden = hideBalances)
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.92f),
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.10f)
                    ) {
                        Text(
                            text = FormatUtils.formatMoney(monthNetCents, currencySymbol, hidden = hideBalances, showSign = true),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (monthNetCents >= 0) HeroMintHighlight else Color(0xFFFFDAD6),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HeroStatBlock(
                    label = stringResource(R.string.overview_assets),
                    value = FormatUtils.formatMoney(assetsCents, currencySymbol, hidden = hideBalances),
                    accent = HeroMintHighlight,
                    modifier = Modifier.weight(1f)
                )
                HeroStatBlock(
                    label = stringResource(R.string.overview_debts),
                    value = FormatUtils.formatMoney(liabilitiesCents, currencySymbol, hidden = hideBalances),
                    accent = HeroGoldAccent,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun HeroStatBlock(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.08f)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.75f)
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun AccountMiniCard(
    account: Account,
    currencySymbol: String,
    hideBalances: Boolean,
    onClick: () -> Unit
) {
    val accent = FormatUtils.parseHexColor(account.colorHex)
    Surface(
        modifier = Modifier
            .width(164.dp)
            .height(116.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = CategoryCatalog.accountIcon(account.iconKey),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = account.accountType.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column {
                Text(
                    text = account.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = FormatUtils.formatMoney(account.balanceCents, currencySymbol, hidden = hideBalances),
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = if (account.balanceCents < 0) CaudalThemeExtras.colors.expense else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
