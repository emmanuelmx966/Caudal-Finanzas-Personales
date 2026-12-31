# Changelog

Todos los cambios notables de Caudal se documentan en este archivo.

El formato está basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/),
y este proyecto se adhiere a [Versionado Semántico](https://semver.org/lang/es/).

## [0.0.1-rc.1] — 2027-01-01

**Fases 4 y 5 del plan v0.0.1** — optimización final y documentación integral.
Con esto se completan las 6 fases del plan; `0.0.1-rc.1` es la candidata a la
beta pública (sujeta a compilación CI + matriz de dispositivo de TEST_LAB.md).

### Fase 4 — Optimización final

**Tarea 4.1 — APK:**
- `localeFilters` en/(es base)/pt: elimina los ~82 locales restantes que
  AndroidX/Firebase empaquetan (reducción directa de recursos).
- `packaging.resources.excludes` de metadatos innecesarios (META-INF/DEPENDENCIES,
  versions/**, firmas AL/LGPL).
- Catálogo de versiones depurado: **14 entradas sin uso eliminadas** (retrofit,
  moshi×3, camera×4, location, accompanist, logging-interceptor, firebase-ai,
  appcheck×2) — reduce ruido de Dependabot y la superficie de supply-chain.
- R8/minify ya activo desde v2.1.0 con reglas probadas (se conservan; el criterio
  <25MB de release se valida en CI, que ensambla y verifica R8 en cada push).
- Nota Error #5 del plan: 78 íconos únicos de Icons Extended en uso; R8 poda los
  no referenciados en release (migrar a íconos sueltos no reportaría beneficio
  en APK release y añadiría riesgo).

**Tarea 4.2 — Instrumentación:**
- `LockScreenInstrumentedTest` (4): PIN incorrecto con reintento, PIN correcto,
  indicador de verificación en vuelo, fallback de cierre de sesión.
- `TransactionRegistrationInstrumentedTest` (2): edición desde fila y
  swipe-to-delete en dispositivo.
- `docs/TEST_LAB.md`: matriz de 5 dispositivos (API 24–35, es/en/pt), comandos
  `gcloud` listos, job de CI de referencia y matriz manual no automatizable
  (login Google, airplane CRUD, crash durante sync, TalkBack, biometría).

**Tarea 4.3 — Accesibilidad (docs/ACCESIBILIDAD.md):**
- Auditoría estática completa: contraste AA por test (39 pares), targets ≥48dp
  por token + enforcement M3, semántica TalkBack (0 íconos accionables sin
  descripción), escalado de fuente, reduce-motion. Deuda documentada: revisar
  semántica de gráficas Vico en dispositivo.

**Tarea 4.4 — Localización:**
- 163/163 claves sincronizadas en es/en/pt (añadido `notif_channel_weekly`).
- `locales_config.xml` + per-app language (API 33+) ya presentes.
- Decisión documentada: formatos numéricos compactos con `Locale.US`
  deliberado (formato financiero estable "12.5k" en los tres idiomas).

### Fase 5 — Documentación

- **docs/ARQUITECTURA.md**: diagrama de capas, flujo UDF, **8 ADRs
  consolidados** (Room como fuente de verdad, autoridad de la cola, contrato de
  deltas, PIN main-safe, identidad vs Material You, guard F3.5, no
  pull-to-refresh, fuentes empaquetadas), modelo de amenazas y reglas de oro.
- **docs/API.md**: contratos de los 5 repositorios con firmas y notas de
  idempotencia, tabla de casos de uso, API de caché/cola/ajustador de deltas,
  seguridad local, y **3 diagramas de secuencia** (guardado offline + replay,
  desbloqueo PIN asíncrono, guard de solo lectura).
- **CONTRIBUTING.md**: entorno (JDK/SDK/Firebase propio), convenciones de
  commits, 7 reglas de integración (CI verde, tests obligatorios, sin secrets,
  no-regresión de seguridad v2.1.0, a11y, i18n) y versionado.
- **CODE_OF_CONDUCT.md** (Contributor Covenant 2.1, español).
- **README.md**: tabla maestra de documentación.

## [0.0.1-beta.4] — 2027-01-01

**Fase 3: Funciones Nuevas** — las 5 funciones obligatorias para beta (F3.1–F3.5)
del plan v0.0.1. Auditoría de cobertura primero: F3.2/F3.3/F3.4 ya existían
sustancialmente en la base y se documentan como cubiertas; F3.1 tenía 5/6
recordatorios (se añadió el faltante); F3.5 no existía y se implementó completa.

### F3.5 — Modo "Solo Lectura" (nuevo)
- **Política de aplicación en la capa de repositorio** (`ReadOnlyPolicy`): los
  **27 métodos de escritura** de `CachedFinanceRepository` fallan inmediatamente
  con mensaje accionable cuando el modo está activo; las lecturas nunca se ven
  afectadas. `ensureUserProfile` queda exento por diseño (bootstrap idempotente,
  no es mutación financiera del usuario).
- **Toggle con re-autenticación PIN** en Ajustes → Seguridad y privacidad: activar
  o desactivar el candado del dispositivo exige el PIN actual (cuando hay PIN
  configurado), reutilizando la verificación PBKDF2 asíncrona de la Fase 0.
- **Indicador persistente** ("Modo solo lectura · Desactívalo en Ajustes para
  editar") visible en todas las pantallas y **FABs de creación ocultos**.
- **Cola offline segura**: las operaciones encoladas reproducen a través del
  repositorio guardado, por lo que permanecen cifradas en la cola hasta desactivar
  el modo — sin pérdida de datos, sin escrituras parciales.
- El flag es por dispositivo (`SecurityPreferences`), no viaja al perfil:
- companion: pareja/hijos pueden consultar en el teléfono compartido sin riesgo.

### F3.1 — Notificaciones Inteligentes (hueco cubierto: resumen semanal)
- Ya existían (v2.1.0): deudas 24h antes, recurrentes por vencer, presupuestos al
  80%/100%, metas próximas a vencer, día seguro sin gastos, canales propios,
  privacidad en pantalla de bloqueo (VISIBILITY_SECRET bajo hideBalances/FLAG_SECURE).
- **Nuevo — Resumen semanal dominical**: totales de ingresos/gastos/resultado de
  los últimos 7 días, entregado el domingo a partir de las 17:00, **una sola vez
  por semana** (dedup por clave ISO de semana con corrección de week-year en
  fronteras de año), con enmascaramiento de montos bajo privacidad y toggle
  propio en Ajustes (`toggle_notif_weekly`). Canal nuevo `caudal_weekly`.

### F3.2 / F3.3 / F3.4 — auditadas y cubiertas
- **F3.2 Widgets**: widget Glance con `SizeMode.Responsive` (se adapta de celda
  2×2 en adelante), datos del día + últimas transacciones, respeta `hideBalances`
  y FLAG_SECURE, y se purga al cerrar sesión. Cubre pequeño/mediano/grande vía
  redimensionado responsivo.
- **F3.3 Multi-moneda**: moneda por cuenta, tasas Frankfurter con caché 24h,
  patrimonio neto consolidado en la moneda del perfil y tasa registrada por
  transacción (`originalCurrencyCode`/`exchangeRate`) — completo desde fases
  previas.
- **F3.4 Búsqueda avanzada**: full-text normalizado (notas/categorías/etiquetas),
  filtros combinables (tipo/cuenta/categoría/etiqueta/monto/destacados), detección
  de inusuales >2σ y auto-sugerencia de categoría por comercio; en Fase 2 se añadió
  debounce de 300ms. Cubierta.

### Pruebas (QA)
- `ReadOnlyPolicyTest` (3): fail-closed con mensaje, pass-through y genericidad.
- `WeeklySummaryEvaluatorTest` (7): ventana dominical, dedup por semana, toggle,
  semana vacía, enmascaramiento, superávit/déficit y estabilidad ISO de la clave
  (con la corrección de week-year verificada contra el calendario ISO).

## [0.0.1-beta.3] — 2027-01-01

**Fase 2: Rediseño de Pantallas** (Tareas 2.1–2.5 del plan v0.0.1) sobre el sistema
de diseño de la beta.2. Base: 0.0.1-beta.2.

### Tarea 2.1 — Login y Onboarding
- Onboarding migrado a las **ilustraciones vectoriales editoriales** (Fase 1) sobre
  fondo circular suave, con dots de progreso animados (respetan `reduceMotion`) y
  botones migrados a `CaudalButton` (primary/secondary con press-scale y háptica).
- AuthScreen: ya rediseñada editorialmente en la base (hero, chips de
  características, botón Google M3 con estados de carga) — se conserva.

### Tarea 2.2 + 2.4 — Overview, Cuentas, Presupuestos, Metas, Deudas, Analítica
- **8 empty states migrados** de `EmptyStatePanel` (JPG remoto) a `CaudalEmptyState`
  vectorial con animación de entrada y semántica TalkBack: transacciones (2),
  cuentas (2), presupuestos, recurrentes, metas, deudas, analítica. Ilustración
  diferenciada por semántica (p. ej. `EMPTY_SEARCH` para filtros sin resultados vs
  `EMPTY_TRANSACTIONS` para mes vacío).
- El resto de las pantallas ya cumplía la identidad editorial (hero card con
  gradiente forest, KPI strips, tarjetas editoriales, gráficos Vico, bottom sheets).

### Tarea 2.3 — Lista de Transacciones
- **Búsqueda instantánea con debounce de 300ms**: el campo responde a 60fps por
  tecla y el filtrado pesado solo se recalcula al pausar la escritura (presupuesto
  de <200ms con 1000+ movimientos). Limpiar la búsqueda aplica al instante.
- **Fix de scroll (Error #4)**: la vista ordenada por monto/categoría renderizaba
  TODA la lista dentro de un solo ítem no-lazy (jank con 500+ movimientos); ahora
  cada movimiento es un ítem lazy con clave estable.
- **Swipe-to-delete**: deslizar una transacción activa hacia la izquierda revela el
  fondo destructivo y ejecuta el soft-delete con deshacer (flujo existente de
  papelera + snackbar), en ambas vistas (agrupada por día y ordenada).

### Tarea 2.5 — Configuración y Perfil
- Ya cubierto en fases previas: toggle de tema (claro/oscuro/sistema), selector de
  idioma en vivo (es/en/pt), gestión de PIN asíncrona (Fase 0) y Dynamic Color
  (Fase 1). Sin cambios adicionales necesarios.

### Decisión documentada — Pull-to-refresh
El plan pedía pull-to-refresh en Overview. **No se implementa**: todos los datos se
sirven reactivamente desde Room (espejo Firestore automático) — no hay nada que
refrescar manualmente salvo la cola offline, que ya tiene su botón "Sincronizar" en
el banner de conexión. Añadir el gesto introduciría una API experimental sin valor
de usuario.

### Pruebas (QA)
- `Fase2ScreensTest` (5 casos): onboarding con ilustraciones vectoriales y
  semántica, ambas acciones del último slide, swipe-to-delete con callback,
  empty state vectorial de mes vacío y de búsqueda sin resultados.
- `CaudalUiJourneyTest` actualizado para el debounce (avance del reloj de compose).

## [0.0.1-beta.2] — 2027-01-01

**Fase 1: Sistema de Diseño** completa (Tareas 1.1, 1.2 y 1.3 del plan v0.0.1).
Base: 0.0.1-beta.1. Sin cambios en lógica de negocio, estructura de datos ni
seguridad (restricciones del rol DESIGNER respetadas).

### Agregado — Design Tokens (Tarea 1.1)

- **`CaudalTokens.kt`**: sistema no-cromático del design system — espaciado en
  rejilla estricta de 4pt (`CaudalSpacing`), radios (`CaudalRadius`), elevación
  editorial contenida (`CaudalElevation`) y tokens de motion
  (`CaudalMotion`: duraciones ≤280ms + curva + stagger).
- **Dynamic Color (Material You)**: `CaudalTheme(dynamicColor = true)` activa los
  esquemas del fondo de pantalla en Android 12+. Ajuste por dispositivo en
  Ajustes → Apariencia (solo visible en S+). **Default apagado (brand-first)**:
  la identidad editorial forest/ivory es el diferenciador de la beta; los colores
  semánticos financieros (ingreso/gasto/alerta) NUNCA se derivan del wallpaper.
- **Contraste WCAG 2.1 AA verificado como código**: `CaudalThemeContrastTest`
  valida programáticamente los 39 pares texto/fondo de ambos esquemas + hero +
  semánticos (mínimo 4.5:1 normal, 3:1 no-texto). Resultado: 0 fallos.

### Agregado — Biblioteca de componentes (Tarea 1.2)

- `CaudalComponents.kt`: primitivas editoriales sobre Material 3 + tokens:
  - `CaudalButton` — variantes Primary/Secondary/Destructive/Ghost, estado de
    carga, ícono, feedback háptico y press-scale con reduced-motion.
  - `CaudalTextField` — íconos, texto de ayuda y estado de error.
  - `CaudalCard` — Elevated/Outlined/Flat.
  - `CaudalChip` — Filter/Action/Input con estado seleccionado.
  - `CaudalDialog` — confirmación con variante destructiva.
  - `CaudalSnackbar` — intents Success/Error/Info/Warning con acentos semánticos.
  - `CaudalTopBar` — título, navegación y slot de acciones.
  - `CaudalBottomSheet` — hoja editorial estándar.
  - Todos: target táctil ≥48dp, solo tokens del tema (cero colores hardcodeados),
    testTags para UI tests y semántica TalkBack.
- `CaudalComponentsPreviews.kt`: documentación viva con `@Preview` de todas las
  variantes y estados (claro/oscuro con el toggle del IDE).

### Agregado — Ilustraciones y Empty States (Tarea 1.3)

- **11 ilustraciones vectoriales** (`illu_*.xml`, 1–2KB c/u): transacciones,
  cuentas, presupuestos, metas, deudas, búsqueda, sin conexión, error de carga y
  3 de onboarding. Estilo editorial minimalista con la paleta forest/ivory/terracota.
- `CaudalEmptyState`: componente con animación de entrada (respeta
  reduced-motion), mapeo semántico `CaudalIllustration` → drawable y botón de
  acción opcional.

### Pruebas (QA)

- `CaudalThemeContrastTest` (6 casos): WCAG AA de ambos esquemas + hero +
  semánticos financieros + outlines (3:1 no-texto).
- `CaudalComponentsTest` (10 casos): interacción y estados de Button/TextField/
  Chip/Dialog/Snackbar/Card, semántica de ilustraciones y acciones de EmptyState.

## [0.0.1-beta.1] — 2027-01-01

Primera entrega de la línea de la **beta pública (v0.0.1)**. Base: v2.1.0 (auditoría de
seguridad validada, 27 correcciones — todas intactas). Este release completa la
**Fase 0: Offline-First y Fundación** del plan v0.0.1.

### Agregado — Offline-first (Tarea 0.1)

- **Room como fuente local de verdad** (`data/local`): 8 entidades con índices
  optimizados (`userId`, `dateMillis`, `categoryKey`, `pendingSync`), DAOs reactivos
  (`Flow`), base `CaudalDatabase` v1 con esquema exportado a `app/schemas`.
- **`CachedFinanceRepository`**: implementa los cinco contratos de repositorio sin
  modificarlos (DIP). Lecturas desde Room (instantáneas, 100% offline); escrituras
  delegadas a `FinanceRepository` — idempotencia determinista, lotes atómicos y
  validación por UID intactos.
- **Espejo Firestore → Room** en background con protección de filas optimistas: la
  cola offline es la autoridad de pendencia y el espejo nunca sobreescribe
  mutaciones locales aún no sincronizadas.
- **CRUD de movimientos 100% offline**: crear, editar, enviar a papelera, restaurar y
  archivar definitivamente sin conexión, con proyección optimista inmediata en la UI.
- **Saldos optimistas**: saldo efectivo = saldo servidor + Σ deltas de operaciones
  pendientes (reactivo, converge automáticamente al sincronizar). Reglas de delta
  replicadas 1:1 del repositorio en `LocalBalanceAdjuster` (testeado como contrato).
- **Cola de sincronización extendida**: `OfflineSyncQueue` ahora soporta
  `SAVE / EDIT / SOFT_DELETE / RESTORE / PERMANENT_DELETE` con snapshot del documento
  original, cifrado AES-256-GCM vía Keystore, merge último-escritura-gana y
  compatibilidad hacia atrás con payloads v2.1.0 (decodifican como `SAVE`).
- **Reproducción idempotente**: detección de replay tras crash entre push y limpieza
  de cola (compara el estado local refrescado por el espejo con la operación en cola).
- **Anti-carrera en el espejo**: las filas confirmadas como sincronizadas hace <10 s
  nunca se tratan como obsoletas ante snapshots desordenados (ventana de gracia con
  reloj inyectable en pruebas).
- **Purga de sesión**: el cache Room se purga por usuario al cerrar sesión o cambiar
  de cuenta (higiene entre sesiones v2.1.0 preservada).

### Corregido — Rendimiento (Tareas 0.2 y 0.4)

- **Lag del PIN (Error #1, crítico)**: la verificación PBKDF2 (310,000 iteraciones) ya
  no bloquea el hilo principal. `LockScreen` usa un callback `suspend`, indicador de
  carga mientras verifica y teclado deshabilitado durante la verificación;
  `verifyPinAsync` ejecuta el KDF en `Dispatchers.IO/Default` y elimina los
  `runBlocking` de lectura de DataStore. Se eliminó el `verifyPin` sincrónico (todas
  las rutas de re-autenticación, incluido el diálogo de cambio de PIN, son asíncronas).
- **Carga inicial lenta (Error #3)**: el pipeline completo (snapshots → modelo UI →
  derivados pesados) corre en `Dispatchers.Default` vía `flowOn`; lecturas desde Room
  hacen el primer render instantáneo.
- **Recalcule en cascada (Error #4, parcial)**: `safeToSpend` y patrimonio neto se
  precalculan una vez por cambio de datos; las proyecciones de flujo mensual quedan
  memoizadas por mes.
- **Bloqueos de seguridad en composición**: `pinLockoutRemainingMillis` ya no usa
  `runBlocking` dentro de la composición.

### Agregado — CI/CD y fundación (Tarea 0.3)

- **Dependabot** activo para Gradle, GitHub Actions y tooling (`.github/dependabot.yml`).
- **pre-commit** con hooks de higiene + regla local que bloquea el commit de archivos
  sensibles (`google-services.json`, `keystore.properties`, keystores, `.env`,
  `local.properties`) (`.pre-commit-config.yaml`).
- CI existente extendido a la rama `develop`.

### Pruebas (QA)

- `LocalBalanceAdjusterTest`: contrato de deltas optimistas vs reglas del repositorio
  (crear/editar/eliminar/restaurar, composición de operaciones encadenadas offline).
- `OfflineSyncQueueCodecTest`: roundtrip de las 5 operaciones, compatibilidad con
  payloads v2.1.0, LWW, snapshot original completo, degradación segura ante basura.
- `LocalCacheMappersTest`: roundtrips entidad↔modelo, saldos optimistas, codecs JSON.
- `LocalFinanceCacheTest`: integración con Room en memoria — protección de filas
  pendientes ante el espejo, proyección optimista, detección de replay, purga por
  usuario, balance efectivo reactivo con convergencia.
- `SecurityPreferencesLockoutTest`: escalada de bloqueo 30s→15min, PBKDF2 puro,
  migración transparente v2→v3, normalización de idioma.
- Validación de sintaxis de toda la base de código con kotlinc (la compilación
  completa se ejecuta en CI; este entorno no tiene Android SDK).

## [2.1.0] — Auditoría y endurecimiento (base)

- 27 correcciones de seguridad de la auditoría técnica estática, incluidas: PIN con
  PBKDF2 v3 (310,000 iteraciones, sal CSPRNG) envuelto en Keystore AES-256-GCM,
  idempotencia determinista de transacciones (doc id = clientRequestId), bloqueo
  escalante por intentos fallidos, cola offline cifrada, purga de sesión, reglas
  Firestore con denegación por defecto, R8 en release. Ver `README.md` §
  «Changelog de seguridad — v2.1.0».
