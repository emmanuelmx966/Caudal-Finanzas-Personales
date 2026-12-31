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
- **Estado de aplicación:** `FinanceViewModel` expone el estado del panel mediante `StateFlow`, recoge flujos de Firestore y coordina acciones de usuario.
- **Datos:** `FinanceRepository` agrupa lecturas y escrituras en Firestore, valida entradas y aplica actualizaciones por lotes.
- **Modelos y cálculos:** modelos financieros, catálogos, agregados patrimoniales y lógica de presupuestos/deudas.
- **Seguridad local:** preferencias de bloqueo, PIN, biometría y protección visual.
- **Servicios Firebase:** autenticación y reglas de acceso a Firestore.

### Flujo simplificado

```text
Pantallas Jetpack Compose
          |
          v
     FinanceViewModel
          |
          v
    FinanceRepository
          |
          v
 Firebase Authentication ---- Cloud Firestore
                                  |
                                  v
                          firestore.rules
```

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

La lectura estática del código identificó asuntos que conviene resolver antes de considerar Caudal listo para producción:

1. **Protección del PIN local:** se usa SHA-256 con un prefijo fijo y un PIN de cuatro dígitos. No es una función de derivación de contraseñas resistente a ataques offline. Debe reemplazarse por una derivación con sal aleatoria y factor de coste apropiado, o delegar el desbloqueo exclusivamente a mecanismos seguros del sistema operativo.
2. **Almacenamiento local de seguridad:** las preferencias se guardan con DataStore Preferences sin cifrado explícito en esta implementación. Definir una política para secretos y material sensible usando Android Keystore y almacenamiento cifrado.
3. **Integridad financiera en Firestore:** las reglas permiten al propietario modificar campos monetarios válidos como saldos, acumulados y límites. La validación de forma/rango no demuestra que el movimiento sea legítimo. Evaluar operaciones financieras críticas en una capa confiable de servidor y limitar las mutaciones directas del cliente.
4. **Concurrencia e idempotencia:** abonos de deuda, aportes a metas y pagos recurrentes necesitan operaciones transaccionales basadas en el estado persistido y claves de idempotencia para impedir dobles contabilizaciones y actualizaciones perdidas.
5. **Eliminación de datos:** la operación denominada eliminación total borra las subcolecciones financieras, pero no elimina el documento `users/{uid}`. Revisar también la confirmación, reintentos y tratamiento de fallos parciales.
6. **Eliminación de cuentas:** impedir borrar una cuenta con movimientos o asociaciones activas, o definir una política explícita de migración/archivo.
7. **Respaldo restaurable:** ampliar el formato JSON para incluir el conjunto completo de datos y crear una importación/validación de restauración con control de versión y reconciliación de referencias.
8. **Importación CSV:** rechazar fechas inválidas en lugar de sustituirlas por la fecha actual; fortalecer el parser y la política de detección de duplicados.
9. **Backups Android:** revisar `allowBackup`, `backup_rules.xml` y `data_extraction_rules.xml` para excluir o controlar expresamente los datos locales sensibles.
10. **Release:** activar y probar minificación/obfuscación, revisar reglas R8 y documentar la firma reproducible de artefactos.
11. **Configuración Firebase:** separar identificadores por entorno en vez de acoplar el código de la aplicación a una única base de datos.
12. **Pruebas reproducibles:** declarar dependencias Node, scripts y versiones; añadir pruebas del repositorio, operaciones concurrentes, reintentos, importación/exportación y autenticación.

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
