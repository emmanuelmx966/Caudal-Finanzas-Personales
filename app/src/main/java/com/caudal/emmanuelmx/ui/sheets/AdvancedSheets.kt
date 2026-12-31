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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.caudal.emmanuelmx.data.Account
import com.caudal.emmanuelmx.data.Budget
import com.caudal.emmanuelmx.data.CategoryCatalog
import com.caudal.emmanuelmx.data.CustomCategory
import com.caudal.emmanuelmx.data.FormatUtils
import com.caudal.emmanuelmx.data.ParsedCsvRow
import com.caudal.emmanuelmx.data.TransactionType
import com.caudal.emmanuelmx.ui.FinanceDashboardData

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnvelopeTransferSheet(
    data: FinanceDashboardData,
    onDismiss: () -> Unit,
    onTransfer: (from: Budget, to: Budget, amountCents: Long) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val budgets = data.monthBudgets
    var fromBudget by remember { mutableStateOf(budgets.firstOrNull()) }
    var toBudget by remember { mutableStateOf(budgets.getOrNull(1)) }
    var amountText by remember { mutableStateOf("") }
    var expandFrom by remember { mutableStateOf(false) }
    var expandTo by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.SwapHoriz, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = "Mover dinero entre sobres",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "Reasigna fondos disponibles de un presupuesto mensual a otro.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (budgets.size < 2) {
                Text(
                    text = "Necesitas al menos dos presupuestos este mes para transferir entre sobres.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
                Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Entendido") }
            } else {
                ExposedDropdownMenuBox(expanded = expandFrom, onExpandedChange = { expandFrom = it }) {
                    OutlinedTextField(
                        value = fromBudget?.let {
                            "${data.categoryLabel(it.categoryKey)} (${FormatUtils.formatMoney(it.monthlyLimitCents, data.currencySymbol)})"
                        }.orEmpty(),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Desde sobre") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandFrom) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(expanded = expandFrom, onDismissRequest = { expandFrom = false }) {
                        budgets.forEach { b ->
                            DropdownMenuItem(
                                text = { Text("${data.categoryLabel(b.categoryKey)} · ${FormatUtils.formatMoney(b.monthlyLimitCents, data.currencySymbol)}") },
                                onClick = { fromBudget = b; expandFrom = false }
                            )
                        }
                    }
                }

                ExposedDropdownMenuBox(expanded = expandTo, onExpandedChange = { expandTo = it }) {
                    OutlinedTextField(
                        value = toBudget?.let {
                            "${data.categoryLabel(it.categoryKey)} (${FormatUtils.formatMoney(it.monthlyLimitCents, data.currencySymbol)})"
                        }.orEmpty(),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Hacia sobre") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandTo) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(expanded = expandTo, onDismissRequest = { expandTo = false }) {
                        budgets.forEach { b ->
                            DropdownMenuItem(
                                text = { Text("${data.categoryLabel(b.categoryKey)} · ${FormatUtils.formatMoney(b.monthlyLimitCents, data.currencySymbol)}") },
                                onClick = { toBudget = b; expandTo = false }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; errorMsg = null },
                    label = { Text("Monto a mover (${data.currencySymbol})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("envelope_amount_input")
                )

                if (errorMsg != null) {
                    Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }

                Button(
                    onClick = {
                        val f = fromBudget
                        val t = toBudget
                        val cents = FormatUtils.parseAmountToCents(amountText)
                        when {
                            f == null || t == null || f.id == t.id -> errorMsg = "Elige dos sobres distintos."
                            cents == null || cents <= 0L -> errorMsg = "Ingresa un monto válido."
                            cents > f.monthlyLimitCents -> errorMsg = "El monto supera el límite del sobre origen."
                            else -> {
                                onTransfer(f, t, cents)
                                onDismiss()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("envelope_save_btn")
                ) {
                    Text("Mover fondos")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CustomCategoryEditorSheet(
    customCategories: List<CustomCategory>,
    onDismiss: () -> Unit,
    onSave: (id: String?, name: String, type: TransactionType, colorHex: String, iconKey: String, subcategories: List<String>) -> Unit,
    onDelete: (categoryId: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var editingId by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(TransactionType.EXPENSE) }
    var colorHex by remember { mutableStateOf(CategoryCatalog.accentColorsHex.first()) }
    var iconKey by remember { mutableStateOf(CategoryCatalog.customCategoryIcons.first().first) }
    var subcategoriesText by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun resetForm() {
        editingId = null
        name = ""
        type = TransactionType.EXPENSE
        colorHex = CategoryCatalog.accentColorsHex.first()
        iconKey = CategoryCatalog.customCategoryIcons.first().first
        subcategoriesText = ""
        errorMsg = null
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Categorías personalizadas",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            if (customCategories.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    customCategories.forEach { cat ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    editingId = cat.id
                                    name = cat.name
                                    type = TransactionType.fromRaw(cat.type)
                                    colorHex = cat.colorHex
                                    iconKey = cat.iconKey
                                    subcategoriesText = cat.subcategories.joinToString(", ")
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(FormatUtils.parseHexColor(cat.colorHex).copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = CategoryCatalog.accountIcon(cat.iconKey),
                                        contentDescription = null,
                                        tint = FormatUtils.parseHexColor(cat.colorHex),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cat.name, fontWeight = FontWeight.SemiBold)
                                    val sub = if (cat.subcategories.isEmpty()) TransactionType.fromRaw(cat.type).label
                                    else "${TransactionType.fromRaw(cat.type).label} · ${cat.subcategories.joinToString(", ")}"
                                    Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(
                                    onClick = { onDelete(cat.id) },
                                    modifier = Modifier.testTag("delete_custom_cat_${cat.id}")
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Eliminar categoría", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }

            Text(
                text = if (editingId == null) "Nueva categoría" else "Editar categoría",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = type == TransactionType.EXPENSE,
                    onClick = { type = TransactionType.EXPENSE },
                    label = { Text("Gasto") }
                )
                FilterChip(
                    selected = type == TransactionType.INCOME,
                    onClick = { type = TransactionType.INCOME },
                    label = { Text("Ingreso") }
                )
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it; errorMsg = null },
                label = { Text("Nombre de la categoría") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("custom_cat_name_input")
            )

            OutlinedTextField(
                value = subcategoriesText,
                onValueChange = { subcategoriesText = it },
                label = { Text("Subcategorías (separadas por coma)") },
                placeholder = { Text("Ej: Restaurantes, Delivery, Café") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Text("Color", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CategoryCatalog.accentColorsHex.forEach { hex ->
                    val selected = hex == colorHex
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable { colorHex = hex }
                            .padding(6.dp)
                            .clip(CircleShape)
                            .background(FormatUtils.parseHexColor(hex))
                            .border(
                                width = if (selected) 3.dp else 0.dp,
                                color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                shape = CircleShape
                            )
                    )
                }
            }

            Text("Ícono", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CategoryCatalog.customCategoryIcons.forEach { (key, label) ->
                    val selected = key == iconKey
                    FilterChip(
                        selected = selected,
                        onClick = { iconKey = key },
                        label = { Text(label) },
                        leadingIcon = {
                            Icon(
                                imageVector = CategoryCatalog.accountIcon(key),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    )
                }
            }

            if (errorMsg != null) {
                Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                if (editingId != null) {
                    OutlinedButton(onClick = { resetForm() }, modifier = Modifier.weight(1f).height(48.dp)) {
                        Text("Cancelar edición")
                    }
                }
                Button(
                    onClick = {
                        val trimmed = name.trim()
                        if (trimmed.isEmpty()) {
                            errorMsg = "Ingresa un nombre."
                            return@Button
                        }
                        val subs = subcategoriesText.split(",")
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .take(10)
                        onSave(editingId, trimmed, type, colorHex, iconKey, subs)
                        resetForm()
                    },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("custom_cat_save_btn")
                ) {
                    Text(if (editingId == null) "Guardar categoría" else "Actualizar")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CsvImportSheet(
    rows: List<ParsedCsvRow>,
    accounts: List<Account>,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onConfirmImport: (accountId: String, selectedRows: List<ParsedCsvRow>) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedAccount by remember { mutableStateOf(accounts.firstOrNull()) }
    var expandAcc by remember { mutableStateOf(false) }
    var skipDuplicates by remember { mutableStateOf(true) }

    val duplicatesCount = rows.count { it.isDuplicate }
    val toImport = remember(rows, skipDuplicates) {
        if (skipDuplicates) rows.filter { !it.isDuplicate } else rows
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("Importar CSV", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Cerrar") }
            }

            Text(
                text = "${rows.size} filas detectadas · $duplicatesCount posibles duplicados.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (accounts.isEmpty()) {
                Text("Primero crea una cuenta para asignar los movimientos.", color = MaterialTheme.colorScheme.error)
                Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Entendido") }
            } else {
                ExposedDropdownMenuBox(expanded = expandAcc, onExpandedChange = { expandAcc = it }) {
                    OutlinedTextField(
                        value = selectedAccount?.name.orEmpty(),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Cuenta destino") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandAcc) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(expanded = expandAcc, onDismissRequest = { expandAcc = false }) {
                        accounts.forEach { acc ->
                            DropdownMenuItem(
                                text = { Text(acc.name) },
                                onClick = { selectedAccount = acc; expandAcc = false }
                            )
                        }
                    }
                }

                FilterChip(
                    selected = skipDuplicates,
                    onClick = { skipDuplicates = !skipDuplicates },
                    label = { Text("Omitir duplicados ($duplicatesCount)") }
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    toImport.take(6).forEach { row ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(row.note.ifBlank { CategoryCatalog.find(row.categoryKey).label }, fontWeight = FontWeight.Medium)
                                    Text(
                                        "${FormatUtils.formatShortDate(row.dateMillis)} · ${row.type.label}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    FormatUtils.formatMoney(row.amountCents, currencySymbol),
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (row.type == TransactionType.INCOME) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                    if (toImport.size > 6) {
                        Text(
                            "…y ${toImport.size - 6} movimientos más",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Button(
                    enabled = selectedAccount != null && toImport.isNotEmpty(),
                    onClick = {
                        selectedAccount?.let { onConfirmImport(it.id, toImport) }
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("csv_import_confirm_btn")
                ) {
                    Text("Importar ${toImport.size} movimientos")
                }
            }
        }
    }
}

@Composable
fun PinSetupDialog(
    hasExistingPin: Boolean,
    onDismiss: () -> Unit,
    onSavePin: (String) -> Unit,
    onRemovePin: () -> Unit
) {
    var pin1 by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (hasExistingPin) "Cambiar PIN de 4 dígitos" else "Configurar PIN de respaldo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Se usa como alternativa si falla o no está disponible la biometría.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = pin1,
                    onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) { pin1 = it; errorMsg = null } },
                    label = { Text("Nuevo PIN (4 dígitos)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("pin_input_1")
                )
                OutlinedTextField(
                    value = pin2,
                    onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) { pin2 = it; errorMsg = null } },
                    label = { Text("Confirmar PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("pin_input_2")
                )
                if (errorMsg != null) {
                    Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                if (hasExistingPin) {
                    TextButton(onClick = { onRemovePin(); onDismiss() }) {
                        Text("Eliminar PIN", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        pin1.length != 4 -> errorMsg = "El PIN debe tener exactamente 4 dígitos."
                        pin1 != pin2 -> errorMsg = "Los PIN no coinciden."
                        else -> {
                            onSavePin(pin1)
                            onDismiss()
                        }
                    }
                },
                modifier = Modifier.testTag("pin_save_btn")
            ) {
                Text("Guardar PIN")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
