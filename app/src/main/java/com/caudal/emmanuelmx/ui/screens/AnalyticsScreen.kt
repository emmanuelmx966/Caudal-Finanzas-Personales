package com.caudal.emmanuelmx.ui.screens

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.caudal.emmanuelmx.R
import com.caudal.emmanuelmx.data.FormatUtils
import com.caudal.emmanuelmx.data.TransactionType
import com.caudal.emmanuelmx.ui.FinanceDashboardData
import com.caudal.emmanuelmx.ui.components.CashflowBarChart
import com.caudal.emmanuelmx.ui.components.CategoryDonutChart
import com.caudal.emmanuelmx.ui.components.CaudalBrandHeader
import com.caudal.emmanuelmx.ui.components.EditorialCard
import com.caudal.emmanuelmx.ui.components.EmptyStatePanel
import com.caudal.emmanuelmx.ui.components.MonthlyExpenseHeatmap
import com.caudal.emmanuelmx.ui.components.SavingsLineAreaChart
import com.caudal.emmanuelmx.ui.components.SegmentedTabRow
import com.caudal.emmanuelmx.ui.theme.CaudalThemeExtras

@Composable
fun AnalyticsScreen(
    data: FinanceDashboardData,
    onAddTransaction: () -> Unit,
    onExportCsv: () -> Unit,
    onExportPdf: () -> Unit,
    onOpenProfile: () -> Unit = {},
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

    val periodTransactions = remember(data.activeTransactions, monthKeys) {
        if (monthKeys == null) data.activeTransactions
        else data.activeTransactions.filter { FormatUtils.monthKeyFromMillis(it.dateMillis) in monthKeys }
    }
    val periodIncome = periodTransactions.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amountCents }
    val periodExpense = periodTransactions.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amountCents }
    val periodNet = periodIncome - periodExpense
    val savingsRate = if (periodIncome <= 0L) 0 else (((periodIncome - periodExpense).toDouble() / periodIncome.toDouble()) * 100.0).toInt().coerceIn(-999, 100)
    val expenseBreakdown = remember(data.activeTransactions, data.customCategories, monthKeys) {
        data.breakdownForMonths(TransactionType.EXPENSE, monthKeys)
    }
    val incomeBreakdown = remember(data.activeTransactions, data.customCategories, monthKeys) {
        data.breakdownForMonths(TransactionType.INCOME, monthKeys)
    }
    val tagBreakdown = remember(data.activeTransactions, monthKeys) {
        data.tagBreakdownForMonths(monthKeys)
    }
    val sixMonthSeries = remember(data.activeTransactions, data.selectedMonthKey) {
        data.lastSixMonthsSeries()
    }
    val insights = remember(data) { data.buildInsights() }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            CaudalBrandHeader(
                displayName = data.profile.displayName,
                onOpenProfile = onOpenProfile
            )
        }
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

        // Export action strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onExportCsv,
                    shape = CircleShape,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("analytics_export_csv_btn")
                ) {
                    Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Exportar CSV")
                }
                OutlinedButton(
                    onClick = onExportPdf,
                    shape = CircleShape,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("analytics_export_pdf_btn")
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Reporte PDF")
                }
            }
        }

        // Period selector pill tabs (Stitch Analisis.html)
        item {
            SegmentedTabRow(
                options = listOf("Mes", "3M", "6M", "Todo"),
                selectedIndex = periodOption,
                onSelect = {
                    periodOption = it
                    selectedExpenseKey = null
                }
            )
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

        // Auto-insights card
        if (insights.isNotEmpty()) {
            item {
                EditorialCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Hallazgos del mes", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        insights.forEach { text ->
                            Text(
                                text = "• $text",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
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
                    Text(
                        text = "Toca una barra o haz zoom para explorar cada mes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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

        // Cumulative Savings Line/Area Chart
        item {
            EditorialCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Tendencia de ahorro acumulado",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Toca o desliza sobre la curva para ver el ahorro acumulado.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    SavingsLineAreaChart(
                        points = sixMonthSeries,
                        currencySymbol = data.currencySymbol,
                        hideBalances = data.hideBalances
                    )
                }
            }
        }

        // Monthly Spending Heatmap
        item {
            EditorialCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Mapa de calor diario (${FormatUtils.formatMonthLabel(data.selectedMonthKey)})",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(12.dp))
                    MonthlyExpenseHeatmap(
                        monthKey = data.selectedMonthKey,
                        dailyExpenses = data.dailyExpensesForMonth(data.selectedMonthKey),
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
                            onSelectCategory = { selectedExpenseKey = it },
                            customCategories = data.customCategories
                        )
                    }
                }
            }
        }

        // Tag Breakdown
        if (tagBreakdown.isNotEmpty()) {
            item {
                EditorialCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Gastos por etiqueta",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        tagBreakdown.take(8).forEach { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "#${item.tag} (${item.count} mov.)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = FormatUtils.formatMoney(item.totalCents, data.currencySymbol, data.hideBalances),
                                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    color = semantics.expense
                                )
                            }
                        }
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

        // Executive summary card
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
