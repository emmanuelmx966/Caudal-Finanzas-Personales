package com.example.ui.sheets

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.Account
import com.example.data.Budget
import com.example.data.CategoryCatalog
import com.example.data.CurrencyOption
import com.example.data.Debt
import com.example.data.DebtDirection
import com.example.data.FormatUtils
import com.example.data.RecurrenceFrequency
import com.example.data.RecurringBill
import com.example.data.SavingsGoal
import com.example.data.SupportedCurrencies
import com.example.data.ThemeMode
import com.example.data.TransactionType
import com.example.data.UserProfile
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.SegmentedTabRow
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BudgetEditorSheet(
    existing: Budget?,
    monthKey: String,
    currencySymbol: String,
    onSave: (categoryKey: String, limitCents: Long, alertThresholdPct: Long) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var categoryKey by remember { mutableStateOf(existing?.categoryKey ?: CategoryCatalog.expenseCategories.first().key) }
    var limitText by remember { mutableStateOf(existing?.let { FormatUtils.centsToInputString(it.monthlyLimitCents) } ?: "") }
    var threshold by remember { mutableFloatStateOf((existing?.alertThresholdPct ?: 80L).toFloat()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    if (confirmDelete && onDelete != null) {
        DeleteConfirmDialog(
            title = "Eliminar presupuesto",
            message = "Se eliminará este límite para ${FormatUtils.formatMonthLabel(monthKey)}.",
            onConfirm = { confirmDelete = false; onDelete() },
            onDismiss = { confirmDelete = false }
        )
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (existing == null) "Nuevo presupuesto" else "Editar presupuesto", style = MaterialTheme.typography.headlineSmall)
                if (existing != null && onDelete != null) {
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.action_delete), tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
            Text("Mes: ${FormatUtils.formatMonthLabel(monthKey)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CategoryCatalog.expenseCategories.forEach { cat ->
                    FilterChip(
                        selected = cat.key == categoryKey,
                        onClick = { categoryKey = cat.key },
                        leadingIcon = { Icon(cat.icon, contentDescription = null, tint = cat.color, modifier = Modifier.size(18.dp)) },
                        label = { Text(cat.label) }
                    )
                }
            }

            OutlinedTextField(
                value = limitText,
                onValueChange = { limitText = it; errorMsg = null },
                label = { Text("Límite mensual ($currencySymbol)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Column {
                Text("Alerta al llegar al ${threshold.roundToLong()}%", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = threshold,
                    onValueChange = { threshold = it },
                    valueRange = 50f..100f
                )
            }

            errorMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

            Button(
                onClick = {
                    val cents = FormatUtils.parseAmountToCents(limitText)
                    if (cents == null || cents <= 0L) errorMsg = "Ingresa un límite válido mayor que cero."
                    else onSave(categoryKey, cents, threshold.roundToLong())
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Text(stringResource(R.string.action_save), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecurringEditorSheet(
    existing: RecurringBill?,
    accounts: List<Account>,
    currencySymbol: String,
    onSave: (
        title: String,
        type: TransactionType,
        amountCents: Long,
        categoryKey: String,
        accountId: String,
        frequency: RecurrenceFrequency,
        nextDueMillis: Long,
        active: Boolean
    ) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var type by remember { mutableStateOf(if (existing?.transactionType == TransactionType.INCOME) TransactionType.INCOME else TransactionType.EXPENSE) }
    var amountText by remember { mutableStateOf(existing?.let { FormatUtils.centsToInputString(it.amountCents) } ?: "") }
    val cats = CategoryCatalog.forType(type)
    var categoryKey by remember(type) { mutableStateOf(if (existing?.transactionType == type) existing.categoryKey else cats.first().key) }
    var accountId by remember { mutableStateOf(existing?.accountId?.takeIf { id -> accounts.any { it.id == id } } ?: accounts.firstOrNull()?.id.orEmpty()) }
    var frequency by remember { mutableStateOf(existing?.recurrenceFrequency ?: RecurrenceFrequency.MONTHLY) }
    var nextDueMillis by remember { mutableLongStateOf(existing?.nextDueMillis ?: System.currentTimeMillis()) }
    var active by remember { mutableStateOf(existing?.active ?: true) }
    var showDatePicker by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    if (showDatePicker) {
        DatePickerModal(initialMillis = nextDueMillis, onDateSelected = { nextDueMillis = it; showDatePicker = false }, onDismiss = { showDatePicker = false })
    }
    if (confirmDelete && onDelete != null) {
        DeleteConfirmDialog(
            title = "Eliminar recurrente",
            message = "Se eliminará este recordatorio programado.",
            onConfirm = { confirmDelete = false; onDelete() },
            onDismiss = { confirmDelete = false }
        )
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (existing == null) "Nuevo recurrente" else "Editar recurrente", style = MaterialTheme.typography.headlineSmall)
                if (existing != null && onDelete != null) {
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.action_delete), tint = MaterialTheme.colorScheme.error)
                    }
                }
            }

            if (accounts.isEmpty()) {
                Text("Crea primero una cuenta para vincular este movimiento recurrente.", color = MaterialTheme.colorScheme.error)
                Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Entendido") }
                return@Column
            }

            SegmentedTabRow(
                options = listOf("Gasto", "Ingreso"),
                selectedIndex = if (type == TransactionType.EXPENSE) 0 else 1,
                onSelect = { type = if (it == 0) TransactionType.EXPENSE else TransactionType.INCOME }
            )

            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 60) title = it; errorMsg = null },
                label = { Text("Nombre") },
                placeholder = { Text("Ej. Renta, Internet, Salario") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it; errorMsg = null },
                label = { Text("Monto ($currencySymbol)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Text("Frecuencia", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RecurrenceFrequency.entries.forEach { freq ->
                    FilterChip(selected = frequency == freq, onClick = { frequency = freq }, label = { Text(freq.label) })
                }
            }

            Text("Cuenta", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                accounts.forEach { acc ->
                    FilterChip(selected = acc.id == accountId, onClick = { accountId = acc.id }, label = { Text(acc.name) })
                }
            }

            Text("Categoría", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                cats.take(10).forEach { cat ->
                    FilterChip(selected = categoryKey == cat.key, onClick = { categoryKey = cat.key }, label = { Text(cat.label) })
                }
            }

            OutlinedButton(
                onClick = { showDatePicker = true },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Rounded.CalendarMonth, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Próxima fecha: ${FormatUtils.formatShortDate(nextDueMillis)}")
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Recordatorio activo", style = MaterialTheme.typography.titleSmall)
                Switch(checked = active, onCheckedChange = { active = it })
            }

            errorMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

            Button(
                onClick = {
                    val cents = FormatUtils.parseAmountToCents(amountText)
                    when {
                        title.trim().isEmpty() -> errorMsg = "Ingresa un nombre."
                        cents == null || cents <= 0L -> errorMsg = "Ingresa un monto válido."
                        accountId.isBlank() -> errorMsg = "Selecciona una cuenta."
                        else -> onSave(title.trim(), type, cents, categoryKey, accountId, frequency, nextDueMillis, active)
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Text(stringResource(R.string.action_save), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GoalEditorSheet(
    existing: SavingsGoal?,
    currencySymbol: String,
    onSave: (name: String, targetCents: Long, currentCents: Long, targetDateMillis: Long?, colorHex: String, iconKey: String) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var targetText by remember { mutableStateOf(existing?.let { FormatUtils.centsToInputString(it.targetAmountCents) } ?: "") }
    var currentText by remember { mutableStateOf(existing?.let { FormatUtils.centsToInputString(it.currentAmountCents) } ?: "0") }
    var targetDateMillis by remember { mutableStateOf(existing?.targetDateMillis) }
    var colorHex by remember { mutableStateOf(existing?.colorHex ?: "#148259") }
    var iconKey by remember { mutableStateOf(existing?.iconKey ?: "shield") }
    var showDatePicker by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    if (showDatePicker) {
        DatePickerModal(
            initialMillis = targetDateMillis ?: System.currentTimeMillis(),
            onDateSelected = { targetDateMillis = it; showDatePicker = false },
            onDismiss = { showDatePicker = false }
        )
    }
    if (confirmDelete && onDelete != null) {
        DeleteConfirmDialog(
            title = "Eliminar meta",
            message = "Se eliminará esta meta de ahorro.",
            onConfirm = { confirmDelete = false; onDelete() },
            onDismiss = { confirmDelete = false }
        )
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (existing == null) "Nueva meta de ahorro" else "Editar meta", style = MaterialTheme.typography.headlineSmall)
                if (existing != null && onDelete != null) {
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.action_delete), tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 60) name = it; errorMsg = null },
                label = { Text("Nombre de la meta") },
                placeholder = { Text("Ej. Fondo de emergencia, Viaje") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = targetText,
                onValueChange = { targetText = it; errorMsg = null },
                label = { Text("Objetivo ($currencySymbol)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = currentText,
                onValueChange = { currentText = it },
                label = { Text("Ahorrado actualmente ($currencySymbol)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Text("Ícono", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CategoryCatalog.goalIcons.forEach { (key, label) ->
                    FilterChip(
                        selected = iconKey == key,
                        onClick = { iconKey = key },
                        leadingIcon = { Icon(CategoryCatalog.accountIcon(key), contentDescription = null, modifier = Modifier.size(18.dp)) },
                        label = { Text(label) }
                    )
                }
            }

            ColorPalettePicker(selectedHex = colorHex, onSelect = { colorHex = it })

            OutlinedButton(
                onClick = { showDatePicker = true },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Rounded.CalendarMonth, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(targetDateMillis?.let { "Fecha objetivo: ${FormatUtils.formatShortDate(it)}" } ?: "Definir fecha objetivo (opcional)")
            }

            errorMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

            Button(
                onClick = {
                    val target = FormatUtils.parseAmountToCents(targetText)
                    val current = FormatUtils.parseAmountToCents(currentText) ?: 0L
                    when {
                        name.trim().isEmpty() -> errorMsg = "Ingresa un nombre para la meta."
                        target == null || target <= 0L -> errorMsg = "Ingresa un objetivo válido mayor que cero."
                        else -> onSave(name.trim(), target, current.coerceAtLeast(0L), targetDateMillis, colorHex, iconKey)
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Text(stringResource(R.string.action_save), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickAmountActionSheet(
    title: String,
    subtitle: String,
    confirmLabel: String,
    accounts: List<Account>,
    currencySymbol: String,
    accountLabel: String,
    onConfirm: (amountCents: Long, accountId: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var amountText by remember { mutableStateOf("") }
    var selectedAccountId by remember { mutableStateOf(accounts.firstOrNull()?.id) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it; errorMsg = null },
                label = { Text("Monto ($currencySymbol)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            if (accounts.isNotEmpty()) {
                Text(accountLabel, style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedAccountId == null,
                        onClick = { selectedAccountId = null },
                        label = { Text("Sin afectar cuenta") }
                    )
                    accounts.forEach { acc ->
                        FilterChip(
                            selected = selectedAccountId == acc.id,
                            onClick = { selectedAccountId = acc.id },
                            label = { Text(acc.name) }
                        )
                    }
                }
            }
            errorMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Button(
                onClick = {
                    val cents = FormatUtils.parseAmountToCents(amountText)
                    if (cents == null || cents <= 0L) errorMsg = "Ingresa un monto válido mayor que cero."
                    else onConfirm(cents, selectedAccountId)
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Text(confirmLabel, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtEditorSheet(
    existing: Debt?,
    currencySymbol: String,
    onSave: (
        name: String,
        direction: DebtDirection,
        totalCents: Long,
        remainingCents: Long,
        interestPct: Double,
        minPaymentCents: Long,
        dueDay: Long,
        counterparty: String
    ) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var direction by remember { mutableStateOf(existing?.debtDirection ?: DebtDirection.OWED_BY_ME) }
    var totalText by remember { mutableStateOf(existing?.let { FormatUtils.centsToInputString(it.totalAmountCents) } ?: "") }
    var remainingText by remember { mutableStateOf(existing?.let { FormatUtils.centsToInputString(it.remainingAmountCents) } ?: "") }
    var interestText by remember { mutableStateOf(existing?.interestRatePct?.takeIf { it > 0.0 }?.toString() ?: "0") }
    var minPayText by remember { mutableStateOf(existing?.minimumPaymentCents?.takeIf { it > 0L }?.let { FormatUtils.centsToInputString(it) } ?: "0") }
    var dueDayText by remember { mutableStateOf((existing?.dueDayOfMonth ?: 15L).toString()) }
    var counterparty by remember { mutableStateOf(existing?.counterparty.orEmpty()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    if (confirmDelete && onDelete != null) {
        DeleteConfirmDialog(
            title = "Eliminar registro",
            message = "Se eliminará esta deuda o préstamo.",
            onConfirm = { confirmDelete = false; onDelete() },
            onDismiss = { confirmDelete = false }
        )
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (existing == null) "Nueva deuda o préstamo" else "Editar deuda", style = MaterialTheme.typography.headlineSmall)
                if (existing != null && onDelete != null) {
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.action_delete), tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
            SegmentedTabRow(
                options = listOf("Debo", "Me deben"),
                selectedIndex = if (direction == DebtDirection.OWED_BY_ME) 0 else 1,
                onSelect = { direction = if (it == 0) DebtDirection.OWED_BY_ME else DebtDirection.OWED_TO_ME }
            )
            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 60) name = it; errorMsg = null },
                label = { Text("Concepto") },
                placeholder = { Text("Ej. Crédito auto, Préstamo personal") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = counterparty,
                onValueChange = { if (it.length <= 80) counterparty = it },
                label = { Text("Banco o persona (opcional)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = totalText,
                    onValueChange = { totalText = it; errorMsg = null },
                    label = { Text("Total ($currencySymbol)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = remainingText,
                    onValueChange = { remainingText = it; errorMsg = null },
                    label = { Text("Pendiente ($currencySymbol)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = interestText,
                    onValueChange = { interestText = it },
                    label = { Text("Interés anual %") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = dueDayText,
                    onValueChange = { dueDayText = it },
                    label = { Text("Día pago (1-31)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = minPayText,
                onValueChange = { minPayText = it },
                label = { Text("Cuota mínima ($currencySymbol, opcional)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            errorMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Button(
                onClick = {
                    val total = FormatUtils.parseAmountToCents(totalText)
                    val remaining = if (remainingText.isBlank()) total else FormatUtils.parseAmountToCents(remainingText)
                    val interest = interestText.replace(",", ".").toDoubleOrNull()?.coerceIn(0.0, 200.0) ?: 0.0
                    val minPay = FormatUtils.parseAmountToCents(minPayText) ?: 0L
                    val dueDay = dueDayText.toLongOrNull()?.coerceIn(1L, 31L) ?: 15L
                    when {
                        name.trim().isEmpty() -> errorMsg = "Ingresa un concepto."
                        total == null || total <= 0L -> errorMsg = "Ingresa un monto total válido."
                        remaining == null || remaining < 0L -> errorMsg = "Ingresa un saldo pendiente válido."
                        remaining > total -> errorMsg = "El pendiente no puede superar el total."
                        else -> onSave(name.trim(), direction, total, remaining, interest, minPay, dueDay, counterparty.trim())
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Text(stringResource(R.string.action_save), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProfileSettingsSheet(
    profile: UserProfile,
    onUpdateCurrency: (CurrencyOption) -> Unit,
    onUpdateTheme: (ThemeMode) -> Unit,
    onShareReport: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column {
                Text("Perfil y preferencias", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(4.dp))
                Text(profile.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (profile.email.isNotBlank()) {
                    Text(profile.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Tema de apariencia", style = MaterialTheme.typography.titleSmall)
                val modes = ThemeMode.entries
                SegmentedTabRow(
                    options = modes.map { it.label },
                    selectedIndex = modes.indexOf(ThemeMode.fromRaw(profile.themeMode)),
                    onSelect = { onUpdateTheme(modes[it]) }
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Moneda principal", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SupportedCurrencies.forEach { currency ->
                        FilterChip(
                            selected = profile.currencyCode == currency.code,
                            onClick = { onUpdateCurrency(currency) },
                            label = { Text("${currency.symbol} ${currency.code}") }
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            OutlinedButton(
                onClick = { onShareReport(); onDismiss() },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_share_report))
            }

            Button(
                onClick = { onSignOut(); onDismiss() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_sign_out), fontWeight = FontWeight.Bold)
            }
        }
    }
}
