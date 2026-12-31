package com.caudal.emmanuelmx.data

import com.caudal.emmanuelmx.data.SecurityPreferences.Companion.lockoutMillisForAttempts
import com.caudal.emmanuelmx.data.SecurityPreferences.Companion.PBKDF2_ITERATIONS_V2
import com.caudal.emmanuelmx.data.SecurityPreferences.Companion.PBKDF2_ITERATIONS_V3
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM tests for the PIN brute-force backoff schedule and the PBKDF2 record
 * helpers (Tarea 0.4 — the escalated lockout must survive the move to async
 * verification unchanged: 30s · 2^(n−5) capped at 15 minutes).
 */
class SecurityPreferencesLockoutTest {

    @Test
    fun `attempts below the threshold never lock out`() {
        assertEquals(0L, lockoutMillisForAttempts(1))
        assertEquals(0L, lockoutMillisForAttempts(4))
    }

    @Test
    fun `escalation schedule matches the documented backoff`() {
        assertEquals(30_000L, lockoutMillisForAttempts(5))
        assertEquals(60_000L, lockoutMillisForAttempts(6))
        assertEquals(120_000L, lockoutMillisForAttempts(7))
        assertEquals(240_000L, lockoutMillisForAttempts(8))
        assertEquals(480_000L, lockoutMillisForAttempts(9))
        assertEquals(900_000L, lockoutMillisForAttempts(10))
    }

    @Test
    fun `lockout is capped at fifteen minutes`() {
        assertEquals(900_000L, lockoutMillisForAttempts(11))
        assertEquals(900_000L, lockoutMillisForAttempts(50))
        assertEquals(900_000L, lockoutMillisForAttempts(1_000))
    }

    @Test
    fun `pbkdf2 record verifies the right pin and rejects the wrong one`() {
        val record = SecurityPreferences.encodePbkdf2Record(
            "1234".toCharArray(),
            iterations = 250 // low cost for CI; the KDF math is identical
        )
        assertTrue(SecurityPreferences.verifyPbkdf2Record("1234".toCharArray(), record, expectedIterations = 250))
        assertFalse(SecurityPreferences.verifyPbkdf2Record("4321".toCharArray(), record, expectedIterations = 250))
    }

    @Test
    fun `records with wrong iteration count fail closed`() {
        val record = SecurityPreferences.encodePbkdf2Record("1234".toCharArray(), iterations = 250)
        // Verifying with a different iteration budget derives a different digest.
        assertFalse(SecurityPreferences.verifyPbkdf2Record("1234".toCharArray(), record, expectedIterations = 251))
    }

    @Test
    fun `scheme parsing and migration detection`() {
        val parsed = SecurityPreferences.parseSchemeAndBody("pbkdf2_v3:abc")
        assertEquals("pbkdf2_v3" to "abc", parsed)
        assertNull(SecurityPreferences.parseSchemeAndBody("no-scheme"))
        assertNull(SecurityPreferences.parseSchemeAndBody(":inverted"))

        assertEquals(PBKDF2_ITERATIONS_V2, SecurityPreferences.iterationsForScheme("pbkdf2_v2"))
        assertEquals(PBKDF2_ITERATIONS_V3, SecurityPreferences.iterationsForScheme("pbkdf2_v3"))
        assertNull(SecurityPreferences.iterationsForScheme("md5"))

        assertTrue(SecurityPreferences.needsMigration("pbkdf2_v2:xyz"))
        assertFalse(SecurityPreferences.needsMigration("pbkdf2_v3:xyz"))
    }

    @Test
    fun `verified v2 record upgrades to v3 keeping the pin valid`() {
        val legacyBody = SecurityPreferences.encodePbkdf2Record("9876".toCharArray(), iterations = 200)
        val versioned = "pbkdf2_v2:$legacyBody"
        val (verified, upgraded) = SecurityPreferences.verifyAndMigratePlainRecord("9876".toCharArray(), versioned)
        assertTrue(verified)
        val upgradedBlob = upgraded!!
        assertTrue(upgradedBlob.startsWith("pbkdf2_v3:"))
        // The upgraded record verifies against v3's iteration budget.
        assertTrue(
            SecurityPreferences.verifyPbkdf2Record(
                "9876".toCharArray(),
                upgradedBlob.removePrefix("pbkdf2_v3:"),
                expectedIterations = PBKDF2_ITERATIONS_V3
            )
        )
        // And the OLD pin still fails.
        assertFalse(
            SecurityPreferences.verifyPbkdf2Record(
                "0000".toCharArray(),
                upgradedBlob.removePrefix("pbkdf2_v3:"),
                expectedIterations = PBKDF2_ITERATIONS_V3
            )
        )
    }

    @Test
    fun `same salt and pin derive deterministically, different salts do not`() {
        val salt = SecurityPreferences.generateSalt()
        val a = SecurityPreferences.derivePbkdf2Hash("1111".toCharArray(), salt, 100)
        val b = SecurityPreferences.derivePbkdf2Hash("1111".toCharArray(), salt, 100)
        assertArrayEquals(a, b)
        val c = SecurityPreferences.derivePbkdf2Hash("1111".toCharArray(), SecurityPreferences.generateSalt(), 100)
        assertFalse(a.contentEquals(c))
    }

    @Test
    fun `language tag normalization accepts only supported locales`() {
        assertEquals("es", SecurityPreferences.normalizeLanguageTag("ES"))
        assertEquals("pt", SecurityPreferences.normalizeLanguageTag("pt"))
        assertEquals("SYSTEM", SecurityPreferences.normalizeLanguageTag("fr"))
        assertEquals("SYSTEM", SecurityPreferences.normalizeLanguageTag(""))
    }
}
