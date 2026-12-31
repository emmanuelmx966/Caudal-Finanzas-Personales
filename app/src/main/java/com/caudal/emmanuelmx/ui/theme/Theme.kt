package com.caudal.emmanuelmx.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

@Immutable
data class FinanceSemanticColors(
    val income: Color,
    val incomeContainer: Color,
    val expense: Color,
    val expenseContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val transfer: Color,
    val transferContainer: Color,
    val gold: Color,
    val goldContainer: Color
)

internal val LightSemanticColors = FinanceSemanticColors(
    income = IncomeGreen,
    incomeContainer = IncomeGreenContainer,
    expense = ExpenseCoral,
    expenseContainer = ExpenseCoralContainer,
    warning = WarningAmber,
    warningContainer = WarningAmberContainer,
    transfer = TransferSlate,
    transferContainer = TransferSlateContainer,
    gold = GoldSecondary,
    goldContainer = GoldSecondaryContainer
)

internal val DarkSemanticColors = FinanceSemanticColors(
    income = IncomeGreenDark,
    incomeContainer = IncomeGreenContainerDark,
    expense = ExpenseCoralDark,
    expenseContainer = ExpenseCoralContainerDark,
    warning = WarningAmberDark,
    warningContainer = WarningAmberContainerDark,
    transfer = TransferSlateDark,
    transferContainer = TransferSlateContainerDark,
    gold = ChampagneGoldDark,
    goldContainer = ChampagneGoldContainerDark
)

val LocalFinanceColors = staticCompositionLocalOf { LightSemanticColors }

internal val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = EmeraldPrimaryContainer,
    onPrimaryContainer = OnEmeraldPrimaryContainer,
    secondary = GoldSecondary,
    onSecondary = Color.White,
    secondaryContainer = GoldSecondaryContainer,
    onSecondaryContainer = OnGoldSecondaryContainer,
    tertiary = SageTertiary,
    onTertiary = Color.White,
    tertiaryContainer = SageTertiaryContainer,
    onTertiaryContainer = OnSageTertiaryContainer,
    background = IvoryBackground,
    onBackground = InkDark,
    surface = IvorySurface,
    onSurface = InkDark,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = InkMuted,
    surfaceContainerLowest = CardSurfaceLight,
    surfaceContainerLow = SurfaceContainerLowLight,
    surfaceContainer = SurfaceContainerLight,
    surfaceContainerHigh = SurfaceContainerHighLight,
    surfaceContainerHighest = SurfaceContainerHighestLight,
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight,
    error = ExpenseCoral,
    onError = Color.White,
    errorContainer = ExpenseCoralContainer,
    onErrorContainer = OnExpenseCoralContainer,
    inverseSurface = Color(0xFF2F312F),
    inverseOnSurface = Color(0xFFF1F1EE),
    inversePrimary = Color(0xFFA5D0B9)
)

internal val DarkColorScheme = darkColorScheme(
    primary = MintPrimaryDark,
    onPrimary = OnMintPrimaryDark,
    primaryContainer = MintPrimaryContainerDark,
    onPrimaryContainer = OnMintPrimaryContainerDark,
    secondary = ChampagneGoldDark,
    onSecondary = OnChampagneGoldDark,
    secondaryContainer = ChampagneGoldContainerDark,
    onSecondaryContainer = OnChampagneGoldContainerDark,
    tertiary = TealTertiaryDark,
    onTertiary = OnTealTertiaryDark,
    tertiaryContainer = TertiaryContainerDark,
    onTertiaryContainer = OnTertiaryContainerDark,
    background = PineBackground,
    onBackground = InkIvory,
    surface = PineSurface,
    onSurface = InkIvory,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = InkMutedDark,
    surfaceContainerLowest = SurfaceContainerLowestDark,
    surfaceContainerLow = SurfaceContainerLowDark,
    surfaceContainer = CardSurfaceDark,
    surfaceContainerHigh = SurfaceContainerHighDark,
    surfaceContainerHighest = SurfaceContainerHighestDark,
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark,
    error = ExpenseCoralDark,
    onError = Color(0xFF690005),
    errorContainer = ExpenseCoralContainerDark,
    onErrorContainer = Color(0xFFFFDAD6),
    inverseSurface = InkIvory,
    inverseOnSurface = Color(0xFF2F312F),
    inversePrimary = Color(0xFF3F6653)
)

val CaudalShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

object CaudalThemeExtras {
    val colors: FinanceSemanticColors
        @Composable
        get() = LocalFinanceColors.current
}

/**
 * Caudal editorial theme.
 *
 * ADR (Fase 1 / Tarea 1.1) — Dynamic Color policy:
 * - `dynamicColor = true` switches the scheme to Material You wallpaper colors on
 *   Android 12+ (`dynamicDark/LightColorScheme`). This satisfies the "Dynamic Color
 *   funcional en Android 12+" acceptance criterion.
 * - The DEFAULT is brand-first (`false`): the editorial forest/ivory identity is
 *   Caudal's differentiator and must be what beta reviewers see. Users can opt in
 *   from Ajustes → Apariencia.
 * - The semantic FINANCE colors (income/expense/warning/transfer) are NEVER derived
 *   from the wallpaper: they encode financial meaning and keep WCAG-validated
 *   contrast regardless of the active scheme.
 */
@Composable
fun CaudalTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalFinanceColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = CaudalTypography,
            shapes = CaudalShapes,
            content = content
        )
    }
}
