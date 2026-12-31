# Guía de Arquitectura — Caudal

> Plan v0.0.1 / Fase 5 / Tarea 5.3. Este documento consolida el diseño actual
> (Fases 0–4) y las decisiones arquitectónicas (ADRs) que lo sostienen.

## 1. Visión general

Caudal es una app Android nativa de finanzas personales **offline-first** con
sincronización en la nube (Firestore) y capa local cifrada. Un único módulo
Gradle (`:app`) con separación de responsabilidades por paquete e inyección de
dependencias con Hilt.

```
┌─────────────────────────────────────────────────────────────────┐
│ PRESENTACIÓN (ui/)                                              │
│  Compose screens · design system (Fase 1) · sheets              │
│  ViewModels por pantalla ←→ FinanceSessionState (sesión única)  │
├─────────────────────────────────────────────────────────────────┤
│ DOMINIO (domain/) — Kotlin puro, testeable en JVM               │
│  FinanceCalculations · SearchEngine · InsightsEngine            │
│  CurrencyConversionEngine · use cases (Execute/Get/Calc/Sync)   │
├─────────────────────────────────────────────────────────────────┤
│ DATOS (data/)                                                   │
│  CachedFinanceRepository (offline-first, F3.5 read-only guard)  │
│   ├─ LocalFinanceCache → Room (fuente local de verdad)          │
│   ├─ OfflineSyncQueue (cifrada AES-256-GCM + Keystore)          │
│   └─ delega escrituras → FinanceRepository → Firestore          │
│  SecurityPreferences (PIN PBKDF2 v3, Keystore-wrapped)          │
│  AuthManager (Credential Manager) · ExchangeRateStore           │
├─────────────────────────────────────────────────────────────────┤
│ SERVICIOS DEL DISPOSITIVO                                       │
│  notifications/ (WorkManager + canales) · widget/ (Glance)      │
└─────────────────────────────────────────────────────────────────┘
                        firestore.rules (denegación por defecto)
```

## 2. Flujo de datos (UDF)

Estado unidireccional estricto en toda la app:

```
Firestore ──(snapshots)──► espejo background ──► Room (source of truth)
Room ──(Flow reactivo)──► GetDashboardDataUseCase ──► FinanceSessionState
      ──(StateFlow<UiState>)──► ViewModels ──(state)──► Compose UI
Usuario ──(eventos)──► ViewModel ──► use case ──► repositorio
      ──► Room (proyección optimista) + cola cifrada ──► replay a Firestore
```

- **Lecturas**: siempre desde Room (instantáneas, 100% offline). El espejo
  Firestore→Room corre en `Dispatchers.IO` y **nunca sobreescribe filas
  optimistas** protegidas por la cola (autoridad de pendencia).
- **Escrituras**: `CachedFinanceRepository` valida primero el guard de
  solo-lectura (F3.5), delega a `FinanceRepository` (lotes atómicos,
  idempotencia determinista) y —sin conexión— proyecta la operación en Room
  con **saldos optimistas** (saldo servidor + Σ deltas pendientes).
- **Sincronización**: al reconectar, la cola se reproduce en FIFO con
  detección de replay idempotente y ventana anti-carrera de 10s en el espejo.

## 3. Decisiones arquitectónicas (ADRs)

### ADR-001 — Room como fuente local de verdad (Fase 0)
**Decisión**: las lecturas se sirven desde Room; un espejo sincroniza desde
Firestore. **Alternativas descartadas**: (a) Firestore cache local — su
persistencia no es consultable reactivamente con granularidad ni proyecta
mutaciones offline no transaccionales; (b) write-through dual — duplica la vía
de escritura y diverge. **Consecuencias**: primer arranque con caché fría
muestra estado vacío breve; la higiene entre sesiones exige purga por usuario.

### ADR-002 — La cola offline es la autoridad de pendencia (Fase 0)
Las filas optimistas de Room quedan protegidas del espejo mientras su
operación esté en la cola. El **id de documento determinista**
(`clientRequestId`) hace que el push aterrice en la misma clave primaria: sin
duplicados ni filas sombra. Replay idempotente ante crash entre push y limpieza
de cola (comparación de estado local vs. operación encolada).

### ADR-003 — Deltas de saldo replicados como contrato (Fase 0)
`LocalBalanceAdjuster` replica 1:1 las reglas de delta del repositorio remoto.
Divergencia = desbalance visible offline. Protección: tests de contrato
(`LocalBalanceAdjusterTest`) que congelan la equivalencia.

### ADR-004 — Verificación de PIN main-safe (Fase 0)
PBKDF2 (310k iteraciones) SIEMPRE en `Dispatchers.Default` vía callback
suspend; cero `runBlocking` en composición. La escalera de lockout
(30s·2^(n−5) máx 15min) es función pura cubierta por tests.

### ADR-005 — Identidad editorial antes que Material You (Fase 1)
Dynamic Color disponible (Android 12+) pero **desactivado por defecto**: la
identidad forest/ivory es el diferenciador. Los colores semánticos financieros
nunca se derivan del wallpaper. WCAG 2.1 AA verificado por test (39 pares).

### ADR-006 — Guard de solo-lectura en el repositorio, no en la UI (Fase 3)
`ReadOnlyPolicy` en el único punto de paso de las 27 mutaciones financieras.
Alternativa descartada: deshabilitar botones por pantalla (evadible con un
botón olvidado). `ensureUserProfile` exento (bootstrap idempotente). El flag
es por dispositivo y su toggle exige re-autenticación PIN.

### ADR-007 — Sin pull-to-refresh (Fase 2)
Los datos fluyen reactivamente desde Room; el único gesto útil (sincronizar
cola) ya tiene botón contextual en el banner de conexión. API experimental sin
valor de usuario: descartado.

### ADR-008 — Fuentes empaquetadas (heredado, ratificado en Fase 1)
Outfit/Hanken Grotesk/Reddit Mono en `res/font/` en lugar de Google Fonts
descargables: coherente con offline-first (sin red en primer arranque).

## 4. Modelo de amenazas (resumen)

| Activo | Amenaza | Control |
|---|---|---|
| PIN local | Extracción offline de DataStore | PBKDF2 v3 (310k) + sal CSPRNG + envelope AES-256-GCM Keystore (StrongBox c/ fallback TEE); lockout escalante |
| Movimientos en cola | Lectura del archivo de cola | Cifrado AES-256-GCM con clave Keystore dedicada |
| Datos entre sesiones | Usuario B ve datos de A | Purga de Room/Widget/snapshot de recordatorios + cola en cierre de sesión; espejos detenidos |
| Snapshot del worker | Fuga en pantalla de bloqueo | VISIBILITY_PRIVATE/SECRET + versión pública sin contenido; montos enmascarados bajo privacidad |
| Integridad contable | Cliente altera saldos | Reglas Firestore de rango/esquema (mejora pendiente: Cloud Functions — ver README § Limitaciones) |
| Wallet/respaldo | Suplantación de escritura | Idempotencia determinista por `clientRequestId`; dedup por período en recurrentes |

## 5. Cobertura de pruebas

- **Dominio (JVM puro)**: cálculos, buscador, insights, conversión, evaluador
  de recordatorios, política de solo-lectura, lockout del PIN. Umbral JaCoCo
  ≥80% enforced en CI.
- **UI (Robolectric + Compose)**: viaje de pantallas, componentes del design
  system, contraste WCAG, flujos de Fase 2/3.
- **Datos (Robolectric + Room in-memory)**: caché offline, espejo anti-carrera,
  codecs de cola, mappers.
- **Instrumentación (dispositivo/FTL)**: ver `docs/TEST_LAB.md`.

## 6. Reglas de oro para contribuir

1. Ningún cálculo pesado en el hilo principal (`Dispatchers.Default/IO`).
2. Ningún color/espaciado/radio hardcodeado: tokens de `ui/theme` o roles M3.
3. Toda mutación financiera pasa por `CachedFinanceRepository` (y por tanto por
   el guard F3.5 y la idempotencia).
4. Toda escritura offline debe proyectar deltas con `LocalBalanceAdjuster` y
   replicarse con snapshot original en la cola.
5. Todo cambio de UI con `testTag` y semántica TalkBack; toda función de
   dominio con test JVM.
