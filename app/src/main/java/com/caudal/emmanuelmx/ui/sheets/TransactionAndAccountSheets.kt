package com.caudal.emmanuelmx.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.caudal.emmanuelmx.R
import com.caudal.emmanuelmx.data.Account
import com.caudal.emmanuelmx.data.AccountType
import com.caudal.emmanuelmx.data.CategoryCatalog
import com.caudal.emmanuelmx.data.CustomCategory
import com.caudal.emmanuelmx.data.FormatUtils
import com.caudal.emmanuelmx.data.SavingsGoal
import com.caudal.emmanuelmx.data.SupportedCurrencies
import com.caudal.emmanuelmx.data.TransactionRecord
import com.caudal.emmanuelmx.data.TransactionType
import com.caudal.emmanuelmx.domain.CurrencyConversionEngine
import com.caudal.emmanuelmx.ui.components.CalculatorNumericKeypad
import com.caudal.emmanuelmx.ui.components.DeleteConfirmDialog
import com.caudal.emmanuelmx.ui.components.SaveSuccessBadge
import com.caudal.emmanuelmx.ui.components.SegmentedTabRow
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionEditorSheet(
    existing: TransactionRecord?,
    initialType: TransactionType,
    accounts: List<Account>,
    customCategories: List<CustomCategory>,
    existingTags: List<String>,
    currencySymbol: String,
    profileCurrencyCode: String = "USD",
    fxRates: Map<String, Double> = emptyMap(),
    isBusy: Boolean = false,
    historyTransactions: List<TransactionRecord> = emptyList(),
    onSave: (
        type: TransactionType,
        amountCents: Long,
        categoryKey: String,
        accountId: String,
        toAccountId: String?,
        note: String,
        dateMillis: Long,
        feeCents: Long?,
        subcategory: String?,
        tags: List<String>,
        clientRequestId: String?,
        originalCurrencyCode: String?,
        originalAmountCents: Long?,
        exchangeRate: Double?
    ) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current
    val clientRequestId = remember(existing?.id) {
        existing?.clientRequestId ?: UUID.randomUUID().toString()
    }
    var submitLocked by remember { mutableStateOf(false) }
    var showSavedBadge by remember { mutableStateOf(false) }

    var type by remember { mutableStateOf(existing?.transactionType ?: initialType) }
    var amountText by remember {
        mutableStateOf(
            existing?.let {
                val initCents = it.originalAmountCents ?: it.amountCents
                FormatUtils.centsToInputString(initCents)
            } ?: ""
        )
    }
    var feeText by remember {
        mutableStateOf(existing?.feeCents?.takeIf { it > 0L }?.let { FormatUtils.centsToInputString(it) } ?: "")
    }
    val typeCategories = remember(type, customCategories) { CategoryCatalog.forType(type, customCategories) }
    var categoryKey by remember(type) {
        mutableStateOf(
            if (existing != null && type == existing.transactionType) existing.categoryKey
            else typeCategories.first().key
        )
    }
    val selectedCategory = remember(categoryKey, typeCategories) {
        typeCategories.firstOrNull { it.key == categoryKey }
    }
    var subcategory by remember(categoryKey) {
        mutableStateOf(if (existing?.categoryKey == categoryKey) existing.subcategory.orEmpty() else "")
    }
    var accountId by remember {
        mutableStateOf(existing?.accountId?.takeIf { id -> accounts.any { it.id == id } } ?: accounts.firstOrNull()?.id.orEmpty())
    }
    var toAccountId by remember {
        mutableStateOf(
            existing?.toAccountId?.takeIf { id -> accounts.any { it.id == id } }
                ?: accounts.firstOrNull { it.id != accountId }?.id.orEmpty()
        )
    }
    val selectedAccount = remember(accountId, accounts) { accounts.firstOrNull { it.id == accountId } }
    val accountCurrencyCode = selectedAccount?.effectiveCurrencyCode(profileCurrencyCode) ?: profileCurrencyCode
    var entryCurrencyCode by remember(accountId) {
        mutableStateOf(existing?.originalCurrencyCode ?: accountCurrencyCode)
    }
    var manualFxRateText by remember {
        mutableStateOf(existing?.exchangeRate?.let { String.format(Locale.US, "%.4f", it) } ?: "")
    }
    var note by remember { mutableStateOf(existing?.note.orEmpty()) }
    var tagsText by remember { mutableStateOf(existing?.tags?.joinToString(", ").orEmpty()) }
    var dateMillis by remember { mutableLongStateOf(existing?.dateMillis ?: System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    if (showDatePicker) {
        DatePickerModal(
            initialMillis = dateMillis,
            onDateSelected = {
                dateMillis = it
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false }
        )
    }

    if (confirmDelete && onDelete != null) {
        DeleteConfirmDialog(
            title = "Mover a la papelera",
            message = "Este movimiento se enviará a la papelera durante 30 días y se ajustará el saldo de la cuenta.",
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
            onDismiss = { confirmDelete = false }
        )
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (existing == null) "Registrar movimiento" else "Editar movimiento",
                    style = MaterialTheme.typography.titleLarge
                )
                if (existing != null && onDelete != null) {
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = stringResource(R.string.action_delete),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            if (accounts.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Primero crea al menos una cuenta activa en la pestaña Cuentas para registrar movimientos.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(14.dp)
                    )
                }
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Entendido")
                }
                return@Column
            }

            val types = listOf(TransactionType.EXPENSE, TransactionType.INCOME, TransactionType.TRANSFER)
            SegmentedTabRow(
                options = types.map { it.label },
                selectedIndex = types.indexOf(type),
                onSelect = { idx ->
                    type = types[idx]
                    errorMsg = null
                }
            )

            val displayEntrySymbol = CurrencyConversionEngine.symbolForCode(entryCurrencyCode)
            val isForeignEntry = entryCurrencyCode != accountCurrencyCode
            val autoFxRate = remember(entryCurrencyCode, accountCurrencyCode, fxRates) {
                CurrencyConversionEngine.computeRate(entryCurrencyCode, accountCurrencyCode, fxRates)
            }
            val effectiveFxRate = remember(isForeignEntry, manualFxRateText, autoFxRate) {
                if (!isForeignEntry) null
                else manualFxRateText.replace(",", ".").toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 } ?: autoFxRate
            }
            val rawEntryCents = FormatUtils.parseAmountToCents(amountText) ?: 0L
            val convertedPreviewCents = if (isForeignEntry && effectiveFxRate != null && rawEntryCents > 0L) {
                (rawEntryCents.toDouble() * effectiveFxRate).roundToLong()
            } else null

            // Large Amount Readout + Calculator-Style Numeric Keypad (3-tap flow)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tx_amount_input")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (amountText.isBlank()) "$displayEntrySymbol 0.00" else "$displayEntrySymbol $amountText",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 36.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = when (type) {
                            TransactionType.EXPENSE -> MaterialTheme.colorScheme.error
                            TransactionType.INCOME -> MaterialTheme.colorScheme.primary
                            TransactionType.TRANSFER -> MaterialTheme.colorScheme.onSurface
                        }
                    )
                    if (isForeignEntry && convertedPreviewCents != null) {
                        val accSymbol = CurrencyConversionEngine.symbolForCode(accountCurrencyCode)
                        Text(
                            text = "≈ ${FormatUtils.formatMoney(convertedPreviewCents, accSymbol)} $accountCurrencyCode (1 $entryCurrencyCode = ${String.format(Locale.US, "%.4f", effectiveFxRate)})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else if (isForeignEntry) {
                        Text(
                            text = "Ingresa tipo de cambio hacia $accountCurrencyCode",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    if (showSavedBadge) {
                        Spacer(Modifier.height(6.dp))
                        SaveSuccessBadge()
                    }
                }
            }

            CalculatorNumericKeypad(
                currentInput = amountText,
                onValueChange = {
                    amountText = it
                    errorMsg = null
                }
            )

            // Entry currency selector (Task 2.5 Multi-currency entry)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Moneda del movimiento ($entryCurrencyCode)", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SupportedCurrencies.take(8).forEach { cur ->
                        FilterChip(
                            selected = entryCurrencyCode == cur.code,
                            onClick = {
                                entryCurrencyCode = cur.code
                                manualFxRateText = ""
                                errorMsg = null
                            },
                            label = { Text("${cur.symbol} ${cur.code}") },
                            modifier = Modifier.testTag("tx_currency_chip_${cur.code}")
                        )
                    }
                }
                if (isForeignEntry) {
                    OutlinedTextField(
                        value = manualFxRateText,
                        onValueChange = { manualFxRateText = it; errorMsg = null },
                        label = {
                            Text(
                                autoFxRate?.let {
                                    "Tasa $entryCurrencyCode → $accountCurrencyCode (auto: ${String.format(Locale.US, "%.4f", it)})"
                                } ?: "Tasa manual $entryCurrencyCode → $accountCurrencyCode"
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("tx_manual_fx_input")
                    )
                }
            }

            // Account selection
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (type == TransactionType.TRANSFER) "Cuenta origen" else "Cuenta",
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    accounts.forEach { acc ->
                        FilterChip(
                            selected = acc.id == accountId,
                            onClick = {
                                accountId = acc.id
                                if (toAccountId == acc.id) {
                                    toAccountId = accounts.firstOrNull { it.id != acc.id }?.id.orEmpty()
                                }
                            },
                            label = { Text(acc.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
            }

            if (type == TransactionType.TRANSFER) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Cuenta destino", style = MaterialTheme.typography.labelLarge)
                    val targets = accounts.filter { it.id != accountId }
                    if (targets.isEmpty()) {
                        Text(
                            text = "Necesitas al menos dos cuentas activas para hacer una transferencia.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            targets.forEach { acc ->
                                FilterChip(
                                    selected = acc.id == toAccountId,
                                    onClick = { toAccountId = acc.id },
                                    label = { Text(acc.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = feeText,
                    onValueChange = { feeText = it; errorMsg = null },
                    label = { Text("Comisión de transferencia ($currencySymbol, opcional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("tx_fee_input")
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Categoría", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        typeCategories.forEach { cat ->
                            val selected = cat.key == categoryKey
                            FilterChip(
                                selected = selected,
                                onClick = { categoryKey = cat.key },
                                leadingIcon = {
                                    Icon(
                                        imageVector = cat.icon,
                                        contentDescription = null,
                                        tint = if (selected) MaterialTheme.colorScheme.primary else cat.color,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                label = { Text(cat.label, maxLines = 1) }
                            )
                        }
                    }
                }

                val subOptions = selectedCategory?.subcategories.orEmpty()
                if (subOptions.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Subcategoría (opcional)", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            subOptions.forEach { sub ->
                                FilterChip(
                                    selected = subcategory == sub,
                                    onClick = { subcategory = if (subcategory == sub) "" else sub },
                                    label = { Text(sub) }
                                )
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { if (it.length <= 200) note = it },
                label = { Text("Nota o comercio (opcional)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tx_note_input")
            )

            val suggestedCategoryKey = remember(note, type, historyTransactions) {
                com.caudal.emmanuelmx.domain.TransactionSearchEngine.suggestCategoryForNote(
                    note = note,
                    type = type,
                    history = historyTransactions
                )
            }
            if (suggestedCategoryKey != null && suggestedCategoryKey != categoryKey && type != TransactionType.TRANSFER) {
                val suggestedCat = remember(suggestedCategoryKey, customCategories) {
                    CategoryCatalog.find(suggestedCategoryKey, customCategories)
                }
                FilterChip(
                    selected = false,
                    onClick = { categoryKey = suggestedCategoryKey },
                    leadingIcon = {
                        Icon(
                            imageVector = suggestedCat.icon,
                            contentDescription = null,
                            tint = suggestedCat.color,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text("Sugerencia: ${suggestedCat.label}") },
                    modifier = Modifier.testTag("tx_smart_category_suggestion")
                )
            }

            OutlinedTextField(
                value = tagsText,
                onValueChange = { tagsText = it },
                label = { Text("Etiquetas (separadas por coma, máx. 10)") },
                placeholder = { Text("Ej. trabajo, vacaciones, urgente") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("tx_tags_input")
            )

            if (existingTags.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    existingTags.take(8).forEach { tag ->
                        val activeList = tagsText.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                        val selected = activeList.any { it.equals(tag, ignoreCase = true) }
                        FilterChip(
                            selected = selected,
                            onClick = {
                                val next = if (selected) {
                                    activeList.filterNot { it.equals(tag, ignoreCase = true) }
                                } else {
                                    (activeList + tag).distinct().take(10)
                                }
                                tagsText = next.joinToString(", ")
                            },
                            label = { Text("#$tag") }
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = { showDatePicker = true },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Rounded.CalendarMonth, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Fecha: ${FormatUtils.formatDayHeader(dateMillis)} (${FormatUtils.formatShortDate(dateMillis)})")
            }

            if (errorMsg != null) {
                Text(
                    text = errorMsg.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                enabled = !isBusy && !submitLocked,
                onClick = {
                    val cents = FormatUtils.parseAmountToCents(amountText)
                    val feeCents = if (type == TransactionType.TRANSFER && feeText.isNotBlank()) {
                        FormatUtils.parseAmountToCents(feeText)?.coerceAtLeast(0L)
                    } else null
                    val parsedTags = tagsText.split(",")
                        .map { it.trim().removePrefix("#") }
                        .filter { it.isNotEmpty() }
                        .distinctBy { it.lowercase() }
                        .take(10)
                    val finalAccountAmountCents = if (isForeignEntry) {
                        if (cents != null && cents > 0L && effectiveFxRate != null) {
                            (cents.toDouble() * effectiveFxRate).roundToLong()
                        } else null
                    } else cents
                    when {
                        cents == null || cents <= 0L -> errorMsg = "Ingresa un monto válido mayor que cero."
                        isForeignEntry && (effectiveFxRate == null || finalAccountAmountCents == null || finalAccountAmountCents <= 0L) ->
                            errorMsg = "Ingresa una tasa de cambio válida para convertir a $accountCurrencyCode."
                        accountId.isBlank() -> errorMsg = "Selecciona una cuenta."
                        type == TransactionType.TRANSFER && (toAccountId.isBlank() || toAccountId == accountId) ->
                            errorMsg = "Selecciona una cuenta destino diferente."
                        // Reject unparseable fees instead of silently dropping them
                        // (a transfer used to be saved WITHOUT the typed fee).
                        type == TransactionType.TRANSFER && feeText.isNotBlank() && FormatUtils.parseAmountToCents(feeText) == null ->
                            errorMsg = "Ingresa una comisión válida (número con hasta 2 decimales) o déjala vacía."
                        else -> {
                            submitLocked = true
                            showSavedBadge = true
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onSave(
                                type,
                                finalAccountAmountCents!!,
                                if (type == TransactionType.TRANSFER) "TRANSFER" else categoryKey,
                                accountId,
                                if (type == TransactionType.TRANSFER) toAccountId else null,
                                note.trim(),
                                dateMillis,
                                feeCents,
                                subcategory.trim().takeIf { it.isNotEmpty() },
                                parsedTags,
                                if (existing == null) clientRequestId else existing.clientRequestId,
                                if (isForeignEntry) entryCurrencyCode else null,
                                if (isForeignEntry) cents else null,
                                if (isForeignEntry) effectiveFxRate else null
                            )
                        }
                    }
                },
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("tx_save_button")
            ) {
                Text(
                    text = if (existing == null) "Guardar movimiento" else stringResource(R.string.action_save),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AccountEditorSheet(
    existing: Account?,
    hasTransactions: Boolean,
    goals: List<SavingsGoal>,
    currencySymbol: String,
    profileCurrencyCode: String = "USD",
    onSave: (
        name: String,
        type: AccountType,
        balanceCents: Long,
        creditLimitCents: Long?,
        colorHex: String,
        iconKey: String,
        includedInNetWorth: Boolean,
        referenceNumber: String?,
        statementDay: Long?,
        paymentDueDay: Long?,
        investmentKind: String?,
        linkedGoalId: String?,
        currencyCode: String?
    ) -> Unit,
    onToggleArchive: ((Boolean) -> Unit)?,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var type by remember { mutableStateOf(existing?.accountType ?: AccountType.CHECKING) }
    var accountCurrencyCode by remember {
        mutableStateOf(existing?.effectiveCurrencyCode(profileCurrencyCode) ?: profileCurrencyCode)
    }
    val accountSymbol = CurrencyConversionEngine.symbolForCode(accountCurrencyCode)
    var balanceText by remember {
        mutableStateOf(
            existing?.let {
                val sign = if (it.balanceCents < 0) "-" else ""
                sign + FormatUtils.centsToInputString(it.balanceCents)
            } ?: "0"
        )
    }
    var creditLimitText by remember {
        mutableStateOf(existing?.creditLimitCents?.let { FormatUtils.centsToInputString(it) } ?: "")
    }
    var referenceNumber by remember { mutableStateOf(existing?.referenceNumber.orEmpty()) }
    var statementDayText by remember { mutableStateOf(existing?.statementDay?.toString().orEmpty()) }
    var paymentDueDayText by remember { mutableStateOf(existing?.paymentDueDay?.toString().orEmpty()) }
    var investmentKind by remember { mutableStateOf(existing?.investmentKind ?: CategoryCatalog.investmentKinds.first()) }
    // Double-submit guard: a rapid double-tap before recomposition disables the
    // button used to create duplicate accounts.
    var submitLocked by remember { mutableStateOf(false) }
    var linkedGoalId by remember { mutableStateOf(existing?.linkedGoalId) }
    var colorHex by remember { mutableStateOf(existing?.colorHex ?: type.defaultColorHex) }
    var includedInNetWorth by remember { mutableStateOf(existing?.includedInNetWorth ?: true) }
    var confirmDelete by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    if (confirmDelete && onDelete != null) {
        DeleteConfirmDialog(
            title = "Eliminar cuenta",
            message = "Esta cuenta no tiene movimientos asociados y se eliminará de forma permanente.",
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
            onDismiss = { confirmDelete = false }
        )
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (existing == null) "Nueva cuenta" else "Editar cuenta",
                    style = MaterialTheme.typography.headlineSmall
                )
                if (existing != null) {
                    Row {
                        if (onToggleArchive != null) {
                            IconButton(
                                onClick = { onToggleArchive(!existing.archived) },
                                modifier = Modifier.testTag("account_archive_btn")
                            ) {
                                Icon(
                                    imageVector = if (existing.archived) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                                    contentDescription = if (existing.archived) "Restaurar cuenta" else "Archivar cuenta",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        if (onDelete != null && !hasTransactions) {
                            IconButton(onClick = { confirmDelete = true }) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = stringResource(R.string.action_delete),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            if (existing != null && hasTransactions) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Esta cuenta tiene movimientos asociados. Para conservar tu historial solo puedes archivarla y restaurarla cuando quieras.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 60) name = it; errorMsg = null },
                label = { Text("Nombre de la cuenta") },
                placeholder = { Text("Ej. Cuenta Principal, Efectivo, Visa") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("account_name_input")
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Tipo de cuenta", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccountType.entries.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = {
                                type = t
                                if (existing == null) colorHex = t.defaultColorHex
                            },
                            label = { Text(t.label) }
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Moneda de la cuenta ($accountCurrencyCode)", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SupportedCurrencies.forEach { cur ->
                        FilterChip(
                            selected = accountCurrencyCode == cur.code,
                            onClick = { accountCurrencyCode = cur.code },
                            label = { Text("${cur.symbol} ${cur.code}") },
                            modifier = Modifier.testTag("account_currency_chip_${cur.code}")
                        )
                    }
                }
            }

            OutlinedTextField(
                value = balanceText,
                onValueChange = { balanceText = it; errorMsg = null },
                label = {
                    Text(
                        if (type == AccountType.CREDIT_CARD) "Saldo actual ($accountSymbol $accountCurrencyCode, negativo si debes)"
                        else "Saldo actual ($accountSymbol $accountCurrencyCode)"
                    )
                },
                // Decimal keyboard: credit-card balances must be enterable with a
                // minus sign and cents ("−100.50" was impossible on a Number pad).
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("account_balance_input")
            )

            if (type == AccountType.CHECKING) {
                OutlinedTextField(
                    value = referenceNumber,
                    onValueChange = { if (it.length <= 32) referenceNumber = it },
                    label = { Text("Referencia o últimos dígitos (opcional)") },
                    placeholder = { Text("Ej. •••• 4821") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (type == AccountType.CREDIT_CARD) {
                OutlinedTextField(
                    value = creditLimitText,
                    onValueChange = { creditLimitText = it },
                    label = { Text("Límite de crédito ($accountSymbol $accountCurrencyCode, opcional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = statementDayText,
                        onValueChange = { if (it.length <= 2) statementDayText = it.filter(Char::isDigit) },
                        label = { Text("Día corte (1-31)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = paymentDueDayText,
                        onValueChange = { if (it.length <= 2) paymentDueDayText = it.filter(Char::isDigit) },
                        label = { Text("Día pago (1-31)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (type == AccountType.INVESTMENT) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Tipo de inversión", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CategoryCatalog.investmentKinds.forEach { kind ->
                            FilterChip(
                                selected = investmentKind == kind,
                                onClick = { investmentKind = kind },
                                label = { Text(kind) }
                            )
                        }
                    }
                }
            }

            if (type == AccountType.SAVINGS && goals.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Meta de ahorro vinculada (opcional)", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = linkedGoalId == null,
                            onClick = { linkedGoalId = null },
                            label = { Text("Ninguna") }
                        )
                        goals.forEach { g ->
                            FilterChip(
                                selected = linkedGoalId == g.id,
                                onClick = { linkedGoalId = g.id },
                                label = { Text(g.name) }
                            )
                        }
                    }
                }
            }

            ColorPalettePicker(
                selectedHex = colorHex,
                onSelect = { colorHex = it }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Incluir en patrimonio neto", style = MaterialTheme.typography.titleSmall)
                    Text("Suma o resta este saldo en el resumen principal", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = includedInNetWorth,
                    onCheckedChange = { includedInNetWorth = it }
                )
            }

            if (errorMsg != null) {
                Text(errorMsg.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Button(
                enabled = !submitLocked,
                onClick = {
                    val balanceCents = FormatUtils.parseAmountToCents(balanceText)
                    val limitCents = if (type == AccountType.CREDIT_CARD && creditLimitText.isNotBlank()) {
                        FormatUtils.parseAmountToCents(creditLimitText)
                    } else null
                    val statementDay = statementDayText.toLongOrNull()?.coerceIn(1L, 31L)
                    val paymentDueDay = paymentDueDayText.toLongOrNull()?.coerceIn(1L, 31L)
                    when {
                        name.trim().isEmpty() -> errorMsg = "Ingresa un nombre para la cuenta."
                        balanceCents == null -> errorMsg = "Ingresa un saldo numérico válido (hasta 2 decimales; usa el signo − para deudas de tarjeta)."
                        else -> {
                            submitLocked = true
                            onSave(
                                name.trim(),
                                type,
                                balanceCents,
                                limitCents,
                                colorHex,
                                type.defaultIconKey,
                                includedInNetWorth,
                                if (type == AccountType.CHECKING) referenceNumber.trim().takeIf { it.isNotEmpty() } else null,
                                if (type == AccountType.CREDIT_CARD) statementDay else null,
                                if (type == AccountType.CREDIT_CARD) paymentDueDay else null,
                                if (type == AccountType.INVESTMENT) investmentKind else null,
                                if (type == AccountType.SAVINGS) linkedGoalId else null,
                                accountCurrencyCode
                            )
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("account_save_button")
            ) {
                Text(stringResource(R.string.action_save), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorPalettePicker(
    selectedHex: String,
    onSelect: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Color", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CategoryCatalog.accentColorsHex.forEach { hex ->
                val color = FormatUtils.parseHexColor(hex)
                val selected = hex.equals(selectedHex, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(color)
                        .border(
                            width = if (selected) 2.5.dp else 0.dp,
                            color = if (selected) MaterialTheme.colorScheme.onBackground else Color.Transparent,
                            shape = CircleShape
                        )
                        .clickable { onSelect(hex) },
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickerModal(
    initialMillis: Long,
    onDateSelected: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val utcMillis = state.selectedDateMillis ?: initialMillis
                val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMillis }
                val localCal = Calendar.getInstance().apply {
                    set(
                        utcCal.get(Calendar.YEAR),
                        utcCal.get(Calendar.MONTH),
                        utcCal.get(Calendar.DAY_OF_MONTH),
                        12,
                        0,
                        0
                    )
                }
                onDateSelected(localCal.timeInMillis)
            }) {
                Text("Seleccionar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    ) {
        DatePicker(state = state)
    }
}
