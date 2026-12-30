package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.security.MessageDigest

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

class SecurityPreferences(private val context: Context) {

    private object Keys {
        val BIOMETRIC = booleanPreferencesKey("biometric_enabled")
        val PIN_HASH = stringPreferencesKey("pin_hash")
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
        context.securityDataStore.edit {
            it[Keys.PIN_HASH] = if (pin.isBlank()) "" else hashPin(pin)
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

    fun verifyPin(rawPin: String, storedHash: String): Boolean {
        if (storedHash.isBlank() || rawPin.length != 4) return false
        return hashPin(rawPin) == storedHash
    }

    companion object {
        fun hashPin(pin: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
            return digest.digest(("caudal:$pin").toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
        }
    }
}
