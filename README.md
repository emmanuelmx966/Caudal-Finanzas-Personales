# Caudal — Finanzas Personales

Aplicación Android nativa para registrar y comprender las finanzas personales desde un solo lugar. Caudal reúne cuentas, ingresos, gastos, transferencias, presupuestos, objetivos de ahorro, deudas, pagos recurrentes y análisis del comportamiento financiero.

> **Estado del proyecto:** desarrollo activo. Este README describe la estructura y las capacidades que aparecen en el código de la rama principal; no representa una certificación de seguridad ni afirma que la compilación o todas las pruebas hayan sido ejecutadas en esta revisión.

## Contenido

- [Características](#características)
- [Tecnologías](#tecnologías)
- [Arquitectura](#arquitectura)
- [Modelo de datos](#modelo-de-datos)
- [Seguridad y privacidad](#seguridad-y-privacidad)
- [Requisitos](#requisitos)
- [Configuración del entorno](#configuración-del-entorno)
- [Compilación](#compilación)
- [Pruebas](#pruebas)
- [Exportación e importación](#exportación-e-importación)
- [Limitaciones conocidas y prioridades](#limitaciones-conocidas-y-prioridades)
- [Estructura del repositorio](#estructura-del-repositorio)

## Características

### Sistema de diseño (Fase 1)
- **Tokens de diseño** (`ui/theme/CaudalTokens.kt`): espaciado en rejilla de 4pt, radios, elevación editorial y tokens de motion (≤280ms, curva propia, stagger) — una sola fuente de verdad para los primitivos no-cromáticos.
- **Biblioteca de componentes** (`ui/components/CaudalComponents.kt`): `CaudalButton` (4 variantes + loading), `CaudalTextField`, `CaudalCard`, `CaudalChip`, `CaudalDialog`, `CaudalSnackbar` (4 intents), `CaudalTopBar`, `CaudalBottomSheet` y `CaudalEmptyState`. Todos accesibles (≥48dp, TalkBack), animados con `reduceMotion` y documentados con `@Preview`.
- **Ilustraciones vectoriales**: 11 empty states editoriales (1–2KB c/u) con la paleta forest/ivory/terracota.
- **Dark mode nativo** (no inversión) + **Dynamic Color de Material You** en Android 12+ (Ajustes → Apariencia; desactivado por defecto para preservar la identidad editorial).
- **WCAG 2.1 AA validado por tests**: los 39 pares de contraste texto/fondo se verifican programáticamente en CI (`CaudalThemeContrastTest`).

### Modo solo lectura (F3.5)
- Candado por dispositivo en Ajustes → Seguridad y privacidad (requiere PIN para activar/desactivar): bloquea las 27 operaciones de escritura en la capa de repositorio — pareja o hijos pueden consultar sin riesgo de editar.
- Indicador persistente en todas las pantallas y botones de creación ocultos mientras está activo; la cola offline cifrada conserva los cambios pendientes hasta desactivarlo.

### Notificaciones inteligentes
- Recordatorio de deudas 24h antes del vencimiento, facturas recurrentes por vencer, alertas de presupuesto al 80% y 100%, metas próximas a vencer, día seguro sin gastos y **resumen semanal los domingos** (una vez por semana, con dedup por semana ISO).
- Privacidad: contenido oculto en pantalla de bloqueo; montos enmascarados si activas ocultar saldos o FLAG_SECURE. Toggles por categoría en Ajustes.

### Funcionamiento sin conexión (offline-first)
- Lecturas 100% locales desde Room: saldos, historial, presupuestos, metas, deudas y recurrentes se consultan sin internet y se muestran al instante.
- Registrar, editar, eliminar (con papelera), restaurar y archivar movimientos sin conexión; todo se sincroniza automáticamente al reconectarse.
- Saldos optimistas mientras hay operaciones pendientes y banner de estado de conexión con contador de sincronización.
- Cola de sincronización cifrada en reposo (AES-256-GCM + Keystore) y reproducción idempotente con claves deterministas.

### Gestión financiera
- Cuentas de efectivo, bancarias, ahorro, tarjetas de crédito e inversión.
- Registro de ingresos, gastos y transferencias entre cuentas.
- Edición de movimientos, papelera lógica, restauración y eliminación permanente.
- Categorías predefinidas y categorías personalizadas.
- Presupuestos por categoría, umbrales de alerta y transferencia de fondos entre sobres.
- Metas de ahorro con aportaciones y seguimiento del progreso.
- Registro de deudas y préstamos, abonos y estrategias de liquidación *snowball* y *avalanche*.
- Ingresos y gastos recurrentes con frecuencia semanal, quincenal, mensual o anual.

### Seguimiento y análisis
- Resumen del patrimonio neto, activos y pasivos.
- Indicadores mensuales de ingresos, gastos y tasa de ahorro.
- Desglose de gastos por categoría y comparativas.
- Gráficas y vistas de análisis.
- Preferencias de moneda, formato de fecha, primer día de la semana y tema visual.

### Exportación e importación
- Exportación de movimientos a CSV.
- Generación de reporte financiero PDF.
- Exportación de un archivo JSON con una selección de datos de la cuenta.
- Importación de movimientos CSV con vista previa y detección básica de posibles duplicados.

**Nota:** el JSON disponible debe considerarse una exportación parcial, no un respaldo completo con restauración garantizada.

## Tecnologías

| Área | Tecnología observada |
|---|---|
| Plataforma | Android |
| Lenguaje | Kotlin |
| Interfaz | Jetpack Compose, Material 3 |
| Navegación | Navigation Compose |
| Estado y concurrencia | ViewModel, Kotlin Coroutines, Flow |
| Autenticación | Firebase Authentication con Google Identity / Credential Manager |
| Persistencia remota | Cloud Firestore |
| Preferencias locales | AndroidX DataStore Preferences |
| Biometría | AndroidX BiometricPrompt |
| Pruebas Kotlin | JUnit, Robolectric, AndroidX Test |
| Pruebas de reglas | Firebase Emulator Suite y `@firebase/rules-unit-testing` |
| Construcción | Gradle Kotlin DSL, Version Catalog |

Las versiones declaradas de plugins y librerías se centralizan en `gradle/libs.versions.toml`.

## Arquitectura

El proyecto está organizado en una aplicación Android de un solo módulo Gradle (`:app`) con separación por responsabilidades:

- **Presentación:** pantallas Compose, componentes reutilizables, hojas modales y tema visual.
- **Estado de aplicación:** `FinanceSessionState` (sesión compartida) y ViewModels por pantalla exponen el estado mediante `StateFlow` y coordinan acciones de usuario.
- **Caché offline-first (`data/local`):** base de datos **Room** que actúa como fuente local de verdad. Todas las lecturas se sirven desde Room (instantáneas, 100% funcionales sin conexión) y un espejo en background las mantiene sincronizadas con Firestore.
- **Datos remotos:** `FinanceRepository` agrupa lecturas y escrituras en Firestore, valida entradas y aplica actualizaciones por lotes. `CachedFinanceRepository` implementa los mismos contratos: lee de Room y delega las escrituras al repositorio remoto sin alterar ninguna garantía de la auditoría v2.1.0.
- **Cola de sincronización offline:** `OfflineSyncQueue` persiste operaciones de movimientos (crear, editar, eliminar, restaurar, archivar) cifradas con AES-256-GCM vía Keystore, con resolución último-escritura-gana y reproducción idempotente al reconectarse.
- **Modelos y cálculos:** modelos financieros, catálogos, agregados patrimoniales y lógica de presupuestos/deudas.
- **Seguridad local:** preferencias de bloqueo, PIN (PBKDF2 310k iteraciones en segundo plano), biometría y protección visual.
- **Servicios Firebase:** autenticación y reglas de acceso a Firestore.

### Flujo simplificado

```text
Pantallas Jetpack Compose
          |
          v
  ViewModels + FinanceSessionState
          |
          v
  CachedFinanceRepository  ──lecturas──>  Room (fuente local de verdad)
          |                                     ^
          |──espejo Firestore → Room────────────┘
          v
    FinanceRepository (escrituras, lotes atómicos)
          |
          v
 Firebase Authentication ---- Cloud Firestore
                                  |
                                  v
                          firestore.rules
```

Operaciones sin conexión: los movimientos se guardan primero en la cola cifrada y se proyectan de forma optimista en Room (incluidos saldos ajustados). Al recuperar la conexión, la cola se reproduce en orden FIFO contra Firestore con detección de reintentos idempotente.

El repositorio usa rutas por usuario con el patrón `/users/{uid}/...`. Las operaciones de escritura relacionadas —por ejemplo, movimiento y saldo de cuenta— utilizan lotes de escritura de Firestore para que el lote se confirme o falle como una unidad.

## Modelo de datos

Las colecciones principales se encuentran bajo el documento privado del usuario:

| Ruta | Propósito |
|---|---|
| `users/{uid}` | Perfil y preferencias |
| `users/{uid}/accounts` | Cuentas y saldos |
| `users/{uid}/transactions` | Ingresos, gastos y transferencias |
| `users/{uid}/budgets` | Presupuestos |
| `users/{uid}/goals` | Objetivos de ahorro |
| `users/{uid}/debts` | Deudas y préstamos |
| `users/{uid}/recurring` | Movimientos recurrentes |
| `users/{uid}/categories` | Categorías personalizadas |

Los importes monetarios se representan principalmente como enteros en unidades menores (por ejemplo, centavos) para evitar cálculos financieros con coma flotante en las operaciones de saldo.

## Seguridad y privacidad

El repositorio incluye controles de seguridad en varias capas:

- Firebase Authentication para establecer la identidad.
- Comprobación del UID activo en el repositorio antes de realizar operaciones.
- Reglas Firestore con denegación global por defecto.
- Acceso a los documentos del usuario limitado al UID autenticado correspondiente.
- Validación de campos permitidos, tipos, rangos y marcas de tiempo en reglas de Firestore.
- Preferencia para ocultar saldos en la interfaz.
- Bloqueo local mediante PIN y autenticación biométrica.
- Opción de `FLAG_SECURE` para impedir capturas de pantalla en la actividad.
- `FileProvider` no exportado para compartir archivos generados con permisos de lectura temporales.

**Importante:** los controles anteriores no equivalen a cifrado integral de datos ni garantizan por sí solos la integridad de todos los movimientos financieros. Consulta las prioridades de seguridad más abajo antes de usar datos financieros reales.

## Requisitos

- Android Studio compatible con el Android Gradle Plugin y el Gradle Wrapper declarados por el proyecto.
- JDK compatible con Gradle 9.3.1 y Android Gradle Plugin 9.1.1.
- Android SDK con Android API 37 (compile/target SDK declarados).
- Dispositivo o emulador Android API 24 o superior.
- Proyecto Firebase configurado con Authentication y Cloud Firestore.
- Cuenta de Google habilitada como proveedor de autenticación en Firebase.
- Aplicación Android registrada en Firebase y configuración correspondiente de Google Services.

Las versiones exactas de Kotlin, AGP, Compose, Firebase y demás dependencias están en `gradle/libs.versions.toml`.

## Configuración del entorno

1. Clona el repositorio:

   ```bash
   git clone https://github.com/emmanuelmx966/Caudal-Finanzas-Personales.git
   cd Caudal-Finanzas-Personales
   ```

2. Abre el proyecto en Android Studio y permite que Gradle sincronice las dependencias.

3. Registra la aplicación Android en tu propio proyecto Firebase y configura:
   - Firebase Authentication con Google Sign-In.
   - Cloud Firestore.
   - El identificador de la base de datos Firestore que utilizará el entorno.
   - Las huellas SHA requeridas por el proveedor de identidad cuando corresponda.

4. Coloca el archivo `google-services.json` de tu aplicación en `app/google-services.json`. No publiques credenciales privadas ni archivos de firma.

5. Revisa el identificador Firestore configurado en:
   - `app/src/main/res/values/firebase_applet_config.xml`
   - `firebase.json`

   Ambos valores deben apuntar intencionalmente a la base de datos del entorno que se está preparando. El identificador incluido en el repositorio es específico de la configuración actual y debe sustituirse al crear otro entorno.

6. Despliega las reglas de Firestore desde la raíz del proyecto:

   ```bash
   firebase deploy --only firestore:rules
   ```

   Asegúrate de que Firebase CLI esté autenticado y asociado al proyecto correcto antes del despliegue.

### Secretos de compilación

El archivo `.env.example` contiene únicamente una plantilla comentada para `GEMINI_API_KEY`. La implementación revisada no incorpora una llamada activa a Gemini en las dependencias de runtime; Firebase Authentication y Firestore son los servicios remotos principales observados.

Para generar una versión firmada, el Gradle build espera variables de entorno para el almacén de firma:

- `KEYSTORE_PATH`
- `STORE_PASSWORD`
- `KEY_PASSWORD`

El alias de firma configurado en Gradle es `upload`. Mantén el keystore y sus contraseñas fuera del control de versiones.

## Compilación

Desde la raíz:

```bash
./gradlew :app:assembleDebug
```

Para instalar en un dispositivo conectado mediante ADB:

```bash
./gradlew :app:installDebug
```

Para compilar el artefacto de release:

```bash
./gradlew :app:assembleRelease
```

La tarea de release requiere que el keystore y las variables de firma estén correctamente configurados.

## Pruebas

### Pruebas unitarias Android/Kotlin

```bash
./gradlew :app:testDebugUnitTest
```

El repositorio contiene pruebas de lógica financiera, entre ellas:

- Cálculo de patrimonio neto.
- Tasa de ahorro.
- Arrastre de presupuesto.
- Ordenamiento de estrategias de liquidación de deuda.
- Estimación de meses para liquidar deuda.
- Parseo básico de CSV y detección de duplicados.
- Derivación determinista del hash del PIN.
- Cálculo de la siguiente recurrencia.

### Pruebas de reglas Firestore

El archivo `firestore.test.js` utiliza Node.js, el módulo de pruebas nativo y `@firebase/rules-unit-testing`. También requiere el emulador Firestore configurado en `firebase.json` (host `127.0.0.1`, puerto `8085`).

El repositorio, en su estado revisado, no incluye un `package.json` que declare las dependencias de Node ni scripts reproducibles para esa suite. Antes de ejecutarla en un equipo limpio, deben instalarse y fijarse explícitamente las dependencias de test necesarias.

La suite existente cubre acceso no autenticado, aislamiento entre usuarios, validación del perfil, cuentas, movimientos, etiquetas, papelera, categorías, presupuestos, metas, deudas y recurrentes.

**No se afirma que estas pruebas hayan sido ejecutadas durante la revisión del repositorio.**

## Exportación e importación

- **CSV:** exporta movimientos con fecha, tipo, categoría, cuenta, monto, nota y etiquetas. La importación acepta filas CSV y marca coincidencias aproximadas para revisión.
- **PDF:** genera un reporte financiero ejecutivo con patrimonio, indicadores mensuales, categorías principales y resumen de cuentas.
- **JSON:** exporta determinados datos del perfil, cuentas, movimientos, presupuestos, metas y deudas.

Trata cualquier archivo exportado como información financiera sensible. Compártelo únicamente con destinatarios y aplicaciones de confianza.

## Limitaciones conocidas y prioridades

> Los items 1, 2, 9 y 10 de la auditoría original (PIN con SHA-256, almacenamiento sin cifrar, backups Android, minificación desactivada) fueron corregidos en v2.1.0; el detalle está en `CHANGELOG.md`.

1. **Integridad financiera en Firestore:** las reglas permiten al propietario modificar campos monetarios válidos como saldos, acumulados y límites. La validación de forma/rango no demuestra que el movimiento sea legítimo. Evaluar operaciones financieras críticas en una capa confiable de servidor y limitar las mutaciones directas del cliente.
2. **Eliminación de datos:** la eliminación total borra las subcolecciones financieras, pero no el documento `users/{uid}`. Revisar confirmación, reintentos y tratamiento de fallos parciales.
3. **Eliminación de cuentas:** impedir borrar una cuenta con movimientos o asociaciones activas, o definir una política explícita de migración/archivo.
4. **Respaldo restaurable:** ampliar el formato JSON al conjunto completo de datos con validación de restauración y reconciliación de referencias.
5. **Importación CSV:** rechazar fechas inválidas en lugar de sustituirlas por la fecha actual; fortalecer el parser y la política de detección de duplicados.
6. **Configuración Firebase:** separar identificadores por entorno en vez de acoplar el código a una única base de datos.
7. **Offline — mutaciones no transaccionales:** crear/editar/eliminar **movimientos** funciona sin conexión (Fase 0), pero editar cuentas, presupuestos, metas, deudas y recurrentes sin conexión aún requiere conectividad (planeado para la siguiente fase).
8. **Offline — primer arranque en frío:** con caché Room vacía (instalación nueva o datos borrados) el panel muestra un estado vacío breve hasta que llega el primer espejo de Firestore.
9. **Offline — ventana transitoria de saldos:** tras sincronizar una operación, el saldo local puede tardar milisegundos en reflejar el saldo autoritativo hasta que llega el evento del espejo de cuentas; converge automáticamente.

Esta lista es una revisión estática de los archivos inspeccionados, no un informe de penetración ni una ejecución dinámica de la aplicación.

## Estructura del repositorio

```text
.
├── app/
│   ├── build.gradle.kts
│   └── src/
│       ├── androidTest/       # Prueba instrumentada de ejemplo
│       ├── main/
│       │   ├── java/com/example/
│       │   │   ├── data/      # Modelos, repositorio, auth, utilidades y preferencias
│       │   │   ├── ui/        # Compose, ViewModel, pantallas y componentes
│       │   │   └── MainActivity.kt
│       │   └── res/           # Recursos, tipografía, temas y XML
│       └── test/              # Pruebas unitarias y Robolectric
├── gradle/
│   ├── libs.versions.toml
│   └── wrapper/
├── firestore.rules            # Reglas de autorización y validación
├── firestore.test.js          # Pruebas de reglas Firestore
├── firebase.json              # Configuración Firebase Emulator/deploy
├── firebase-blueprint.json    # Blueprint documental del esquema
├── .env.example
├── build.gradle.kts
└── settings.gradle.kts
```

## Estado y contribuciones

Caudal se encuentra en desarrollo activo. Antes de proponer cambios que afecten importes, saldos, deuda o patrimonio, deben acompañarse de pruebas que verifiquen tanto el resultado correcto como los escenarios de concurrencia, reintentos, datos inválidos y aislamiento entre usuarios.

Las contribuciones deben mantener la privacidad y la integridad de los datos financieros como requisitos centrales.

### Documentación del proyecto

| Documento | Contenido |
|---|---|
| [docs/ARQUITECTURA.md](docs/ARQUITECTURA.md) | Capas, flujo UDF, ADR-001…008 y modelo de amenazas |
| [docs/API.md](docs/API.md) | Contratos de repositorios, casos de uso, cola offline y diagramas de secuencia |
| [docs/ACCESIBILIDAD.md](docs/ACCESIBILIDAD.md) | Auditoría WCAG 2.1 AA (contraste, targets, TalkBack, reduce-motion) |
| [docs/TEST_LAB.md](docs/TEST_LAB.md) | Suite de instrumentación, matriz Firebase Test Lab y matriz manual |
| [CONTRIBUTING.md](CONTRIBUTING.md) | Entorno, convenciones, reglas de integración y seguridad |
| [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md) | Código de conducta (Contributor Covenant 2.1) |
| [CHANGELOG.md](CHANGELOG.md) | Historial de versiones (Keep a Changelog) |

## Changelog de seguridad — v2.1.0 (auditoría y endurecimiento)

Endurecimiento aplicado tras la auditoría de seguridad integral (estática, sin ejecución):

**Privacidad y datos locales**
- `allowBackup=false` + reglas de backup/transferencia que excluyen los DataStore sensibles (cola offline, seguridad, cachés de widget/notificaciones y FX).
- Cola offline de transacciones cifrada en reposo con AES-256-GCM anclado a Keystore (clave dedicada `caudal_offline_queue_master_key_v1`), con migración transparente de datos en texto plano.
- Cierre de sesión: el widget, las notificaciones, la instantánea de recordatorios y la programación de WorkManager se purgan (antes el widget seguía mostrando las finanzas del usuario anterior en dispositivos compartidos).
- `FLAG_SECURE` activado por defecto (bloqueo de capturas y vista previa en multitarea) y aplicado antes del primer frame.
- Sanitización de PII en logcat: `FirestoreErrorHandler` ya no registra email/UID/proveedores.

**Bloqueo y autenticación local**
- Límite de intentos del PIN con bloqueo escalable persistente (5 intentos → 30 s, duplicando hasta 15 min; sobrevive al reinicio del proceso).
- Biometría fuerte (Class 3) con degradación explícita a Class 2 solo si no hay sensor Class 3.
- Cambiar o eliminar el PIN exige re-autenticarse con el PIN actual.
- Corregida condición de carrera que permitía omitir la pantalla de bloqueo en el arranque en frío.

**Integridad financiera**
- Claves de idempotencia deterministas para pagos recurrentes, abonos a deudas y aportes a metas: elimina el doble gasto por doble toque o reintento de red.
- Importación por lotes: deduplicación previa por clave y procesamiento por bloques de 150 en vez de truncar silenciosamente.
- FITID de OFX con hash SHA-256 cuando el sanitizador del repositorio colisionaría claves.
- Saturación de sumas (patrimonio neto) y conversión de divisas acotada; rangos de tasas FX validados (1e-4…1e4).
- Fechas de estados de cuenta: rechazo explícito de fechas inválidas (calendario no leniente) y desambiguación dd/MM vs MM/dd por evidencia del archivo.
- Proyección de flujo de caja coherente con "Saldo seguro" (los vencimientos de hoy y los movimientos fechados a futuro ahora afectan la proyección).

**Robustez de UI/UX**
- Confirmación para el borrado permanente de movimientos; candados anti doble envío en todos los editores; teclado decimal para saldos (con signo −) y filtros; validación de comisión en transferencias; límite de tamaño (10 MB) en importación de archivos; contraseña de respaldo reforzada (no solo dígitos, no repetitiva); limpia automática de exportaciones antiguas (>24 h).
