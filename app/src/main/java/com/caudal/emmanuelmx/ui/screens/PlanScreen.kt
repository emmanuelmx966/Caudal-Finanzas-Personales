package com.caudal.emmanuelmx.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.caudal.emmanuelmx.R
import com.caudal.emmanuelmx.data.Budget
import com.caudal.emmanuelmx.data.CategoryCatalog
import com.caudal.emmanuelmx.data.CustomCategory
import com.caudal.emmanuelmx.data.FormatUtils
import com.caudal.emmanuelmx.data.RecurringBill
import com.caudal.emmanuelmx.data.TransactionType
import com.caudal.emmanuelmx.ui.FinanceDashboardData
import com.caudal.emmanuelmx.ui.components.AnimatedLinearMeter
import com.caudal.emmanuelmx.ui.components.CategoryBadge
import com.caudal.emmanuelmx.ui.components.CaudalBrandHeader
import com.caudal.emmanuelmx.ui.components.EditorialCard
import com.caudal.emmanuelmx.ui.components.CaudalEmptyState
import com.caudal.emmanuelmx.ui.theme.CaudalIllustration
import com.caudal.emmanuelmx.ui.components.MonthSelectorBar
import com.caudal.emmanuelmx.ui.components.SectionHeader
import com.caudal.emmanuelmx.ui.components.SegmentedTabRow
import com.caudal.emmanuelmx.ui.components.StatusPill
import com.caudal.emmanuelmx.ui.components.rememberReducedMotionEnabled
import com.caudal.emmanuelmx.ui.theme.CaudalThemeExtras

@Composable
fun PlanScreen(
    data: FinanceDashboardData,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onResetMonth: () -> Unit,
    onAddBudget: () -> Unit,
    onEditBudget: (Budget) -> Unit,
    onOpenEnvelopeTransfer: () -> Unit,
    onAddRecurring: () -> Unit,
    onEditRecurring: (RecurringBill) -> Unit,
    onPayRecurring: (RecurringBill) -> Unit,
    onToggleRecurringUnused: (RecurringBill) -> Unit,
    onOpenProfile: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val semantics = CaudalThemeExtras.colors
    val reducedMotion = rememberReducedMotionEnabled()

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            CaudalBrandHeader(
                displayName = data.profile.displayName,
                onOpenProfile = onOpenProfile
            )
            Text(
                text = stringResource(R.string.plan_title),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.semantics { heading() }
            )
            SegmentedTabRow(
                options = listOf(
                    stringResource(R.string.plan_tab_budgets),
                    stringResource(R.string.plan_tab_recurring)
                ),
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it }
            )
        }

        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = {
                val ms = if (reducedMotion) 0 else 180
                fadeIn(tween(ms)) togetherWith fadeOut(tween(ms))
            },
            label = "plan_tab_transition",
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) { activeTab ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                if (activeTab == 0) {
                    item {
                        MonthSelectorBar(
                            monthKey = data.selectedMonthKey,
                            onPrevious = onPreviousMonth,
                            onNext = onNextMonth,
                            onResetCurrent = onResetMonth
                        )
                    }

            if (data.monthBudgets.isNotEmpty()) {
                item {
                    val limit = data.totalBudgetLimitCents.coerceAtLeast(1L)
                    val spent = data.totalBudgetSpentCents
                    val ratio = spent.toFloat() / limit.toFloat()
                    val remaining = data.totalBudgetLimitCents - spent
                    val statusColor = when {
                        ratio > 0.9f -> semantics.expense
                        ratio >= 0.7f -> semantics.warning
                        else -> semantics.income
                    }
                    EditorialCard {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.plan_total_budget),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                StatusPill(
                                    text = "${(ratio * 100).toInt()}% usado",
                                    containerColor = statusColor.copy(alpha = 0.14f),
                                    contentColor = statusColor
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = FormatUtils.formatMoney(spent, data.currencySymbol, data.hideBalances),
                                style = MaterialTheme.typography.displayMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "de ${FormatUtils.formatMoney(data.totalBudgetLimitCents, data.currencySymbol, data.hideBalances)} efectivos (incluye rollover)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(12.dp))
                            AnimatedLinearMeter(progress = ratio, fillColor = statusColor, height = 10)
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(stringResource(R.string.plan_remaining), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = FormatUtils.formatMoney(remaining, data.currencySymbol, data.hideBalances, showSign = remaining < 0),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        color = if (remaining >= 0) semantics.income else semantics.expense
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(stringResource(R.string.plan_safe_daily), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = FormatUtils.formatMoney(data.safeDailySpendCents, data.currencySymbol, data.hideBalances),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            if (data.monthBudgets.size >= 2) {
                                Spacer(Modifier.height(12.dp))
                                OutlinedButton(
                                    onClick = onOpenEnvelopeTransfer,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_envelope_transfer_btn")
                                ) {
                                    Icon(Icons.Rounded.SwapHoriz, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Mover dinero entre sobres")
                                }
                            }
                        }
                    }
                }
            }

            item {
                SectionHeader(
                    title = stringResource(R.string.plan_budgets_header),
                    actionLabel = "+ Nuevo",
                    onActionClick = onAddBudget
                )
            }

            if (data.monthBudgets.isEmpty()) {
                item {
                    EditorialCard {
                        CaudalEmptyState(
                            illustration = CaudalIllustration.EMPTY_BUDGETS,
                            title = "Sin presupuestos para este mes",
                            message = "Define sobres mensuales por categoría con rollover automático y alertas de color (<70%, 70–90%, >90%).",
                            actionLabel = "Crear presupuesto",
                            onAction = onAddBudget,
                            testTag = "budgets_empty_state"
                        )
                    }
                }
            } else {
                items(data.monthBudgets, key = { it.id }) { budget ->
                    BudgetItemCard(
                        budget = budget,
                        effectiveLimitCents = data.effectiveBudgetLimitCents(budget),
                        spentCents = data.spentForCategoryInMonth(budget.categoryKey, budget.monthKey),
                        currencySymbol = data.currencySymbol,
                        hideBalances = data.hideBalances,
                        customCategories = data.customCategories,
                        onClick = { onEditBudget(budget) }
                    )
                }
            }
        } else {
            if (data.monthlySubscriptionsEstimateCents > 0L) {
                val now = System.currentTimeMillis()
                val dueNext7 = data.activeRecurringUpcoming.count {
                    val d = (it.nextDueMillis - now) / (1000L * 60L * 60L * 24L)
                    d in 0..7
                }
                val unusedCount = data.recurringBills.count { it.unused }
                item {
                    EditorialCard {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Estimado mensual de suscripciones y fijos", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = FormatUtils.formatMoney(data.monthlySubscriptionsEstimateCents, data.currencySymbol, data.hideBalances),
                                style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "$dueNext7 vencimiento(s) en los próximos 7 días" +
                                    if (unusedCount > 0) " · $unusedCount sin usar" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (unusedCount > 0) semantics.warning else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                SectionHeader(
                    title = stringResource(R.string.plan_recurring_header),
                    actionLabel = "+ Nuevo",
                    onActionClick = onAddRecurring
                )
            }

            if (data.recurringBills.isEmpty()) {
                item {
                    EditorialCard {
                        CaudalEmptyState(
                            illustration = CaudalIllustration.EMPTY_TRANSACTIONS,
                            title = "Sin movimientos recurrentes",
                            message = "Controla suscripciones, renta, servicios o salario y regístralos en un solo toque.",
                            actionLabel = "Agregar recurrente",
                            onAction = onAddRecurring,
                            testTag = "recurring_empty_state"
                        )
                    }
                }
            } else {
                items(data.recurringBills.sortedBy { it.nextDueMillis }, key = { it.id }) { bill ->
                    RecurringBillCard(
                        bill = bill,
                        accountName = data.accountById(bill.accountId)?.name ?: "Cuenta",
                        currencySymbol = data.currencySymbol,
                        hideBalances = data.hideBalances,
                        customCategories = data.customCategories,
                        onPay = { onPayRecurring(bill) },
                        onToggleUnused = { onToggleRecurringUnused(bill) },
                        onEdit = { onEditRecurring(bill) }
                    )
                }
                item {
                    Button(
                        onClick = onAddRecurring,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("add_recurring_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Nuevo pago o ingreso recurrente")
                    }
                }
            }
        }
            }
        }
    }
}

@Composable
private fun BudgetItemCard(
    budget: Budget,
    effectiveLimitCents: Long,
    spentCents: Long,
    currencySymbol: String,
    hideBalances: Boolean,
    customCategories: List<CustomCategory>,
    onClick: () -> Unit
) {
    val category = CategoryCatalog.find(budget.categoryKey, customCategories)
    val semantics = CaudalThemeExtras.colors
    val ratio = if (effectiveLimitCents > 0L) spentCents.toFloat() / effectiveLimitCents.toFloat() else 0f
    val pct = (ratio * 100).toInt()
    val statusColor = when {
        ratio > 0.9f -> semantics.expense
        ratio >= 0.7f -> semantics.warning
        else -> semantics.income
    }
    val statusLabel = when {
        ratio >= 1f -> "Excedido"
        ratio > 0.9f -> "Crítico"
        ratio >= 0.7f -> "Atención"
        else -> "En control"
    }
    val rolloverAdded = (effectiveLimitCents - budget.monthlyLimitCents).coerceAtLeast(0L)

    EditorialCard(onClick = onClick) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CategoryBadge(icon = category.icon, tint = category.color, size = 42.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = category.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val rolloverText = if (rolloverAdded > 0L) {
                        " (+${FormatUtils.formatMoney(rolloverAdded, currencySymbol, hideBalances, decimals = 0)} rollover)"
                    } else if (budget.rollover) " (rollover activo)" else ""
                    Text(
                        text = "${FormatUtils.formatMoney(spentCents, currencySymbol, hideBalances)} / ${FormatUtils.formatMoney(effectiveLimitCents, currencySymbol, hideBalances)}$rolloverText",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    text = statusLabel,
                    containerColor = statusColor.copy(alpha = 0.14f),
                    contentColor = statusColor
                )
            }
            Spacer(Modifier.height(12.dp))
            AnimatedLinearMeter(progress = ratio, fillColor = statusColor, height = 8)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "$pct% utilizado",
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    fontWeight = FontWeight.SemiBold
                )
                val diff = effectiveLimitCents - spentCents
                Text(
                    text = if (diff >= 0) "Disponible: ${FormatUtils.formatMoney(diff, currencySymbol, hideBalances)}"
                    else "Exceso: ${FormatUtils.formatMoney(-diff, currencySymbol, hideBalances)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun RecurringBillCard(
    bill: RecurringBill,
    accountName: String,
    currencySymbol: String,
    hideBalances: Boolean,
    customCategories: List<CustomCategory>,
    onPay: () -> Unit,
    onToggleUnused: () -> Unit,
    onEdit: () -> Unit
) {
    val category = CategoryCatalog.find(bill.categoryKey, customCategories)
    val semantics = CaudalThemeExtras.colors
    val now = System.currentTimeMillis()
    val daysUntil = ((bill.nextDueMillis - now) / (1000L * 60L * 60L * 24L))
    val isOverdue = bill.nextDueMillis < FormatUtils.dayStartMillis(now)
    val isDueSoon = !isOverdue && daysUntil <= 5
    val statusColor = when {
        !bill.active -> MaterialTheme.colorScheme.onSurfaceVariant
        bill.unused -> semantics.warning
        isOverdue -> semantics.expense
        isDueSoon -> semantics.warning
        else -> semantics.income
    }
    val statusText = when {
        !bill.active -> "Pausado"
        bill.unused -> "Sin usar"
        isOverdue -> "Vencido"
        isDueSoon -> "Próximo"
        else -> "Al día"
    }

    EditorialCard(onClick = onEdit) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CategoryBadge(icon = category.icon, tint = category.color, size = 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = bill.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${bill.recurrenceFrequency.label} · $accountName · ${FormatUtils.formatShortDate(bill.nextDueMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = (if (bill.transactionType == TransactionType.INCOME) "+" else "-") +
                            FormatUtils.formatMoney(bill.amountCents, currencySymbol, hideBalances),
                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = if (bill.transactionType == TransactionType.INCOME) semantics.income else semantics.expense
                    )
                    Spacer(Modifier.height(4.dp))
                    StatusPill(
                        text = statusText,
                        containerColor = statusColor.copy(alpha = 0.14f),
                        contentColor = statusColor
                    )
                }
            }
            if (bill.transactionType == TransactionType.EXPENSE) {
                Spacer(Modifier.height(8.dp))
                FilterChip(
                    selected = bill.unused,
                    onClick = onToggleUnused,
                    label = { Text(if (bill.unused) "Marcada sin usar" else "Marcar sin usar") }
                )
            }
            if (bill.active) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onEdit,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text(stringResource(R.string.action_edit))
                    }
                    Button(
                        onClick = onPay,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text(
                            if (bill.transactionType == TransactionType.INCOME) "Registrar ingreso"
                            else stringResource(R.string.action_register_payment),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
