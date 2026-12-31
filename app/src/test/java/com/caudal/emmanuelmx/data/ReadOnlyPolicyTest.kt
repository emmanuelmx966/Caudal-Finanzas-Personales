package com.caudal.emmanuelmx.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * F3.5 — read-only enforcement policy (pure JVM).
 *
 * The policy is the single decision point guarding all 27 repository write
 * methods; these tests freeze its contract: fail-closed with an actionable
 * message when enabled, transparent pass-through when disabled.
 */
class ReadOnlyPolicyTest {

    @Test
    fun `guard passes through when read-only is disabled`() {
        val result: Result<Unit>? = ReadOnlyPolicy.guard(readOnlyEnabled = false)
        assertNull("Sin solo lectura el guard debe ser transparente (null)", result)
    }

    @Test
    fun `guard fails closed with actionable message when enabled`() {
        val result: Result<Unit>? = ReadOnlyPolicy.guard(readOnlyEnabled = true)
        assertNotNull("Modo solo lectura debe bloquear la escritura", result)
        assertTrue(result!!.isFailure)
        val error = result.exceptionOrNull()
        assertTrue(error is IllegalStateException)
        assertEquals(ReadOnlyPolicy.READ_ONLY_MESSAGE, error?.message)
        // The message must tell the user where to turn it off.
        assertTrue(ReadOnlyPolicy.READ_ONLY_MESSAGE.contains("Ajustes"))
    }

    @Test
    fun `guard is generic over the result type`() {
        val intResult: Result<Int>? = ReadOnlyPolicy.guard<Int>(readOnlyEnabled = true)
        assertNotNull(intResult)
        assertTrue(intResult!!.isFailure)

        val okInt: Result<Int>? = ReadOnlyPolicy.guard<Int>(readOnlyEnabled = false)
        assertNull(okInt)
    }
}
