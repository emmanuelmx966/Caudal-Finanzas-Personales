package com.caudal.emmanuelmx.ui.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * ────────────────────────────────────────────────────────────────────────────────────
 * CAUDAL DESIGN TOKENS (Fase 1 / Tarea 1.1)
 * ────────────────────────────────────────────────────────────────────────────────────
 * Single source of truth for the non-color, non-type primitives of the design system:
 * spacing (strict 4pt grid), corner radii, elevation and motion durations/curves.
 *
 * Rules of use:
 *  - Screens and components must consume THESE values (or MaterialTheme.shapes, which
 *    mirrors CaudalShapes) instead of hand-picked literals. Literal dp values remain
 *    acceptable only for one-off layout offsets inside a single composable.
 *  - Motion tokens pair with `rememberReducedMotionEnabled()`: when the system reduces
 *    animation, consumers must snap instead of animate (see CaudalMotion helpers).
 */
object CaudalSpacing {
    /** 4pt baseline grid. Every spacing value is a multiple of 4. */
    val xs: Dp = 4.dp    // intra-element micro gap
    val sm: Dp = 8.dp    // tight group gap
    val md: Dp = 12.dp   // default list gap
    val lg: Dp = 16.dp   // card interior / section gap
    val xl: Dp = 20.dp   // screen horizontal padding
    val xxl: Dp = 24.dp  // between major sections
    val xxxl: Dp = 32.dp // hero separation

    /** Minimum interactive target per WCAG 2.1 AA / Material guidance. */
    val minTouchTarget: Dp = 48.dp
}

object CaudalRadius {
    val sm: Dp = 8.dp    // chips, small controls
    val md: Dp = 12.dp   // inputs
    val lg: Dp = 16.dp   // buttons, medium cards
    val xl: Dp = 20.dp   // cards
    val xxl: Dp = 24.dp  // sheets, hero cards
    val pill: Dp = 100.dp // fully rounded (buttons pill, badges)
}

object CaudalElevation {
    /** Editorial profile: elevation is intentionally restrained. */
    val flat: Dp = 0.dp
    val raised: Dp = 1.dp   // resting cards
    val lifted: Dp = 3.dp   // emphasized cards (logo tile, hero)
    val overlay: Dp = 6.dp  // sheets, dialogs
}

object CaudalMotion {
    /** Durations (ms) — kept under ~250ms so nothing outlives a frame budget. */
    const val instantMs: Int = 50       // press feedback
    const val quickMs: Int = 120        // chip/switch state
    const val standardMs: Int = 200     // cards, sheets entries
    const val emphasizedMs: Int = 280   // staggered list reveals

    /** Editorial motion curve: confident start, soft landing. */
    const val EaseOutSoft = "cubic-bezier(0.25f, 0.8f, 0.35f, 1f)"

    /** Stagger step for list entrances (pairs with CaudalStaggeredSection). */
    const val staggerStepMs: Long = 32L
}

/**
 * Semantic illustration keys (Fase 1 / Tarea 1.3). Screens reference empty states
 * through this enum so the drawable mapping lives in exactly one place.
 */
enum class CaudalIllustration(val description: String) {
    EMPTY_TRANSACTIONS("Sin movimientos aún"),
    EMPTY_ACCOUNTS("Sin cuentas registradas"),
    EMPTY_BUDGETS("Sin presupuestos"),
    EMPTY_GOALS("Sin metas de ahorro"),
    EMPTY_DEBTS("Sin deudas registradas"),
    EMPTY_SEARCH("Sin resultados"),
    OFFLINE("Sin conexión"),
    ERROR("No se pudo cargar"),
    ONBOARDING_WELCOME("Bienvenido a Caudal"),
    ONBOARDING_ORGANIZE("Organiza tus finanzas"),
    ONBOARDING_GROW("Haz crecer tu patrimonio")
}
