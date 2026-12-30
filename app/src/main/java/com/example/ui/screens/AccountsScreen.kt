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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.Account
import com.example.data.AccountType
import com.example.data.CategoryCatalog
import com.example.data.Debt
import com.example.data.DebtDirection
import com.example.data.FormatUtils
import com.example.data.SavingsGoal
import com.example.ui.FinanceDashboardData
import com.example.ui.components.AnimatedLinearMeter
import com.example.ui.components.CategoryBadge
import com.example.ui.components.EditorialCard
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.SectionHeader
import com.example.ui.components.SegmentedTabRow
import com.example.ui.components.StatusPill
import com.example.ui.theme.CaudalThemeExtras
import kotlin.math.abs

@Composable
fun AccountsScreen(
    data: FinanceDashboardData,
    onAddAccount: () -> Unit,
    onEditAccount: (Account) -> Unit,
    onCreateBasicAccounts: () -> Unit,
    onAddGoal: () -> Unit,
    onEditGoal: (SavingsGoal) -> Unit,
    onContributeGoal: (SavingsGoal) -> Unit,
    onAddDebt: () -> Unit,
    onEditDebt: (Debt) -> Unit,
    onPayDebt: (Debt) -> Unit,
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
                text = "Cuentas y Patrimonio",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        item {
            SegmentedTabRow(
                options = listOf("Cuentas", "Metas", "Deudas"),
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it }
            )
        }

        when (selectedTab) {
            0 -> {
                // Accounts Summary
                item {
                    EditorialCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("Activos", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = FormatUtils.formatMoney(data.totalAssetsCents, data.currencySymbol, data.hideBalances),
                                    style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                                    color = semantics.income
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Pasivos", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = FormatUtils.formatMoney(data.totalLiabilitiesCents, data.currencySymbol, data.hideBalances),
                                    style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                                    color = semantics.expense
                                )
                            }
                        }
                    }
                }
                item {
                    SectionHeader(
                        title = "Mis cuentas (${data.accounts.size})",
                        actionLabel = "+ Nueva",
                        onActionClick = onAddAccount
                    )
                }
                if (data.accounts.isEmpty()) {
                    item {
                        EditorialCard {
                            EmptyStatePanel(
                                title = "Sin cuentas registradas",
                                message = "Crea tus cuentas bancarias, efectivo, ahorros o tarjetas de crédito.",
                                actionLabel = stringResource(R.string.action_create_basic_accounts),
                                onAction = onCreateBasicAccounts,
                                secondaryActionLabel = "Crear cuenta personalizada",
                                onSecondaryAction = onAddAccount
                            )
                        }
                    }
                } else {
                    items(data.accounts, key = { it.id }) { account ->
                        AccountDetailCard(
                            account = account,
                            currencySymbol = data.currencySymbol,
                            hideBalances = data.hideBalances,
                            onClick = { onEditAccount(account) }
                        )
                    }
                }
            }

            1 -> {
                if (data.goals.isNotEmpty()) {
                    item {
                        val saved = data.totalSavingsGoalsCents
                        val target = data.totalSavingsTargetsCents.coerceAtLeast(1L)
                        val progress = saved.toFloat() / target.toFloat()
                        EditorialCard {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text("Ahorro acumulado en metas", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = FormatUtils.formatMoney(saved, data.currencySymbol, data.hideBalances),
                                    style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "de ${FormatUtils.formatMoney(data.totalSavingsTargetsCents, data.currencySymbol, data.hideBalances)} objetivo total",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(10.dp))
                                AnimatedLinearMeter(progress = progress, fillColor = semantics.income, height = 9)
                            }
                        }
                    }
                }
                item {
                    SectionHeader(
                        title = "Metas de ahorro",
                        actionLabel = "+ Nueva",
                        onActionClick = onAddGoal
                    )
                }
                if (data.goals.isEmpty()) {
                    item {
                        EditorialCard {
                            EmptyStatePanel(
                                title = "Define tus metas",
                                message = "Ahorra para un fondo de emergencia, viaje, hogar o cualquier objetivo con seguimiento claro.",
                                actionLabel = "Crear primera meta",
                                onAction = onAddGoal
                            )
                        }
                    }
                } else {
                    items(data.goals, key = { it.id }) { goal ->
                        SavingsGoalCard(
                            goal = goal,
                            currencySymbol = data.currencySymbol,
                            hideBalances = data.hideBalances,
                            onContribute = { onContributeGoal(goal) },
                            onEdit = { onEditGoal(goal) }
                        )
                    }
                }
            }

            2 -> {
                if (data.debts.isNotEmpty()) {
                    item {
                        EditorialCard {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text("Por pagar", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = FormatUtils.formatMoney(data.totalOwedByMeCents, data.currencySymbol, data.hideBalances),
                                        style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                                        color = semantics.expense
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("Por cobrar", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = FormatUtils.formatMoney(data.totalOwedToMeCents, data.currencySymbol, data.hideBalances),
                                        style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                                        color = semantics.income
                                    )
                                }
                            }
                        }
                    }
                }
                item {
                    SectionHeader(
                        title = "Deudas y préstamos",
                        actionLabel = "+ Nuevo",
                        onActionClick = onAddDebt
                    )
                }
                if (data.debts.isEmpty()) {
                    item {
                        EditorialCard {
                            EmptyStatePanel(
                                title = "Sin deudas ni préstamos",
                                message = "Registra créditos, préstamos personales o dinero que prestaste para llevar control de abonos.",
                                actionLabel = "Registrar deuda o préstamo",
                                onAction = onAddDebt
                            )
                        }
                    }
                } else {
                    items(data.debts, key = { it.id }) { debt ->
                        DebtCard(
                            debt = debt,
                            currencySymbol = data.currencySymbol,
                            hideBalances = data.hideBalances,
                            onPay = { onPayDebt(debt) },
                            onEdit = { onEditDebt(debt) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountDetailCard(
    account: Account,
    currencySymbol: String,
    hideBalances: Boolean,
    onClick: () -> Unit
) {
    val accent = FormatUtils.parseHexColor(account.colorHex)
    val semantics = CaudalThemeExtras.colors

    EditorialCard(onClick = onClick) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CategoryBadge(
                    icon = CategoryCatalog.accountIcon(account.iconKey),
                    tint = accent,
                    size = 46.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = account.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = account.accountType.label,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!account.includedInNetWorth) {
                            StatusPill(
                                text = "Excluida",
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Text(
                    text = FormatUtils.formatMoney(account.balanceCents, currencySymbol, hideBalances),
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = if (account.balanceCents < 0) semantics.expense else MaterialTheme.colorScheme.onSurface
                )
            }

            // Credit Card utilization meter
            val limit = account.creditLimitCents
            if (account.accountType == AccountType.CREDIT_CARD && limit != null && limit > 0L) {
                val used = if (account.balanceCents < 0L) abs(account.balanceCents) else 0L
                val ratio = used.toFloat() / limit.toFloat()
                val meterColor = when {
                    ratio >= 0.8f -> semantics.expense
                    ratio >= 0.5f -> semantics.warning
                    else -> semantics.income
                }
                Spacer(Modifier.height(12.dp))
                AnimatedLinearMeter(progress = ratio, fillColor = meterColor, height = 7)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Uso: ${(ratio * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = meterColor
                    )
                    Text(
                        text = "Límite: ${FormatUtils.formatMoney(limit, currencySymbol, hideBalances)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SavingsGoalCard(
    goal: SavingsGoal,
    currencySymbol: String,
    hideBalances: Boolean,
    onContribute: () -> Unit,
    onEdit: () -> Unit
) {
    val accent = FormatUtils.parseHexColor(goal.colorHex)
    val semantics = CaudalThemeExtras.colors
    val progress = if (goal.targetAmountCents > 0L) {
        (goal.currentAmountCents.toFloat() / goal.targetAmountCents.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val pct = (progress * 100).toInt()
    val completed = goal.currentAmountCents >= goal.targetAmountCents

    EditorialCard(onClick = onEdit) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CategoryBadge(
                    icon = CategoryCatalog.accountIcon(goal.iconKey),
                    tint = accent,
                    size = 44.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = goal.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = goal.targetDateMillis?.let { "Meta: ${FormatUtils.formatShortDate(it)}" } ?: "Sin fecha límite",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    text = if (completed) "Completada" else "$pct%",
                    containerColor = if (completed) semantics.incomeContainer else accent.copy(alpha = 0.14f),
                    contentColor = if (completed) semantics.income else accent
                )
            }
            Spacer(Modifier.height(12.dp))
            AnimatedLinearMeter(progress = progress, fillColor = if (completed) semantics.income else accent, height = 9)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = FormatUtils.formatMoney(goal.currentAmountCents, currencySymbol, hideBalances),
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "de ${FormatUtils.formatMoney(goal.targetAmountCents, currencySymbol, hideBalances)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!completed) {
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onEdit,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text(stringResource(R.string.action_edit))
                    }
                    Button(
                        onClick = onContribute,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.action_contribute))
                    }
                }
            }
        }
    }
}

@Composable
private fun DebtCard(
    debt: Debt,
    currencySymbol: String,
    hideBalances: Boolean,
    onPay: () -> Unit,
    onEdit: () -> Unit
) {
    val semantics = CaudalThemeExtras.colors
    val isOwedByMe = debt.debtDirection == DebtDirection.OWED_BY_ME
    val paidCents = (debt.totalAmountCents - debt.remainingAmountCents).coerceAtLeast(0L)
    val progress = if (debt.totalAmountCents > 0L) paidCents.toFloat() / debt.totalAmountCents.toFloat() else 0f
    val settled = debt.remainingAmountCents <= 0L
    val accent = if (isOwedByMe) semantics.expense else semantics.income

    EditorialCard(onClick = onEdit) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = debt.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = buildString {
                        if (debt.counterparty.isNotBlank()) append("${debt.counterparty} · ")
                        append("Vence día ${debt.dueDayOfMonth}")
                        if (debt.interestRatePct > 0.0) append(" · ${debt.interestRatePct}% anual")
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                StatusPill(
                    text = if (settled) "Saldada" else debt.debtDirection.label,
                    containerColor = accent.copy(alpha = 0.14f),
                    contentColor = accent
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    Text("Restante", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = FormatUtils.formatMoney(debt.remainingAmountCents, currencySymbol, hideBalances),
                        style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                        color = accent
                    )
                }
                Text(
                    text = "${(progress * 100).toInt()}% pagado",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(8.dp))
            AnimatedLinearMeter(progress = progress, fillColor = if (settled) semantics.income else accent, height = 8)
            if (!settled) {
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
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
                        Text(stringResource(R.string.action_pay_debt))
                    }
                }
            }
        }
    }
}
