# Estrategia de pruebas en dispositivo — Firebase Test Lab

> Fase 4 / Tarea 4.2 del plan v0.0.1. La suite de instrumentación
> (`app/src/androidTest/`) cubre los flujos críticos automatizables; este
> documento define la matriz de dispositivos y los pasos para ejecutarla en
> Firebase Test Lab (FTL) desde CI o local.

## Suites de instrumentación

| Clase | Flujo crítico | Casos |
|---|---|---|
| `LockScreenInstrumentedTest` | Bloqueo/desbloqueo por PIN (verificación asíncrona de Fase 0, indicador en vuelo, error y reintento) | 4 |
| `TransactionRegistrationInstrumentedTest` | Lista de movimientos: edición desde fila y swipe-to-delete | 2 |
| `ExampleInstrumentedTest` | Smoke de arranque de contexto | 1 |

**Login (Google Credential Manager)**: no es automatizable headless — requiere
interacción con la hoja de cuentas de Google Play Services. Se cubre en la matriz
manual (ver abajo). La lógica de sesión detrás del login sí está cubierta por
tests unitarios (`FinanceSessionState`, Fase 0).

## Ejecución

### Desde local (requiere `gcloud` autenticado)

```bash
# APKs necesarios
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest

# Matriz recomendada (5 dispositivos, gama de entrada a alta, API 24–35)
gcloud firebase test android run \
  --type instrumentation \
  --app app/build/outputs/apk/debug/caudal-v0.0.1-rc.1-debug.apk \
  --test app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk \
  --device model=Pixel2,version=28,locale=es,orientation=portrait \
  --device model=Pixel4,version=30,locale=en,orientation=portrait \
  --device model=Pixel6,version=33,locale=es,orientation=portrait \
  --device model=NexusLowRes,version=24,locale=pt,orientation=portrait \
  --device model=MediumPhone,version=35,locale=es,orientation=portrait \
  --num-flaky-test-attempts 2 \
  --timeout 15m
```

> Nota: los identificadores exactos de modelo se listan con
> `gcloud firebase test android models list`. La matriz cubre el requisito del
> plan de "5 dispositivos mínimo" con API mínima (24), gama media (28/30) y
> reciente (33/35), en los tres idiomas soportados.

### Desde CI

El workflow `.github/workflows/android-ci.yml` compila y sube el APK de debug
como artefacto. Para FTL, añadir un job con el secret `GOOGLE_SERVICE_ACCOUNT`
(credential file de una cuenta con rol *Firebase Test Lab Admin*):

```yaml
  test-lab:
    needs: verify
    if: github.ref == 'refs/heads/main'
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with: { distribution: temurin, java-version: "17" }
      - run: ./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
      - uses: google-github-actions/auth@v2
        with:
          credentials_json: ${{ secrets.FIREBASE_TEST_LAB_SA }}
      - uses: google-github-actions/setup-gcloud@v2
      - run: gcloud firebase test android run --type instrumentation
             --app app/build/outputs/apk/debug/*.apk
             --test app/build/outputs/apk/androidTest/debug/*.apk
             --device model=Pixel6,version=33,locale=es,orientation=portrait
             --device model=NexusLowRes,version=24,locale=es,orientation=portrait
             --num-flaky-test-attempts 2
```

## Matriz manual (no automatizable)

| Escenario | Pasos | Resultado esperado |
|---|---|---|
| Login Google | Primera instalación → "Continuar con Google" → elegir cuenta | Onboarding → Overview con perfil |
| Airplane CRUD | Modo avión: crear, editar, eliminar, restaurar movimientos; recuperar conexión | Todo se proyecta localmente y sincroniza al reconectar (banner de pendientes) |
| Crash durante sync | Crear offline → matar app → reconectar → abrir | Replay idempotente: sin duplicados ni dobles deltas |
| TalkBack | Navegar Overview, Transacciones y Ajustes con TalkBack | Anuncios coherentes: ilustraciones con descripción, montos legibles, botones identificados |
| Biometría | Bloqueo biométrico activado → segundo plano → regresar | BiometricPrompt Class 3; fallback a PIN |

## Screenshots de regresión visual

Los reportes de FTL incluyen capturas automáticas por dispositivo en la
consola (paso a paso con `--enable-video --enable-performance-metrics`).
Para diffs automáticos por PR, integrar Roborazzi en un futuro (los
`@Preview` de `CaudalComponentsPreviews` ya son la base natural de la
golden suite).
