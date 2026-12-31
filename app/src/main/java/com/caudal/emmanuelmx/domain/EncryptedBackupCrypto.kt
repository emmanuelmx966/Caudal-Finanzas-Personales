package com.caudal.emmanuelmx.domain

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure-JVM AES-256-GCM encrypted backup engine using PBKDF2WithHmacSHA256 (310,000 iterations).
 *
 * Security rule: NEVER derive the backup key from the 4-digit app-lock PIN. Always require a
 * dedicated backup passphrase of at least 8 characters.
 */
object EncryptedBackupCrypto {

    const val FORMAT_VERSION = "caudal_enc_v1"
    const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    const val PBKDF2_ITERATIONS = 310_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val KEY_BITS = 256
    private const val GCM_TAG_BITS = 128
    private const val MIN_PASSPHRASE_LENGTH = 8
    private const val MIN_DISTINCT_CHARS = 4

    fun validatePassphrase(passphrase: String): Result<Unit> {
        if (passphrase.isBlank() || passphrase.length < MIN_PASSPHRASE_LENGTH) {
            return Result.failure(
                IllegalArgumentException(
                    "La contraseña del respaldo debe tener al menos $MIN_PASSPHRASE_LENGTH caracteres (no uses tu PIN de 4 dígitos)."
                )
            )
        }
        // Hardening: a digits-only passphrase is numerically brute-forceable
        // offline against the PBKDF2 envelope; reject it outright.
        if (passphrase.all { it.isDigit() }) {
            return Result.failure(
                IllegalArgumentException(
                    "La contraseña del respaldo no puede ser solo números: mezcla letras, números y símbolos."
                )
            )
        }
        // Hardening: reject trivially repetitive passphrases (e.g. "aaaaaaaa")
        // whose entropy is effectively one character.
        // FIX: String doesn't have distinct(), use toSet() which is a collection of unique chars.
        if (passphrase.toSet().size < MIN_DISTINCT_CHARS) {
            return Result.failure(
                IllegalArgumentException(
                    "La contraseña del respaldo es demasiado repetitiva: usa caracteres variados."
                )
            )
        }
        return Result.success(Unit)
    }

    fun encrypt(plainJson: String, passphrase: String, iterations: Int = PBKDF2_ITERATIONS): Result<String> {
        validatePassphrase(passphrase).onFailure { return Result.failure(it) }
        return runCatching {
            val rng = SecureRandom()
            val salt = ByteArray(SALT_BYTES).also { rng.nextBytes(it) }
            val iv = ByteArray(IV_BYTES).also { rng.nextBytes(it) }
            val keyBytes = deriveKey(passphrase.toCharArray(), salt, iterations)
            try {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(
                    Cipher.ENCRYPT_MODE,
                    SecretKeySpec(keyBytes, "AES"),
                    GCMParameterSpec(GCM_TAG_BITS, iv)
                )
                cipher.updateAAD(FORMAT_VERSION.toByteArray(Charsets.UTF_8))
                val cipherBytes = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))
                val encoder = Base64.getEncoder()
                buildString {
                    appendLine("{")
                    appendLine("  \"format\": \"$FORMAT_VERSION\",")
                    appendLine("  \"kdf\": \"$KDF_ALGORITHM\",")
                    appendLine("  \"iterations\": $iterations,")
                    appendLine("  \"saltB64\": \"${encoder.encodeToString(salt)}\",")
                    appendLine("  \"ivB64\": \"${encoder.encodeToString(iv)}\",")
                    appendLine("  \"cipherB64\": \"${encoder.encodeToString(cipherBytes)}\"")
                    append("}")
                }
            } finally {
                keyBytes.fill(0)
            }
        }
    }

    fun decrypt(envelopeJson: String, passphrase: String): Result<String> {
        if (passphrase.isBlank()) {
            return Result.failure(IllegalArgumentException("Ingresa la contraseña del respaldo."))
        }
        return runCatching {
            val format = extractJsonString(envelopeJson, "format").orEmpty()
            require(format == FORMAT_VERSION) { "Formato de respaldo cifrado no compatible." }
            val iterations = (extractJsonInt(envelopeJson, "iterations") ?: PBKDF2_ITERATIONS)
                .coerceIn(100_000, 1_000_000)
            val decoder = Base64.getDecoder()
            val salt = decoder.decode(extractJsonString(envelopeJson, "saltB64") ?: error("Falta saltB64"))
            val iv = decoder.decode(extractJsonString(envelopeJson, "ivB64") ?: error("Falta ivB64"))
            val cipherBytes = decoder.decode(extractJsonString(envelopeJson, "cipherB64") ?: error("Falta cipherB64"))
            val keyBytes = deriveKey(passphrase.toCharArray(), salt, iterations)
            try {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(
                    Cipher.DECRYPT_MODE,
                    SecretKeySpec(keyBytes, "AES"),
                    GCMParameterSpec(GCM_TAG_BITS, iv)
                )
                cipher.updateAAD(FORMAT_VERSION.toByteArray(Charsets.UTF_8))
                String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
            } catch (e: Exception) {
                throw IllegalArgumentException("Contraseña incorrecta o archivo de respaldo dañado.", e)
            } finally {
                keyBytes.fill(0)
            }
        }
    }

    private fun extractJsonString(json: String, field: String): String? {
        val regex = Regex(""""${Regex.escape(field)}"\s*:\s*"([^"]*)"""")
        return regex.find(json)?.groupValues?.get(1)
    }

    private fun extractJsonInt(json: String, field: String): Int? {
        val regex = Regex(""""${Regex.escape(field)}"\s*:\s*(\d+)""")
        return regex.find(json)?.groupValues?.get(1)?.toIntOrNull()
    }

    private fun deriveKey(passChars: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(passChars, salt, iterations, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance(KDF_ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            passChars.fill('\u0000')
        }
    }
}