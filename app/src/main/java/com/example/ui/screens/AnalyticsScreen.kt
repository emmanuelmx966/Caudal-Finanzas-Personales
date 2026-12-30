package com.example.ui.screens

import android.content.Intent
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.FormatUtils
import com.example.data.TransactionType
import com.example.ui.FinanceDashboardData
import com.example.ui.components.CashflowBarChart
import com.example.ui.components.CategoryDonutChart
import com.example.ui.components.EditorialCard
import com.example.ui.components.EmptyStatePanel
import com.example.ui.theme.CaudalThemeExtras

@Composable
fun AnalyticsScreen(
    data: FinanceDashboardData,
    onAddTransaction: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val semantics = CaudalThemeExtras.colors
    var periodOption by remember { mutableIntStateOf(0) } // 0 = Este mes, 1 = 3M, 2 = 6M, 3 = Todo
    var selectedExpenseKey by remember { mutableStateOf<String?>(null) }

    val monthKeys = remember(data.selectedMonthKey, periodOption) {
        when (periodOption) {
            0 -> setOf(data.selectedMonthKey)
            1 -> (0..2).map { FormatUtils.shiftMonthKey(data.selectedMonthKey, -it) }.toSet()
            2 -> (0..5).map { FormatUtils.shiftMonthKey(data.selectedMonthKey, -it) }.toSet()
            else -> null
        }
    }

    val periodTransactions = remember(data.transactions, monthKeys) {
        if (monthKeys == null) data.transactions
        else data.transactions.filter { FormatUtils.monthKeyFromMillis(it.dateMillis) in monthKeys }
    }
    val periodIncome = periodTransactions.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amountCents }
    val periodExpense = periodTransactions.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amountCents }
    val periodNet = periodIncome - periodExpense
    val savingsRate = if (periodIncome <= 0L) 0 else (((periodIncome - periodExpense).toDouble() / periodIncome.toDouble()) * 100.0).toInt().coerceIn(-999, 100)
    val expenseBreakdown = remember(data.transactions, monthKeys) {
        data.breakdownForMonths(TransactionType.EXPENSE, monthKeys)
    }
    val incomeBreakdown = remember(data.transactions, monthKeys) {
        data.breakdownForMonths(TransactionType.INCOME, monthKeys)
    }
    val sixMonthSeries = remember(data.transactions, data.selectedMonthKey) {
        data.lastSixMonthsSeries()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Análisis",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                IconButton(
                    onClick = {
                        val sendIntent = Intent().apply {
                            action = Intent.ACTION_SEND
                            putExtra(Intent.EXTRA_TEXT, data.buildShareReportText())
                            type = "text/plain"
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Compartir reporte financiero"))
                    },
                    modifier = Modifier.testTag("share_report_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = stringResource(R.string.action_share_report),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Period selector chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val labels = listOf("Este mes", "3 meses", "6 meses", "Todo")
                labels.forEachIndexed { idx, label ->
                    item {
                        FilterChip(
                            selected = periodOption == idx,
                            onClick = {
                                periodOption = idx
                                selectedExpenseKey = null
                            },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }

        // KPI Grid
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                KpiCard(
                    label = "Ingresos",
                    value = FormatUtils.formatCompactMoney(periodIncome, data.currencySymbol, data.hideBalances),
                    color = semantics.income,
                    modifier = Modifier.weight(1f)
                )
                KpiCard(
                    label = "Gastos",
                    value = FormatUtils.formatCompactMoney(periodExpense, data.currencySymbol, data.hideBalances),
                    color = semantics.expense,
                    modifier = Modifier.weight(1f)
                )
                KpiCard(
                    label = "Tasa ahorro",
                    value = "$savingsRate%",
                    color = if (periodNet >= 0) semantics.income else semantics.expense,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Cashflow 6-Month Chart
        item {
            EditorialCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Flujo de caja (últimos 6 meses)",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(12.dp))
                    CashflowBarChart(
                        points = sixMonthSeries,
                        currencySymbol = data.currencySymbol,
                        hideBalances = data.hideBalances
                    )
                }
            }
        }

        // Expense Breakdown Donut
        item {
            EditorialCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Distribución de gastos",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (expenseBreakdown.isEmpty()) {
                        EmptyStatePanel(
                            title = "Sin gastos en este periodo",
                            message = "Cuando registres gastos, verás exactamente en qué se va tu dinero.",
                            actionLabel = "Registrar gasto",
                            onAction = onAddTransaction,
                            showIllustration = false
                        )
                    } else {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Toca una categoría para enfocarla en el gráfico.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        CategoryDonutChart(
                            items = expenseBreakdown,
                            totalCents = periodExpense,
                            currencySymbol = data.currencySymbol,
                            hideBalances = data.hideBalances,
                            selectedCategoryKey = selectedExpenseKey,
                            onSelectCategory = { selectedExpenseKey = it }
                        )
                    }
                }
            }
        }

        // Income Breakdown
        if (incomeBreakdown.isNotEmpty()) {
            item {
                EditorialCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Fuentes de ingreso",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(12.dp))
                        incomeBreakdown.forEach { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${item.count} mov. · ${String.format("%.1f%%", item.percentage)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = FormatUtils.formatMoney(item.totalCents, data.currencySymbol, data.hideBalances),
                                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    color = semantics.income
                                )
                            }
                        }
                    }
                }
            }
        }

        // Daily insight card
        item {
            val daysDiv = when (periodOption) {
                0 -> 30
                1 -> 90
                2 -> 180
                else -> 30
            }
            val avgDaily = periodExpense / daysDiv
            val topCategory = expenseBreakdown.firstOrNull()
            EditorialCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Resumen ejecutivo",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    InsightLine("Balance neto del periodo", FormatUtils.formatMoney(periodNet, data.currencySymbol, data.hideBalances, showSign = true))
                    InsightLine("Gasto promedio diario estimado", FormatUtils.formatMoney(avgDaily, data.currencySymbol, data.hideBalances))
                    if (topCategory != null) {
                        InsightLine("Mayor categoría de gasto", "${topCategory.label} (${topCategory.percentage.toInt()}%)")
                    }
                    InsightLine("Total de movimientos", "${periodTransactions.size}")
                }
            }
        }
    }
}

@Composable
private fun KpiCard(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    EditorialCard(modifier = modifier) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = color,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun InsightLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
