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
import androidx.compose.material3.Surface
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.caudal.emmanuelmx.R
import com.caudal.emmanuelmx.data.FormatUtils
import com.caudal.emmanuelmx.data.TransactionType
import com.caudal.emmanuelmx.domain.InsightSeverity
import com.caudal.emmanuelmx.ui.FinanceDashboardData
import com.caudal.emmanuelmx.ui.components.CashflowBarChart
import com.caudal.emmanuelmx.ui.components.CategoryDonutChart
import com.caudal.emmanuelmx.ui.components.CaudalBrandHeader
import com.caudal.emmanuelmx.ui.components.CaudalStaggeredSection
import com.caudal.emmanuelmx.ui.components.EditorialCard
import com.caudal.emmanuelmx.ui.components.CaudalEmptyState
import com.caudal.emmanuelmx.ui.theme.CaudalIllustration
import com.caudal.emmanuelmx.ui.components.MonthlyExpenseHeatmap
import com.caudal.emmanuelmx.ui.components.SavingsLineAreaChart
import com.caudal.emmanuelmx.ui.components.SegmentedTabRow
import com.caudal.emmanuelmx.ui.components.StatusPill
import com.caudal.emmanuelmx.ui.components.rememberReducedMotionEnabled
import com.caudal.emmanuelmx.ui.theme.CaudalThemeExtras

@Composable
fun AnalyticsScreen(
    data: FinanceDashboardData,
    onAddTransaction: () -> Unit,
    onExportCsv: () -> Unit,
    onExportPdf: () -> Unit,
    onOpenProfile: () -> Unit = {},
    modifier: Modifier = Modifier,
    languageTag: String = "es"
) {
    val context = LocalContext.current
    val semantics = CaudalThemeExtras.colors
    val reducedMotion = rememberReducedMotionEnabled()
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
    val structuredInsights = remember(data, languageTag) { data.buildStructuredInsights(languageTag) }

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
                    text = stringResource(R.string.analytics_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.semantics { heading() }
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
                    Text(stringResource(R.string.analytics_export_csv))
                }
                OutlinedButton(
                    onClick = onExportPdf,
                    shape = CircleShape,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("analytics_export_pdf_btn")
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.analytics_export_pdf))
                }
            }
        }

        // Period selector pill tabs (Stitch Analisis.html)
        item {
            SegmentedTabRow(
                options = listOf(
                    stringResource(R.string.analytics_period_month),
                    stringResource(R.string.analytics_period_3m),
                    stringResource(R.string.analytics_period_6m),
                    stringResource(R.string.analytics_period_all)
                ),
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
                    label = stringResource(R.string.overview_income),
                    value = FormatUtils.formatCompactMoney(periodIncome, data.currencySymbol, data.hideBalances),
                    color = semantics.income,
                    modifier = Modifier.weight(1f)
                )
                KpiCard(
                    label = stringResource(R.string.overview_expenses),
                    value = FormatUtils.formatCompactMoney(periodExpense, data.currencySymbol, data.hideBalances),
                    color = semantics.expense,
                    modifier = Modifier.weight(1f)
                )
                KpiCard(
                    label = stringResource(R.string.analytics_savings_rate),
                    value = "$savingsRate%",
                    color = if (periodNet >= 0) semantics.income else semantics.expense,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Smart structured insights card
        if (structuredInsights.isNotEmpty()) {
            item {
                CaudalStaggeredSection(index = 1, reducedMotion = reducedMotion) {
                    EditorialCard {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Column {
                                    Text(
                                        text = stringResource(R.string.analytics_insights_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.semantics { heading() }
                                    )
                                    Text(
                                        text = stringResource(R.string.analytics_insights_subtitle),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            structuredInsights.forEach { insight ->
                                val (badgeContainer, badgeContent, severityLabel) = when (insight.severity) {
                                    InsightSeverity.ALERT -> Triple(semantics.expenseContainer, semantics.expense, stringResource(R.string.a11y_severity_alert))
                                    InsightSeverity.WARNING -> Triple(semantics.warningContainer, semantics.warning, stringResource(R.string.a11y_severity_warning))
                                    InsightSeverity.POSITIVE -> Triple(semantics.incomeContainer, semantics.income, stringResource(R.string.a11y_severity_positive))
                                    InsightSeverity.INFO -> Triple(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer, stringResource(R.string.a11y_severity_info))
                                }
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("analytics_insight_card_${insight.id}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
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
                                            insight.metricLabel?.let { metric ->
                                                StatusPill(
                                                    text = metric,
                                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                    contentColor = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                        Text(
                                            text = insight.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = insight.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Cashflow 6-Month Chart
        item {
            CaudalStaggeredSection(index = 2, reducedMotion = reducedMotion) {
                EditorialCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = stringResource(R.string.analytics_cashflow_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() }
                        )
                        Text(
                            text = stringResource(R.string.analytics_cashflow_hint),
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
        }

        // Cumulative Savings Line/Area Chart
        item {
            CaudalStaggeredSection(index = 3, reducedMotion = reducedMotion) {
                EditorialCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = stringResource(R.string.analytics_savings_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() }
                        )
                        Text(
                            text = stringResource(R.string.analytics_savings_hint),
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
        }

        // Monthly Spending Heatmap
        item {
            EditorialCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.analytics_heatmap_title, FormatUtils.formatMonthLabel(data.selectedMonthKey)),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() }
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
                        text = stringResource(R.string.analytics_donut_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() }
                    )
                    if (expenseBreakdown.isEmpty()) {
                        CaudalEmptyState(
                            illustration = CaudalIllustration.EMPTY_SEARCH,
                            title = "Sin gastos en este periodo",
                            message = "Cuando registres gastos, verás exactamente en qué se va tu dinero.",
                            actionLabel = "Registrar gasto",
                            onAction = onAddTransaction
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
            // "Todo" (all time) previously divided by a fixed 30, overstating the
            // daily average; derive the real day span from the data instead.
            val daysDiv = when (periodOption) {
                0 -> 30
                1 -> 90
                2 -> 180
                else -> {
                    val minDate = periodTransactions.minOfOrNull { it.dateMillis }
                    val maxDate = periodTransactions.maxOfOrNull { it.dateMillis }
                    if (minDate != null && maxDate != null && maxDate > minDate) {
                        (((maxDate - minDate) / 86_400_000L) + 1L).coerceIn(1L, 3650L).toInt()
                    } else 30
                }
            }
            val avgDaily = if (daysDiv > 0) periodExpense / daysDiv else 0L
            val topCategory = expenseBreakdown.firstOrNull()
            EditorialCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.analytics_executive_summary),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() }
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
