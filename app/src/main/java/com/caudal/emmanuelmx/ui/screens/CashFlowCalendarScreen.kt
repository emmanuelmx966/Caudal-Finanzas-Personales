package com.caudal.emmanuelmx.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.caudal.emmanuelmx.R
import com.caudal.emmanuelmx.data.CategoryCatalog
import com.caudal.emmanuelmx.data.DayCashFlowProjection
import com.caudal.emmanuelmx.data.FormatUtils
import com.caudal.emmanuelmx.data.RecurringBill
import com.caudal.emmanuelmx.data.TransactionRecord
import com.caudal.emmanuelmx.data.TransactionType
import com.caudal.emmanuelmx.ui.FinanceDashboardData
import com.caudal.emmanuelmx.ui.components.rememberCaudalHaptics
import com.caudal.emmanuelmx.ui.theme.CaudalThemeExtras
import com.caudal.emmanuelmx.ui.theme.CoralAccent
import com.caudal.emmanuelmx.ui.theme.EmeraldAccent
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CashFlowCalendarScreen(
    data: FinanceDashboardData,
    onShiftMonth: (Int) -> Unit,
    onBack: () -> Unit,
    onPayRecurring: (RecurringBill) -> Unit,
    onTransactionClick: (TransactionRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val monthKey = data.selectedMonthKey
    val projections = remember(monthKey, data.liquidBalanceCents, data.transactions, data.recurringBills) {
        data.projectedCashFlowForMonth(monthKey)
    }

    val (firstWeekdayOffset, daysInMonth) = remember(monthKey) {
        val parts = monthKey.split("-")
        // Fallback to the CURRENT year (a hardcoded 2026 would silently render
        // January 2026 for any malformed key).
        val year = parts.getOrNull(0)?.toIntOrNull() ?: Calendar.getInstance().get(Calendar.YEAR)
        val month = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        // Monday-first index (0..6)
        val offset = (dayOfWeek + 5) % 7
        offset to cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    val todayDayInMonth = remember(monthKey) {
        val now = Calendar.getInstance()
        val curKey = FormatUtils.currentMonthKey()
        if (monthKey == curKey) now.get(Calendar.DAY_OF_MONTH) else -1
    }

    var selectedDay by remember { mutableStateOf<DayCashFlowProjection?>(null) }

    val positiveDays = projections.values.count { it.isPositive }
    val negativeDays = projections.values.count { !it.isPositive }
    val haptics = rememberCaudalHaptics()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("cash_flow_calendar_screen")
    ) {
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("calendar_back_button")) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.action_back)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.calendar_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = stringResource(R.string.calendar_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.Rounded.CalendarMonth,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(end = 12.dp)
            )
        }

        // Month selector
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = { onShiftMonth(-1) }) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = stringResource(R.string.cd_previous_month))
                }
                Text(
                    text = FormatUtils.formatMonthLabel(monthKey),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(onClick = { onShiftMonth(1) }) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = stringResource(R.string.cd_next_month))
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Legend & summary pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = CaudalThemeExtras.colors.incomeContainer,
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(EmeraldAccent))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.calendar_green_days, positiveDays),
                        style = MaterialTheme.typography.labelMedium,
                        color = CaudalThemeExtras.colors.income,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = CaudalThemeExtras.colors.expenseContainer,
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(CoralAccent))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.calendar_risk_days, negativeDays),
                        style = MaterialTheme.typography.labelMedium,
                        color = CaudalThemeExtras.colors.expense,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Weekday labels
        val weekdays = listOf("L", "M", "X", "J", "V", "S", "D")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            weekdays.forEach { wd ->
                Text(
                    text = wd,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Full-month grid
        val totalCells = firstWeekdayOffset + daysInMonth
        val rowsCount = (totalCells + 6) / 7

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items((0 until rowsCount).toList()) { rowIdx ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (col in 0 until 7) {
                        val cellIndex = rowIdx * 7 + col
                        val dayNum = cellIndex - firstWeekdayOffset + 1
                        if (dayNum in 1..daysInMonth) {
                            val proj = projections[dayNum]
                            val isToday = dayNum == todayDayInMonth
                            val isPositive = proj?.isPositive ?: true
                            val indicatorColor = if (isPositive) EmeraldAccent else CoralAccent
                            val cellBg = when {
                                isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                proj != null && !proj.isPositive -> CaudalThemeExtras.colors.expenseContainer.copy(alpha = 0.65f)
                                proj != null && proj.hasActivity -> MaterialTheme.colorScheme.surfaceContainerLowest
                                else -> MaterialTheme.colorScheme.surfaceContainerLow
                            }

                            val dayDesc = buildString {
                                append("$dayNum: ")
                                append(if (isPositive) "OK" else "Risk")
                                if (proj != null && proj.scheduledRecurring.isNotEmpty()) {
                                    append(", ${proj.scheduledRecurring.size} prog.")
                                } else if (proj != null && proj.realTransactions.isNotEmpty()) {
                                    append(", ${proj.realTransactions.size} mov.")
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .aspectRatio(0.92f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(cellBg)
                                    .then(
                                        if (isToday) Modifier.border(
                                            1.5.dp,
                                            MaterialTheme.colorScheme.primary,
                                            RoundedCornerShape(14.dp)
                                        ) else Modifier
                                    )
                                    .clickable {
                                        haptics.tap()
                                        proj?.let { selectedDay = it }
                                    }
                                    .semantics(mergeDescendants = true) {
                                        contentDescription = dayDesc
                                    }
                                    .padding(4.dp)
                                    .testTag("calendar_day_$dayNum"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "$dayNum",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                                Box(
                                    modifier = Modifier
                                        .size(if (proj?.hasActivity == true) 10.dp else 6.dp)
                                        .clip(CircleShape)
                                        .background(indicatorColor)
                                )
                                Text(
                                    text = when {
                                        proj == null -> ""
                                        proj.scheduledRecurring.isNotEmpty() -> "${proj.scheduledRecurring.size} prog."
                                        proj.realTransactions.isNotEmpty() -> "${proj.realTransactions.size} mov."
                                        else -> ""
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    selectedDay?.let { day ->
        ModalBottomSheet(
            onDismissRequest = { selectedDay = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "${FormatUtils.formatDayHeader(day.dateMillis)} (${FormatUtils.formatShortDate(day.dateMillis)})",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (day.isPositive) "Saldo proyectado saludable" else "Atención: saldo proyectado negativo",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (day.isPositive) CaudalThemeExtras.colors.income else CaudalThemeExtras.colors.expense
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (day.isPositive) CaudalThemeExtras.colors.incomeContainer else CaudalThemeExtras.colors.expenseContainer
                    ) {
                        Text(
                            text = FormatUtils.formatMoney(day.projectedBalanceCents, data.currencySymbol, data.hideBalances),
                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                            color = if (day.isPositive) CaudalThemeExtras.colors.income else CaudalThemeExtras.colors.expense,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                HorizontalDivider()

                if (day.scheduledRecurring.isNotEmpty()) {
                    Text(
                        text = "Recurrentes programados (${day.scheduledRecurring.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    day.scheduledRecurring.forEach { bill ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onPayRecurring(bill)
                                    selectedDay = null
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.EventRepeat,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(bill.title, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${bill.recurrenceFrequency.label} • Toca para registrar",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = FormatUtils.formatMoney(
                                        cents = if (bill.transactionType == TransactionType.INCOME) bill.amountCents else -bill.amountCents,
                                        symbol = data.currencySymbol,
                                        hidden = data.hideBalances,
                                        showSign = true
                                    ),
                                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                    color = if (bill.transactionType == TransactionType.INCOME)
                                        CaudalThemeExtras.colors.income else CaudalThemeExtras.colors.expense,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                if (day.realTransactions.isNotEmpty()) {
                    Text(
                        text = "Movimientos reales (${day.realTransactions.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    day.realTransactions.forEach { tx ->
                        val cat = CategoryCatalog.find(tx.categoryKey, data.customCategories)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onTransactionClick(tx)
                                    selectedDay = null
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = cat.icon,
                                    contentDescription = null,
                                    tint = cat.color
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tx.note.ifBlank { cat.label }, fontWeight = FontWeight.Medium)
                                    Text(
                                        cat.label,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = FormatUtils.formatMoney(
                                        cents = when (tx.transactionType) {
                                            TransactionType.INCOME -> tx.amountCents
                                            TransactionType.EXPENSE -> -tx.amountCents
                                            TransactionType.TRANSFER -> tx.amountCents
                                        },
                                        symbol = data.currencySymbol,
                                        hidden = data.hideBalances,
                                        showSign = tx.transactionType != TransactionType.TRANSFER
                                    ),
                                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                    color = if (tx.transactionType == TransactionType.INCOME)
                                        CaudalThemeExtras.colors.income else CaudalThemeExtras.colors.expense,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                if (!day.hasActivity) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ReceiptLong,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Sin movimientos reales ni programados en este día.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
