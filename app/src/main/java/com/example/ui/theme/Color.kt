package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// WCAG 2.1 AA Extended Material 3 Palette
// Slate neutral (#334155), Emerald positive (#10B981 accent / #047857 AA text), Coral negative (#F87171 accent / #B91C1C AA text)

// Light palette
val EmeraldPrimary = Color(0xFF047857) // Contrast ~5.5:1 on white
val EmeraldPrimaryContainer = Color(0xFFD1FAE5)
val OnEmeraldPrimaryContainer = Color(0xFF064E3B)

val GoldSecondary = Color(0xFF92400E) // High-contrast warm amber/gold
val GoldSecondaryContainer = Color(0xFFFEF3C7)
val OnGoldSecondaryContainer = Color(0xFF451A03)

val SageTertiary = Color(0xFF334155) // Slate 700
val SageTertiaryContainer = Color(0xFFE2E8F0)
val OnSageTertiaryContainer = Color(0xFF0F172A)

val IvoryBackground = Color(0xFFF8FAFC)
val IvorySurface = Color(0xFFF8FAFC)
val CardSurfaceLight = Color(0xFFFFFFFF)
val SurfaceVariantLight = Color(0xFFE2E8F0)
val OutlineLight = Color(0xFFCBD5E1)
val OutlineVariantLight = Color(0xFFE2E8F0)
val InkDark = Color(0xFF0F172A)
val InkMuted = Color(0xFF334155) // Slate 700 -> >9:1 contrast on white

// Semantic financial colors (Light - AA verified text contrast >= 4.5:1)
val IncomeGreen = Color(0xFF047857) // Accessible text tone paired with #10B981 accent
val IncomeGreenContainer = Color(0xFFD1FAE5)
val ExpenseCoral = Color(0xFFB91C1C) // Accessible text tone paired with #F87171 accent
val ExpenseCoralContainer = Color(0xFFFEE2E2)
val WarningAmber = Color(0xFFB45309)
val WarningAmberContainer = Color(0xFFFEF3C7)
val TransferSlate = Color(0xFF334155)
val TransferSlateContainer = Color(0xFFE2E8F0)

// Accent tokens (non-text fills, chart strokes, badges on dark hero)
val EmeraldAccent = Color(0xFF10B981)
val CoralAccent = Color(0xFFF87171)
val SlateNeutral = Color(0xFF334155)

// Dark palette: Slate Obsidian + Luminous Emerald & Soft Coral
val PineBackground = Color(0xFF0B1117)
val PineSurface = Color(0xFF0B1117)
val CardSurfaceDark = Color(0xFF131C24)
val SurfaceVariantDark = Color(0xFF1E293B)
val OutlineDark = Color(0xFF334155)
val OutlineVariantDark = Color(0xFF243041)
val InkIvory = Color(0xFFF1F5F9)
val InkMutedDark = Color(0xFF94A3B8)

val MintPrimaryDark = Color(0xFF34D399)
val OnMintPrimaryDark = Color(0xFF022C22)
val MintPrimaryContainerDark = Color(0xFF064E3B)
val OnMintPrimaryContainerDark = Color(0xFFD1FAE5)

val ChampagneGoldDark = Color(0xFFFBBF24)
val OnChampagneGoldDark = Color(0xFF451A03)
val ChampagneGoldContainerDark = Color(0xFF451A03)
val OnChampagneGoldContainerDark = Color(0xFFFEF3C7)

val TealTertiaryDark = Color(0xFFCBD5E1)
val OnTealTertiaryDark = Color(0xFF0F172A)

// Semantic financial colors (Dark)
val IncomeGreenDark = Color(0xFF10B981)
val IncomeGreenContainerDark = Color(0xFF064E3B)
val ExpenseCoralDark = Color(0xFFF87171)
val ExpenseCoralContainerDark = Color(0xFF450A0A)
val WarningAmberDark = Color(0xFFFBBF24)
val WarningAmberContainerDark = Color(0xFF451A03)
val TransferSlateDark = Color(0xFF94A3B8)
val TransferSlateContainerDark = Color(0xFF1E293B)

// Hero gradient colors (Command Center Slate-Emerald)
val HeroEmeraldTop = Color(0xFF0F2922)
val HeroEmeraldMid = Color(0xFF0D1F2D)
val HeroEmeraldDeep = Color(0xFF0B151E)
val HeroGoldAccent = Color(0xFFFBBF24)
val HeroMintHighlight = Color(0xFF10B981)

// Curated chart & category accent colors (no pure #FF0000 / #00FF00)
val ChartPalette = listOf(
    Color(0xFF10B981),
    Color(0xFF334155),
    Color(0xFFF59E0B),
    Color(0xFF3B82F6),
    Color(0xFFF87171),
    Color(0xFF8B5CF6),
    Color(0xFF06B6D4),
    Color(0xFF047857),
    Color(0xFFEC4899),
    Color(0xFF64748B)
)
