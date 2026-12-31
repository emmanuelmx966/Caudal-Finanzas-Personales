# Auditoría de Accesibilidad — WCAG 2.1 AA

> Fase 4 / Tarea 4.3. Auditoría estática del código (Fases 0–3) + verificación
> programática en CI. La validación con TalkBack real se ejecuta en la matriz
> manual de dispositivo (ver [TEST_LAB.md](TEST_LAB.md)).

## 1. Contraste de color — ✅ verificado por test

`CaudalThemeContrastTest` (JVM, corre en cada CI) valida **39 pares** de la
paleta en claro y oscuro:

| Grupo | Mínimo | Resultado |
|---|---|---|
| Texto normal sobre fondos/contenedores (ambos esquemas) | 4.5:1 | 23/23 ✓ (rango real 5.0–16.3) |
| Semánticos financieros como texto (ingreso/gasto/alerta/transferencia) | 4.5:1 | 8/8 ✓ |
| Semánticos sobre sus contenedores | 4.5:1 | 6/6 ✓ |
| Hero card (texto blanco sobre las 3 paradas del gradiente) | 4.5:1 | 3/3 ✓ |
| Outlines / elementos no-texto | 3:1 | 2/2 ✓ |

Nota sobre la paleta categórica de gráficos (`ChartPalette`): las series se
distinguen por **tono** (+ posición/leyenda), el canal correcto para datos
categóricos; WCAG no exige ratio de luminancia entre series. Documentado en el
propio test.

## 2. Tamaño de objetivos táctiles — ✅ por construcción

- **Design system**: `CaudalSpacing.minTouchTarget = 48.dp` — todos los
  `CaudalButton`, `CaudalChip` y diálogos usan el token (Fase 1).
- **Material 3**: `IconButton` (48dp por defecto) y todos los chips/toggles
  cuentan con `LocalMinimumInteractiveComponentEnforcement` activo (target
  táctil ≥48dp aunque el visual sea menor).
- **Auditoría estática**: sin `clickable` con alturas <48dp detectados en
  `ui/` (búsqueda por patrones `.size(30-47.dp)` + clickable).

## 3. Semántica de lector de pantalla (TalkBack) — ✅ por construcción

- Ilustraciones de empty states y onboarding: `contentDescription` semántica
  (p. ej. "Sin movimientos aún") — verificado por tests de UI.
- Indicador de progreso del PIN: progreso leído como descripción agrupada
  (`cd_pin_progress`).
- Cabeceras de sección marcadas con `semantics { heading() }` en Overview,
  Transacciones, Configuración.
- Iconos decorativos junto a texto: `contentDescription = null` (64 casos —
  patrón correcto: el texto adyacente ya aporta el significado).
- **Auditoría**: 0 `IconButton` accionables con ícono sin descripción.

## 4. Tamaño de fuente y tipografía — ✅

- Escalado de fuente del sistema respetado (sp en todo el sistema tipográfico).
- Escala adicional por preferencia de app (0.9×/1.0×/1.15×) aplicada vía
  `LocalDensity` sin romper layouts (Fase 0/base).

## 5. Movimiento reducido — ✅

- `rememberReducedMotionEnabled()` respeta la configuración del sistema:
  press-scale, staggered sections, entrada de empty states y dots de
  onboarding hacen *snap* instantáneo cuando `reduceMotion` está activo.

## 6. Navegación por teclado / D-pad — ⚠️ validación en dispositivo

Compose expone el orden de foco por defecto (declaración de composición).
La verificación D-pad real está en la matriz manual de Test Lab (paso TalkBack
+ navegación por teclado). Sin hallazgos estáticos que lo impidan.

## 7. Deuda conocida

- Los textos alternativos de las gráficas Vico dependen de la semántica de la
  biblioteca; se recomienda revisar en dispositivo y, si el lector no anuncia
  valores, añadir `Modifier.semantics { contentDescription = … }` resumido a
  cada gráfica (mejora menor, no bloqueante para beta).
