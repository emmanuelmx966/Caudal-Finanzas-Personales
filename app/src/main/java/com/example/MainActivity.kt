package com.example

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.credentials.CredentialManager
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.FinanceRepository
import com.example.data.LocalSecuritySettings
import com.example.data.SecurityPreferences
import com.example.data.ThemeMode
import com.example.data.authStateFlow
import com.example.data.signOut
import com.example.ui.CaudalApp
import com.example.ui.FinanceViewModel
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.LockScreen
import com.example.ui.theme.CaudalTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val securityPrefs = remember { SecurityPreferences(applicationContext) }
            val securitySettings by securityPrefs.settings.collectAsStateWithLifecycle(
                initialValue = LocalSecuritySettings()
            )
            var themeMode by remember { mutableStateOf(ThemeMode.SYSTEM) }

            LaunchedEffect(securitySettings.flagSecureEnabled) {
                if (securitySettings.flagSecureEnabled) {
                    window.setFlags(
                        WindowManager.LayoutParams.FLAG_SECURE,
                        WindowManager.LayoutParams.FLAG_SECURE
                    )
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            val darkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            val fontScaleMultiplier = when (securitySettings.fontScaleKey) {
                "SMALL" -> 0.9f
                "LARGE" -> 1.15f
                else -> 1.0f
            }
            val baseDensity = LocalDensity.current

            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = baseDensity.density,
                    fontScale = baseDensity.fontScale * fontScaleMultiplier
                )
            ) {
                CaudalTheme(darkTheme = darkTheme) {
                    AppContent(
                        securityPrefs = securityPrefs,
                        securitySettings = securitySettings,
                        onThemeModeChanged = { themeMode = it }
                    )
                }
            }
        }
    }
}

@Composable
private fun AppContent(
    securityPrefs: SecurityPreferences,
    securitySettings: LocalSecuritySettings,
    onThemeModeChanged: (ThemeMode) -> Unit
) {
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val lockEnabled = securitySettings.biometricEnabled || securitySettings.hasPin
    var isLocked by remember { mutableStateOf(false) }
    var initializedLock by remember { mutableStateOf(false) }
    var lastBackgroundAt by remember { mutableLongStateOf(0L) }

    LaunchedEffect(lockEnabled, user?.uid) {
        if (user != null && !initializedLock) {
            isLocked = lockEnabled
            initializedLock = true
        } else if (user == null) {
            isLocked = false
            initializedLock = false
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, lockEnabled, securitySettings.autoLockMinutes) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    lastBackgroundAt = System.currentTimeMillis()
                }
                Lifecycle.Event.ON_START -> {
                    if (lockEnabled && lastBackgroundAt > 0L) {
                        val elapsed = System.currentTimeMillis() - lastBackgroundAt
                        val timeoutMs = securitySettings.autoLockMinutes * 60_000L
                        if (elapsed >= timeoutMs) {
                            isLocked = true
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else if (isLocked && lockEnabled) {
        LockScreen(
            biometricEnabled = securitySettings.biometricEnabled,
            hasPin = securitySettings.hasPin,
            onVerifyPin = { raw -> securityPrefs.verifyPin(raw, securitySettings.pinHash) },
            onUnlocked = {
                isLocked = false
                lastBackgroundAt = 0L
            },
            onSignOutFallback = {
                signOut(credentialManager = credentialManager, scope = scope)
            }
        )
    } else {
        key(user.uid) {
            val viewModel: FinanceViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        FinanceViewModel(
                            repository = FinanceRepository(db),
                            currentUserId = user.uid,
                            initialDisplayName = user.displayName.orEmpty(),
                            initialEmail = user.email
                        )
                    }
                }
            )
            CaudalApp(
                viewModel = viewModel,
                securitySettings = securitySettings,
                onThemeModeChanged = onThemeModeChanged,
                onToggleBiometric = { scope.launch { securityPrefs.setBiometricEnabled(it) } },
                onSavePin = { scope.launch { securityPrefs.setPin(it) } },
                onRemovePin = { scope.launch { securityPrefs.setPin("") } },
                onUpdateAutoLockMinutes = { scope.launch { securityPrefs.setAutoLockMinutes(it) } },
                onToggleFlagSecure = { scope.launch { securityPrefs.setFlagSecureEnabled(it) } },
                onUpdateFontScale = { scope.launch { securityPrefs.setFontScaleKey(it) } },
                onCompleteOnboarding = { scope.launch { securityPrefs.setOnboardingCompleted(true) } }
            )
        }
    }
}
