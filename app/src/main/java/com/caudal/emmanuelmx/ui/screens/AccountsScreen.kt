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
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.caudal.emmanuelmx.R
import com.caudal.emmanuelmx.data.Account
import com.caudal.emmanuelmx.data.AccountType
import com.caudal.emmanuelmx.data.CategoryCatalog
import com.caudal.emmanuelmx.data.Debt
import com.caudal.emmanuelmx.data.DebtDirection
import com.caudal.emmanuelmx.data.DebtPayoffStrategy
import com.caudal.emmanuelmx.domain.FinanceCalculations
import com.caudal.emmanuelmx.data.FormatUtils
import com.caudal.emmanuelmx.data.SavingsGoal
import com.caudal.emmanuelmx.ui.FinanceDashboardData
import com.caudal.emmanuelmx.ui.components.AnimatedLinearMeter
import com.caudal.emmanuelmx.ui.components.CategoryBadge
import com.caudal.emmanuelmx.ui.components.CaudalBrandHeader
import com.caudal.emmanuelmx.ui.components.EditorialCard
import com.caudal.emmanuelmx.ui.components.CaudalEmptyState
import com.caudal.emmanuelmx.ui.theme.CaudalIllustration
import com.caudal.emmanuelmx.ui.components.SectionHeader
import com.caudal.emmanuelmx.ui.components.SegmentedTabRow
import com.caudal.emmanuelmx.ui.components.StatusPill
import com.caudal.emmanuelmx.ui.components.rememberReducedMotionEnabled
import com.caudal.emmanuelmx.ui.theme.CaudalThemeExtras
import kotlin.math.abs

@Composable
fun AccountsScreen(
    data: FinanceDashboardData,
    onAddAccount: () -> Unit,
    onEditAccount: (Account) -> Unit,
    onRestoreAccount: (Account) -> Unit,
    onCreateBasicAccounts: () -> Unit,
    onAddGoal: () -> Unit,
    onEditGoal: (SavingsGoal) -> Unit,
    onContributeGoal: (SavingsGoal) -> Unit,
    onAddDebt: () -> Unit,
    onEditDebt: (Debt) -> Unit,
    onPayDebt: (Debt) -> Unit,
    onOpenProfile: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var debtStrategy by remember { mutableStateOf(DebtPayoffStrategy.AVALANCHE) }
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
                text = stringResource(R.string.accounts_title),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.semantics { heading() }
            )
            SegmentedTabRow(
                options = listOf(
                    stringResource(R.string.accounts_tab_accounts),
                    stringResource(R.string.accounts_tab_goals),
                    stringResource(R.string.accounts_tab_debts)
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
            label = "accounts_tab_transition",
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) { activeTab ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                when (activeTab) {
                    0 -> {
                        item {
                            EditorialCard {
                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(stringResource(R.string.overview_assets), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = FormatUtils.formatMoney(data.totalAssetsCents, data.currencySymbol, data.hideBalances),
                                        style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                                        color = semantics.income
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(stringResource(R.string.accounts_liabilities), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = FormatUtils.formatMoney(data.totalLiabilitiesCents, data.currencySymbol, data.hideBalances),
                                        style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                                        color = semantics.expense
                                    )
                                }
                            }
                            if (data.hasMixedCurrencies) {
                                val fxNote = if (data.consolidatedNetWorth.missingRateCurrencies.isEmpty()) {
                                    "Patrimonio consolidado en ${data.profile.currencyCode}"
                                } else {
                                    "Consolidado en ${data.profile.currencyCode} · Sin tasa para: ${data.consolidatedNetWorth.missingRateCurrencies.joinToString()}"
                                }
                                Text(
                                    text = fxNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
                item {
                    SectionHeader(
                        title = "Cuentas activas (${data.activeAccounts.size})",
                        actionLabel = "+ Nueva",
                        onActionClick = onAddAccount
                    )
                }
                if (data.activeAccounts.isEmpty()) {
                    item {
                        EditorialCard {
                            CaudalEmptyState(
                                illustration = CaudalIllustration.EMPTY_ACCOUNTS,
                                title = "Sin cuentas activas",
                                message = "Crea tus cuentas bancarias, efectivo, ahorros, inversiones o tarjetas de crédito.",
                                actionLabel = stringResource(R.string.action_create_basic_accounts),
                                onAction = onCreateBasicAccounts,
                                testTag = "accounts_empty_state"
                            )
                        }
                    }
                } else {
                    items(data.activeAccounts, key = { it.id }) { account ->
                        val linkedGoalName = account.linkedGoalId?.let { gid ->
                            data.goals.firstOrNull { it.id == gid }?.name
                        }
                        val accCur = account.effectiveCurrencyCode(data.profile.currencyCode)
                        val accSymbol = data.accountCurrencySymbol(account)
                        val convertedCents = if (accCur != data.profile.currencyCode) {
                            com.caudal.emmanuelmx.domain.CurrencyConversionEngine.convertCents(
                                account.balanceCents, accCur, data.profile.currencyCode, data.fxSnapshot.usdRates
                            )
                        } else null
                        AccountDetailCard(
                            account = account,
                            linkedGoalName = linkedGoalName,
                            currencySymbol = accSymbol,
                            accountCurrencyCode = accCur,
                            baseCurrencyCode = data.profile.currencyCode,
                            baseCurrencySymbol = data.currencySymbol,
                            convertedBaseCents = convertedCents,
                            hideBalances = data.hideBalances,
                            onClick = { onEditAccount(account) }
                        )
                    }
                }

                if (data.archivedAccounts.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(4.dp))
                        SectionHeader(title = "Cuentas archivadas (${data.archivedAccounts.size})")
                    }
                    items(data.archivedAccounts, key = { "arch_${it.id}" }) { account ->
                        EditorialCard(onClick = { onEditAccount(account) }) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CategoryBadge(
                                    icon = CategoryCatalog.accountIcon(account.iconKey),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    size = 40.dp
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(account.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${account.accountType.label} · ${FormatUtils.formatMoney(account.balanceCents, data.currencySymbol, data.hideBalances)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(onClick = { onRestoreAccount(account) }) {
                                    Icon(Icons.Rounded.Unarchive, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Restaurar")
                                }
                            }
                        }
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
                        title = stringResource(R.string.accounts_goals_header),
                        actionLabel = "+ Nueva",
                        onActionClick = onAddGoal
                    )
                }
                if (data.goals.isEmpty()) {
                    item {
                        EditorialCard {
                            CaudalEmptyState(
                                illustration = CaudalIllustration.EMPTY_GOALS,
                                title = "Define tus metas",
                                message = "Ahorra para un fondo de emergencia, viaje, hogar o cualquier objetivo con seguimiento claro.",
                                actionLabel = "Crear primera meta",
                                onAction = onAddGoal,
                                testTag = "goals_empty_state"
                            )
                        }
                    }
                } else {
                    items(data.goals.sortedBy { it.priority }, key = { it.id }) { goal ->
                        val linkedAccName = goal.accountId?.let { aid -> data.accountById(aid)?.name }
                        SavingsGoalCard(
                            goal = goal,
                            linkedAccountName = linkedAccName,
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
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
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
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    DebtPayoffStrategy.entries.forEach { strat ->
                                        FilterChip(
                                            selected = debtStrategy == strat,
                                            onClick = { debtStrategy = strat },
                                            label = { Text(strat.label) }
                                        )
                                    }
                                }
                                Text(
                                    text = "Orden: ${debtStrategy.hint}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                item {
                    SectionHeader(
                        title = stringResource(R.string.accounts_debts_header),
                        actionLabel = "+ Nuevo",
                        onActionClick = onAddDebt
                    )
                }
                if (data.debts.isEmpty()) {
                    item {
                        EditorialCard {
                            CaudalEmptyState(
                                illustration = CaudalIllustration.EMPTY_DEBTS,
                                title = "Sin deudas ni préstamos",
                                message = "Registra créditos, préstamos personales o dinero que prestaste para llevar control de abonos.",
                                actionLabel = "Registrar deuda o préstamo",
                                onAction = onAddDebt,
                                testTag = "debts_empty_state"
                            )
                        }
                    }
                } else {
                    val orderedDebts = FinanceCalculations.sortDebtsByStrategy(data.debts, debtStrategy)
                    items(orderedDebts, key = { it.id }) { debt ->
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
    }
}

@Composable
private fun AccountDetailCard(
    account: Account,
    linkedGoalName: String?,
    currencySymbol: String,
    accountCurrencyCode: String,
    baseCurrencyCode: String,
    baseCurrencySymbol: String,
    convertedBaseCents: Long?,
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
                    val subtitle = buildString {
                        append(account.accountType.label)
                        if (accountCurrencyCode != baseCurrencyCode) append(" · $accountCurrencyCode")
                        if (!account.referenceNumber.isNullOrBlank()) append(" · ${account.referenceNumber}")
                        if (!account.investmentKind.isNullOrBlank()) append(" · ${account.investmentKind}")
                        if (!linkedGoalName.isNullOrBlank()) append(" · Meta: $linkedGoalName")
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!account.includedInNetWorth) {
                        Spacer(Modifier.height(4.dp))
                        StatusPill(
                            text = "Excluida del patrimonio",
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = FormatUtils.formatMoney(account.balanceCents, currencySymbol, hideBalances),
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = if (account.balanceCents < 0) semantics.expense else MaterialTheme.colorScheme.onSurface
                    )
                    if (convertedBaseCents != null) {
                        Text(
                            text = "≈ ${FormatUtils.formatMoney(convertedBaseCents, baseCurrencySymbol, hideBalances)} $baseCurrencyCode",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (account.accountType == AccountType.CREDIT_CARD) {
                val limit = account.creditLimitCents
                if (limit != null && limit > 0L) {
                    val used = if (account.balanceCents < 0L) abs(account.balanceCents) else 0L
                    val available = (limit - used).coerceAtLeast(0L)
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
                            text = "Disponible: ${FormatUtils.formatMoney(available, currencySymbol, hideBalances)}",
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
                if (account.statementDay != null || account.paymentDueDay != null) {
                    Spacer(Modifier.height(4.dp))
                    val dates = listOfNotNull(
                        account.statementDay?.let { "Corte día $it" },
                        account.paymentDueDay?.let { "Pago día $it" }
                    ).joinToString(" · ")
                    Text(
                        text = dates,
                        style = MaterialTheme.typography.labelSmall,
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
    linkedAccountName: String?,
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
    val priorityLabel = when (goal.priority) {
        1L -> "Alta"
        5L -> "Baja"
        else -> "Media"
    }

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
                    val meta = buildString {
                        append("Prioridad $priorityLabel")
                        goal.targetDateMillis?.let { append(" · ${FormatUtils.formatShortDate(it)}") }
                        if (!linkedAccountName.isNullOrBlank()) append(" · $linkedAccountName")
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
    val estMonths = if (!settled && debt.minimumPaymentCents > 0L) {
        FinanceCalculations.estimatePayoffMonths(
            debt.remainingAmountCents,
            debt.minimumPaymentCents,
            debt.interestRatePct
        )
    } else null
    val estPayoffDateMillis = if (!settled && debt.minimumPaymentCents > 0L) {
        FinanceCalculations.estimatePayoffDateMillis(
            debt.remainingAmountCents,
            debt.minimumPaymentCents,
            debt.interestRatePct
        )
    } else null
    val monthlyInterestCents = FinanceCalculations.monthlyInterestCents(
        debt.remainingAmountCents,
        debt.interestRatePct
    )
    val insufficientPayment = !settled && debt.minimumPaymentCents > 0L &&
        !FinanceCalculations.isPaymentCoveringMonthlyInterest(
            debt.remainingAmountCents,
            debt.minimumPaymentCents,
            debt.interestRatePct
        )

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
                        if (debt.interestRatePct > 0.0) {
                            append(" · ${debt.interestRatePct}% ${debt.interestTypeEnum.label.lowercase()}")
                        }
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
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${(progress * 100).toInt()}% pagado",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (estMonths != null && estPayoffDateMillis != null) {
                        Text(
                            text = "Libre: ${FormatUtils.formatShortDate(estPayoffDateMillis)} (≈ $estMonths m)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            if (insufficientPayment) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = semantics.expenseContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = "Alerta de interés",
                            tint = semantics.expense
                        )
                        Text(
                            text = "El pago mensual (${FormatUtils.formatMoney(debt.minimumPaymentCents, currencySymbol, hideBalances)}) no cubre el interés mensual (${FormatUtils.formatMoney(monthlyInterestCents, currencySymbol, hideBalances)}).",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantics.expense,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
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
