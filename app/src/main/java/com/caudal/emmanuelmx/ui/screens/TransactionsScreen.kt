package com.caudal.emmanuelmx.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.caudal.emmanuelmx.R
import com.caudal.emmanuelmx.data.FormatUtils
import com.caudal.emmanuelmx.data.TransactionRecord
import com.caudal.emmanuelmx.data.TransactionType
import com.caudal.emmanuelmx.domain.TransactionFilterCriteria
import com.caudal.emmanuelmx.domain.TransactionSearchEngine
import com.caudal.emmanuelmx.ui.FinanceDashboardData
import com.caudal.emmanuelmx.ui.components.CaudalBrandHeader
import com.caudal.emmanuelmx.ui.components.CaudalEmptyState
import com.caudal.emmanuelmx.ui.components.DeleteConfirmDialog
import com.caudal.emmanuelmx.ui.components.EditorialCard
import com.caudal.emmanuelmx.ui.components.MonthSelectorBar
import com.caudal.emmanuelmx.ui.components.MonthlyExpenseHeatmap
import com.caudal.emmanuelmx.ui.components.SegmentedTabRow
import com.caudal.emmanuelmx.ui.components.TransactionRow
import com.caudal.emmanuelmx.ui.components.rememberCaudalHaptics
import com.caudal.emmanuelmx.ui.theme.CaudalThemeExtras
import com.caudal.emmanuelmx.ui.theme.CaudalIllustration
import kotlinx.coroutines.delay

private enum class TxSortOrder(val label: String) {
    DATE_DESC("Fecha ↓"),
    AMOUNT_DESC("Monto ↓"),
    AMOUNT_ASC("Monto ↑"),
    CATEGORY("Categoría")
}

/** Debounce window for the search field (Tarea 2.3: instant search). */
private const val SEARCH_DEBOUNCE_MS = 300L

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
    onSoftDeleteTransaction: (TransactionRecord) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedTypeFilter by remember { mutableStateOf<TransactionType?>(null) }
    var selectedAccountFilter by remember { mutableStateOf<String?>(null) }
    var selectedCategoryFilter by remember { mutableStateOf<String?>(null) }
    var selectedTagFilter by remember { mutableStateOf<String?>(null) }
    var minAmountInput by remember { mutableStateOf("") }
    var maxAmountInput by remember { mutableStateOf("") }
    var featuredOnly by remember { mutableStateOf(false) }
    var showAmountFilterDialog by remember { mutableStateOf(false) }
    var sortOrder by remember { mutableStateOf(TxSortOrder.DATE_DESC) }
    var calendarMode by remember { mutableStateOf(false) }
    var sectionTab by remember { mutableIntStateOf(0) } // 0 = Activos, 1 = Papelera
    val semantics = CaudalThemeExtras.colors
    val haptics = rememberCaudalHaptics()

    // Tarea 2.3 — instant search: keystrokes update the field immediately (60fps
    // typing) but the heavy filter only recomputes when typing pauses for
    // SEARCH_DEBOUNCE_MS, keeping the <200ms response budget with 1000+ rows.
    // Clearing the query applies INSTANTLY (no point debouncing an empty filter).
    var debouncedQuery by remember { mutableStateOf("") }
    LaunchedEffect(searchQuery) {
        if (searchQuery == debouncedQuery) return@LaunchedEffect
        if (searchQuery.isEmpty()) {
            debouncedQuery = ""
            return@LaunchedEffect
        }
        delay(SEARCH_DEBOUNCE_MS)
        debouncedQuery = searchQuery
    }

    val unusualIds = remember(data.activeTransactions) {
        TransactionSearchEngine.findUnusualTransactionIds(data.activeTransactions)
    }

    val criteria = remember(
        debouncedQuery, selectedTypeFilter, selectedAccountFilter,
        selectedCategoryFilter, selectedTagFilter, minAmountInput, maxAmountInput, featuredOnly
    ) {
        TransactionFilterCriteria(
            query = debouncedQuery,
            type = selectedTypeFilter,
            accountId = selectedAccountFilter,
            categoryKey = selectedCategoryFilter,
            tag = selectedTagFilter,
            minAmountCents = FormatUtils.parseAmountToCents(minAmountInput),
            maxAmountCents = FormatUtils.parseAmountToCents(maxAmountInput),
            featuredOnly = featuredOnly
        )
    }

    val filteredTransactions = remember(
        data.monthTransactions,
        data.customCategories,
        criteria,
        sortOrder,
        unusualIds
    ) {
        val base = TransactionSearchEngine.filter(
            transactions = data.monthTransactions,
            criteria = criteria,
            categoryLabelProvider = { data.categoryLabel(it) },
            accountNameProvider = { data.accountById(it)?.name.orEmpty() },
            unusualIds = unusualIds
        )
        when (sortOrder) {
            TxSortOrder.DATE_DESC -> base.sortedByDescending { it.dateMillis }
            TxSortOrder.AMOUNT_DESC -> base.sortedByDescending { it.amountCents }
            TxSortOrder.AMOUNT_ASC -> base.sortedBy { it.amountCents }
            TxSortOrder.CATEGORY -> base.sortedBy { data.categoryLabel(it.categoryKey) }
        }
    }

    val availableCategories = remember(data.monthTransactions) {
        data.monthTransactions.map { it.categoryKey }.distinct().sortedBy { data.categoryLabel(it) }
    }

    if (showAmountFilterDialog) {
        var draftMin by remember { mutableStateOf(minAmountInput) }
        var draftMax by remember { mutableStateOf(maxAmountInput) }
        val minParseError = FormatUtils.parseAmountToCents(draftMin.trim())?.let { it < 0L } ?: false
        val maxCents = FormatUtils.parseAmountToCents(draftMax.trim())
        val minCents = FormatUtils.parseAmountToCents(draftMin.trim())
        val rangeInvalid = minCents != null && maxCents != null && minCents > maxCents
        AlertDialog(
            onDismissRequest = { showAmountFilterDialog = false },
            title = { Text("Filtrar por monto (${data.currencySymbol})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = draftMin,
                        onValueChange = { draftMin = it },
                        label = { Text("Monto mínimo") },
                        isError = minParseError || rangeInvalid,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = draftMax,
                        onValueChange = { draftMax = it },
                        isError = rangeInvalid,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (rangeInvalid) {
                        Text(
                            "El monto mínimo no puede superar el máximo.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !minParseError && !rangeInvalid,
                    onClick = {
                        minAmountInput = draftMin.trim()
                        maxAmountInput = draftMax.trim()
                        showAmountFilterDialog = false
                    }
                ) { Text("Aplicar") }
            },
            dismissButton = {
                TextButton(onClick = {
                    minAmountInput = ""
                    maxAmountInput = ""
                    showAmountFilterDialog = false
                }) { Text("Limpiar") }
            }
        )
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
                    text = stringResource(R.string.tx_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.semantics { heading() }
                )
                if (sectionTab == 0) {
                    Row {
                        IconButton(
                            onClick = {
                                haptics.tap()
                                val nextIdx = (TxSortOrder.entries.indexOf(sortOrder) + 1) % TxSortOrder.entries.size
                                sortOrder = TxSortOrder.entries[nextIdx]
                            },
                            modifier = Modifier.testTag("tx_sort_btn")
                        ) {
                            Icon(Icons.Rounded.SwapVert, contentDescription = "Cambiar orden: ${sortOrder.label}")
                        }
                        IconButton(
                            onClick = {
                                haptics.tap()
                                calendarMode = !calendarMode
                            },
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
                options = listOf(
                    stringResource(R.string.tx_tab_active),
                    stringResource(R.string.tx_tab_trash, data.trashTransactions.size)
                ),
                selectedIndex = sectionTab,
                onSelect = { sectionTab = it }
            )
        }

        if (sectionTab == 1) {
            if (data.trashTransactions.isEmpty()) {
                item {
                    EditorialCard {
                        CaudalEmptyState(
                            illustration = CaudalIllustration.EMPTY_TRANSACTIONS,
                            title = "Papelera vacía",
                            message = "Los movimientos que elimines permanecerán aquí durante 30 días por si deseas restaurarlos."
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
                                var confirmPermDelete by remember { mutableStateOf(false) }
                                OutlinedButton(
                                    onClick = { confirmPermDelete = true },
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                    Text(" Borrar", color = MaterialTheme.colorScheme.error)
                                }
                                if (confirmPermDelete) {
                                    DeleteConfirmDialog(
                                        title = "Borrar definitivamente",
                                        message = "Este movimiento se archivará de forma permanente y no podrá restaurarse desde la papelera. ¿Continuar?",
                                        onConfirm = {
                                            confirmPermDelete = false
                                            onPermanentDeleteTransaction(tx)
                                        },
                                        onDismiss = { confirmPermDelete = false }
                                    )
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
                        label = stringResource(R.string.overview_income),
                        value = FormatUtils.formatMoney(data.monthIncomeCents, data.currencySymbol, data.hideBalances, decimals = 0),
                        color = semantics.income
                    )
                    SummaryMiniColumn(
                        label = stringResource(R.string.overview_expenses),
                        value = FormatUtils.formatMoney(data.monthExpenseCents, data.currencySymbol, data.hideBalances, decimals = 0),
                        color = semantics.expense
                    )
                    SummaryMiniColumn(
                        label = stringResource(R.string.overview_net_balance),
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
                placeholder = { Text(stringResource(R.string.tx_search_placeholder)) },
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
                        onClick = { haptics.tap(); selectedTypeFilter = null },
                        label = { Text(stringResource(R.string.tx_filter_all)) }
                    )
                }
                item {
                    FilterChip(
                        selected = selectedTypeFilter == TransactionType.EXPENSE,
                        onClick = { haptics.tap(); selectedTypeFilter = TransactionType.EXPENSE },
                        label = { Text(stringResource(R.string.tx_filter_expenses)) }
                    )
                }
                item {
                    FilterChip(
                        selected = selectedTypeFilter == TransactionType.INCOME,
                        onClick = { haptics.tap(); selectedTypeFilter = TransactionType.INCOME },
                        label = { Text(stringResource(R.string.tx_filter_income)) }
                    )
                }
                item {
                    FilterChip(
                        selected = selectedTypeFilter == TransactionType.TRANSFER,
                        onClick = { haptics.tap(); selectedTypeFilter = TransactionType.TRANSFER },
                        label = { Text(stringResource(R.string.tx_filter_transfers)) }
                    )
                }
                item {
                    FilterChip(
                        selected = featuredOnly,
                        onClick = { haptics.tap(); featuredOnly = !featuredOnly },
                        leadingIcon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
                        label = { Text(stringResource(R.string.tx_filter_featured)) },
                        modifier = Modifier.testTag("tx_featured_chip")
                    )
                }
                item {
                    FilterChip(
                        selected = minAmountInput.isNotBlank() || maxAmountInput.isNotBlank(),
                        onClick = { haptics.tap(); showAmountFilterDialog = true },
                        leadingIcon = { Icon(Icons.Rounded.Tune, contentDescription = null) },
                        label = { Text(stringResource(R.string.tx_filter_amount)) },
                        modifier = Modifier.testTag("tx_amount_filter_chip")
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
                if (criteria.hasAnyFilter) {
                    item {
                        FilterChip(
                            selected = false,
                            onClick = {
                                searchQuery = ""
                                selectedTypeFilter = null
                                selectedAccountFilter = null
                                selectedCategoryFilter = null
                                selectedTagFilter = null
                                minAmountInput = ""
                                maxAmountInput = ""
                                featuredOnly = false
                            },
                            label = { Text("Limpiar (${criteria.activeFilterCount})") }
                        )
                    }
                }
            }
        }

        // Category, Account & Tag Filter Chips
        if (availableCategories.isNotEmpty() || data.activeAccounts.size > 1 || data.allAvailableTags.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(availableCategories, key = { "cat_$it" }) { catKey ->
                        FilterChip(
                            selected = selectedCategoryFilter == catKey,
                            onClick = { selectedCategoryFilter = if (selectedCategoryFilter == catKey) null else catKey },
                            label = { Text(data.categoryLabel(catKey)) }
                        )
                    }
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
                    CaudalEmptyState(
                        illustration = if (criteria.hasAnyFilter) {
                            CaudalIllustration.EMPTY_SEARCH
                        } else {
                            CaudalIllustration.EMPTY_TRANSACTIONS
                        },
                        title = if (criteria.hasAnyFilter) {
                            "Sin resultados"
                        } else {
                            "Sin movimientos este mes"
                        },
                        message = if (criteria.hasAnyFilter) {
                            "Prueba cambiando los filtros o el término de búsqueda."
                        } else {
                            "Registra ingresos, gastos o transferencias para llevar un historial preciso."
                        },
                        actionLabel = "Agregar movimiento",
                        onAction = onAddTransaction,
                        testTag = "tx_empty_state"
                    )
                }
            }
        } else if (sortOrder != TxSortOrder.DATE_DESC) {
            // Tarea 2.3 / Error #4: previously the whole filtered list rendered
            // inside ONE non-lazy item (scroll jank with 500+ transactions when
            // sorted by amount/category). Now every transaction is its own lazy
            // item with a stable key.
            items(filteredTransactions, key = { it.id }) { tx ->
                SwipeableTransactionCard(
                    tx = tx,
                    data = data,
                    onEdit = onEditTransaction,
                    onSoftDelete = onSoftDeleteTransaction
                )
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
                                    SwipeableTransactionRow(
                                        tx = tx,
                                        data = data,
                                        onEdit = onEditTransaction,
                                        onSoftDelete = onSoftDeleteTransaction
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

/**
 * Tarea 2.3 — swipe-to-delete with undo affordance on an active transaction row.
 * End-to-start swipe reveals the destructive background and triggers the soft
 * delete (the UndoDelete snackbar is emitted by the existing event flow).
 */
@Composable
private fun SwipeableTransactionRow(
    tx: TransactionRecord,
    data: FinanceDashboardData,
    onEdit: (TransactionRecord) -> Unit,
    onSoftDelete: (TransactionRecord) -> Unit
) {
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) {
                onSoftDelete(tx)
                true
            } else {
                false
            }
        }
    )
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = true,
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.errorContainer),
                contentAlignment = Alignment.CenterEnd
            ) {
                Row(
                    modifier = Modifier.padding(end = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        "Eliminar",
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    ) {
        TransactionRow(
            tx = tx,
            accountName = data.accountById(tx.accountId)?.name ?: "Cuenta",
            toAccountName = tx.toAccountId?.let { data.accountById(it)?.name },
            currencySymbol = data.currencySymbol,
            hideBalances = data.hideBalances,
            onClick = { onEdit(tx) },
            customCategories = data.customCategories
        )
    }
}

/** Card-wrapped variant for the flat (non date-grouped) list. */
@Composable
private fun SwipeableTransactionCard(
    tx: TransactionRecord,
    data: FinanceDashboardData,
    onEdit: (TransactionRecord) -> Unit,
    onSoftDelete: (TransactionRecord) -> Unit
) {
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) {
                onSoftDelete(tx)
                true
            } else {
                false
            }
        }
    )
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = true,
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        MaterialTheme.colorScheme.errorContainer,
                        RoundedCornerShape(20.dp)
                    ),
                contentAlignment = Alignment.CenterEnd
            ) {
                Row(
                    modifier = Modifier.padding(end = 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        "Eliminar",
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    ) {
        EditorialCard {
            TransactionRow(
                tx = tx,
                accountName = data.accountById(tx.accountId)?.name ?: "Cuenta",
                toAccountName = tx.toAccountId?.let { data.accountById(it)?.name },
                currencySymbol = data.currencySymbol,
                hideBalances = data.hideBalances,
                onClick = { onEdit(tx) },
                customCategories = data.customCategories
            )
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
