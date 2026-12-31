# Guía de Contribución — Caudal

¡Gracias por tu interés en contribuir! Caudal es una app de finanzas
personales offline-first para Android. Antes de empezar, lee
[docs/ARQUITECTURA.md](docs/ARQUITECTURA.md) — en particular las **reglas de
oro** — y el [README](README.md).

## Configuración del entorno

Requisitos:

- **JDK 17** (Temurin recomendado)
- **Android Studio** (Ladybug o superior) con SDK API 37
- Cuenta **Firebase** propia para desarrollo (ver abajo)

Pasos:

```bash
git clone <tu-fork> && cd Caudal-Finanzas-Personales-2.1.0
cp .env.example .env                # y completa los valores de TU proyecto
# Coloca tu google-services.json (NO se commitea) y keystore.properties si firmas
./gradlew :app:assembleDebug        # primera compilación
```

### Proyecto Firebase de desarrollo

1. Crea un proyecto en [Firebase Console](https://console.firebase.google.com).
2. Habilita **Authentication** (proveedor Google) y **Firestore** (modo
   producción, reglas estrictas).
3. Descarga `google-services.json` y colócalo en `app/`.
4. Despliega las reglas: `firebase deploy --only firestore:rules`.

> La app arranca con `googleServices.missing.passthrough=true`, así que la
> compilación funciona sin `google-services.json`, pero el login no.

## Flujos de trabajo

### Convenciones de commits (Conventional Commits)

```
feat(offline-first): cola reintentable para ediciones
fix(ui): teclado del PIN deshabilitado durante verificación
perf: precomputo de safe-to-spend en toUiData
test(domain): contrato de deltas del LocalBalanceAdjuster
docs: ADR-006 guard de solo lectura
chore(deps): bump compose BOM
```

Ámbitos habituales: `offline-first`, `design-system`, `ui`, `data`, `domain`,
`notifications`, `widget`, `security`, `ci`, `deps`.

### Reglas de integración

1. **Rama por cambio** desde `develop`; PRs a `develop` (los releases salen de
   `main` vía `develop` → `main`).
2. **CI verde obligatorio**: build + tests + JaCoCo ≥80% dominio + lint + R8.
3. **Todo cambio de comportamiento** viene con test (dominio → JVM puro; UI →
   Robolectric+Compose con `testTag`).
4. **Sin secretos en el repo**: `google-services.json`, `keystore.properties`,
   `*.jks/.keystore`, `.env` y `local.properties` están bloqueados por
   `.gitignore` y por el hook de pre-commit (`.pre-commit-config.yaml`).
   Instálalo una vez: `pip install pre-commit && pre-commit install`.
5. **Regresiones de seguridad**: ninguna contribución puede degradar las 27
   correcciones de la auditoría v2.1.0 (PIN PBKDF2+Keystore, idempotencia
   determinista, aislamiento de sesión, reglas Firestore, cifrado de cola,
   purga de sesión). Si tu cambio toca esas áreas, dilo explícitamente en el PR.
6. **Accesibilidad**: nuevos componentes con target táctil ≥48dp, semántica
   TalkBack y contraste AA (el test `CaudalThemeContrastTest` lo protege).
7. **Localización**: strings de usuario en `values/strings.xml` + traducciones
   en `values-en/` y `values-pt/` en el mismo PR.

### Versionado

`APP_VERSION_NAME` y `APP_VERSION_CODE` viven en `gradle.properties` (fuente
única de verdad). Formato SemVer: `0.0.1-beta.N` durante la beta pública.

## Código de conducta

Ver [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md). Sé respetuoso; mantenemos un
espacio libre de acoso para cualquiera que contribuya.
