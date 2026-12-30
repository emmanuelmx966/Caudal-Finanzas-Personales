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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.CategoryCatalog
import com.example.data.FormatUtils
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.ui.FinanceDashboardData
import com.example.ui.components.EditorialCard
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.MonthSelectorBar
import com.example.ui.components.TransactionRow
import com.example.ui.theme.CaudalThemeExtras

@Composable
fun TransactionsScreen(
    data: FinanceDashboardData,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onResetMonth: () -> Unit,
    onAddTransaction: () -> Unit,
    onEditTransaction: (TransactionRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedTypeFilter by remember { mutableStateOf<TransactionType?>(null) }
    val semantics = CaudalThemeExtras.colors

    val filteredTransactions = remember(data.monthTransactions, searchQuery, selectedTypeFilter) {
        data.monthTransactions.filter { tx ->
            val matchesType = selectedTypeFilter == null || tx.transactionType == selectedTypeFilter
            val matchesQuery = searchQuery.isBlank() ||
                tx.note.contains(searchQuery, ignoreCase = true) ||
                CategoryCatalog.find(tx.categoryKey).label.contains(searchQuery, ignoreCase = true) ||
                (data.accountById(tx.accountId)?.name?.contains(searchQuery, ignoreCase = true) == true)
            matchesType && matchesQuery
        }
    }

    val groupedByDay = remember(filteredTransactions) {
        filteredTransactions.groupBy { FormatUtils.dayStartMillis(it.dateMillis) }
            .toSortedMap(compareByDescending { it })
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Movimientos",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        item {
            MonthSelectorBar(
                monthKey = data.selectedMonthKey,
                onPrevious = onPreviousMonth,
                onNext = onNextMonth,
                onResetCurrent = onResetMonth
            )
        }

        // Monthly totals strip
        item {
            EditorialCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 14.dp, horizontal = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    SummaryMiniColumn(
                        label = "Ingresos",
                        value = FormatUtils.formatMoney(data.monthIncomeCents, data.currencySymbol, data.hideBalances, decimals = 0),
                        color = semantics.income
                    )
                    SummaryMiniColumn(
                        label = "Gastos",
                        value = FormatUtils.formatMoney(data.monthExpenseCents, data.currencySymbol, data.hideBalances, decimals = 0),
                        color = semantics.expense
                    )
                    SummaryMiniColumn(
                        label = "Balance",
                        value = FormatUtils.formatMoney(data.monthNetCents, data.currencySymbol, data.hideBalances, showSign = true, decimals = 0),
                        color = if (data.monthNetCents >= 0) semantics.income else semantics.expense
                    )
                }
            }
        }

        // Search
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Buscar por nota, categoría o cuenta") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Limpiar búsqueda")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("transactions_search_input")
            )
        }

        // Filter Chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedTypeFilter == null,
                        onClick = { selectedTypeFilter = null },
                        label = { Text("Todos") }
                    )
                }
                item {
                    FilterChip(
                        selected = selectedTypeFilter == TransactionType.EXPENSE,
                        onClick = { selectedTypeFilter = TransactionType.EXPENSE },
                        label = { Text("Gastos") }
                    )
                }
                item {
                    FilterChip(
                        selected = selectedTypeFilter == TransactionType.INCOME,
                        onClick = { selectedTypeFilter = TransactionType.INCOME },
                        label = { Text("Ingresos") }
                    )
                }
                item {
                    FilterChip(
                        selected = selectedTypeFilter == TransactionType.TRANSFER,
                        onClick = { selectedTypeFilter = TransactionType.TRANSFER },
                        label = { Text("Transferencias") }
                    )
                }
            }
        }

        if (groupedByDay.isEmpty()) {
            item {
                EditorialCard {
                    EmptyStatePanel(
                        title = if (searchQuery.isNotBlank() || selectedTypeFilter != null) {
                            "Sin resultados"
                        } else {
                            "Sin movimientos este mes"
                        },
                        message = if (searchQuery.isNotBlank() || selectedTypeFilter != null) {
                            "Prueba cambiando los filtros o el término de búsqueda."
                        } else {
                            "Registra ingresos, gastos o transferencias para llevar un historial preciso."
                        },
                        actionLabel = "Agregar movimiento",
                        onAction = onAddTransaction
                    )
                }
            }
        } else {
            groupedByDay.forEach { (dayMillis, txs) ->
                val dayNet = txs.sumOf { tx ->
                    when (tx.transactionType) {
                        TransactionType.INCOME -> tx.amountCents
                        TransactionType.EXPENSE -> -tx.amountCents
                        TransactionType.TRANSFER -> 0L
                    }
                }
                item(key = "day_$dayMillis") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = FormatUtils.formatDayHeader(dayMillis),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (dayNet != 0L) {
                                Text(
                                    text = FormatUtils.formatMoney(dayNet, data.currencySymbol, data.hideBalances, showSign = true),
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = if (dayNet > 0) semantics.income else semantics.expense
                                )
                            }
                        }
                        EditorialCard {
                            Column {
                                txs.forEachIndexed { idx, tx ->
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
                                        onClick = { onEditTransaction(tx) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryMiniColumn(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}
