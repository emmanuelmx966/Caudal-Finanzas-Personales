# Auditoría técnica estática — Caudal Finanzas Personales

**Repositorio:** emmanuelmx966/Caudal-Finanzas-Personales  
**Rama examinada:** main  
**Snapshot de árbol:** 6c5cebf096a1108f2c8b9ab599284daad1fabbf2  
**Alcance:** revisión estática del árbol y lectura de archivos de configuración, aplicación Kotlin, persistencia, reglas Firestore y pruebas visibles.

## 1. Resumen ejecutivo

La aplicación presenta una base funcional sustancial: Android nativo con Kotlin y Jetpack Compose, autenticación Firebase/Google, Firestore, panel financiero, cuentas, transacciones, presupuestos, metas, deudas, recurrentes, analítica y exportación/importación.

Las reglas de Firestore aplican denegación predeterminada, requieren identidad autenticada, aíslan documentos por UID y validan campos y rangos. Hay pruebas específicas de reglas y lógica financiera.

**Evaluación global:** funcionalmente avanzada para una aplicación individual en desarrollo, pero todavía no debe considerarse lista para producción con datos financieros reales hasta cerrar las cuestiones de integridad financiera, protección del PIN, persistencia local, concurrencia, configuración y pruebas reproducibles.

No se ejecutó Gradle, Firebase Emulator, pruebas de integración, análisis dinámico, SAST, DAST ni pruebas de penetración. Por tanto, esta auditoría no certifica compilación, comportamiento en dispositivo ni seguridad efectiva del despliegue.

## 2. Hallazgos priorizados

| ID | Prioridad | Área | Hallazgo |
|---|---|---|---|
| SEC-01 | Crítica | Integridad de datos | El propietario puede alterar directamente saldos y acumulados financieros mediante reglas de cliente. |
| SEC-02 | Alta | PIN local | SHA-256 con prefijo fijo y PIN de cuatro dígitos, sin sal aleatoria ni factor de coste. |
| SEC-03 | Alta | Aportes a metas | Operación basada en datos suministrados por cliente, sin idempotencia de operación. |
| SEC-04 | Alta | Abonos a deudas | El saldo restante se calcula desde snapshot cliente y se sobrescribe; riesgo de actualización perdida. |
| SEC-05 | Alta | Pagos recurrentes | Invocaciones repetidas pueden generar movimientos duplicados. |
| DATA-01 | Alta | Privacidad/eliminación | El borrado total no elimina el documento principal del perfil. |
| DATA-02 | Alta | Consistencia | La eliminación de una cuenta no verifica dependencias financieras. |
| DATA-03 | Media | Respaldo | El JSON exportado no es completo ni tiene restauración equivalente. |
| DATA-04 | Media | CSV | Fecha inválida termina convertida en fecha actual; deduplicación incompleta. |
| SEC-06 | Media | Backups locales | allowBackup=true y reglas XML de muestra no establecen exclusiones explícitas de preferencias sensibles. |
| SEC-07 | Media | Release | Minificación desactivada para release. |
| CFG-01 | Alta | Portabilidad | ID de base Firestore específico está embebido en recursos y firebase.json. |
| CFG-02 | Media | Reproducibilidad | No hay package.json/scripts de test Node pese a existir firestore.test.js. |
| ARCH-01 | Media | Identidad Android | Namespace com.example y applicationId generado requieren una identidad de distribución consistente. |
| TEST-01 | Media | Cobertura | Las pruebas actuales no demuestran invariantes del repositorio ni escenarios concurrentes. |

### SEC-01 — Reglas no garantizan integridad contable

**Evidencia:** `firestore.rules`, reglas `allow update` de perfiles, cuentas, transacciones, presupuestos, metas y deudas. En particular, los campos `balanceCents`, `currentAmountCents`, `remainingAmountCents` y `monthlyLimitCents` están dentro de conjuntos de claves modificables por el propietario.

El aislamiento por UID impide que otro usuario modifique el documento ajeno, pero no impide que el cliente autenticado modifique sus propios importes de forma arbitraria, siempre que satisfaga los rangos y esquemas.

**Impacto:** integridad patrimonial y auditabilidad débiles frente a cliente modificado, automatización maliciosa o manipulación local.

**Corrección recomendada:** trasladar mutaciones contables críticas a Cloud Functions/API confiable; hacer que cada operación reciba una intención y sea validada contra documentos actuales; restringir reglas de cliente para campos que solo un servicio confiable deba alterar. Añadir un ledger inmutable o historial auditable de operaciones.

### SEC-02 — PIN de cuatro dígitos con SHA-256 simple

**Evidencia:** `SecurityPreferences.hashPin` concatena el PIN con el prefijo fijo `caudal:` y calcula SHA-256. La verificación compara hash y entrada. DataStore Preferences es utilizado sin capa de cifrado explícita en el código revisado.

**Impacto:** ante extracción de preferencias, el espacio de PIN puede recorrerse offline con facilidad. El prefijo fijo no funciona como sal secreta o aleatoria. El PIN no debe considerarse protección criptográfica fuerte.

**Corrección recomendada:** preferir Android BiometricPrompt/Keystore para protección de claves; si se mantiene PIN, usar KDF resistente a fuerza bruta, sal aleatoria individual, contador/backoff y política de recuperación. No persistir secretos ni hashes débiles en preferencias sin protección.

### SEC-03 — Contribuciones a metas

**Evidencia:** `FinanceRepository.contributeToGoal` incrementa el acumulado con `FieldValue.increment`, pero la verificación de cuenta y el descuento están en un flujo distinto del cálculo del objetivo, y la operación no usa clave de idempotencia.

**Impacto:** las reejecuciones pueden duplicar una aportación. El lote hace atómicas las escrituras incluidas, pero no convierte una validación de lectura previa en garantía de concurrencia.

**Corrección recomendada:** operación de servidor con transacción que lea objetivo y cuenta actuales, compruebe fondos/política, registre movimiento con ID de idempotencia y actualice ambos saldos en el mismo commit.

### SEC-04 — Abonos a deuda

**Evidencia:** `recordDebtPayment` calcula `newRemaining` desde el objeto `Debt` recibido y luego escribe ese valor. Dos pagos simultáneos con el mismo saldo de partida pueden sobrescribir el resultado uno del otro.

**Corrección recomendada:** leer deuda en transacción del servidor, validar monto contra el saldo actual, registrar pago con ID único idempotente y actualizar saldo y movimiento de forma indivisible.

### SEC-05 — Pagos recurrentes

**Evidencia:** `payRecurring` crea una transacción nueva, actualiza saldo de cuenta y adelanta `nextDueMillis`. No se encontró un token de idempotencia ni una verificación de vencimiento/estado activo previa a la contabilización.

**Impacto:** doble pulsación, reintento de red o repetición desde un cliente modificado pueden ocasionar duplicación.

**Corrección recomendada:** clave única por recurrente y periodo vencido, con transacción de servidor que bloquee/rechace pagos repetidos y valide el estado actual.

### DATA-01 — Eliminación total no elimina el perfil

**Evidencia:** `deleteAllUserData` recorre siete subcolecciones (cuentas, movimientos, presupuestos, metas, deudas, recurrentes y categorías), pero el método no elimina `users/{uid}`.

**Impacto:** sobreviven datos del perfil como nombre, correo y preferencias. El texto de éxito puede ser interpretado como borrado total cuando no lo es.

**Corrección recomendada:** definir exactamente el alcance de borrado, borrar el perfil cuando aplique y verificar subcolecciones anidadas; diseñar borrado reanudable y seguro para colecciones grandes. El cierre de cuenta Firebase debe ser un flujo separado y explícito.

### DATA-02 — Eliminación de cuentas sin política de referencias

**Evidencia:** `deleteAccount` elimina el documento de cuenta directamente. No comprueba movimientos, metas o recurrentes asociados.

**Impacto:** referencias huérfanas, reportes incompletos y registros sin cuenta relacionada.

**Corrección recomendada:** bloquear eliminación si existen referencias, o exigir migración/archivo con una política auditable.

### DATA-03 — JSON no es respaldo completo

**Evidencia:** el método `exportFullBackupJson` escribe subconjuntos de campos; no incluye todas las colecciones ni un procedimiento equivalente de restauración en el código revisado.

**Corrección recomendada:** versionar el esquema de exportación, incluir todas las entidades y relaciones, validar integridad de archivo, incorporar vista previa y restauración transaccional por fases. Hasta entonces denominarlo “exportación JSON parcial”.

### DATA-04 — Robustez del CSV

**Evidencia:** en `parseCsvForImport`, una fecha que no parsea termina en `System.currentTimeMillis()`. La firma usada para duplicados combina fecha, monto y nota, sin tipo ni cuenta.

**Impacto:** fechas incorrectas aceptadas y falsos positivos/negativos de duplicados.

**Corrección recomendada:** rechazar fecha inválida, reportar errores por fila, deduplicar con una clave normalizada configurable y robustecer el parser RFC 4180.

### SEC-06 — Android Auto Backup

**Evidencia:** manifiesto declara `android:allowBackup="true"`; XML de respaldo/extracción contienen plantillas sin exclusiones activas. Las preferencias incluyen hash PIN y configuración de bloqueo.

**Corrección recomendada:** excluir preferencias de seguridad del backup o adoptar almacenamiento respaldado por Keystore y verificar las reglas con backup/restore real en API compatibles. Decidir explícitamente qué datos remotos/locales pueden recuperarse.

### SEC-07 — Release sin minificación

**Evidencia:** `app/build.gradle.kts` declara `isMinifyEnabled = false` en release.

**Corrección recomendada:** habilitar R8 tras comprobar reglas, probar login, Firestore, serialización de modelos y flujo de exportación en el APK minificado. La ofuscación no reemplaza controles de seguridad.

### CFG-01 — Firebase acoplado a un ID

**Evidencia:** `firebase_applet_config.xml` y `firebase.json` usan el mismo identificador Firestore específico de un proyecto.

**Corrección recomendada:** configuración separada por ambiente/flavor, sin valores de entorno personal en defaults universales. Verificar también opciones Firebase y package name antes de publicar.

### CFG-02 — Tests Node no reproducibles desde el repo

**Evidencia:** `firestore.test.js` requiere `@firebase/rules-unit-testing`, SDK Firebase y Node test runner; no se encontró `package.json` con versiones o scripts.

**Corrección recomendada:** añadir package manifest, lockfile, versiones exactas y scripts para iniciar emulador/ejecutar tests/limpiar entorno.

## 3. Aspectos positivos

- Reglas Firestore con denegación global por defecto.
- Aislamiento de lectura/escritura por UID en las rutas privadas.
- Validaciones de esquema, rangos, identificadores y timestamps.
- El repositorio comprueba que el UID solicitado coincide con la sesión autenticada.
- Los importes se guardan mayoritariamente como enteros en unidades menores.
- Movimientos normales actualizan transacción y saldos con WriteBatch.
- Existe papelera lógica con restauración y eliminación permanente.
- La lógica financiera tiene tests unitarios útiles.
- Las reglas cuentan con tests de usuario anónimo, separación entre usuarios y distintos esquemas.
- Exportación PDF/CSV usa FileProvider no exportado y permisos de lectura temporales.

## 4. Cobertura que falta

La suite actual no demuestra:
- consistencia contable bajo concurrencia;
- reintentos de operaciones tras timeout;
- idempotencia real del pago recurrente/aporte/deuda;
- integridad de referencias al eliminar cuentas;
- round-trip de respaldo y restauración;
- importación CSV con datos malformados y fechas inválidas;
- comportamiento de bloqueo en segundo plano y reinicio de proceso;
- protección de preferencias en backup;
- funcionamiento del APK minificado;
- comportamiento offline y reconciliación al reconectar.

## 5. Plan de remediación recomendado

### P0 — Antes de datos reales
1. Mover contabilización crítica a servicio confiable y limitar mutaciones directas de campos monetarios.
2. Rehacer almacenamiento/autenticación del PIN.
3. Corregir pagos de deuda, aportes y recurrentes con transacciones de servidor e idempotencia.
4. Corregir borrado completo y dependencias al eliminar cuentas.
5. Definir política de backup y protección local.

### P1 — Antes de distribución
1. Separar configuración Firebase por ambiente y fijar identidad Android de producción.
2. Completar backup/restauración y robustecer CSV.
3. Añadir manifest/lockfile/scripts para pruebas Firestore.
4. Activar y validar R8 en release.
5. Agregar pruebas instrumentadas e integración para operaciones contables.

### P2 — Mantenimiento
1. Añadir CI para Gradle, reglas, tests y análisis estático.
2. Definir versionado de esquema/backup y política de migración.
3. Añadir observabilidad sin registrar PII ni importes sensibles en logs.
4. Documentar modelo de amenazas, retención, eliminación y recuperación ante incidentes.

## 6. Archivos relevantes revisados

- `app/build.gradle.kts`, `gradle/libs.versions.toml`, `settings.gradle.kts`
- `app/src/main/AndroidManifest.xml`
- `app/src/main/java/com/example/MainActivity.kt`
- `app/src/main/java/com/example/data/AuthManager.kt`
- `app/src/main/java/com/example/data/FinanceModels.kt`
- `app/src/main/java/com/example/data/FinanceRepository.kt`
- `app/src/main/java/com/example/data/SecurityPreferences.kt`
- `app/src/main/java/com/example/data/ExportImportUtils.kt`
- `app/src/main/java/com/example/ui/FinanceViewModel.kt`
- `app/src/main/java/com/example/ui/CaudalApp.kt`
- `firestore.rules`, `firestore.test.js`, `firebase.json`, `firebase-blueprint.json`
- Recursos XML de backup, FileProvider y configuración Firebase.

## 7. Límites de esta auditoría

Se inspeccionó estáticamente el árbol de la rama main y los archivos enumerados. Por límites del método de revisión, no se descargó ni compiló el repositorio completo, no se ejecutó Firebase Emulator, no se ejecutaron tests ni herramientas SAST/DAST y no se inspeccionó un APK. Algunas conclusiones pueden cambiar después de pruebas dinámicas o tras incorporar controles de servidor no presentes en el repositorio revisado.

**Conclusión:** Caudal tiene una base de producto prometedora y un conjunto de funciones considerable. Los controles de acceso por usuario están mejor desarrollados que la integridad de las operaciones contables. La principal prioridad debe ser proteger los importes contra manipulación, duplicación y concurrencia, y reforzar la protección de datos locales antes de ampliar funcionalidades.
