package com.example.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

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
 * Local security settings persisted via DataStore Preferences.
 *
 * The PIN is NEVER stored in plaintext nor hashed with a static salt.
 * On first use, a 16-byte random salt is generated via [SecureRandom], encrypted
 * with a hardware-backed Android Keystore AES-256-GCM key, and stored alongside
 * the PBKDF2WithHmacSHA256 derived hash (100,000 iterations).
 */
class SecurityPreferences(private val context: Context) {

    private object Keys {
        val BIOMETRIC = booleanPreferencesKey("biometric_enabled")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT_WRAPPED = stringPreferencesKey("pin_salt_wrapped")
        val AUTO_LOCK_MIN = intPreferencesKey("auto_lock_minutes")
        val FLAG_SECURE = booleanPreferencesKey("flag_secure_enabled")
        val FONT_SCALE = stringPreferencesKey("font_scale_key")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
    }

    val settings: Flow<LocalSecuritySettings> = context.securityDataStore.data.map { prefs ->
        LocalSecuritySettings(
            biometricEnabled = prefs[Keys.BIOMETRIC] ?: false,
            pinHash = prefs[Keys.PIN_HASH].orEmpty(),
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
                it[Keys.PIN_HASH] = ""
                it.remove(Keys.PIN_SALT_WRAPPED)
            }
            return
        }
        val salt = getOrCreateDeviceSalt()
        val derived = derivePinHash(pin, salt)
        context.securityDataStore.edit {
            it[Keys.PIN_HASH] = derived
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
     * Verifies a 4-digit PIN using constant-time comparison against the
     * PBKDF2WithHmacSHA256 hash derived with the Keystore-wrapped device salt.
     */
    suspend fun verifyPinAsync(rawPin: String, storedHash: String): Boolean {
        if (storedHash.isBlank() || rawPin.length != 4) return false
        val parts = storedHash.split(":")
        if (parts.size != 2 || parts[0] != HASH_SCHEME_PBKDF2) {
            return false
        }
        val salt = readDeviceSalt() ?: return false
        val candidate = derivePinHash(rawPin, salt)
        return MessageDigest.isEqual(
            candidate.toByteArray(Charsets.UTF_8),
            storedHash.toByteArray(Charsets.UTF_8)
        )
    }

    /**
     * Synchronous check retained only as a safe format-aware fallback when salt is
     * already available in memory; returns false for legacy static-salt hashes so
     * callers prefer [verifyPinAsync].
     */
    fun verifyPin(rawPin: String, storedHash: String): Boolean {
        if (storedHash.isBlank() || rawPin.length != 4) return false
        val parts = storedHash.split(":")
        if (parts.size != 2 || parts[0] != HASH_SCHEME_PBKDF2) return false
        return runCatching {
            val wrapped = kotlinx.coroutines.runBlocking {
                context.securityDataStore.data.first()[Keys.PIN_SALT_WRAPPED]
            } ?: return false
            val salt = unwrapWithKeystore(wrapped)
            val candidate = derivePinHash(rawPin, salt)
            MessageDigest.isEqual(
                candidate.toByteArray(Charsets.UTF_8),
                storedHash.toByteArray(Charsets.UTF_8)
            )
        }.getOrDefault(false)
    }

    private suspend fun getOrCreateDeviceSalt(): ByteArray {
        readDeviceSalt()?.let { return it }
        val freshSalt = ByteArray(SALT_LENGTH_BYTES).also { SecureRandom().nextBytes(it) }
        val wrapped = wrapWithKeystore(freshSalt)
        context.securityDataStore.edit { it[Keys.PIN_SALT_WRAPPED] = wrapped }
        return freshSalt
    }

    private suspend fun readDeviceSalt(): ByteArray? {
        val wrapped = context.securityDataStore.data.first()[Keys.PIN_SALT_WRAPPED] ?: return null
        return runCatching { unwrapWithKeystore(wrapped) }.getOrNull()
    }

    private fun getOrCreateKeystoreKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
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
        require(pieces.size == 2) { "Formato de salt cifrado inválido." }
        val iv = Base64.decode(pieces[0], Base64.NO_WRAP)
        val cipherText = Base64.decode(pieces[1], Base64.NO_WRAP)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKeystoreKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(cipherText)
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "caudal_pin_salt_key_v2"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val SALT_LENGTH_BYTES = 16
        private const val PBKDF2_ITERATIONS = 100_000
        private const val PBKDF2_KEY_BITS = 256
        const val HASH_SCHEME_PBKDF2 = "pbkdf2_v2"

        /**
         * Pure JVM-safe PBKDF2WithHmacSHA256 derivation helper.
         * Never uses a static salt; callers must supply a random per-device salt.
         */
        fun derivePinHash(pin: String, salt: ByteArray, iterations: Int = PBKDF2_ITERATIONS): String {
            require(salt.size >= SALT_LENGTH_BYTES) { "El salt debe tener al menos 16 bytes." }
            val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, PBKDF2_KEY_BITS)
            return try {
                val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                val hashBytes = factory.generateSecret(spec).encoded
                val hex = hashBytes.joinToString("") { "%02x".format(it) }
                "$HASH_SCHEME_PBKDF2:$hex"
            } finally {
                spec.clearPassword()
            }
        }

        fun generateSalt(): ByteArray =
            ByteArray(SALT_LENGTH_BYTES).also { SecureRandom().nextBytes(it) }
    }
}
