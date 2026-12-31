package com.caudal.emmanuelmx.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

private val Context.securityDataStore: DataStore<Preferences> by preferencesDataStore(name = "caudal_security")

data class LocalSecuritySettings(
    val biometricEnabled: Boolean = false,
    val pinHash: String = "",
    val autoLockMinutes: Int = 5,
    val flagSecureEnabled: Boolean = true,
    val fontScaleKey: String = "MEDIUM",
    val onboardingCompleted: Boolean = false,
    val languageTag: String = "SYSTEM",
    val pinFailedAttempts: Int = 0,
    val pinLockoutUntilMillis: Long = 0L,
    /** Fase 1 / Tarea 1.1: Material You wallpaper colors on Android 12+ (brand-first default off). */
    val dynamicColorEnabled: Boolean = false,
    /**
     * F3.5 — Read-only mode: disables every financial write on this device
     * (share the app with partner/kids without edit risk). Reads keep working.
     * Guarded at the repository layer and toggled only after PIN re-auth.
     */
    val readOnlyEnabled: Boolean = false
) {
    val hasPin: Boolean get() = pinHash.isNotBlank()

    fun pinLockoutRemainingMillis(nowMillis: Long = System.currentTimeMillis()): Long =
        (pinLockoutUntilMillis - nowMillis).coerceAtLeast(0L)

    val isPinLockedOut: Boolean get() = pinLockoutUntilMillis > System.currentTimeMillis()
}

/**
 * Local security preferences persisted asynchronously via Jetpack DataStore and protected
 * at rest with a hardware-backed Android Keystore AES-256-GCM master key (StrongBox on
 * API 28+ with automatic TEE fallback).
 *
 * ────────────────────────────────────────────────────────────────────────────────────
 * ARCHITECTURE DECISION RECORD (ADR) — EPIC-002 Task 2.1
 * Why NO external hashing dependencies (jbcrypt, argon2, etc.) are used:
 * ────────────────────────────────────────────────────────────────────────────────────
 * 1. Minimal attack surface & supply-chain hygiene: Relying solely on Android/JDK JCA
 *    primitives (`PBKDF2WithHmacSHA256`, `SecureRandom`, `AndroidKeyStore` AES-256-GCM)
 *    eliminates third-party native/bytecode dependencies, CVE tracking overhead, and
 *    APK bloat.
 * 2. FIPS/OWASP compliance: `PBKDF2WithHmacSHA256` with 310,000 iterations matches the
 *    OWASP Password Storage Cheat Sheet (2023+) baseline for HMAC-SHA256 KDFs.
 * 3. Hardware-anchored salt protection: Unlike a server password database, the salt and
 *    derived verifier never leave the device and are encrypted at rest inside a
 *    non-exportable hardware Keystore key.
 *
 * ────────────────────────────────────────────────────────────────────────────────────
 * THREAT MODEL — Local 4-Digit App-Lock PIN
 * ────────────────────────────────────────────────────────────────────────────────────
 * - What this protects against:
 *   • Opportunistic physical access (shoulder surfing, brief unlocked handoff).
 *   • Offline extraction of the DataStore file (e.g., via backup or rooted filesystem
 *     copy): the attacker sees only an AES-256-GCM ciphertext whose master key is
 *     non-exportable from StrongBox/TEE hardware.
 *   • Timing side-channels during verification: digests are compared in constant time
 *     via `MessageDigest.isEqual`.
 * - Residual risk & compensating controls:
 *   • A 4-digit PIN inherently has 10,000 combinations; key-stretching alone cannot
 *     replace rate limiting. Combined with BiometricPrompt, auto-lock timeout, and
 *     hardware-backed Keystore wrapping, brute force requires active execution on the
 *     live unlocked device.
 * - Note on `EncryptedSharedPreferences`:
 *   • Intentionally replaced with Jetpack DataStore (async I/O) + direct Android
 *     Keystore AES-256-GCM wrapping because `androidx.security:security-crypto` was
 *     deprecated due to keyset corruption crashes and main-thread blocking I/O.
 *
 * ────────────────────────────────────────────────────────────────────────────────────
 * TRANSPARENT SCHEMA MIGRATION (`pbkdf2_v2` → `pbkdf2_v3`)
 * ────────────────────────────────────────────────────────────────────────────────────
 * - `pbkdf2_v2:<wrapped(salt:hash)>` — legacy 100,000 iterations (PBKDF2WithHmacSHA256)
 * - `pbkdf2_v3:<wrapped(salt:hash)>` — current 310,000 iterations (OWASP 2023)
 * When a user successfully verifies their PIN against `pbkdf2_v2`, it is automatically
 * re-derived with a fresh 32-byte CSPRNG salt at 310,000 iterations and re-wrapped.
 */
class SecurityPreferences(private val context: Context) {

    private object Keys {
        val BIOMETRIC = booleanPreferencesKey("biometric_enabled")
        val PIN_BLOB_WRAPPED = stringPreferencesKey("pin_blob_wrapped")
        val AUTO_LOCK_MIN = intPreferencesKey("auto_lock_minutes")
        val FLAG_SECURE = booleanPreferencesKey("flag_secure_enabled")
        val FONT_SCALE = stringPreferencesKey("font_scale_key")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val APP_LANGUAGE = stringPreferencesKey("app_language_tag")
        val PIN_FAILED_ATTEMPTS = intPreferencesKey("pin_failed_attempts")
        val PIN_LOCKOUT_UNTIL = longPreferencesKey("pin_lockout_until_millis")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color_enabled")
        val READ_ONLY = booleanPreferencesKey("read_only_enabled")
    }

    val settings: Flow<LocalSecuritySettings> = context.securityDataStore.data.map { prefs ->
        LocalSecuritySettings(
            biometricEnabled = prefs[Keys.BIOMETRIC] ?: false,
            pinHash = prefs[Keys.PIN_BLOB_WRAPPED].orEmpty(),
            autoLockMinutes = prefs[Keys.AUTO_LOCK_MIN] ?: 5,
            // Privacy-first default: FLAG_SECURE (screenshots/recents thumbnail blocked)
            // is ON unless the user explicitly disables it.
            flagSecureEnabled = prefs[Keys.FLAG_SECURE] ?: true,
            fontScaleKey = prefs[Keys.FONT_SCALE] ?: "MEDIUM",
            onboardingCompleted = prefs[Keys.ONBOARDING_DONE] ?: false,
            languageTag = prefs[Keys.APP_LANGUAGE] ?: "SYSTEM",
            pinFailedAttempts = prefs[Keys.PIN_FAILED_ATTEMPTS] ?: 0,
            pinLockoutUntilMillis = prefs[Keys.PIN_LOCKOUT_UNTIL] ?: 0L,
            dynamicColorEnabled = prefs[Keys.DYNAMIC_COLOR] ?: false,
            readOnlyEnabled = prefs[Keys.READ_ONLY] ?: false
        )
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.securityDataStore.edit { it[Keys.BIOMETRIC] = enabled }
    }

    suspend fun setPin(pin: String) {
        if (pin.isBlank()) {
            context.securityDataStore.edit { it.remove(Keys.PIN_BLOB_WRAPPED) }
            return
        }
        val pinChars = pin.toCharArray()
        try {
            val payload = encodePbkdf2Record(pinChars, iterations = PBKDF2_ITERATIONS_V3)
            val wrapped = wrapWithKeystore(payload.toByteArray(Charsets.UTF_8))
            context.securityDataStore.edit {
                it[Keys.PIN_BLOB_WRAPPED] = "$HASH_SCHEME_V3:$wrapped"
            }
        } finally {
            pinChars.fill('\u0000')
        }
    }

    suspend fun setAutoLockMinutes(minutes: Int) {
        context.securityDataStore.edit { it[Keys.AUTO_LOCK_MIN] = minutes.coerceIn(1, 30) }
    }

    suspend fun setFlagSecureEnabled(enabled: Boolean) {
        context.securityDataStore.edit { it[Keys.FLAG_SECURE] = enabled }
    }

    suspend fun setFontScaleKey(key: String) {
        context.securityDataStore.edit { it[Keys.FONT_SCALE] = key }
    }

    suspend fun setDynamicColorEnabled(enabled: Boolean) {
        context.securityDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    /**
     * F3.5: read-only mode is a per-device lock. The UI must verify the current
     * PIN (when one is set) BEFORE calling this — the repository guard depends on
     * this flag alone, so writing it must be an authenticated action.
     */
    suspend fun setReadOnlyEnabled(enabled: Boolean) {
        context.securityDataStore.edit { it[Keys.READ_ONLY] = enabled }
    }

    suspend fun setOnboardingCompleted(done: Boolean) {
        context.securityDataStore.edit { it[Keys.ONBOARDING_DONE] = done }
    }

    suspend fun setLanguageTag(tag: String) {
        val normalized = normalizeLanguageTag(tag)
        writeSyncLanguageTag(context, normalized)
        context.securityDataStore.edit { it[Keys.APP_LANGUAGE] = normalized }
    }

    /**
     * Verifies [rawPin] against [storedBlob] and transparently upgrades legacy `pbkdf2_v2`
     * records to `pbkdf2_v3` (310,000 iterations, fresh CSPRNG salt) upon success.
     * Enforced PIN rate limiting: verification is refused while the account is in
     * lockout, and every failed attempt persists the escalating backoff.
     *
     * PERFORMANCE CONTRACT (Fase 0 / Task 0.4 — PIN lag fix):
     * This function is the ONLY verification entry point and is fully main-safe:
     * 1. The lockout check reads DataStore with a suspend `first()` (no `runBlocking`).
     * 2. The CPU-bound PBKDF2 derivation (310,000 iterations) always runs on
     *    [Dispatchers.Default] via `withContext`, so callers can invoke it directly
     *    from a Compose coroutine without jank.
     */
    suspend fun verifyPinAsync(rawPin: String, storedBlob: String): Boolean {
        if (storedBlob.isBlank() || rawPin.length != 4) return false
        val nowMillis = System.currentTimeMillis()
        val prefs = context.securityDataStore.data.first()
        val lockoutUntil = prefs[Keys.PIN_LOCKOUT_UNTIL] ?: 0L
        if (nowMillis < lockoutUntil) return false
        val outcome = withContext(Dispatchers.Default) { verifyWrappedBlob(rawPin, storedBlob) }
        if (outcome.verified) {
            if (outcome.needsUpgrade) setPin(rawPin)
            registerSuccessfulPinUnlock()
        } else {
            registerFailedPinAttempt(nowMillis)
        }
        return outcome.verified
    }

    /**
     * Registers one failed PIN attempt and persists the escalated lockout.
     * Backoff schedule: attempts 1–4 free, then 30s * 2^(n-5) capped at 15 min.
     */
    suspend fun registerFailedPinAttempt(nowMillis: Long = System.currentTimeMillis()) {
        context.securityDataStore.edit { prefs ->
            val attempts = (prefs[Keys.PIN_FAILED_ATTEMPTS] ?: 0) + 1
            prefs[Keys.PIN_FAILED_ATTEMPTS] = attempts
            if (attempts >= MAX_ATTEMPTS_BEFORE_LOCKOUT) {
                prefs[Keys.PIN_LOCKOUT_UNTIL] = nowMillis + lockoutMillisForAttempts(attempts)
            }
        }
    }

    suspend fun registerSuccessfulPinUnlock() {
        context.securityDataStore.edit { prefs ->
            if (prefs[Keys.PIN_FAILED_ATTEMPTS] != null || prefs[Keys.PIN_LOCKOUT_UNTIL] != null) {
                prefs.remove(Keys.PIN_FAILED_ATTEMPTS)
                prefs.remove(Keys.PIN_LOCKOUT_UNTIL)
            }
        }
    }

    private data class VerifyOutcome(val verified: Boolean, val needsUpgrade: Boolean)

    private fun verifyWrappedBlob(rawPin: String, blob: String): VerifyOutcome {
        val (scheme, wrapped) = parseSchemeAndBody(blob) ?: return VerifyOutcome(false, false)
        val iterations = iterationsForScheme(scheme) ?: return VerifyOutcome(false, false)
        val pinChars = rawPin.toCharArray()
        return try {
            val payloadBytes = KeystoreCipher.unwrap(KEY_ALIAS, wrapped)
            val payloadStr = String(payloadBytes, Charsets.UTF_8)
            payloadBytes.fill(0)
            val verified = verifyPbkdf2Record(pinChars, payloadStr, expectedIterations = iterations)
            VerifyOutcome(
                verified = verified,
                needsUpgrade = verified && scheme != HASH_SCHEME_V3
            )
        } catch (_: Exception) {
            VerifyOutcome(false, false)
        } finally {
            pinChars.fill('\u0000')
        }
    }

    private fun wrapWithKeystore(plainBytes: ByteArray): String = KeystoreCipher.wrap(KEY_ALIAS, plainBytes)

    companion object {
        private const val KEY_ALIAS = "caudal_pin_master_key_v3"

        const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
        const val PBKDF2_ITERATIONS_V2 = 100_000
        const val PBKDF2_ITERATIONS_V3 = 310_000
        const val SALT_BYTES = 32
        const val KEY_LENGTH_BITS = 256

        // --- PIN brute-force rate limiting (escalating backoff) ---
        const val MAX_ATTEMPTS_BEFORE_LOCKOUT = 5
        const val LOCKOUT_BASE_MILLIS = 30_000L        // 30 s
        const val LOCKOUT_MAX_MILLIS = 15 * 60_000L   // 15 min cap

        const val HASH_SCHEME_V2 = "pbkdf2_v2"
        const val HASH_SCHEME_V3 = "pbkdf2_v3"

        private const val LOCALE_PREFS = "caudal_locale_prefs"
        private const val KEY_SYNC_LANGUAGE = "sync_language_tag"

        fun normalizeLanguageTag(raw: String): String = when (raw.lowercase()) {
            "es", "en", "pt" -> raw.lowercase()
            else -> "SYSTEM"
        }

        fun readSyncLanguageTag(context: Context): String =
            context.getSharedPreferences(LOCALE_PREFS, Context.MODE_PRIVATE)
                .getString(KEY_SYNC_LANGUAGE, "SYSTEM") ?: "SYSTEM"

        fun writeSyncLanguageTag(context: Context, tag: String) {
            context.getSharedPreferences(LOCALE_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_SYNC_LANGUAGE, normalizeLanguageTag(tag))
                .commit()
        }

        private val secureRandom = SecureRandom()

        fun generateSalt(): ByteArray = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }

        fun parseSchemeAndBody(storedBlob: String): Pair<String, String>? {
            val idx = storedBlob.indexOf(':')
            if (idx <= 0 || idx >= storedBlob.lastIndex) return null
            return storedBlob.substring(0, idx) to storedBlob.substring(idx + 1)
        }

        fun iterationsForScheme(scheme: String): Int? = when (scheme) {
            HASH_SCHEME_V2 -> PBKDF2_ITERATIONS_V2
            HASH_SCHEME_V3 -> PBKDF2_ITERATIONS_V3
            else -> null
        }

        fun needsMigration(storedBlob: String): Boolean {
            val (scheme, _) = parseSchemeAndBody(storedBlob) ?: return false
            return scheme == HASH_SCHEME_V2
        }

        /**
         * Pure escalation schedule for the PIN brute-force backoff (JVM-testable).
         * Attempts 1–4 → no lockout; then 30s · 2^(n−5) capped at 15 minutes:
         * 5→30s, 6→60s, 7→120s, 8→240s, 9→480s, 10+→900s.
         */
        fun lockoutMillisForAttempts(attempts: Int): Long {
            if (attempts < MAX_ATTEMPTS_BEFORE_LOCKOUT) return 0L
            val exponent = (attempts - MAX_ATTEMPTS_BEFORE_LOCKOUT).coerceAtMost(5)
            return (LOCKOUT_BASE_MILLIS shl exponent).coerceAtMost(LOCKOUT_MAX_MILLIS)
        }

        /**
         * Derives a PBKDF2WithHmacSHA256 hash using [salt] and [iterations].
         * Safe to invoke directly in JVM unit tests without Android Keystore.
         */
        fun derivePbkdf2Hash(
            pinChars: CharArray,
            salt: ByteArray,
            iterations: Int = PBKDF2_ITERATIONS_V3
        ): ByteArray {
            val spec = PBEKeySpec(pinChars, salt, iterations, KEY_LENGTH_BITS)
            return try {
                SecretKeyFactory.getInstance(PBKDF2_ALGORITHM).generateSecret(spec).encoded
            } finally {
                spec.clearPassword()
            }
        }

        /**
         * Encodes a salt + PBKDF2 digest pair using Base64 URL-safe/no-wrap encoding
         * (`<saltHex>:<hashHex>`) so it stays pure JVM testable.
         */
        fun encodePbkdf2Record(
            pinChars: CharArray,
            salt: ByteArray = generateSalt(),
            iterations: Int = PBKDF2_ITERATIONS_V3
        ): String {
            val digest = derivePbkdf2Hash(pinChars, salt, iterations)
            return try {
                "${salt.toHexString()}:${digest.toHexString()}"
            } finally {
                digest.fill(0)
            }
        }

        /**
         * Verifies [rawPinChars] against a `<saltHex>:<hashHex>` PBKDF2 record in constant time.
         */
        fun verifyPbkdf2Record(
            rawPinChars: CharArray,
            encodedRecord: String,
            expectedIterations: Int = PBKDF2_ITERATIONS_V3
        ): Boolean {
            val parts = encodedRecord.split(":")
            if (parts.size != 2) return false
            val salt = parts[0].fromHexStringOrNull() ?: return false
            val expectedDigest = parts[1].fromHexStringOrNull() ?: return false
            val candidateDigest = derivePbkdf2Hash(rawPinChars, salt, expectedIterations)
            return try {
                MessageDigest.isEqual(candidateDigest, expectedDigest)
            } finally {
                candidateDigest.fill(0)
                expectedDigest.fill(0)
            }
        }

        /**
         * Pure-JVM helper returning `(migratedBlob, didMigrate)` when a `pbkdf2_v2` record
         * is verified successfully and upgraded to `pbkdf2_v3`.
         */
        fun verifyAndMigratePlainRecord(rawPinChars: CharArray, versionedRecord: String): Pair<Boolean, String?> {
            val (scheme, body) = parseSchemeAndBody(versionedRecord) ?: return false to null
            val iterations = iterationsForScheme(scheme) ?: return false to null
            val verified = verifyPbkdf2Record(rawPinChars, body, expectedIterations = iterations)
            if (!verified) return false to null
            if (scheme == HASH_SCHEME_V3) return true to versionedRecord
            val upgradedBody = encodePbkdf2Record(rawPinChars, iterations = PBKDF2_ITERATIONS_V3)
            return true to "$HASH_SCHEME_V3:$upgradedBody"
        }

        private fun ByteArray.toHexString(): String = joinToString("") { "%02x".format(it) }

        private fun String.fromHexStringOrNull(): ByteArray? {
            if (length % 2 != 0 || isEmpty()) return null
            return runCatching {
                ByteArray(length / 2) { i ->
                    substring(i * 2, i * 2 + 2).toInt(16).toByte()
                }
            }.getOrNull()
        }
    }
}
