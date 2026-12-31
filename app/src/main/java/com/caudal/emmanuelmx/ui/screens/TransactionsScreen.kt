package com.caudal.emmanuelmx.ui.screens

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
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.caudal.emmanuelmx.data.FormatUtils
import com.caudal.emmanuelmx.data.TransactionRecord
import com.caudal.emmanuelmx.data.TransactionType
import com.caudal.emmanuelmx.ui.FinanceDashboardData
import com.caudal.emmanuelmx.ui.components.CaudalBrandHeader
import com.caudal.emmanuelmx.ui.components.EditorialCard
import com.caudal.emmanuelmx.ui.components.EmptyStatePanel
import com.caudal.emmanuelmx.ui.components.MonthSelectorBar
import com.caudal.emmanuelmx.ui.components.MonthlyExpenseHeatmap
import com.caudal.emmanuelmx.ui.components.SegmentedTabRow
import com.caudal.emmanuelmx.ui.components.TransactionRow
import com.caudal.emmanuelmx.ui.theme.CaudalThemeExtras

private enum class TxSortOrder(val label: String) {
    DATE_DESC("Fecha ↓"),
    AMOUNT_DESC("Monto ↓"),
    AMOUNT_ASC("Monto ↑"),
    CATEGORY("Categoría")
}

@Composable
fun TransactionsScreen(
    data: FinanceDashboardData,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onResetMonth: () -> Unit,
    onAddTransaction: () -> Unit,
    onEditTransaction: (TransactionRecord) -> Unit,
    onRestoreTransaction: (TransactionRecord) -> Unit,
    onPermanentDeleteTransaction: (TransactionRecord) -> Unit,
    onOpenProfile: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedTypeFilter by remember { mutableStateOf<TransactionType?>(null) }
    var selectedAccountFilter by remember { mutableStateOf<String?>(null) }
    var selectedTagFilter by remember { mutableStateOf<String?>(null) }
    var sortOrder by remember { mutableStateOf(TxSortOrder.DATE_DESC) }
    var calendarMode by remember { mutableStateOf(false) }
    var sectionTab by remember { mutableIntStateOf(0) } // 0 = Activos, 1 = Papelera
    val semantics = CaudalThemeExtras.colors

    val filteredTransactions = remember(
        data.monthTransactions,
        data.customCategories,
        searchQuery,
        selectedTypeFilter,
        selectedAccountFilter,
        selectedTagFilter,
        sortOrder
    ) {
        val base = data.monthTransactions.filter { tx ->
            val matchesType = selectedTypeFilter == null || tx.transactionType == selectedTypeFilter
            val matchesAccount = selectedAccountFilter == null ||
                tx.accountId == selectedAccountFilter || tx.toAccountId == selectedAccountFilter
            val matchesTag = selectedTagFilter == null || tx.tags.contains(selectedTagFilter)
            val catLabel = data.categoryLabel(tx.categoryKey)
            val amountStr = FormatUtils.centsToInputString(tx.amountCents)
            val matchesQuery = searchQuery.isBlank() ||
                tx.note.contains(searchQuery, ignoreCase = true) ||
                catLabel.contains(searchQuery, ignoreCase = true) ||
                amountStr.contains(searchQuery, ignoreCase = true) ||
                tx.tags.any { it.contains(searchQuery, ignoreCase = true) } ||
                (data.accountById(tx.accountId)?.name?.contains(searchQuery, ignoreCase = true) == true)
            matchesType && matchesAccount && matchesTag && matchesQuery
        }
        when (sortOrder) {
            TxSortOrder.DATE_DESC -> base.sortedByDescending { it.dateMillis }
            TxSortOrder.AMOUNT_DESC -> base.sortedByDescending { it.amountCents }
            TxSortOrder.AMOUNT_ASC -> base.sortedBy { it.amountCents }
            TxSortOrder.CATEGORY -> base.sortedBy { data.categoryLabel(it.categoryKey) }
        }
    }

    val groupedByDay = remember(filteredTransactions, sortOrder) {
        filteredTransactions.groupBy { FormatUtils.dayStartMillis(it.dateMillis) }
            .toSortedMap(compareByDescending { it })
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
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
                    text = "Movimientos",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (sectionTab == 0) {
                    Row {
                        IconButton(
                            onClick = {
                                val nextIdx = (TxSortOrder.entries.indexOf(sortOrder) + 1) % TxSortOrder.entries.size
                                sortOrder = TxSortOrder.entries[nextIdx]
                            },
                            modifier = Modifier.testTag("tx_sort_btn")
                        ) {
                            Icon(Icons.Rounded.SwapVert, contentDescription = "Cambiar orden: ${sortOrder.label}")
                        }
                        IconButton(
                            onClick = { calendarMode = !calendarMode },
                            modifier = Modifier.testTag("tx_view_toggle_btn")
                        ) {
                            Icon(
                                imageVector = if (calendarMode) Icons.Rounded.FormatListBulleted else Icons.Rounded.CalendarMonth,
                                contentDescription = if (calendarMode) "Vista de lista" else "Vista de calendario"
                            )
                        }
                    }
                }
            }
        }

        item {
            SegmentedTabRow(
                options = listOf("Activos", "Papelera (${data.trashTransactions.size})"),
                selectedIndex = sectionTab,
                onSelect = { sectionTab = it }
            )
        }

        if (sectionTab == 1) {
            if (data.trashTransactions.isEmpty()) {
                item {
                    EditorialCard {
                        EmptyStatePanel(
                            title = "Papelera vacía",
                            message = "Los movimientos que elimines permanecerán aquí durante 30 días por si deseas restaurarlos.",
                            showIllustration = false
                        )
                    }
                }
            } else {
                items(data.trashTransactions, key = { it.id }) { tx ->
                    EditorialCard {
                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
                            TransactionRow(
                                tx = tx,
                                accountName = data.accountById(tx.accountId)?.name ?: "Cuenta",
                                toAccountName = tx.toAccountId?.let { data.accountById(it)?.name },
                                currencySymbol = data.currencySymbol,
                                hideBalances = data.hideBalances,
                                onClick = {},
                                customCategories = data.customCategories
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onRestoreTransaction(tx) },
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.RestoreFromTrash, contentDescription = null)
                                    Text(" Restaurar")
                                }
                                OutlinedButton(
                                    onClick = { onPermanentDeleteTransaction(tx) },
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                    Text(" Borrar", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
            return@LazyColumn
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

        if (calendarMode) {
            item {
                EditorialCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Mapa de gastos diarios",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        MonthlyExpenseHeatmap(
                            monthKey = data.selectedMonthKey,
                            dailyExpenses = data.dailyExpensesForMonth(data.selectedMonthKey),
                            currencySymbol = data.currencySymbol,
                            hideBalances = data.hideBalances
                        )
                    }
                }
            }
        }

        // Search
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Buscar por nota, monto, categoría o #etiqueta") },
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

        // Type Filter Chips + Sort label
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
                item {
                    FilterChip(
                        selected = sortOrder != TxSortOrder.DATE_DESC,
                        onClick = {
                            val nextIdx = (TxSortOrder.entries.indexOf(sortOrder) + 1) % TxSortOrder.entries.size
                            sortOrder = TxSortOrder.entries[nextIdx]
                        },
                        label = { Text("Orden: ${sortOrder.label}") }
                    )
                }
            }
        }

        // Account & Tag Filter Chips
        if (data.activeAccounts.size > 1 || data.allAvailableTags.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(data.activeAccounts, key = { "acc_${it.id}" }) { acc ->
                        FilterChip(
                            selected = selectedAccountFilter == acc.id,
                            onClick = { selectedAccountFilter = if (selectedAccountFilter == acc.id) null else acc.id },
                            label = { Text(acc.name) }
                        )
                    }
                    items(data.allAvailableTags, key = { "tag_$it" }) { tag ->
                        FilterChip(
                            selected = selectedTagFilter == tag,
                            onClick = { selectedTagFilter = if (selectedTagFilter == tag) null else tag },
                            label = { Text("#$tag") }
                        )
                    }
                }
            }
        }

        if (filteredTransactions.isEmpty()) {
            item {
                EditorialCard {
                    EmptyStatePanel(
                        title = if (searchQuery.isNotBlank() || selectedTypeFilter != null || selectedAccountFilter != null || selectedTagFilter != null) {
                            "Sin resultados"
                        } else {
                            "Sin movimientos este mes"
                        },
                        message = if (searchQuery.isNotBlank() || selectedTypeFilter != null || selectedAccountFilter != null || selectedTagFilter != null) {
                            "Prueba cambiando los filtros o el término de búsqueda."
                        } else {
                            "Registra ingresos, gastos o transferencias para llevar un historial preciso."
                        },
                        actionLabel = "Agregar movimiento",
                        onAction = onAddTransaction
                    )
                }
            }
        } else if (sortOrder != TxSortOrder.DATE_DESC) {
            item {
                EditorialCard {
                    Column {
                        filteredTransactions.forEachIndexed { idx, tx ->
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
