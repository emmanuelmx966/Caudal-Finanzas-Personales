package com.caudal.emmanuelmx

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import com.caudal.emmanuelmx.ui.screens.LockScreen
import com.caudal.emmanuelmx.ui.theme.CaudalTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Fase 4 / Tarea 4.2 — INSTRUMENTED critical flow #1: app lock / unlock.
 * Runs on a real device (or Firebase Test Lab). Verifies the async PIN
 * verification UX introduced in Fase 0: wrong PIN shows the error and clears,
 * correct PIN triggers the unlock callback, and the keypad stays usable.
 *
 * The verification callback is deterministic (no Keystore involved) so the flow
 * under test is the UI state machine, not the crypto.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class LockScreenInstrumentedTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun lockScreen(verify: suspend (String) -> Boolean, onUnlocked: () -> Unit = {}) {
        composeRule.setContent {
            CaudalTheme(darkTheme = false) {
                LockScreen(
                    biometricEnabled = false,
                    hasPin = true,
                    onVerifyPin = verify,
                    onUnlocked = onUnlocked,
                    onSignOutFallback = {}
                )
            }
        }
    }

    @Test
    fun wrongPin_showsErrorAndClearsForRetry() {
        lockScreen(verify = { false })
        listOf("1", "2", "3", "4").forEach { d ->
            composeRule.onNodeWithTag("lock_key_$d").performClick()
        }
        composeRule.onNodeWithTag("lock_pin_error").assertIsDisplayed()
        composeRule.waitForIdle()
        // Keypad stays enabled for a retry.
        composeRule.onNodeWithTag("lock_key_5").performClick()
        composeRule.onNodeWithTag("lock_key_5").assertExists()
    }

    @Test
    fun correctPin_unlocksApp() {
        var unlocked = false
        lockScreen(verify = { it == "2580" }, onUnlocked = { unlocked = true })
        listOf("2", "5", "8", "0").forEach { d ->
            composeRule.onNodeWithTag("lock_key_$d").performClick()
        }
        composeRule.waitUntil(timeoutMillis = 5_000) { unlocked }
        assertTrue(unlocked)
    }

    @Test
    fun verificationIndicatorAppearsWhileVerifying() {
        // A slow verifier surfaces the in-flight indicator (Fase 0 acceptance).
        lockScreen(verify = { pin ->
            kotlinx.coroutines.delay(600)
            pin == "1234"
        })
        listOf("1", "2", "3", "4").forEach { d ->
            composeRule.onNodeWithTag("lock_key_$d").performClick()
        }
        composeRule.onNodeWithTag("lock_verifying_indicator").assertIsDisplayed()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("lock_verifying_indicator").fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun signOutFallback_isReachable() {
        lockScreen(verify = { false })
        composeRule.onNodeWithTag("lock_signout_button").assertIsDisplayed()
        assertFalse(composeRule.onAllNodesWithTag("lock_key_1").fetchSemanticsNodes().isEmpty())
    }
}
