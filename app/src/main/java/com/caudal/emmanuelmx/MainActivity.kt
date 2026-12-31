package com.caudal.emmanuelmx

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import java.util.Locale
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.credentials.CredentialManager
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.caudal.emmanuelmx.data.LocalSecuritySettings
import com.caudal.emmanuelmx.data.SecurityPreferences
import com.caudal.emmanuelmx.data.ThemeMode
import com.caudal.emmanuelmx.data.authStateFlow
import com.caudal.emmanuelmx.data.signOut
import com.caudal.emmanuelmx.notifications.NotificationHelper
import com.caudal.emmanuelmx.ui.CaudalApp
import com.caudal.emmanuelmx.ui.FinanceSessionState
import com.caudal.emmanuelmx.ui.viewmodel.AccountsViewModel
import com.caudal.emmanuelmx.ui.viewmodel.DashboardViewModel
import com.caudal.emmanuelmx.ui.viewmodel.PlanningViewModel
import com.caudal.emmanuelmx.ui.viewmodel.SettingsViewModel
import com.caudal.emmanuelmx.ui.viewmodel.TransactionsViewModel
import com.caudal.emmanuelmx.ui.screens.AuthScreen
import com.caudal.emmanuelmx.ui.screens.LockScreen
import com.caudal.emmanuelmx.ui.theme.CaudalTheme
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject
    lateinit var securityPrefs: SecurityPreferences

    @Inject
    lateinit var firebaseAuth: FirebaseAuth

    @Inject
    lateinit var credentialManager: CredentialManager

    @Inject
    lateinit var financeSessionState: FinanceSessionState

    override fun attachBaseContext(newBase: Context) {
        val tag = SecurityPreferences.readSyncLanguageTag(newBase)
        if (tag == "es" || tag == "en" || tag == "pt") {
            val locale = Locale.forLanguageTag(tag)
            Locale.setDefault(locale)
            val config = Configuration(newBase.resources.configuration)
            config.setLocale(locale)
            super.attachBaseContext(newBase.createConfigurationContext(config))
        } else {
            Locale.setDefault(initialSystemLocale)
            super.attachBaseContext(newBase)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NotificationHelper.ensureChannels(this)
        enableEdgeToEdge()
        // Apply FLAG_SECURE before the first frame is composed so the very first
        // screenshot/recents capture is already protected. The LaunchedEffect in
        // the composition keeps it in sync with preference changes afterwards.
        val initialFlagSecure = runCatching {
            runBlocking { securityPrefs.settings.first().flagSecureEnabled }
        }.getOrDefault(true)
        if (initialFlagSecure) {
            window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
            )
        }
        setContent {
            // Null until the DataStore emits real values: prevents acting on
            // default (unlocked) settings during cold start.
            val loadedSecuritySettings by securityPrefs.settings.collectAsStateWithLifecycle(
                initialValue = null
            )
            val securitySettings = loadedSecuritySettings ?: LocalSecuritySettings()
            val settingsLoaded = loadedSecuritySettings != null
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
                CaudalTheme(
                    darkTheme = darkTheme,
                    dynamicColor = securitySettings.dynamicColorEnabled
                ) {
                    AppContent(
                        auth = firebaseAuth,
                        credentialManager = credentialManager,
                        securityPrefs = securityPrefs,
                        financeSessionState = financeSessionState,
                        securitySettings = securitySettings,
                        settingsLoaded = settingsLoaded,
                        onThemeModeChanged = { themeMode = it },
                        onUpdateLanguageTag = { tag ->
                            val normalized = SecurityPreferences.normalizeLanguageTag(tag)
                            val current = SecurityPreferences.readSyncLanguageTag(this@MainActivity)
                            if (current != normalized) {
                                SecurityPreferences.writeSyncLanguageTag(this@MainActivity, normalized)
                                kotlinx.coroutines.MainScope().launch {
                                    securityPrefs.setLanguageTag(normalized)
                                }
                                recreate()
                            }
                        }
                    )
                }
            }
        }
    }

    companion object {
        private val initialSystemLocale: Locale = Locale.getDefault()
    }
}

@Composable
private fun AppContent(
    auth: FirebaseAuth,
    credentialManager: CredentialManager,
    securityPrefs: SecurityPreferences,
    financeSessionState: FinanceSessionState,
    securitySettings: LocalSecuritySettings,
    settingsLoaded: Boolean,
    onThemeModeChanged: (ThemeMode) -> Unit,
    onUpdateLanguageTag: (String) -> Unit
) {
    val currentUser by auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser
    val scope = rememberCoroutineScope()

    val lockEnabled = securitySettings.biometricEnabled || securitySettings.hasPin
    var isLocked by remember { mutableStateOf(false) }
    var initializedLock by remember { mutableStateOf(false) }
    var lastBackgroundAt by remember { mutableLongStateOf(0L) }

    // RACE FIX: only latch the initial lock state AFTER the security DataStore has
    // emitted real values. Previously, Firebase could emit the signed-in user
    // before DataStore emitted the real hasPin/biometric flags, latching
    // isLocked=false and skipping the LockScreen entirely for users who had
    // configured a lock.
    LaunchedEffect(settingsLoaded, lockEnabled, user?.uid) {
        if (user != null && settingsLoaded && !initializedLock) {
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
        LaunchedEffect(Unit) {
            financeSessionState.clearSession()
        }
        AuthScreen(onAuthSuccess = {})
    } else if (isLocked && lockEnabled) {
        LockScreen(
            biometricEnabled = securitySettings.biometricEnabled,
            hasPin = securitySettings.hasPin,
            pinLockoutRemainingMillis = securitySettings.pinLockoutRemainingMillis(),
            onVerifyPin = { raw -> securityPrefs.verifyPinAsync(raw, securitySettings.pinHash) },
            onUnlocked = {
                isLocked = false
                lastBackgroundAt = 0L
            },
            onSignOutFallback = {
                financeSessionState.clearSession()
                signOut(credentialManager = credentialManager, scope = scope)
            }
        )
    } else {
        key(user.uid) {
            val dashboardViewModel: DashboardViewModel = hiltViewModel(key = "dash_${user.uid}")
            val transactionsViewModel: TransactionsViewModel = hiltViewModel(key = "tx_${user.uid}")
            val planningViewModel: PlanningViewModel = hiltViewModel(key = "plan_${user.uid}")
            val accountsViewModel: AccountsViewModel = hiltViewModel(key = "acc_${user.uid}")
            val settingsViewModel: SettingsViewModel = hiltViewModel(key = "set_${user.uid}")

            LaunchedEffect(user.uid) {
                dashboardViewModel.bindUser(
                    userId = user.uid,
                    displayName = user.displayName.orEmpty(),
                    email = user.email
                )
            }
            CaudalApp(
                dashboardViewModel = dashboardViewModel,
                transactionsViewModel = transactionsViewModel,
                planningViewModel = planningViewModel,
                accountsViewModel = accountsViewModel,
                settingsViewModel = settingsViewModel,
                securitySettings = securitySettings,
                onThemeModeChanged = onThemeModeChanged,
                onToggleBiometric = { scope.launch { securityPrefs.setBiometricEnabled(it) } },
                onSavePin = { scope.launch { securityPrefs.setPin(it) } },
                onRemovePin = { scope.launch { securityPrefs.setPin("") } },
                onVerifyCurrentPin = { raw -> securityPrefs.verifyPinAsync(raw, securitySettings.pinHash) },
                onUpdateAutoLockMinutes = { scope.launch { securityPrefs.setAutoLockMinutes(it) } },
                onToggleFlagSecure = { scope.launch { securityPrefs.setFlagSecureEnabled(it) } },
                onToggleDynamicColor = { scope.launch { securityPrefs.setDynamicColorEnabled(it) } },
                onToggleReadOnly = { scope.launch { securityPrefs.setReadOnlyEnabled(it) } },
                onUpdateFontScale = { scope.launch { securityPrefs.setFontScaleKey(it) } },
                onUpdateLanguage = { tag ->
                    scope.launch { securityPrefs.setLanguageTag(tag) }
                    onUpdateLanguageTag(tag)
                },
                onCompleteOnboarding = { scope.launch { securityPrefs.setOnboardingCompleted(true) } }
            )
        }
    }
}
