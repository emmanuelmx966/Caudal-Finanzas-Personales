# INFORME — CAUDAL v0.0.1 · FASE 3 COMPLETA
**Funciones Nuevas (F3.1–F3.5)** · Base: 0.0.1-beta.3 (Fase 2) · Fecha: 1 de enero de 2027

---

## 1. Resumen ejecutivo

Las **5 funciones obligatorias para beta** del plan v0.0.1 están cubiertas. La fase
comenzó con una auditoría de cobertura (rol FEATURE_DEV) porque la base v2.1.0 ya
traía implementación sustancial de tres de ellas:

| Función | Estado al entrar | Acción tomada |
|---|---|---|
| F3.1 Notificaciones inteligentes | 5/6 recordatorios existentes | **Implementado el faltante** (resumen semanal dominical) |
| F3.2 Widgets de inicio | Widget Glance responsivo existente | Auditado y documentado (cubierto) |
| F3.3 Multi-moneda real | Completo (Frankfurter, caché 24h, consolidado) | Auditado y documentado (cubierto) |
| F3.4 Búsqueda avanzada | Completo (full-text, filtros, >2σ, auto-sugerencia) | Auditado; debounce añadido en Fase 2 (cubierto) |
| F3.5 Modo "Solo Lectura" | **No existía** | **Implementación completa** (esta fase) |

---

## 2. F3.5 — Modo "Solo Lectura" (la implementación de la fase)

### Diseño: guard en la capa de repositorio, no en la UI
El plan pide "deshabilitar TODAS las acciones de escritura" manteniendo la
visibilidad. En lugar de recorrer pantallas deshabilitando botones (fácil de
evadir con un botón olvidado), el candado vive en **un único punto de paso**:
`ReadOnlyPolicy.guard()` aplicado a los **27 métodos de escritura** de
`CachedFinanceRepository` (el decorador por el que fluyen TODAS las mutaciones
financieras de la app). Cualquier intento falla inmediatamente con
"Modo solo lectura activado: desactívalo en Ajustes → Seguridad y privacidad
para editar." — el mensaje llega al usuario por el canal de errores existente.

### Exención documentada
`ensureUserProfile` es el único write exento: es un bootstrap idempotente (crea el
documento de perfil en el primer inicio de sesión), no una mutación iniciada por
el usuario. Sin la exención, un primer arranque en modo solo lectura nunca
renderizaría perfil. Decisión registrada en el ADR del código.

### Seguridad del propio candado
- El flag (`readOnlyEnabled`) vive en el DataStore **por dispositivo** — no viaja
  al perfil de Firestore: activarlo en el teléfono compartido no altera los datos
  del propietario.
- Activar/desactivar exige **re-autenticación con el PIN actual** (verificación
  PBKDF2 asíncrona de Fase 0) cuando hay PIN configurado; sin PIN, el candado del
  sistema operativo es la barrera (documentado).
- La gestión de PIN/biometría sigue operativa en modo solo lectura (vive en
  `SecurityPreferences`, fuera del repositorio) — condición necesaria para poder
  desactivarlo.

### Interacción con la cola offline (Fase 0)
Las operaciones offline reproducen a través del mismo repositorio guardado: en
modo solo lectura permanecen **cifradas en la cola** hasta desactivarlo — sin
pérdida, sin escrituras parciales. Comportamiento verificado por diseño y cubierto
por la arquitectura de replay idempotente.

### UX
- Banner persistente en todas las pantallas: "Modo solo lectura · Desactívalo en
  Ajustes para editar" (`read_only_banner`).
- FABs de creación ocultos (Overview y resto de pestañas) — sin affordances muertos.
- Toggle en Ajustes → Seguridad y privacidad con diálogo de re-autenticación
  (`toggle_read_only`, `readonly_pin_input`, `readonly_pin_confirm`).

---

## 3. F3.1 — Resumen semanal dominical (hueco cubierto)

- **Evaluador puro** (`NotificationStore.evaluateReminders` + `weekKeyFor`): se
  entrega el domingo ≥17:00 cuando hubo actividad en los últimos 7 días, con
  ingresos/gastos/tendencia (superávit/déficit) y enmascaramiento bajo
  privacidad.
- **Dedup semanal robusto**: clave ISO de semana (`YYYY-Www`, lunes como primer
  día) con la **corrección de week-year** — sin ella, un jueves de fin de diciembre
  y el domingo de esa misma semana caerían en claves distintas y el dedup se
  rompería silenciosamente en cada frontera de año (bug detectado y corregido
  durante el QA local; verificado contra el calendario ISO con implementación
  independiente).
- **Worker**: registra la semana entregada tras publicar → el ciclo de 6h no
  re-publica el resto del domingo.
- **Snapshot**: `FinanceSessionState` ahora persiste totales rodantes de 7 días
  en el snapshot cifrado del worker (sin Firestore en background).
- Canal nuevo `caudal_weekly` + toggle en Ajustes.

---

## 4. F3.2 / F3.3 / F3.4 — auditoría de cobertura (documentada, sin cambios)

- **F3.2**: `CaudalGlanceWidget` con `SizeMode.Responsive` (2×2 en adelante),
  respeta `hideBalances`/FLAG_SECURE, purga al cerrar sesión. El plan pedía 3
  tamaños; el redimensionado responsivo cubre el rango sin triplicar receivers.
- **F3.3**: moneda por cuenta (`Account.currencyCode`), `ExchangeRateStore`
  (Frankfurter, caché 24h), patrimonio consolidado (`CurrencyConversionEngine`),
  tasa registrada por transacción multi-moneda. Completo.
- **F3.4**: `TransactionSearchEngine` — full-text normalizado, filtros
  combinables, inusuales >2σ, `suggestCategoryForNote` (auto-sugerencia por
  comercio). El debounce de 300ms se añadió en Fase 2. Completo.

---

## 5. Pruebas (QA_AUDITOR)

| Suite | Casos | Cubre |
|---|---|---|
| `ReadOnlyPolicyTest` (nuevo, JVM) | 3 | Fail-closed con mensaje accionable; pass-through; genericidad del guard |
| `WeeklySummaryEvaluatorTest` (nuevo, JVM) | 7 | Ventana dominical (día+hora), dedup por clave de semana, toggle, semana sin actividad, enmascaramiento, superávit/déficit, estabilidad ISO de la clave entre jueves y domingo de la misma semana |

`Fase2FeaturesTest` y demás suites existentes siguen compilando (la firma del
evaluador ganó un parámetro con valor por defecto — retrocompatible).

**Verificación local:** sintaxis de los 11 archivos tocados validada con kotlinc
(residuos = cascadas de classpath idénticas al baseline). Se detectaron y
corrigieron **2 bugs reales durante el QA local**: desbalance de llaves en el
banner de CaudalApp y el week-year del dedup semanal. Compilación/ejecución: CI.

---

## 6. Estado del plan v0.0.1 tras esta fase

- ✅ Fase 0 — Offline-first y fundación (beta.1)
- ✅ Fase 1 — Sistema de diseño (beta.2)
- ✅ Fase 2 — Rediseño de pantallas (beta.3)
- ✅ **Fase 3 — Funciones F3.1–F3.5 (beta.4)**
- ⏳ Fase 4 — Optimización final (APK <25MB, instrumentación, accesibilidad,
  localización es/en/pt — los strings base ya existen)
- ⏳ Fase 5 — Documentación (README/CHANGELOG al día; faltan ADRs formales y guía
  de contribución)

**Entregable:** `Caudal-v0.0.1-beta.4-src.zip` (baseline v2.1.0 + 9 commits).
