package com.caudal.emmanuelmx.ui.screens

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.caudal.emmanuelmx.R
import kotlinx.coroutines.launch
import com.caudal.emmanuelmx.ui.components.caudalPressScale
import com.caudal.emmanuelmx.ui.components.rememberCaudalHaptics
import com.caudal.emmanuelmx.ui.components.rememberReducedMotionEnabled

/** Strong (Class 3) biometrics when available; Class 2 only as explicit fallback. */
private enum class BiometricCapability { STRONG, WEAK_FALLBACK, NONE }

@Composable
fun LockScreen(
    biometricEnabled: Boolean,
    hasPin: Boolean,
    pinLockoutRemainingMillis: Long = 0L,
    onVerifyPin: suspend (String) -> Boolean,
    onUnlocked: () -> Unit,
    onSignOutFallback: () -> Unit
) {
    val context = LocalContext.current
    val haptics = rememberCaudalHaptics()
    val reducedMotion = rememberReducedMotionEnabled()
    val invalidPinMsg = stringResource(R.string.lock_pin_error)
    val scope = rememberCoroutineScope()
    var enteredPin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    // Task 0.4 (PIN lag fix): the PBKDF2 verification (310k iterations) now runs
    // in a coroutine on Dispatchers.Default instead of blocking the main thread.
    // The keypad stays responsive (<16ms per digit) and a progress affordance is
    // shown while verification is in flight.
    var isVerifying by remember { mutableStateOf(false) }

    /**
     * Biometric capability: Class 3 (BIOMETRIC_STRONG) is required for financial
     * apps per Android guidance; Class 2 is only used as an explicit fallback when
     * the device has no Class 3 sensor enrolled.
     */
    val biometricCapability = remember(context, biometricEnabled) {
        if (!biometricEnabled) return@remember BiometricCapability.NONE
        val mgr = BiometricManager.from(context)
        when {
            mgr.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
                BiometricManager.BIOMETRIC_SUCCESS -> BiometricCapability.STRONG
            mgr.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
                BiometricManager.BIOMETRIC_SUCCESS -> BiometricCapability.WEAK_FALLBACK
            else -> BiometricCapability.NONE
        }
    }
    val canUseBiometric = biometricCapability != BiometricCapability.NONE

    // Escalating PIN lockout countdown (fed from the persisted failed-attempt
    // counter in SecurityPreferences; survives process death).
    var lockoutRemaining by remember { mutableLongStateOf(pinLockoutRemainingMillis) }
    LaunchedEffect(pinLockoutRemainingMillis) {
        lockoutRemaining = pinLockoutRemainingMillis
    }
    if (lockoutRemaining > 0L) {
        LaunchedEffect(lockoutRemaining) {
            kotlinx.coroutines.delay(1_000L)
            lockoutRemaining = (lockoutRemaining - 1_000L).coerceAtLeast(0L)
        }
    }
    val keypadEnabled = lockoutRemaining <= 0L

    fun launchBiometric() {
        val activity = context as? FragmentActivity ?: return
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    errorMsg = null
                    haptics.confirm()
                    onUnlocked()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                        errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON
                    ) {
                        errorMsg = errString.toString()
                    }
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Desbloquear Caudal")
            .setSubtitle("Confirma tu identidad para ver tus finanzas")
            .setAllowedAuthenticators(
                if (biometricCapability == BiometricCapability.STRONG) {
                    BiometricManager.Authenticators.BIOMETRIC_STRONG
                } else {
                    BiometricManager.Authenticators.BIOMETRIC_WEAK
                }
            )
            .setNegativeButtonText(if (hasPin) "Usar PIN" else "Cancelar")
            .build()
        prompt.authenticate(info)
    }

    LaunchedEffect(canUseBiometric) {
        if (canUseBiometric) {
            launchBiometric()
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 380.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFFF7F8F2),
                    shadowElevation = 3.dp
                ) {
                    Image(
                        painter = painterResource(R.drawable.caudal_logo_mark),
                        contentDescription = "Logo Caudal",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(20.dp))
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.lock_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { heading() }
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(
                            if (hasPin) R.string.lock_subtitle_pin else R.string.lock_subtitle_bio
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                if (hasPin) {
                    val pinProgressDesc = stringResource(R.string.cd_pin_progress, enteredPin.length)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .padding(vertical = 8.dp)
                            .semantics(mergeDescendants = true) {
                                contentDescription = pinProgressDesc
                            }
                    ) {
                        repeat(4) { idx ->
                            val filled = idx < enteredPin.length
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (filled) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                            )
                        }
                    }

                    errorMsg?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("lock_pin_error")
                        )
                    }

                    if (lockoutRemaining > 0L) {
                        val secondsLeft = ((lockoutRemaining + 999L) / 1000L).toInt()
                        Text(
                            text = stringResource(R.string.lock_pin_locked_out, secondsLeft),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("lock_pin_lockout")
                        )
                    }

                    val rows = listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9"),
                        listOf("BIO", "0", "DEL")
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        rows.forEach { row ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(20.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                row.forEach { key ->
                                    when (key) {
                                        "BIO" -> {
                                            Box(
                                                modifier = Modifier
                                                    .size(68.dp)
                                                    .clip(CircleShape)
                                                    .clickable(enabled = canUseBiometric && !isVerifying) {
                                                        haptics.tap()
                                                        launchBiometric()
                                                    }
                                                    .testTag("lock_biometric_button"),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (canUseBiometric) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Fingerprint,
                                                        contentDescription = stringResource(R.string.cd_use_biometrics),
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(32.dp)
                                                    )
                                                }
                                            }
                                        }
                                        "DEL" -> {
                                            Box(
                                                modifier = Modifier
                                                    .size(68.dp)
                                                    .clip(CircleShape)
                                                    .clickable(enabled = enteredPin.isNotEmpty() && !isVerifying) {
                                                        haptics.tap()
                                                        enteredPin = enteredPin.dropLast(1)
                                                        errorMsg = null
                                                    }
                                                    .testTag("lock_backspace_button"),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                                    contentDescription = stringResource(R.string.cd_delete_digit),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        else -> {
                                            val interactionSource = remember { MutableInteractionSource() }
                                            Surface(
                                                modifier = Modifier
                                                    .size(68.dp)
                                                    .caudalPressScale(
                                                        interactionSource = interactionSource,
                                                        reducedMotion = reducedMotion,
                                                        pressedScale = 0.92f
                                                    )
                                                    .clip(CircleShape)
                                                    .clickable(
                                                        enabled = keypadEnabled && !isVerifying,
                                                        interactionSource = interactionSource,
                                                        indication = ripple()
                                                    ) {
                                                        if (enteredPin.length < 4 && !isVerifying) {
                                                            haptics.tap()
                                                            errorMsg = null
                                                            val next = enteredPin + key
                                                            enteredPin = next
                                                            if (next.length == 4) {
                                                                // Async verification: PBKDF2 runs on
                                                                // Dispatchers.Default inside the
                                                                // suspend callback; the UI thread
                                                                // stays free to animate at 60fps.
                                                                isVerifying = true
                                                                scope.launch {
                                                                    val success = onVerifyPin(next)
                                                                    if (success) {
                                                                        haptics.confirm()
                                                                        onUnlocked()
                                                                    } else {
                                                                        haptics.reject()
                                                                        errorMsg = invalidPinMsg
                                                                        enteredPin = ""
                                                                    }
                                                                    isVerifying = false
                                                                }
                                                            }
                                                        }
                                                    }
                                                    .testTag("lock_key_$key"),
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                shape = CircleShape
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(
                                                        text = key,
                                                        style = MaterialTheme.typography.titleLarge,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Verification-in-flight affordance (Task 0.4): replaces the
                    // frozen frame the synchronous PBKDF2 call used to produce.
                    if (isVerifying) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .size(28.dp)
                                .testTag("lock_verifying_indicator"),
                            strokeWidth = 3.dp
                        )
                    }
                } else {
                    errorMsg?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center
                        )
                    }
                    Surface(
                        onClick = { launchBiometric() },
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("lock_unlock_bio_btn")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Fingerprint,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.size(10.dp))
                            Text(
                                text = stringResource(R.string.lock_unlock_bio),
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                TextButton(
                    onClick = onSignOutFallback,
                    modifier = Modifier.testTag("lock_signout_button")
                ) {
                    Text(stringResource(R.string.lock_signout))
                }
            }
        }
    }
}
