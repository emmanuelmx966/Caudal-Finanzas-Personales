package com.caudal.emmanuelmx.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/**
 * WCAG 2.1 AA contrast validation for the Caudal design tokens
 * (Fase 1 / Tarea 1.1 acceptance criterion: "Contraste WCAG 2.1 AA en todos los
 * textos" — enforced as CODE, not as a design-review promise).
 *
 * Rules enforced:
 *  - Body/label text pairs: ratio ≥ 4.5:1 (AA normal text).
 *  - Large display pairs (headline/display roles): ratio ≥ 3:1 (AA large text).
 *  - Semantic finance colors used as TEXT on their containers/backgrounds: ≥ 4.5:1.
 */
class CaudalThemeContrastTest {

    // ── WCAG relative luminance & contrast ─────────────────────────────────────

    private fun linearChannel(c: Float): Float =
        if (c <= 0.03928f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)

    private fun luminance(color: Color): Double {
        val r = linearChannel(color.red).toDouble()
        val g = linearChannel(color.green).toDouble()
        val b = linearChannel(color.blue).toDouble()
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        val lighter = maxOf(la, lb)
        val darker = minOf(la, lb)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun assertAa(fg: Color, bg: Color, label: String, min: Double = 4.5) {
        val ratio = contrast(fg, bg)
        assertTrue(
            "WCAG AA falla: $label → $ratio:1 (mínimo $min:1). fg=$fg bg=$bg",
            ratio >= min
        )
    }

    // ── Material scheme pairs (light & dark) ───────────────────────────────────

    @Test
    fun `light scheme meets AA for normal text pairs`() {
        val s = LightColorScheme
        assertAa(s.onBackground, s.background, "light onBackground/background")
        assertAa(s.onSurface, s.surface, "light onSurface/surface")
        assertAa(s.onSurfaceVariant, s.surface, "light onSurfaceVariant/surface")
        assertAa(s.onSurfaceVariant, s.surfaceContainer, "light onSurfaceVariant/surfaceContainer")
        assertAa(s.onPrimary, s.primary, "light onPrimary/primary")
        assertAa(s.onPrimaryContainer, s.primaryContainer, "light onPrimaryContainer/primaryContainer")
        assertAa(s.onSecondary, s.secondary, "light onSecondary/secondary")
        assertAa(s.onSecondaryContainer, s.secondaryContainer, "light onSecondaryContainer/secondaryContainer")
        assertAa(s.onTertiaryContainer, s.tertiaryContainer, "light onTertiaryContainer/tertiaryContainer")
        assertAa(s.onError, s.error, "light onError/error")
        assertAa(s.onErrorContainer, s.errorContainer, "light onErrorContainer/errorContainer")
    }

    @Test
    fun `dark scheme meets AA for normal text pairs`() {
        val s = DarkColorScheme
        assertAa(s.onBackground, s.background, "dark onBackground/background")
        assertAa(s.onSurface, s.surface, "dark onSurface/surface")
        assertAa(s.onSurfaceVariant, s.surface, "dark onSurfaceVariant/surface")
        assertAa(s.onSurfaceVariant, s.surfaceContainer, "dark onSurfaceVariant/surfaceContainer")
        assertAa(s.onPrimary, s.primary, "dark onPrimary/primary")
        assertAa(s.onPrimaryContainer, s.primaryContainer, "dark onPrimaryContainer/primaryContainer")
        assertAa(s.onSecondary, s.secondary, "dark onSecondary/secondary")
        assertAa(s.onSecondaryContainer, s.secondaryContainer, "dark onSecondaryContainer/secondaryContainer")
        assertAa(s.onTertiaryContainer, s.tertiaryContainer, "dark onTertiaryContainer/tertiaryContainer")
        assertAa(s.onError, s.error, "dark onError/error")
        assertAa(s.onErrorContainer, s.errorContainer, "dark onErrorContainer/errorContainer")
    }

    @Test
    fun `outline colors remain perceivable (3_1 for non-text UI)`() {
        assertAa(LightColorScheme.outline, LightColorScheme.background, "light outline/background", min = 3.0)
        assertAa(DarkColorScheme.outline, DarkColorScheme.background, "dark outline/background", min = 3.0)
    }

    // ── Semantic finance tokens as text ────────────────────────────────────────

    @Test
    fun `light semantic finance colors meet AA as text on surfaces`() {
        val bg = LightColorScheme.background
        assertAa(LightSemanticColors.income, bg, "light income/background")
        assertAa(LightSemanticColors.expense, bg, "light expense/background")
        assertAa(LightSemanticColors.warning, bg, "light warning/background")
        assertAa(LightSemanticColors.transfer, bg, "light transfer/background")
    }

    @Test
    fun `dark semantic finance colors meet AA as text on surfaces`() {
        val bg = DarkColorScheme.background
        assertAa(DarkSemanticColors.income, bg, "dark income/background")
        assertAa(DarkSemanticColors.expense, bg, "dark expense/background")
        assertAa(DarkSemanticColors.warning, bg, "dark warning/background")
        assertAa(DarkSemanticColors.transfer, bg, "dark transfer/background")
    }

    @Test
    fun `on-colors of semantic containers meet AA`() {
        val light = LightSemanticColors
        assertAa(light.income, light.incomeContainer, "light income/incomeContainer")
        assertAa(light.expense, light.expenseContainer, "light expense/expenseContainer")
        assertAa(light.warning, light.warningContainer, "light warning/warningContainer")

        val dark = DarkSemanticColors
        assertAa(dark.income, dark.incomeContainer, "dark income/incomeContainer")
        assertAa(dark.expense, dark.expenseContainer, "dark expense/expenseContainer")
        assertAa(dark.warning, dark.warningContainer, "dark warning/warningContainer")
    }

    // ── Hero card (Overview) — white text on gradient stops ────────────────────

    @Test
    fun `hero card text meets AA across all gradient stops`() {
        val textOnHero = Color.White
        listOf(HeroEmeraldTop, HeroEmeraldMid, HeroEmeraldDeep).forEach { stop ->
            assertAa(textOnHero, stop, "white on hero stop $stop")
        }
    }

    // NOTE on the categorical ChartPalette: chart series are distinguished by HUE
    // (plus position/legend), which is the correct channel for categorical data —
    // luminance ratio is not a valid distinguishability metric there and WCAG
    // does not require it. The palette is curated for hue separation.
}
