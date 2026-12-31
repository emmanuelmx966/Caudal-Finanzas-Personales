package com.caudal.emmanuelmx.ui.viewmodel

import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.caudal.emmanuelmx.data.CurrencyOption
import com.caudal.emmanuelmx.data.DateFormatPref
import com.caudal.emmanuelmx.data.DriveAuthOutcome
import com.caudal.emmanuelmx.data.DriveBackupFile
import com.caudal.emmanuelmx.data.ExportImportUtils
import com.caudal.emmanuelmx.data.FirstDayPref
import com.caudal.emmanuelmx.data.GoogleDriveBackupService
import com.caudal.emmanuelmx.data.ProfileRepository
import com.caudal.emmanuelmx.data.ThemeMode
import com.caudal.emmanuelmx.domain.EncryptedBackupCrypto
import com.caudal.emmanuelmx.domain.FxRatesSnapshot
import com.caudal.emmanuelmx.notifications.NotificationPreferences
import com.caudal.emmanuelmx.ui.FeedbackEvent
import com.caudal.emmanuelmx.ui.FinanceDashboardData
import com.caudal.emmanuelmx.ui.FinanceSessionState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

/**
 * Orchestrates user profile preferences, theme, locale formats, FX rate refreshes,
 * notification channels, AES-256-GCM encrypted Google Drive backups, and privacy actions.
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val sessionState: FinanceSessionState,
    private val profileRepository: ProfileRepository,
    private val driveBackupService: GoogleDriveBackupService
) : ViewModel() {

    val notificationPreferences: Flow<NotificationPreferences> = sessionState.notificationPreferences
    val fxSnapshot: StateFlow<FxRatesSnapshot> = sessionState.fxSnapshot
    val lastDriveBackupMillis: Flow<Long> = driveBackupService.lastDriveBackupMillis

    private val _driveBackups = MutableStateFlow<List<DriveBackupFile>>(emptyList())
    val driveBackups: StateFlow<List<DriveBackupFile>> = _driveBackups.asStateFlow()

    private val _isDriveBusy = MutableStateFlow(false)
    val isDriveBusy: StateFlow<Boolean> = _isDriveBusy.asStateFlow()

    fun refreshExchangeRates() {
        viewModelScope.launch {
            sessionState.refreshExchangeRates()
        }
    }

    fun updateNotificationPreferences(prefs: NotificationPreferences) {
        viewModelScope.launch {
            sessionState.updateNotificationPreferences(prefs)
        }
    }

    fun updateCurrency(currency: CurrencyOption) {
        val userId = sessionState.currentUserId()
        viewModelScope.launch {
            sessionState.runMutation("Moneda actualizada a ${currency.code}") {
                profileRepository.updateProfile(userId, currency = currency)
            }
        }
    }

    fun updateThemeMode(mode: ThemeMode) {
        val userId = sessionState.currentUserId()
        viewModelScope.launch {
            sessionState.runMutation {
                profileRepository.updateProfile(userId, themeMode = mode)
            }
        }
    }

    fun updateDateFormat(pref: DateFormatPref) {
        val userId = sessionState.currentUserId()
        viewModelScope.launch {
            sessionState.runMutation("Formato de fecha actualizado") {
                profileRepository.updateProfile(userId, dateFormat = pref)
            }
        }
    }

    fun updateFirstDay(pref: FirstDayPref) {
        val userId = sessionState.currentUserId()
        viewModelScope.launch {
            sessionState.runMutation("Primer día actualizado") {
                profileRepository.updateProfile(userId, firstDayOfWeek = pref)
            }
        }
    }

    fun updateSavingsGoalPct(pct: Long) {
        val userId = sessionState.currentUserId()
        viewModelScope.launch {
            sessionState.runMutation("Meta de ahorro mensual: $pct%") {
                profileRepository.updateProfile(userId, savingsGoalPct = pct)
            }
        }
    }

    fun updateDisplayName(name: String) {
        val userId = sessionState.currentUserId()
        viewModelScope.launch {
            sessionState.runMutation("Nombre actualizado") {
                profileRepository.updateProfile(userId, displayName = name)
            }
        }
    }

    fun deleteAllUserData() {
        val userId = sessionState.currentUserId()
        viewModelScope.launch {
            sessionState.runMutation("Cuenta y registros desactivados permanentemente") {
                profileRepository.deleteAllUserData(userId)
            }
        }
    }

    fun authorizeDrive(
        activity: Activity,
        onNeedsResolution: (PendingIntent) -> Unit,
        onAuthorized: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isDriveBusy.value = true
            try {
                driveBackupService.authorizeDriveAppData(activity)
                    .onSuccess { outcome ->
                        when (outcome) {
                            is DriveAuthOutcome.Authorized -> onAuthorized(outcome.accessToken)
                            is DriveAuthOutcome.NeedsResolution -> onNeedsResolution(outcome.pendingIntent)
                        }
                    }
                    .onFailure { err ->
                        sessionState.emitEvent(
                            FeedbackEvent.Message(err.localizedMessage ?: "No se pudo conectar con Google Drive.")
                        )
                    }
            } finally {
                _isDriveBusy.value = false
            }
        }
    }

    fun extractDriveTokenFromIntent(activity: Activity, data: Intent?): String? {
        return driveBackupService.extractTokenFromIntent(activity, data)
            .onFailure { err ->
                viewModelScope.launch {
                    sessionState.emitEvent(FeedbackEvent.Message(err.localizedMessage ?: "Autorización cancelada."))
                }
            }
            .getOrNull()
    }

    fun uploadEncryptedBackupToDrive(
        accessToken: String,
        data: FinanceDashboardData,
        passphrase: String
    ) {
        viewModelScope.launch {
            _isDriveBusy.value = true
            try {
                // PBKDF2 with 310k iterations + full-data serialization must run
                // off the main thread.
                val encrypted = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val plainJson = ExportImportUtils.buildFullBackupJsonString(data)
                    EncryptedBackupCrypto.encrypt(plainJson, passphrase)
                }.getOrElse { err ->
                    sessionState.emitEvent(FeedbackEvent.Message(err.localizedMessage ?: "Contraseña inválida."))
                    return@launch
                }
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                val fileName = "caudal_backup_$stamp.caudal"
                driveBackupService.uploadEncryptedBackup(accessToken, fileName, encrypted)
                    .onSuccess { file ->
                        sessionState.emitEvent(
                            FeedbackEvent.Message("Respaldo cifrado guardado en Drive (${file.name})", haptic = true)
                        )
                    }
                    .onFailure { err ->
                        sessionState.emitEvent(
                            FeedbackEvent.Message(err.localizedMessage ?: "Error al subir respaldo a Google Drive.")
                        )
                    }
            } finally {
                _isDriveBusy.value = false
            }
        }
    }

    fun loadDriveBackups(accessToken: String) {
        viewModelScope.launch {
            _isDriveBusy.value = true
            try {
                driveBackupService.listBackups(accessToken)
                    .onSuccess { files -> _driveBackups.value = files }
                    .onFailure { err ->
                        sessionState.emitEvent(
                            FeedbackEvent.Message(err.localizedMessage ?: "No se pudieron listar respaldos en Drive.")
                        )
                    }
            } finally {
                _isDriveBusy.value = false
            }
        }
    }

    fun restoreFromDriveBackup(
        accessToken: String,
        fileId: String,
        passphrase: String
    ) {
        val userId = sessionState.currentUserId()
        viewModelScope.launch {
            _isDriveBusy.value = true
            try {
                val envelope = driveBackupService.downloadBackup(accessToken, fileId).getOrElse { err ->
                    sessionState.emitEvent(FeedbackEvent.Message(err.localizedMessage ?: "Error descargando de Drive."))
                    return@launch
                }
                restoreEncryptedEnvelope(userId, envelope, passphrase)
            } finally {
                _isDriveBusy.value = false
            }
        }
    }

    fun restoreFromLocalEncryptedEnvelope(
        envelopeJson: String,
        passphrase: String
    ) {
        val userId = sessionState.currentUserId()
        viewModelScope.launch {
            _isDriveBusy.value = true
            try {
                restoreEncryptedEnvelope(userId, envelopeJson, passphrase)
            } finally {
                _isDriveBusy.value = false
            }
        }
    }

    private suspend fun restoreEncryptedEnvelope(
        userId: String,
        envelopeJson: String,
        passphrase: String
    ) {
        val plain = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            EncryptedBackupCrypto.decrypt(envelopeJson, passphrase)
        }.getOrElse { err ->
            sessionState.emitEvent(FeedbackEvent.Message(err.localizedMessage ?: "No se pudo descifrar el respaldo."))
            return
        }
        profileRepository.restoreBackupJson(userId, plain)
            .onSuccess { count ->
                val msg = if (count > 0) "Respaldo restaurado ($count registros recuperados)" else "Respaldo verificado (sin registros nuevos)"
                sessionState.emitEvent(FeedbackEvent.Message(msg, haptic = true))
            }
            .onFailure { err ->
                sessionState.emitEvent(FeedbackEvent.Message(err.localizedMessage ?: "Error al restaurar datos."))
            }
    }
}
