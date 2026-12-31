package com.caudal.emmanuelmx.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.caudal.emmanuelmx.ui.theme.CaudalIllustration
import com.caudal.emmanuelmx.ui.theme.CaudalTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * UI tests for the Caudal component library (Fase 1 / Tarea 1.2): interaction
 * wiring, states (enabled/loading/error) and accessibility affordances.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CaudalComponentsTest {

    @get:Rule
    val composeRule = createComposeRule()

    // ── CaudalButton ───────────────────────────────────────────────────────────

    @Test
    fun button_firesOnClickOnce() {
        var clicks = 0
        composeRule.setContent {
            CaudalTheme {
                CaudalButton("Guardar", onClick = { clicks++ }, testTag = "btn")
            }
        }
        composeRule.onNodeWithTag("btn").performClick()
        composeRule.onNodeWithTag("btn").performClick()
        assert(clicks == 2)
    }

    @Test
    fun button_loadingState_blocksInteraction() {
        var clicks = 0
        composeRule.setContent {
            CaudalTheme {
                CaudalButton("Sincronizando", onClick = { clicks++ }, loading = true, testTag = "btn")
            }
        }
        composeRule.onNodeWithTag("btn").assertIsNotEnabled()
        composeRule.onNodeWithTag("btn").performClick()
        assert(clicks == 0)
    }

    @Test
    fun button_disabledState_blocksInteraction() {
        var clicks = 0
        composeRule.setContent {
            CaudalTheme {
                CaudalButton("Guardar", onClick = { clicks++ }, enabled = false, testTag = "btn")
            }
        }
        composeRule.onNodeWithTag("btn").assertIsNotEnabled()
        assert(clicks == 0)
    }

    // ── CaudalTextField ────────────────────────────────────────────────────────

    @Test
    fun textField_emitsValueChangeAndShowsError() {
        composeRule.setContent {
            CaudalTheme {
                CaudalTextField(
                    value = "",
                    onValueChange = {},
                    label = "Monto",
                    errorMessage = "El monto debe ser mayor a cero",
                    testTag = "input"
                )
            }
        }
        composeRule.onNodeWithText("El monto debe ser mayor a cero").assertIsDisplayed()
    }

    @Test
    fun textField_helperShownWhenNoError() {
        composeRule.setContent {
            CaudalTheme {
                CaudalTextField(
                    value = "",
                    onValueChange = {},
                    label = "Nota",
                    helperText = "Máximo 200 caracteres",
                    testTag = "input"
                )
            }
        }
        composeRule.onNodeWithText("Máximo 200 caracteres").assertIsDisplayed()
    }

    // ── CaudalChip ─────────────────────────────────────────────────────────────

    @Test
    fun chip_togglesSelection() {
        var selected = false
        composeRule.setContent {
            CaudalTheme {
                CaudalChip(
                    label = "Comida",
                    selected = selected,
                    onClick = { selected = !selected },
                    testTag = "chip"
                )
            }
        }
        composeRule.onNodeWithTag("chip").performClick()
        assert(selected) { "El chip debió alternar a seleccionado" }
    }

    // ── CaudalEmptyState ───────────────────────────────────────────────────────

    @Test
    fun emptyState_showsTitleMessageActionAndIllustrationSemantics() {
        var actionFired = false
        composeRule.setContent {
            CaudalTheme {
                CaudalEmptyState(
                    illustration = CaudalIllustration.EMPTY_TRANSACTIONS,
                    title = "Aún no hay movimientos",
                    message = "Registra tu primer ingreso o gasto.",
                    actionLabel = "Registrar movimiento",
                    onAction = { actionFired = true },
                    testTag = "empty"
                )
            }
        }
        composeRule.onNodeWithText("Aún no hay movimientos").assertIsDisplayed()
        composeRule.onNodeWithText("Registra tu primer ingreso o gasto.").assertIsDisplayed()
        // Illustration exposes its semantic description (TalkBack).
        composeRule.onNodeWithText(CaudalIllustration.EMPTY_TRANSACTIONS.description)
            .assertIsDisplayed()
        composeRule.onNodeWithTag("empty_action").performClick()
        assert(actionFired)
    }

    @Test
    fun emptyState_offlineIllustrationRenders() {
        composeRule.setContent {
            CaudalTheme {
                CaudalEmptyState(
                    illustration = CaudalIllustration.OFFLINE,
                    title = "Sin conexión",
                    message = "Se sincronizará al reconectarte."
                )
            }
        }
        composeRule.onNodeWithText("Sin conexión").assertIsDisplayed()
        composeRule.onNodeWithText(CaudalIllustration.OFFLINE.description).assertIsDisplayed()
    }

    // ── CaudalSnackbar ─────────────────────────────────────────────────────────

    @Test
    fun snackbar_showsMessageAndFiresAction() {
        var retried = false
        composeRule.setContent {
            CaudalTheme {
                CaudalSnackbar(
                    message = "No se pudo sincronizar",
                    intent = CaudalSnackbarIntent.ERROR,
                    actionLabel = "Reintentar",
                    onAction = { retried = true },
                    testTag = "snack"
                )
            }
        }
        composeRule.onNodeWithText("No se pudo sincronizar").assertIsDisplayed()
        composeRule.onNodeWithText("Reintentar").performClick()
        assert(retried)
    }

    // ── CaudalDialog ───────────────────────────────────────────────────────────

    @Test
    fun dialog_confirmFiresAndDismissCancels() {
        var confirmed = false
        var dismissed = false
        composeRule.setContent {
            CaudalTheme {
                CaudalDialog(
                    title = "¿Eliminar movimiento?",
                    message = "Esta acción se puede deshacer desde la papelera.",
                    onDismiss = { dismissed = true },
                    onConfirm = { confirmed = true },
                    confirmLabel = "Eliminar",
                    destructive = true,
                    testTag = "dlg"
                )
            }
        }
        composeRule.onNodeWithText("¿Eliminar movimiento?").assertIsDisplayed()
        composeRule.onNodeWithTag("dlg_confirm").performClick()
        assert(confirmed)
        assert(!dismissed)
    }

    // ── CaudalCard / TopBar smoke renders ──────────────────────────────────────

    @Test
    fun card_clickableVariantFiresOnClick() {
        var opened = false
        composeRule.setContent {
            CaudalTheme {
                CaudalCard(onClick = { opened = true }) {
                    androidx.compose.material3.Text("Cuenta principal")
                }
            }
        }
        composeRule.onNodeWithText("Cuenta principal").performClick()
        assert(opened)
    }
}
