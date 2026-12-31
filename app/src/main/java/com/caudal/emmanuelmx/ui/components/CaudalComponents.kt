package com.caudal.emmanuelmx.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.caudal.emmanuelmx.R
import com.caudal.emmanuelmx.ui.theme.CaudalElevation
import com.caudal.emmanuelmx.ui.theme.CaudalIllustration
import com.caudal.emmanuelmx.ui.theme.CaudalMotion
import com.caudal.emmanuelmx.ui.theme.CaudalRadius
import com.caudal.emmanuelmx.ui.theme.CaudalSpacing
import com.caudal.emmanuelmx.ui.theme.CaudalThemeExtras

/**
 * ────────────────────────────────────────────────────────────────────────────────────
 * CAUDAL COMPONENT LIBRARY (Fase 1 / Tarea 1.2)
 * ────────────────────────────────────────────────────────────────────────────────────
 * Editorial primitives built on Material 3 + the Caudal token system. Every component:
 *  - consumes ONLY design tokens / MaterialTheme roles (no hardcoded colors),
 *  - keeps a ≥48dp touch target,
 *  - pairs haptics with reduced-motion-aware press feedback (CaudalMotion helpers),
 *  - exposes testTags for UI tests and TalkBack-friendly semantics.
 */

// ─────────────────────────────────────────────────────────────────────────────
// CaudalButton
// ─────────────────────────────────────────────────────────────────────────────

enum class CaudalButtonVariant { PRIMARY, SECONDARY, DESTRUCTIVE, GHOST }

@Composable
fun CaudalButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: CaudalButtonVariant = CaudalButtonVariant.PRIMARY,
    enabled: Boolean = true,
    loading: Boolean = false,
    leadingIcon: ImageVector? = null,
    testTag: String? = null
) {
    val haptics = rememberCaudalHaptics()
    val interaction = remember { MutableInteractionSource() }
    val scheme = MaterialTheme.colorScheme
    val (container, content) = when (variant) {
        CaudalButtonVariant.PRIMARY -> scheme.primary to scheme.onPrimary
        CaudalButtonVariant.SECONDARY -> scheme.secondaryContainer to scheme.onSecondaryContainer
        CaudalButtonVariant.DESTRUCTIVE -> scheme.error to scheme.onError
        CaudalButtonVariant.GHOST -> Color.Transparent to scheme.primary
    }
    Button(
        onClick = {
            if (!loading) {
                haptics.tap()
                onClick()
            }
        },
        enabled = enabled && !loading,
        shape = RoundedCornerShape(CaudalRadius.pill),
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = if (variant == CaudalButtonVariant.GHOST) Color.Transparent
            else scheme.surfaceContainerHigh,
            disabledContentColor = scheme.onSurfaceVariant
        ),
        interactionSource = interaction,
        modifier = modifier
            .height(CaudalSpacing.minTouchTarget)
            .caudalPressScale(interactionSource = interaction)
            .let { m -> testTag?.let { m.testTag(it) } ?: m }
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = content
            )
        } else {
            leadingIcon?.let { icon ->
                Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(CaudalSpacing.sm))
            }
            Text(label, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// CaudalTextField
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun CaudalTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    helperText: String? = null,
    errorMessage: String? = null,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    testTag: String? = null
) {
    val hasError = errorMessage != null
    Column(modifier = modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            leadingIcon = leadingIcon?.let { { Icon(it, contentDescription = null, modifier = Modifier.size(20.dp)) } },
            trailingIcon = trailingIcon?.let { { Icon(it, contentDescription = null, modifier = Modifier.size(20.dp)) } },
            isError = hasError,
            enabled = enabled,
            singleLine = singleLine,
            shape = RoundedCornerShape(CaudalRadius.md),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                errorBorderColor = MaterialTheme.colorScheme.error
            ),
            modifier = Modifier
                .fillMaxWidth()
                .let { m -> testTag?.let { m.testTag(it) } ?: m }
        )
        val support = errorMessage ?: helperText
        if (support != null) {
            Spacer(Modifier.height(CaudalSpacing.xs))
            Text(
                text = support,
                style = MaterialTheme.typography.bodySmall,
                color = if (hasError) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = CaudalSpacing.xs)
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// CaudalCard
// ─────────────────────────────────────────────────────────────────────────────

enum class CaudalCardVariant { ELEVATED, OUTLINED, FLAT }

@Composable
fun CaudalCard(
    modifier: Modifier = Modifier,
    variant: CaudalCardVariant = CaudalCardVariant.ELEVATED,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(CaudalRadius.xl)
    // CORRECCIÓN: interactionSource explícito para caudalPressScale
    val interaction = remember { MutableInteractionSource() }
    val base = if (onClick != null) {
        Modifier.caudalPressScale(interactionSource = interaction)
    } else {
        Modifier
    }
    val container = when (variant) {
        CaudalCardVariant.ELEVATED -> scheme.surfaceContainerLow
        CaudalCardVariant.OUTLINED -> scheme.surface
        CaudalCardVariant.FLAT -> scheme.surfaceContainer
    }
    val decorated = base.then(modifier)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = shape,
            color = container,
            tonalElevation = if (variant == CaudalCardVariant.ELEVATED) CaudalElevation.raised else CaudalElevation.flat,
            shadowElevation = if (variant == CaudalCardVariant.ELEVATED) CaudalElevation.raised else CaudalElevation.flat,
            border = if (variant == CaudalCardVariant.OUTLINED) {
                BorderStroke(1.dp, scheme.outlineVariant)
            } else null,
            modifier = decorated
        ) { content() }
    } else {
        Surface(
            shape = shape,
            color = container,
            tonalElevation = if (variant == CaudalCardVariant.ELEVATED) CaudalElevation.raised else CaudalElevation.flat,
            shadowElevation = if (variant == CaudalCardVariant.ELEVATED) CaudalElevation.raised else CaudalElevation.flat,
            border = if (variant == CaudalCardVariant.OUTLINED) {
                BorderStroke(1.dp, scheme.outlineVariant)
            } else null,
            modifier = decorated
        ) { content() }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// CaudalChip
// ─────────────────────────────────────────────────────────────────────────────

enum class CaudalChipVariant { FILTER, ACTION, INPUT }

@Composable
fun CaudalChip(
    label: String,
    selected: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: CaudalChipVariant = CaudalChipVariant.FILTER,
    enabled: Boolean = true,
    testTag: String? = null
) {
    val haptics = rememberCaudalHaptics()
    val scheme = MaterialTheme.colorScheme
    val container = when {
        selected -> scheme.primary
        variant == CaudalChipVariant.ACTION -> scheme.secondaryContainer
        else -> scheme.surfaceContainerHigh
    }
    val contentColor = when {
        selected -> scheme.onPrimary
        variant == CaudalChipVariant.ACTION -> scheme.onSecondaryContainer
        else -> scheme.onSurfaceVariant
    }
    val shape = when (variant) {
        CaudalChipVariant.INPUT -> RoundedCornerShape(CaudalRadius.pill)
        else -> RoundedCornerShape(CaudalRadius.sm)
    }
    Surface(
        onClick = {
            haptics.tap()
            onClick()
        },
        selected = selected,
        enabled = enabled,
        shape = shape,
        color = container,
        contentColor = contentColor,
        border = if (!selected && variant == CaudalChipVariant.FILTER) {
            BorderStroke(1.dp, scheme.outlineVariant)
        } else null,
        modifier = modifier
            .height(CaudalSpacing.minTouchTarget)
            .let { m -> testTag?.let { m.testTag(it) } ?: m }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = CaudalSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CaudalSpacing.xs)
        ) {
            if (selected && variant == CaudalChipVariant.FILTER) {
                Icon(
                    Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// CaudalDialog
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun CaudalDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    confirmLabel: String,
    dismissLabel: String? = "Cancelar",
    destructive: Boolean = false,
    icon: ImageVector? = null,
    testTag: String? = null
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = icon?.let { { Icon(it, contentDescription = null, tint = MaterialTheme.colorScheme.primary) } },
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    contentColor = if (destructive) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary
                ),
                shape = RoundedCornerShape(CaudalRadius.pill),
                modifier = Modifier
                    .height(CaudalSpacing.minTouchTarget)
                    .let { m -> testTag?.let { m.testTag("${it}_confirm") } ?: m }
            ) { Text(confirmLabel) }
        },
        dismissButton = dismissLabel?.let {
            {
                TextButton(onClick = onDismiss) { Text(it) }
            }
        }
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// CaudalSnackbar (editorial variants)
// ─────────────────────────────────────────────────────────────────────────────

enum class CaudalSnackbarIntent { SUCCESS, ERROR, INFO, WARNING }

@Composable
fun CaudalSnackbar(
    message: String,
    intent: CaudalSnackbarIntent = CaudalSnackbarIntent.INFO,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    testTag: String? = null
) {
    val scheme = MaterialTheme.colorScheme
    val finance = CaudalThemeExtras.colors
    val (icon, accent) = when (intent) {
        CaudalSnackbarIntent.SUCCESS -> Icons.Rounded.CheckCircle to finance.income
        CaudalSnackbarIntent.ERROR -> Icons.Rounded.ErrorOutline to scheme.error
        CaudalSnackbarIntent.INFO -> Icons.Rounded.Info to scheme.primary
        CaudalSnackbarIntent.WARNING -> Icons.Rounded.WarningAmber to finance.warning
    }
    Surface(
        shape = RoundedCornerShape(CaudalRadius.lg),
        color = scheme.inverseSurface,
        contentColor = scheme.inverseOnSurface,
        shadowElevation = CaudalElevation.overlay,
        modifier = modifier
            .padding(horizontal = CaudalSpacing.lg)
            .let { m -> testTag?.let { m.testTag(it) } ?: m }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = CaudalSpacing.lg, vertical = CaudalSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CaudalSpacing.sm)
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (actionLabel != null && onAction != null) {
                TextButton(onClick = onAction) { Text(actionLabel, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// CaudalTopBar
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CaudalTopBar(
    title: String,
    modifier: Modifier = Modifier,
    navigationIcon: ImageVector? = null,
    contentDescription: String? = null,
    onNavigate: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    testTag: String? = null
) {
    TopAppBar(
        title = {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        navigationIcon = {
            if (navigationIcon != null && onNavigate != null) {
                IconButton(onClick = onNavigate) {
                    Icon(
                        navigationIcon,
                        contentDescription = contentDescription ?: title,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
            titleContentColor = MaterialTheme.colorScheme.onBackground
        ),
        modifier = modifier.let { m -> testTag?.let { m.testTag(it) } ?: m }
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// CaudalBottomSheet (standard editorial sheet)
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CaudalBottomSheet(
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = CaudalRadius.xxl, topEnd = CaudalRadius.xxl),
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = CaudalElevation.overlay
    ) {
        content()
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// CaudalEmptyState (vector illustrations, Fase 1 / Tarea 1.3)
// ─────────────────────────────────────────────────────────────────────────────

/** Maps the semantic illustration key to its vector drawable resource. */
fun illustrationRes(illustration: CaudalIllustration): Int = when (illustration) {
    CaudalIllustration.EMPTY_TRANSACTIONS -> R.drawable.illu_empty_transactions
    CaudalIllustration.EMPTY_ACCOUNTS -> R.drawable.illu_empty_accounts
    CaudalIllustration.EMPTY_BUDGETS -> R.drawable.illu_empty_budgets
    CaudalIllustration.EMPTY_GOALS -> R.drawable.illu_empty_goals
    CaudalIllustration.EMPTY_DEBTS -> R.drawable.illu_empty_debts
    CaudalIllustration.EMPTY_SEARCH -> R.drawable.illu_empty_search
    CaudalIllustration.OFFLINE -> R.drawable.illu_empty_offline
    CaudalIllustration.ERROR -> R.drawable.illu_error_load
    CaudalIllustration.ONBOARDING_WELCOME -> R.drawable.illu_onboarding_welcome
    CaudalIllustration.ONBOARDING_ORGANIZE -> R.drawable.illu_onboarding_organize
    CaudalIllustration.ONBOARDING_GROW -> R.drawable.illu_onboarding_grow
}

@Composable
fun CaudalEmptyState(
    illustration: CaudalIllustration,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    testTag: String? = null
) {
    val reducedMotion = rememberReducedMotionEnabled()
    var visible by remember { mutableStateOf(reducedMotion) }
    LaunchedEffect(Unit) {
        if (!reducedMotion) visible = true
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = CaudalSpacing.xxl, vertical = CaudalSpacing.xxl)
            .let { m -> testTag?.let { m.testTag(it) } ?: m },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = if (reducedMotion) fadeIn(tween(0)) else {
                slideInVertically(
                    initialOffsetY = { it / 6 },
                    animationSpec = tween(CaudalMotion.emphasizedMs)
                ) + fadeIn(tween(CaudalMotion.emphasizedMs))
            }
        ) {
            Image(
                painter = painterResource(illustrationRes(illustration)),
                contentDescription = illustration.description,
                modifier = Modifier
                    .size(148.dp)
                    .semantics { contentDescription = illustration.description }
            )
        }
        Spacer(Modifier.height(CaudalSpacing.lg))
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(CaudalSpacing.xs + 2.dp))
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(CaudalSpacing.lg))
            CaudalButton(
                label = actionLabel,
                onClick = onAction,
                variant = CaudalButtonVariant.PRIMARY,
                testTag = testTag?.let { "${it}_action" }
            )
        }
    }
}