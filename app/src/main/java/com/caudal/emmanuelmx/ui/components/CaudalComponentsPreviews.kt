package com.caudal.emmanuelmx.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.caudal.emmanuelmx.ui.theme.CaudalTheme
import com.caudal.emmanuelmx.ui.theme.CaudalIllustration

/**
 * Living documentation for the Caudal component library (Fase 1 / Tarea 1.2).
 * Open any preview in Android Studio to inspect light/dark variants and states.
 * (Dark variants: toggle the IDE preview's dark mode.)
 */

@Preview(name = "Buttons — variants & states", showBackground = true)
@Composable
private fun CaudalButtonPreview() {
    CaudalTheme {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CaudalButton("Guardar", onClick = {}, leadingIcon = Icons.Rounded.Add)
                CaudalButton("Secundario", onClick = {}, variant = CaudalButtonVariant.SECONDARY)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CaudalButton("Eliminar", onClick = {}, variant = CaudalButtonVariant.DESTRUCTIVE, leadingIcon = Icons.Rounded.Delete)
                CaudalButton("Fantasma", onClick = {}, variant = CaudalButtonVariant.GHOST)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CaudalButton("Cargando…", onClick = {}, loading = true)
                CaudalButton("Deshabilitado", onClick = {}, enabled = false)
            }
        }
    }
}

@Preview(name = "TextField — helper & error", showBackground = true)
@Composable
private fun CaudalTextFieldPreview() {
    CaudalTheme {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            CaudalTextField(
                value = "café con leche",
                onValueChange = {},
                label = "Nota del movimiento",
                leadingIcon = Icons.Rounded.Search,
                helperText = "Máximo 200 caracteres"
            )
            CaudalTextField(
                value = "",
                onValueChange = {},
                label = "Monto",
                errorMessage = "El monto debe ser mayor a cero"
            )
        }
    }
}

@Composable
private fun PreviewCardInner(label: String) {
    Column(modifier = Modifier.padding(16.dp)) {
        androidx.compose.material3.Text(text = label)
    }
}

@Preview(name = "Cards — elevated / outlined / flat", showBackground = true)
@Composable
private fun CaudalCardPreview() {
    CaudalTheme {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CaudalCard { PreviewCardInner("Elevated") }
            CaudalCard(variant = CaudalCardVariant.OUTLINED) { PreviewCardInner("Outlined") }
            CaudalCard(variant = CaudalCardVariant.FLAT) { PreviewCardInner("Flat") }
        }
    }
}

@Preview(name = "Chips — filter / action / input", showBackground = true)
@Composable
private fun CaudalChipPreview() {
    CaudalTheme {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CaudalChip("Comida", selected = true, onClick = {})
            CaudalChip("Transporte", onClick = {})
            CaudalChip("Nueva categoría", onClick = {}, variant = CaudalChipVariant.ACTION)
            CaudalChip("#café", onClick = {}, variant = CaudalChipVariant.INPUT)
        }
    }
}

@Preview(name = "Snackbar — four intents", showBackground = true)
@Composable
private fun CaudalSnackbarPreview() {
    CaudalTheme {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CaudalSnackbar("Movimiento registrado", CaudalSnackbarIntent.SUCCESS)
            CaudalSnackbar("No se pudo sincronizar", CaudalSnackbarIntent.ERROR, actionLabel = "Reintentar", onAction = {})
            CaudalSnackbar("3 movimientos pendientes", CaudalSnackbarIntent.INFO)
            CaudalSnackbar("Presupuesto al 80%", CaudalSnackbarIntent.WARNING)
        }
    }
}

@Preview(name = "TopBar", showBackground = true)
@Composable
private fun CaudalTopBarPreview() {
    CaudalTheme {
        CaudalTopBar(
            title = "Movimientos",
            navigationIcon = Icons.AutoMirrored.Rounded.ArrowBack,
            onNavigate = {}
        )
    }
}

@Preview(name = "EmptyState — transactions", showBackground = true)
@Composable
private fun CaudalEmptyStatePreview() {
    CaudalTheme {
        CaudalEmptyState(
            illustration = CaudalIllustration.EMPTY_TRANSACTIONS,
            title = "Aún no hay movimientos",
            message = "Registra tu primer ingreso o gasto para ver aquí tu historial.",
            actionLabel = "Registrar movimiento",
            onAction = {}
        )
    }
}

@Preview(name = "EmptyState — offline", showBackground = true)
@Composable
private fun CaudalEmptyStateOfflinePreview() {
    CaudalTheme {
        CaudalEmptyState(
            illustration = CaudalIllustration.OFFLINE,
            title = "Sin conexión",
            message = "Tus datos se guardan localmente y se sincronizarán automáticamente."
        )
    }
}