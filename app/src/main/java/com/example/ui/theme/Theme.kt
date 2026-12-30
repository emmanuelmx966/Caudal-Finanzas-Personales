package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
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

private val LightSemanticColors = FinanceSemanticColors(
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

private val DarkSemanticColors = FinanceSemanticColors(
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

private val LightColorScheme = lightColorScheme(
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
    surfaceContainerLow = Color(0xFFFBFBF8),
    surfaceContainer = CardSurfaceLight,
    surfaceContainerHigh = Color(0xFFF2F0EA),
    surfaceContainerHighest = SurfaceVariantLight,
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight,
    error = ExpenseCoral,
    onError = Color.White,
    errorContainer = ExpenseCoralContainer,
    onErrorContainer = Color(0xFF5F140E)
)

private val DarkColorScheme = darkColorScheme(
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
    background = PineBackground,
    onBackground = InkIvory,
    surface = PineSurface,
    onSurface = InkIvory,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = InkMutedDark,
    surfaceContainerLowest = Color(0xFF0A0F0D),
    surfaceContainerLow = Color(0xFF121B17),
    surfaceContainer = CardSurfaceDark,
    surfaceContainerHigh = Color(0xFF1B2822),
    surfaceContainerHighest = SurfaceVariantDark,
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark,
    error = ExpenseCoralDark,
    onError = Color(0xFF4B120E),
    errorContainer = ExpenseCoralContainerDark,
    onErrorContainer = Color(0xFFFFD6D2)
)

val CaudalShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

object CaudalThemeExtras {
    val colors: FinanceSemanticColors
        @Composable
        get() = LocalFinanceColors.current
}

@Composable
fun CaudalTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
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
