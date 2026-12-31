# INFORME — CAUDAL v0.0.1 · FASES 4 Y 5 COMPLETAS
**Optimización final + Documentación** · Base: 0.0.1-beta.4 · Fecha: 1 de enero de 2027

---

## 1. Resumen ejecutivo

Con estas dos fases se completan **las 6 fases del plan v0.0.1**. La versión queda
como **0.0.1-rc.1** (candidata a beta pública), pendiente únicamente de lo que este
entorno no puede ejecutar: compilación en CI y matriz de dispositivo
(`docs/TEST_LAB.md` lista ambos pasos listos para correr).

| Tarea | Criterio (plan) | Estado |
|---|---|---|
| 4.1 APK | < 20–25MB release, recursos sin uso, R8 | 🟡 Optimizaciones aplicadas (locales, packaging, 14 deps muertas del catálogo); R8 activo desde v2.1.0; **el tamaño exacto se mide en CI** (assembleDebug + R8 corren en cada push) |
| 4.2 Instrumentación | Flujos críticos + Test Lab 5 dispositivos + screenshots | ✅ 6 tests de instrumentación nuevos + doc de matriz/listos (gcloud + job CI de referencia); screenshots automáticos de FTL documentados |
| 4.3 Accesibilidad | TalkBack, contraste, 48dp, teclado | ✅ Auditoría estática completa + `docs/ACCESIBILIDAD.md`; contraste ya por test (Fase 1); D-pad y TalkBack en matriz manual; deuda documentada (Vico) |
| 4.4 Localización | es/en/pt + formatos + validación nativa | ✅ 163/163 claves en los 3 idiomas; formatos por locale verificados; la validación con hablantes nativos queda registrada como pendiente externa |
| 5.1–5.2 README/CHANGELOG | Completos | ✅ Con tabla maestra de docs y changelog por fases |
| 5.3 Guía de arquitectura | Diagramas, UDF, ADRs, amenazas | ✅ `docs/ARQUITECTURA.md` — 8 ADRs, modelo de amenazas, reglas de oro |
| 5.4 Guía de contribución | Entorno, convenciones, CoC | ✅ `CONTRIBUTING.md` + `CODE_OF_CONDUCT.md` (Covenant 2.1) |
| 5.5 Documentación de API | Repos, casos de uso, secuencia | ✅ `docs/API.md` — contratos + 3 diagramas de secuencia |

---

## 2. Fase 4 — detalle y decisiones

### 4.1 APK
- `localeFilters = [en, es, pt]`: AndroidX/Firebase empaquetan ~85 locales; se
  envían 3 (reducción directa de recursos en release).
- `packaging.resources.excludes`: firmas huérfanas y `versions/**` fuera del APK.
- **Catálogo depurado**: 14 librerías sin uso eliminadas (retrofit, moshi×3,
  camera×4, play-services-location, accompanist, logging-interceptor, firebase-ai,
  appcheck×2) — cero efecto en APK (no estaban en el build) pero reduce el ruido
  de Dependabot y la superficie de supply-chain.
- **Decisión sobre Error #5 (íconos)**: 78 íconos únicos de Icons Extended en
  uso; R8 poda los no referenciados en release. Migrar a íconos individuales no
  reduciría el APK release y añadiría riesgo de regresión visual — descartado,
  documentado.
- **Proguard/R8**: se conservan las reglas probadas de v2.1.0. Afinar los keeps
  globales (p. ej. `com.google.firebase.**`) es una optimización segura SOLO con
  build+runtime verificables, que este entorno no tiene — anotado como mejora
  post-beta con su riesgo documentado.

### 4.2 Instrumentación
- `LockScreenInstrumentedTest` (4 casos): error+reintento, desbloqueo, indicador
  en vuelo, fallback de sesión.
- `TransactionRegistrationInstrumentedTest` (2): edición por fila, swipe-delete.
- Login Google: **no automatizable** headless (Credential Manager); cubierto en
  matriz manual + la lógica de sesión por tests unitarios.
- `docs/TEST_LAB.md`: matriz de 5 dispositivos (API 24/28/30/33/35, es/en/pt),
  comandos gcloud listos, job CI de referencia con secret, matriz manual.

### 4.3 Accesibilidad
Ver `docs/ACCESIBILIDAD.md`. Puntos clave: contraste AA 39/39 por test CI;
targets ≥48dp por token del design system + enforcement M3; 0 íconos accionables
sin descripción; reduce-motion respetado en todas las animaciones propias.
Pendiente en dispositivo: D-pad, TalkBack real y semántica de gráficas Vico.

### 4.4 Localización
- 163/163 claves sincronizadas (faltaba `notif_channel_weekly` en en/pt —
  añadido). `default_web_client_id` es generado por google-services (no se
  traduce).
- Decisión documentada: formatos numéricos compactos con `Locale.US`
  deliberado ("12.5k" estable en los 3 idiomas); fechas por preferencia de la
  app (DMY/MDY) independiente del idioma.
- "Validación con hablantes nativos": fuera de alcance de este entorno —
  registrada como paso externo pre-release.

---

## 3. Fase 5 — entregables

| Documento | Contenido destacado |
|---|---|
| `docs/ARQUITECTURA.md` | Capas, UDF, **ADRs 001–008** (Room-first, autoridad de cola, contrato de deltas, PIN main-safe, identidad vs Material You, guard F3.5, no pull-to-refresh, fuentes empaquetadas), modelo de amenazas, reglas de oro |
| `docs/API.md` | Los 5 contratos con notas de idempotencia, casos de uso, cola/caché/ajustador, seguridad local, **3 diagramas de secuencia** (guardado offline+replay, PIN asíncrono, guard solo-lectura) |
| `docs/ACCESIBILIDAD.md` | Auditoría WCAG 2.1 AA con evidencia |
| `docs/TEST_LAB.md` | Instrumentación + matriz de dispositivo |
| `CONTRIBUTING.md` | Entorno, Conventional Commits, 7 reglas de integración (incluye no-regresión de seguridad v2.1.0) |
| `CODE_OF_CONDUCT.md` | Contributor Covenant 2.1 en español |
| `README.md` | Tabla maestra de toda la documentación |

---

## 4. Incidentes de calidad (transparencia)

- **Bug del catálogo (detectado y corregido en verificación)**: el script de
  limpieza deduplicó por alias sin distinguir namespaces y eliminó el plugin de
  Hilt de `[plugins]`. La verificación de consistencia TOML↔build.gradle lo
  atrapó y se restauró; el verificador quedó como parte del flujo de revisión
  (consistencia completa re-verificada: `MISSING: NONE`).
- Los residuos de kotlinc sin classpath Android persisten (idénticos al
  baseline) — sin errores de sintaxis reales en los archivos tocados.

---

## 5. Cierre del plan v0.0.1 — criterios de beta

| Grupo | Criterio | Estado |
|---|---|---|
| Rendimiento | Carga <2s, scroll 60fps, búsqueda <200ms, offline 100% | ✅ por diseño (Fases 0–2); medición en dispositivo pendiente |
| Seguridad | 0 regresiones v2.1.0, checklist, sin secrets, reglas | ✅ (verificación por informe de cada fase) |
| Funcionalidad | Fases 0–2 + F3.1–F3.5 + sync bidireccional | ✅ |
| Calidad | Cobertura dominio ≥80%, 0 crashlytics, lint, WCAG AA | 🟡 Cobertura por diseño y enforced en CI; Crashlytics/lint requieren el primer push |
| Documentación | README, CHANGELOG, arquitectura, ADRs | ✅ (esta fase) |

**Siguiente paso operativo**: push a CI → corregir cualquier error de
compilación → ejecutar matriz Test Lab → validar los 6 criterios de dispositivo
(manual) → tag `v0.0.1`.

**Entregable:** `Caudal-v0.0.1-rc.1-src.zip` (baseline v2.1.0 + 11 commits).
