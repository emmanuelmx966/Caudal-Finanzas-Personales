package com.caudal.emmanuelmx.ui.sheets

import android.os.Build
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
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.caudal.emmanuelmx.R
import com.caudal.emmanuelmx.data.Account
import com.caudal.emmanuelmx.data.Budget
import com.caudal.emmanuelmx.data.CategoryCatalog
import com.caudal.emmanuelmx.data.CurrencyOption
import com.caudal.emmanuelmx.data.CustomCategory
import com.caudal.emmanuelmx.data.DateFormatPref
import com.caudal.emmanuelmx.data.Debt
import com.caudal.emmanuelmx.data.DebtDirection
import com.caudal.emmanuelmx.data.FirstDayPref
import com.caudal.emmanuelmx.data.FormatUtils
import com.caudal.emmanuelmx.data.InterestType
import com.caudal.emmanuelmx.data.LocalSecuritySettings
import com.caudal.emmanuelmx.data.RecurrenceFrequency
import com.caudal.emmanuelmx.data.RecurringBill
import com.caudal.emmanuelmx.data.SavingsGoal
import com.caudal.emmanuelmx.data.SupportedCurrencies
import com.caudal.emmanuelmx.data.ThemeMode
import com.caudal.emmanuelmx.data.TransactionType
import com.caudal.emmanuelmx.domain.FxRatesSnapshot
import com.caudal.emmanuelmx.notifications.NotificationPreferences
import com.caudal.emmanuelmx.data.UserProfile
import com.caudal.emmanuelmx.ui.components.DeleteConfirmDialog
import com.caudal.emmanuelmx.ui.components.SegmentedTabRow
import kotlinx.coroutines.launch
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BudgetEditorSheet(
    existing: Budget?,
    monthKey: String,
    customCategories: List<CustomCategory>,
    currencySymbol: String,
    onSave: (categoryKey: String, limitCents: Long, alertThresholdPct: Long, rollover: Boolean) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val expenseCategories = remember(customCategories) {
        CategoryCatalog.forType(TransactionType.EXPENSE, customCategories)
    }
    var categoryKey by remember { mutableStateOf(existing?.categoryKey ?: expenseCategories.first().key) }
    var limitText by remember { mutableStateOf(existing?.let { FormatUtils.centsToInputString(it.monthlyLimitCents) } ?: "") }
    var threshold by remember { mutableFloatStateOf((existing?.alertThresholdPct ?: 80L).toFloat()) }
    var rollover by remember { mutableStateOf(existing?.rollover ?: false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var submitLocked by remember { mutableStateOf(false) }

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
                expenseCategories.forEach { cat ->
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

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Acumular sobrante (Rollover)", style = MaterialTheme.typography.titleSmall)
                    Text("Suma al límite lo que no gastaste el mes anterior", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = rollover, onCheckedChange = { rollover = it })
            }

            errorMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

            Button(
                enabled = !submitLocked,
                onClick = {
                    val cents = FormatUtils.parseAmountToCents(limitText)
                    if (cents == null || cents <= 0L) errorMsg = "Ingresa un límite válido mayor que cero."
                    else {
                        submitLocked = true
                        onSave(categoryKey, cents, threshold.roundToLong(), rollover)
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
fun RecurringEditorSheet(
    existing: RecurringBill?,
    accounts: List<Account>,
    customCategories: List<CustomCategory>,
    currencySymbol: String,
    onSave: (
        title: String,
        type: TransactionType,
        amountCents: Long,
        categoryKey: String,
        accountId: String,
        frequency: RecurrenceFrequency,
        nextDueMillis: Long,
        active: Boolean,
        unused: Boolean
    ) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var type by remember { mutableStateOf(if (existing?.transactionType == TransactionType.INCOME) TransactionType.INCOME else TransactionType.EXPENSE) }
    var amountText by remember { mutableStateOf(existing?.let { FormatUtils.centsToInputString(it.amountCents) } ?: "") }
    val cats = remember(type, customCategories) { CategoryCatalog.forType(type, customCategories) }
    var categoryKey by remember(type) { mutableStateOf(if (existing?.transactionType == type) existing.categoryKey else cats.first().key) }
    var accountId by remember { mutableStateOf(existing?.accountId?.takeIf { id -> accounts.any { it.id == id } } ?: accounts.firstOrNull()?.id.orEmpty()) }
    var frequency by remember { mutableStateOf(existing?.recurrenceFrequency ?: RecurrenceFrequency.MONTHLY) }
    var nextDueMillis by remember { mutableLongStateOf(existing?.nextDueMillis ?: System.currentTimeMillis()) }
    var active by remember { mutableStateOf(existing?.active ?: true) }
    var unused by remember { mutableStateOf(existing?.unused ?: false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var submitLocked by remember { mutableStateOf(false) }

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
                placeholder = { Text("Ej. Renta, Internet, Streaming, Salario") },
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
                cats.take(12).forEach { cat ->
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

            if (type == TransactionType.EXPENSE) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Marcar como suscripción sin usar", style = MaterialTheme.typography.titleSmall)
                        Text("Te avisará en los insights para evaluar si cancelarla", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = unused, onCheckedChange = { unused = it })
                }
            }

            errorMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

            Button(
                enabled = !submitLocked,
                onClick = {
                    val cents = FormatUtils.parseAmountToCents(amountText)
                    when {
                        title.trim().isEmpty() -> errorMsg = "Ingresa un nombre."
                        cents == null || cents <= 0L -> errorMsg = "Ingresa un monto válido."
                        accountId.isBlank() -> errorMsg = "Selecciona una cuenta."
                        else -> {
                            submitLocked = true
                            onSave(title.trim(), type, cents, categoryKey, accountId, frequency, nextDueMillis, active, if (type == TransactionType.EXPENSE) unused else false)
                        }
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
    accounts: List<Account>,
    currencySymbol: String,
    onSave: (
        name: String,
        targetCents: Long,
        currentCents: Long,
        targetDateMillis: Long?,
        colorHex: String,
        iconKey: String,
        accountId: String?,
        priority: Long
    ) -> Unit,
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
    var linkedAccountId by remember { mutableStateOf(existing?.accountId) }
    var priority by remember { mutableLongStateOf(existing?.priority ?: 3L) }
    var showDatePicker by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var submitLocked by remember { mutableStateOf(false) }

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

            Text("Prioridad", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1L to "Alta", 3L to "Media", 5L to "Baja").forEach { (p, label) ->
                    FilterChip(selected = priority == p, onClick = { priority = p }, label = { Text(label) })
                }
            }

            if (accounts.isNotEmpty()) {
                Text("Cuenta asociada (opcional)", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = linkedAccountId == null, onClick = { linkedAccountId = null }, label = { Text("Ninguna") })
                    accounts.forEach { acc ->
                        FilterChip(selected = linkedAccountId == acc.id, onClick = { linkedAccountId = acc.id }, label = { Text(acc.name) })
                    }
                }
            }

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
                enabled = !submitLocked,
                onClick = {
                    val target = FormatUtils.parseAmountToCents(targetText)
                    val current = FormatUtils.parseAmountToCents(currentText) ?: 0L
                    when {
                        name.trim().isEmpty() -> errorMsg = "Ingresa un nombre para la meta."
                        target == null || target <= 0L -> errorMsg = "Ingresa un objetivo válido mayor que cero."
                        else -> {
                            submitLocked = true
                            onSave(name.trim(), target, current.coerceAtLeast(0L), targetDateMillis, colorHex, iconKey, linkedAccountId, priority)
                        }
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
    var submitLocked by remember { mutableStateOf(false) }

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
                enabled = !submitLocked,
                onClick = {
                    val cents = FormatUtils.parseAmountToCents(amountText)
                    if (cents == null || cents <= 0L) errorMsg = "Ingresa un monto válido mayor que cero."
                    else {
                        submitLocked = true
                        onConfirm(cents, selectedAccountId)
                    }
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
        interestType: InterestType,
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
    var interestType by remember { mutableStateOf(existing?.interestTypeEnum ?: InterestType.FIXED) }
    var minPayText by remember { mutableStateOf(existing?.minimumPaymentCents?.takeIf { it > 0L }?.let { FormatUtils.centsToInputString(it) } ?: "0") }
    var dueDayText by remember { mutableStateOf((existing?.dueDayOfMonth ?: 15L).toString()) }
    var counterparty by remember { mutableStateOf(existing?.counterparty.orEmpty()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var submitLocked by remember { mutableStateOf(false) }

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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InterestType.entries.forEach { t ->
                    FilterChip(
                        selected = interestType == t,
                        onClick = { interestType = t },
                        label = { Text("Interés ${t.label.lowercase()}") }
                    )
                }
            }
            OutlinedTextField(
                value = minPayText,
                onValueChange = { minPayText = it },
                label = { Text("Cuota mensual ($currencySymbol, opcional)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            errorMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Button(
                enabled = !submitLocked,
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
                        else -> {
                            submitLocked = true
                            onSave(name.trim(), direction, total, remaining, interest, interestType, minPay, dueDay, counterparty.trim())
                        }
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
    securitySettings: LocalSecuritySettings,
    onUpdateDisplayName: (String) -> Unit,
    onUpdateCurrency: (CurrencyOption) -> Unit,
    onUpdateTheme: (ThemeMode) -> Unit,
    onUpdateDateFormat: (DateFormatPref) -> Unit,
    onUpdateFirstDay: (FirstDayPref) -> Unit,
    onUpdateSavingsGoalPct: (Long) -> Unit,
    onUpdateFontScale: (String) -> Unit,
    onUpdateLanguage: (String) -> Unit = {},
    onToggleBiometric: (Boolean) -> Unit,
    onOpenPinSetup: () -> Unit,
    onUpdateAutoLockMinutes: (Int) -> Unit,
    onToggleFlagSecure: (Boolean) -> Unit,
    onToggleDynamicColor: (Boolean) -> Unit = {},
    /** F3.5: read-only mode toggle — the caller persists it AFTER PIN re-auth. */
    onToggleReadOnly: (Boolean) -> Unit = {},
    verifyCurrentPin: (suspend (String) -> Boolean)? = null,
    onOpenCustomCategories: () -> Unit,
    onExportCsv: () -> Unit,
    onExportPdf: () -> Unit,
    onExportJsonBackup: () -> Unit,
    onImportCsv: () -> Unit,
    onShareReport: () -> Unit,
    onDeleteAllData: () -> Unit,
    onSignOut: () -> Unit,
    notificationPrefs: NotificationPreferences = NotificationPreferences(),
    onUpdateNotificationPrefs: (NotificationPreferences) -> Unit = {},
    onRequestNotificationPermission: () -> Unit = {},
    fxSnapshot: FxRatesSnapshot = FxRatesSnapshot(),
    lastDriveBackupMillis: Long = 0L,
    isDriveBusy: Boolean = false,
    onRefreshExchangeRates: () -> Unit = {},
    onBackupToDrive: () -> Unit = {},
    onRestoreFromDrive: () -> Unit = {},
    onExportEncryptedFile: () -> Unit = {},
    onImportEncryptedFile: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // Keyed by profile.id (stable): keying on displayName re-created the state and
    // reset the field to the server value whenever ANY profile field was written
    // mid-typing (e.g. a currency or theme change landing asynchronously).
    var nameEdit by remember(profile.id) { mutableStateOf(profile.displayName) }
    var savingsPct by remember(profile.savingsGoalPct) { mutableFloatStateOf(profile.savingsGoalPct.toFloat()) }
    var confirmWipeStep1 by remember { mutableStateOf(false) }
    var confirmWipeStep2 by remember { mutableStateOf(false) }
    var wipeConfirmationText by remember { mutableStateOf("") }
    // F3.5 — read-only mode: PIN re-auth gate before flipping the device-wide lock.
    var showReadOnlyPinDialog by remember { mutableStateOf(false) }
    var pendingReadOnlyValue by remember { mutableStateOf(false) }
    var readOnlyPinInput by remember { mutableStateOf("") }
    var readOnlyPinError by remember { mutableStateOf<String?>(null) }
    var readOnlyVerifying by remember { mutableStateOf(false) }
    val readOnlyScope = rememberCoroutineScope()

    fun requestReadOnlyToggle(enabled: Boolean) {
        if (securitySettings.hasPin && verifyCurrentPin != null) {
            pendingReadOnlyValue = enabled
            readOnlyPinInput = ""
            readOnlyPinError = null
            showReadOnlyPinDialog = true
        } else {
            onToggleReadOnly(enabled)
        }
    }

    if (showReadOnlyPinDialog) {
        AlertDialog(
            onDismissRequest = { if (!readOnlyVerifying) showReadOnlyPinDialog = false },
            title = { Text(if (pendingReadOnlyValue) "Activar modo solo lectura" else "Desactivar modo solo lectura") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (pendingReadOnlyValue) {
                            "Se desactivarán todas las acciones de edición en este dispositivo. Podrás seguir consultando tus finanzas."
                        } else {
                            "Se volverán a habilitar las acciones de edición en este dispositivo."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = readOnlyPinInput,
                        onValueChange = {
                            if (it.length <= 4 && it.all(Char::isDigit)) {
                                readOnlyPinInput = it
                                readOnlyPinError = null
                            }
                        },
                        label = { Text("PIN actual (autoriza el cambio)") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        isError = readOnlyPinError != null,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("readonly_pin_input")
                    )
                    readOnlyPinError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                Button(
                    enabled = !readOnlyVerifying && readOnlyPinInput.length == 4,
                    onClick = {
                        readOnlyVerifying = true
                        readOnlyScope.launch {
                            val ok = verifyCurrentPin?.invoke(readOnlyPinInput) ?: true
                            if (ok) {
                                onToggleReadOnly(pendingReadOnlyValue)
                                showReadOnlyPinDialog = false
                            } else {
                                readOnlyPinError = "PIN incorrecto."
                            }
                            readOnlyVerifying = false
                        }
                    },
                    modifier = Modifier.testTag("readonly_pin_confirm")
                ) { Text(if (readOnlyVerifying) "Verificando…" else "Confirmar") }
            },
            dismissButton = {
                TextButton(onClick = { if (!readOnlyVerifying) showReadOnlyPinDialog = false }) { Text("Cancelar") }
            }
        )
    }

    if (confirmWipeStep1) {
        AlertDialog(
            onDismissRequest = { confirmWipeStep1 = false },
            title = { Text("Derecho al olvido (GDPR / CCPA)") },
            text = { Text("Esta acción eliminará tu perfil y desactivará permanentemente tus cuentas, movimientos, presupuestos, metas, deudas, recurrentes y categorías.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        confirmWipeStep1 = false
                        wipeConfirmationText = ""
                        confirmWipeStep2 = true
                    }
                ) { Text("Continuar") }
            },
            dismissButton = { TextButton(onClick = { confirmWipeStep1 = false }) { Text("Cancelar") } }
        )
    }

    if (confirmWipeStep2) {
        val unlocked = wipeConfirmationText.trim() == "ELIMINAR"
        AlertDialog(
            onDismissRequest = { confirmWipeStep2 = false },
            title = { Text("Confirmación definitiva") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Para confirmar, escribe exactamente ELIMINAR. Te recomendamos exportar un respaldo JSON o CSV antes.")
                    OutlinedTextField(
                        value = wipeConfirmationText,
                        onValueChange = { wipeConfirmationText = it },
                        label = { Text("Escribe ELIMINAR") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("nuclear_confirm_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = unlocked,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        confirmWipeStep2 = false
                        wipeConfirmationText = ""
                        onDeleteAllData()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("confirm_wipe_final_btn")
                ) { Text("Eliminar definitivamente") }
            },
            dismissButton = { TextButton(onClick = { confirmWipeStep2 = false }) { Text("Cancelar") } }
        )
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(Modifier.height(4.dp))
                if (profile.email.isNotBlank()) {
                    Text(profile.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // Name edit
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = nameEdit,
                    onValueChange = { if (it.length <= 50) nameEdit = it },
                    label = { Text("Nombre visible") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { if (nameEdit.isNotBlank()) onUpdateDisplayName(nameEdit.trim()) },
                    modifier = Modifier.height(52.dp)
                ) { Text("OK") }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Appearance & Localization
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Apariencia", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                val modes = ThemeMode.entries
                SegmentedTabRow(
                    options = modes.map { it.label },
                    selectedIndex = modes.indexOf(ThemeMode.fromRaw(profile.themeMode)),
                    onSelect = { onUpdateTheme(modes[it]) }
                )
                // Fase 1 / Tarea 1.1: Material You (Android 12+). Brand-first default.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Color del sistema (Material You)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("Usa los colores de tu fondo de pantalla", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = securitySettings.dynamicColorEnabled,
                            onCheckedChange = onToggleDynamicColor,
                            modifier = Modifier.testTag("toggle_dynamic_color")
                        )
                    }
                }
                Text("Tamaño de texto", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("SMALL" to "Pequeño", "MEDIUM" to "Normal", "LARGE" to "Grande").forEach { (key, label) ->
                        FilterChip(
                            selected = securitySettings.fontScaleKey == key,
                            onClick = { onUpdateFontScale(key) },
                            label = { Text(label) }
                        )
                    }
                }
                Text(stringResource(R.string.settings_language), style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        "SYSTEM" to R.string.settings_lang_system,
                        "es" to R.string.settings_lang_es,
                        "en" to R.string.settings_lang_en,
                        "pt" to R.string.settings_lang_pt
                    ).forEach { (code, labelRes) ->
                        FilterChip(
                            selected = securitySettings.languageTag == code,
                            onClick = { onUpdateLanguage(code) },
                            label = { Text(stringResource(labelRes)) },
                            modifier = Modifier.testTag("lang_chip_$code")
                        )
                    }
                }
                Text("Formato de fecha", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DateFormatPref.entries.forEach { pref ->
                        FilterChip(
                            selected = profile.dateFormat == pref.name,
                            onClick = { onUpdateDateFormat(pref) },
                            label = { Text(pref.label) }
                        )
                    }
                }
                Text("Primer día de la semana", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FirstDayPref.entries.forEach { pref ->
                        FilterChip(
                            selected = profile.firstDayOfWeek == pref.name,
                            onClick = { onUpdateFirstDay(pref) },
                            label = { Text(pref.label) }
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Meta de ahorro mensual: ${savingsPct.roundToLong()}%", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Slider(
                    value = savingsPct,
                    onValueChange = { savingsPct = it },
                    onValueChangeFinished = { onUpdateSavingsGoalPct(savingsPct.roundToLong()) },
                    valueRange = 5f..80f
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Moneda principal", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SupportedCurrencies.forEach { currency ->
                        FilterChip(
                            selected = profile.currencyCode == currency.code,
                            onClick = { onUpdateCurrency(currency) },
                            label = { Text("${currency.symbol} ${currency.code}") }
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Tipos de cambio multi-moneda", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            val fxStatus = when {
                                fxSnapshot.updatedAtMillis > 0L ->
                                    "Actualizado ${FormatUtils.formatShortDate(fxSnapshot.updatedAtMillis)} (${fxSnapshot.source})"
                                fxSnapshot.lastError != null ->
                                    fxSnapshot.lastError
                                else -> "Sin tipos de cambio descargados aún"
                            }
                            Text(fxStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(
                            onClick = onRefreshExchangeRates,
                            modifier = Modifier.height(48.dp).testTag("refresh_fx_btn")
                        ) {
                            Icon(Icons.Rounded.CurrencyExchange, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Actualizar")
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Security Section
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Seguridad y privacidad", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Fingerprint, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("Bloqueo biométrico", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("Solicita huella o rostro al volver", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Switch(checked = securitySettings.biometricEnabled, onCheckedChange = onToggleBiometric, modifier = Modifier.testTag("toggle_biometric"))
                }

                OutlinedButton(
                    onClick = onOpenPinSetup,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("setup_pin_btn")
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (securitySettings.hasPin) "Cambiar o quitar PIN (activo)" else "Configurar PIN de 4 dígitos")
                }

                Text("Tiempo de bloqueo automático", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 5, 15, 30).forEach { min ->
                        FilterChip(
                            selected = securitySettings.autoLockMinutes == min,
                            onClick = { onUpdateAutoLockMinutes(min) },
                            label = { Text("$min min") }
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Ocultar capturas (FLAG_SECURE)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text("Bloquea vista previa en apps recientes", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = securitySettings.flagSecureEnabled, onCheckedChange = onToggleFlagSecure, modifier = Modifier.testTag("toggle_flag_secure"))
                }

                // F3.5 — Read-only mode: share the app without edit risk.
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Modo solo lectura", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            if (securitySettings.readOnlyEnabled) "Activo: solo se pueden consultar los datos (requiere PIN para desactivar)"
                            else "Comparte la app sin riesgo de que editen tus finanzas",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = securitySettings.readOnlyEnabled,
                        onCheckedChange = { requestReadOnlyToggle(it) },
                        modifier = Modifier.testTag("toggle_read_only")
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Smart Local Notifications Section (TAREA 2.2)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Notificaciones y recordatorios", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("Alertas locales inteligentes", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("Ocultan montos si activas ocultar saldos o FLAG_SECURE", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Switch(
                        checked = notificationPrefs.masterEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled) onRequestNotificationPermission()
                            onUpdateNotificationPrefs(notificationPrefs.copy(masterEnabled = enabled))
                        },
                        modifier = Modifier.testTag("toggle_notif_master")
                    )
                }

                if (notificationPrefs.masterEnabled) {
                    val toggles = listOf(
                        Triple("Pagos de deudas (24h antes)", notificationPrefs.debtReminders, "toggle_notif_debts") to { v: Boolean ->
                            onUpdateNotificationPrefs(notificationPrefs.copy(debtReminders = v))
                        },
                        Triple("Facturas recurrentes por vencer", notificationPrefs.recurringReminders, "toggle_notif_recurring") to { v: Boolean ->
                            onUpdateNotificationPrefs(notificationPrefs.copy(recurringReminders = v))
                        },
                        Triple("Presupuestos al 80% y 100%", notificationPrefs.budgetAlerts, "toggle_notif_budgets") to { v: Boolean ->
                            onUpdateNotificationPrefs(notificationPrefs.copy(budgetAlerts = v))
                        },
                        Triple("Metas próximas a vencer", notificationPrefs.goalReminders, "toggle_notif_goals") to { v: Boolean ->
                            onUpdateNotificationPrefs(notificationPrefs.copy(goalReminders = v))
                        },
                        Triple("Resumen de día seguro sin gastos", notificationPrefs.safeDayReminder, "toggle_notif_safe_day") to { v: Boolean ->
                            onUpdateNotificationPrefs(notificationPrefs.copy(safeDayReminder = v))
                        },
                        Triple("Resumen semanal (domingos)", notificationPrefs.weeklySummary, "toggle_notif_weekly") to { v: Boolean ->
                            onUpdateNotificationPrefs(notificationPrefs.copy(weeklySummary = v))
                        }
                    )
                    toggles.forEach { (meta, onChange) ->
                        val (label, checked, tag) = meta
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Switch(checked = checked, onCheckedChange = onChange, modifier = Modifier.testTag(tag))
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Categories & Data Export/Import
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Datos, categorías y respaldos", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                OutlinedButton(
                    onClick = { onDismiss(); onOpenCustomCategories() },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("manage_custom_categories_btn")
                ) {
                    Icon(Icons.Rounded.Category, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Gestionar categorías personalizadas")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onExportCsv, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).height(48.dp)) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("CSV")
                    }
                    OutlinedButton(onClick = onExportPdf, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).height(48.dp)) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("PDF")
                    }
                    OutlinedButton(onClick = onExportJsonBackup, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).height(48.dp)) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("JSON")
                    }
                }
                OutlinedButton(
                    onClick = onImportCsv,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("import_csv_btn")
                ) {
                    Icon(Icons.Rounded.FileUpload, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_import_statement))
                }

                // Encrypted Google Drive + .caudal backup section (TAREA 2.8)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Respaldo cifrado (AES-256-GCM)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (lastDriveBackupMillis > 0L) {
                                "Último respaldo en Drive: ${FormatUtils.formatShortDate(lastDriveBackupMillis)}"
                            } else {
                                "Tu contraseña maestra cifra los datos antes de subirlos a tu carpeta privada de Drive."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = onBackupToDrive,
                                enabled = !isDriveBusy,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("drive_backup_btn")
                            ) {
                                Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Subir a Drive", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onRestoreFromDrive,
                                enabled = !isDriveBusy,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("drive_restore_btn")
                            ) {
                                Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Restaurar", maxLines = 1)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = onExportEncryptedFile,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("export_caudal_btn")
                            ) {
                                Text("Exportar .caudal", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onImportEncryptedFile,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("import_caudal_btn")
                            ) {
                                Text("Importar .caudal", maxLines = 1)
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = { onShareReport(); onDismiss() },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_share_report))
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Acerca de Caudal · v2.0", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Text(
                        "Inicio de sesión exclusivo con Google. Los recordatorios locales se ejecutan en segundo plano; push en la nube (FCM) y Open Banking no están habilitados en este entorno.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            OutlinedButton(
                onClick = { confirmWipeStep1 = true },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("delete_all_data_btn")
            ) {
                Icon(Icons.Rounded.DeleteForever, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Eliminar mi cuenta y todos los datos permanentemente", maxLines = 2)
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
