package com.caudal.emmanuelmx.data

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import at.favre.lib.crypto.bcrypt.BCrypt
import at.favre.lib.crypto.bcrypt.LongPasswordStrategies
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.securityDataStore: DataStore<Preferences> by preferencesDataStore(name = "caudal_security")

data class LocalSecuritySettings(
    val biometricEnabled: Boolean = false,
    val pinHash: String = "",
    val autoLockMinutes: Int = 5,
    val flagSecureEnabled: Boolean = false,
    val fontScaleKey: String = "MEDIUM",
    val onboardingCompleted: Boolean = false
) {
    val hasPin: Boolean get() = pinHash.isNotBlank()
}

/**
 * Hardened local security preferences persisted asynchronously via Jetpack DataStore
 * and protected at rest by a hardware-backed Android Keystore AES-256-GCM master key
 * (StrongBox on API 28+ with graceful TEE fallback).
 *
 * OWASP M2 compliance:
 * - Replaces deprecated EncryptedSharedPreferences (removed by Google due to keyset
 *   corruption and synchronous main-thread I/O) with async DataStore + direct Keystore AES-GCM.
 * - The user's PIN is NEVER stored, logged, or transmitted in plaintext.
 * - PIN verification uses adaptive bcrypt (cost 12) with a cryptographically secure random salt,
 *   and the resulting bcrypt digest itself is encrypted with the Keystore master key before storage.
 */
class SecurityPreferences(private val context: Context) {

    private object Keys {
        val BIOMETRIC = booleanPreferencesKey("biometric_enabled")
        val PIN_BLOB_WRAPPED = stringPreferencesKey("pin_blob_wrapped")
        val AUTO_LOCK_MIN = intPreferencesKey("auto_lock_minutes")
        val FLAG_SECURE = booleanPreferencesKey("flag_secure_enabled")
        val FONT_SCALE = stringPreferencesKey("font_scale_key")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
    }

    val settings: Flow<LocalSecuritySettings> = context.securityDataStore.data.map { prefs ->
        LocalSecuritySettings(
            biometricEnabled = prefs[Keys.BIOMETRIC] ?: false,
            pinHash = prefs[Keys.PIN_BLOB_WRAPPED].orEmpty(),
            autoLockMinutes = prefs[Keys.AUTO_LOCK_MIN] ?: 5,
            flagSecureEnabled = prefs[Keys.FLAG_SECURE] ?: false,
            fontScaleKey = prefs[Keys.FONT_SCALE] ?: "MEDIUM",
            onboardingCompleted = prefs[Keys.ONBOARDING_DONE] ?: false
        )
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.securityDataStore.edit { it[Keys.BIOMETRIC] = enabled }
    }

    suspend fun setPin(pin: String) {
        if (pin.isBlank()) {
            context.securityDataStore.edit {
                it.remove(Keys.PIN_BLOB_WRAPPED)
            }
            return
        }
        val pinChars = pin.toCharArray()
        try {
            val bcryptDigest = deriveBcryptHash(pinChars, BCRYPT_COST)
            val wrapped = wrapWithKeystore(bcryptDigest.toByteArray(Charsets.UTF_8))
            context.securityDataStore.edit {
                it[Keys.PIN_BLOB_WRAPPED] = "$HASH_SCHEME_BCRYPT_WRAPPED:$wrapped"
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

    suspend fun setOnboardingCompleted(done: Boolean) {
        context.securityDataStore.edit { it[Keys.ONBOARDING_DONE] = done }
    }

    /**
     * Unwraps the Keystore-encrypted bcrypt digest and verifies [rawPin] in constant time.
     */
    suspend fun verifyPinAsync(rawPin: String, storedBlob: String): Boolean {
        if (storedBlob.isBlank() || rawPin.length != 4) return false
        val blob = storedBlob.ifBlank { context.securityDataStore.data.first()[Keys.PIN_BLOB_WRAPPED].orEmpty() }
        return verifyWrappedBlob(rawPin, blob)
    }

    /**
     * Synchronous verification helper used by the Compose LockScreen callback.
     */
    fun verifyPin(rawPin: String, storedBlob: String): Boolean {
        if (storedBlob.isBlank() || rawPin.length != 4) return false
        val blob = runCatching {
            storedBlob.ifBlank {
                runBlocking { context.securityDataStore.data.first()[Keys.PIN_BLOB_WRAPPED].orEmpty() }
            }
        }.getOrDefault("")
        return verifyWrappedBlob(rawPin, blob)
    }

    private fun verifyWrappedBlob(rawPin: String, blob: String): Boolean {
        if (!blob.startsWith("$HASH_SCHEME_BCRYPT_WRAPPED:")) return false
        val wrapped = blob.removePrefix("$HASH_SCHEME_BCRYPT_WRAPPED:")
        val pinChars = rawPin.toCharArray()
        return try {
            val digestBytes = unwrapWithKeystore(wrapped)
            val digestStr = String(digestBytes, Charsets.UTF_8)
            digestBytes.fill(0)
            verifyBcryptHash(pinChars, digestStr)
        } catch (_: Exception) {
            false
        } finally {
            pinChars.fill('\u0000')
        }
    }

    private fun getOrCreateKeystoreKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val baseSpec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                generator.setIsStrongBoxBacked(baseSpec, true)
                generator.init(baseSpec.build())
                return generator.generateKey()
            } catch (_: StrongBoxUnavailableException) {
                // Device does not include a dedicated StrongBox chip; fall back to hardware TEE Keystore.
            }
        }
        val teeSpec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(teeSpec)
        return generator.generateKey()
    }

    private fun KeyGenerator.setIsStrongBoxBacked(builder: KeyGenParameterSpec.Builder, enabled: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            builder.setIsStrongBoxBacked(enabled)
        }
    }

    private fun wrapWithKeystore(plainBytes: ByteArray): String {
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKeystoreKey())
        val ivB64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val ctB64 = Base64.encodeToString(cipher.doFinal(plainBytes), Base64.NO_WRAP)
        return "$ivB64:$ctB64"
    }

    private fun unwrapWithKeystore(wrapped: String): ByteArray {
        val pieces = wrapped.split(":")
        require(pieces.size == 2) { "Formato de credencial cifrada inválido." }
        val iv = Base64.decode(pieces[0], Base64.NO_WRAP)
        val cipherText = Base64.decode(pieces[1], Base64.NO_WRAP)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKeystoreKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(cipherText)
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "caudal_pin_master_key_v3"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val BCRYPT_COST = 12
        const val HASH_SCHEME_BCRYPT_WRAPPED = "bcrypt_ks_v3"

        /**
         * Derives an adaptive bcrypt digest with a fresh CSPRNG salt.
         * Safe to test directly on the JVM without Android Keystore.
         */
        fun deriveBcryptHash(pinChars: CharArray, cost: Int = BCRYPT_COST): String {
            return BCrypt.with(
                BCrypt.Version.VERSION_2A,
                SecureRandom(),
                LongPasswordStrategies.strict(BCrypt.Version.VERSION_2A)
            ).hashToString(cost, pinChars)
        }

        /**
         * Verifies a candidate PIN against a stored bcrypt digest in constant time.
         */
        fun verifyBcryptHash(rawPinChars: CharArray, storedDigest: String): Boolean {
            if (storedDigest.isBlank()) return false
            return BCrypt.verifyer().verify(rawPinChars, storedDigest).verified
        }
    }
}
