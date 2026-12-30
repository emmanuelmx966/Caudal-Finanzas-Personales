package com.example.ui.screens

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
import androidx.compose.material3.Button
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.Budget
import com.example.data.CategoryCatalog
import com.example.data.FormatUtils
import com.example.data.RecurringBill
import com.example.data.TransactionType
import com.example.ui.FinanceDashboardData
import com.example.ui.components.AnimatedLinearMeter
import com.example.ui.components.CategoryBadge
import com.example.ui.components.EditorialCard
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.MonthSelectorBar
import com.example.ui.components.SectionHeader
import com.example.ui.components.SegmentedTabRow
import com.example.ui.components.StatusPill
import com.example.ui.theme.CaudalThemeExtras

@Composable
fun PlanScreen(
    data: FinanceDashboardData,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onResetMonth: () -> Unit,
    onAddBudget: () -> Unit,
    onEditBudget: (Budget) -> Unit,
    onAddRecurring: () -> Unit,
    onEditRecurring: (RecurringBill) -> Unit,
    onPayRecurring: (RecurringBill) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val semantics = CaudalThemeExtras.colors

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "Planificación",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        item {
            SegmentedTabRow(
                options = listOf("Presupuestos", "Recurrentes"),
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it }
            )
        }

        if (selectedTab == 0) {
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
                        ratio >= 1f -> semantics.expense
                        ratio >= 0.8f -> semantics.warning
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
                                    text = "Presupuesto total",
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
                                text = "de ${FormatUtils.formatMoney(data.totalBudgetLimitCents, data.currencySymbol, data.hideBalances)} presupuestados",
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
                                    Text("Restante", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = FormatUtils.formatMoney(remaining, data.currencySymbol, data.hideBalances, showSign = remaining < 0),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        color = if (remaining >= 0) semantics.income else semantics.expense
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("Seguro por día", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = FormatUtils.formatMoney(data.safeDailySpendCents, data.currencySymbol, data.hideBalances),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                SectionHeader(
                    title = "Categorías presupuestadas",
                    actionLabel = "+ Nuevo",
                    onActionClick = onAddBudget
                )
            }

            if (data.monthBudgets.isEmpty()) {
                item {
                    EditorialCard {
                        EmptyStatePanel(
                            title = "Sin presupuestos para este mes",
                            message = "Define límites por categoría para recibir alertas visuales antes de pasarte.",
                            actionLabel = "Crear presupuesto",
                            onAction = onAddBudget
                        )
                    }
                }
            } else {
                items(data.monthBudgets, key = { it.id }) { budget ->
                    BudgetItemCard(
                        budget = budget,
                        spentCents = data.spentForCategoryInMonth(budget.categoryKey, budget.monthKey),
                        currencySymbol = data.currencySymbol,
                        hideBalances = data.hideBalances,
                        onClick = { onEditBudget(budget) }
                    )
                }
            }
        } else {
            item {
                SectionHeader(
                    title = "Pagos e ingresos recurrentes",
                    actionLabel = "+ Nuevo",
                    onActionClick = onAddRecurring
                )
            }

            if (data.recurringBills.isEmpty()) {
                item {
                    EditorialCard {
                        EmptyStatePanel(
                            title = "Sin movimientos recurrentes",
                            message = "Controla suscripciones, renta, servicios o salario y regístralos en un solo toque.",
                            actionLabel = "Agregar recurrente",
                            onAction = onAddRecurring
                        )
                    }
                }
            } else {
                items(data.recurringBills, key = { it.id }) { bill ->
                    RecurringBillCard(
                        bill = bill,
                        accountName = data.accountById(bill.accountId)?.name ?: "Cuenta",
                        currencySymbol = data.currencySymbol,
                        hideBalances = data.hideBalances,
                        onPay = { onPayRecurring(bill) },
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

@Composable
private fun BudgetItemCard(
    budget: Budget,
    spentCents: Long,
    currencySymbol: String,
    hideBalances: Boolean,
    onClick: () -> Unit
) {
    val category = CategoryCatalog.find(budget.categoryKey)
    val semantics = CaudalThemeExtras.colors
    val ratio = if (budget.monthlyLimitCents > 0L) spentCents.toFloat() / budget.monthlyLimitCents.toFloat() else 0f
    val pct = (ratio * 100).toInt()
    val statusColor = when {
        ratio >= 1f -> semantics.expense
        pct >= budget.alertThresholdPct -> semantics.warning
        else -> semantics.income
    }
    val statusLabel = when {
        ratio >= 1f -> "Excedido"
        pct >= budget.alertThresholdPct -> "Cerca del límite"
        else -> "En control"
    }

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
                    Text(
                        text = "${FormatUtils.formatMoney(spentCents, currencySymbol, hideBalances)} / ${FormatUtils.formatMoney(budget.monthlyLimitCents, currencySymbol, hideBalances)}",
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
                val diff = budget.monthlyLimitCents - spentCents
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
    onPay: () -> Unit,
    onEdit: () -> Unit
) {
    val category = CategoryCatalog.find(bill.categoryKey)
    val semantics = CaudalThemeExtras.colors
    val now = System.currentTimeMillis()
    val daysUntil = ((bill.nextDueMillis - now) / (1000L * 60L * 60L * 24L))
    val isOverdue = bill.nextDueMillis < FormatUtils.dayStartMillis(now)
    val isDueSoon = !isOverdue && daysUntil <= 5
    val statusColor = when {
        !bill.active -> MaterialTheme.colorScheme.onSurfaceVariant
        isOverdue -> semantics.expense
        isDueSoon -> semantics.warning
        else -> semantics.income
    }
    val statusText = when {
        !bill.active -> "Pausado"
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
            if (bill.active) {
                Spacer(Modifier.height(12.dp))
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
