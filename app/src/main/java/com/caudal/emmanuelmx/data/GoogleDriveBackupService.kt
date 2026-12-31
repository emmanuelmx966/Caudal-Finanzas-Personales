package com.caudal.emmanuelmx.data

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

private val Context.driveBackupDataStore: DataStore<Preferences> by preferencesDataStore(name = "caudal_drive_meta")

data class DriveBackupFile(
    val id: String,
    val name: String,
    val modifiedTime: String,
    val sizeBytes: Long
)

sealed interface DriveAuthOutcome {
    data class Authorized(val accessToken: String) : DriveAuthOutcome
    data class NeedsResolution(val pendingIntent: PendingIntent) : DriveAuthOutcome
}

/**
 * Uploads, lists, and restores AES-256-GCM encrypted backups in the user's private
 * Google Drive `appDataFolder` via Identity AuthorizationClient + Drive REST API v3.
 */
class GoogleDriveBackupService(
    private val context: Context,
    private val httpClient: OkHttpClient = defaultClient()
) {
    private val keyLastBackupMillis = longPreferencesKey("last_drive_backup_millis")

    val lastDriveBackupMillis: Flow<Long> = context.driveBackupDataStore.data.map { prefs ->
        prefs[keyLastBackupMillis] ?: 0L
    }

    suspend fun authorizeDriveAppData(activity: Activity): Result<DriveAuthOutcome> = runCatching {
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(SCOPE_DRIVE_APPDATA)))
            .build()
        val result = Identity.getAuthorizationClient(activity).authorize(request).await()
        if (result.hasResolution()) {
            val pi = result.pendingIntent
                ?: error("No se recibió confirmación para autorizar Google Drive.")
            DriveAuthOutcome.NeedsResolution(pi)
        } else {
            val token = result.accessToken?.takeIf { it.isNotBlank() }
                ?: error("No se pudo obtener el token de acceso para Google Drive.")
            DriveAuthOutcome.Authorized(token)
        }
    }

    fun extractTokenFromIntent(activity: Activity, data: Intent?): Result<String> = runCatching {
        val authResult = Identity.getAuthorizationClient(activity).getAuthorizationResultFromIntent(data)
        authResult.accessToken?.takeIf { it.isNotBlank() }
            ?: error("Autorización de Google Drive cancelada.")
    }

    suspend fun uploadEncryptedBackup(
        accessToken: String,
        fileName: String,
        encryptedEnvelopeJson: String
    ): Result<DriveBackupFile> = withContext(Dispatchers.IO) {
        runCatching {
            val boundary = "caudal_${UUID.randomUUID().toString().replace("-", "")}"
            val metadataJson = JSONObject()
                .put("name", fileName)
                .put("parents", org.json.JSONArray().put("appDataFolder"))
                .toString()

            val multipartBody = buildString {
                append("--").append(boundary).append("\r\n")
                append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                append(metadataJson).append("\r\n")
                append("--").append(boundary).append("\r\n")
                append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                append(encryptedEnvelopeJson).append("\r\n")
                append("--").append(boundary).append("--")
            }

            val req = Request.Builder()
                .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,modifiedTime,size")
                .addHeader("Authorization", "Bearer $accessToken")
                .post(multipartBody.toRequestBody("multipart/related; boundary=$boundary".toMediaType()))
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    error("Error Drive (${resp.code}): ${raw.take(180)}")
                }
                val json = JSONObject(raw)
                val uploaded = DriveBackupFile(
                    id = json.getString("id"),
                    name = json.optString("name", fileName),
                    modifiedTime = json.optString("modifiedTime"),
                    sizeBytes = json.optString("size").toLongOrNull() ?: encryptedEnvelopeJson.length.toLong()
                )
                context.driveBackupDataStore.edit { prefs ->
                    prefs[keyLastBackupMillis] = System.currentTimeMillis()
                }
                uploaded
            }
        }
    }

    suspend fun listBackups(accessToken: String): Result<List<DriveBackupFile>> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://www.googleapis.com/drive/v3/files" +
                "?spaces=appDataFolder" +
                "&fields=files(id,name,modifiedTime,size)" +
                "&orderBy=modifiedTime%20desc" +
                "&pageSize=15"
            val req = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer $accessToken")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    error("Error al listar respaldos en Drive (${resp.code}).")
                }
                val arr = JSONObject(raw).optJSONArray("files") ?: return@use emptyList()
                buildList {
                    for (i in 0 until arr.length()) {
                        val f = arr.getJSONObject(i)
                        add(
                            DriveBackupFile(
                                id = f.getString("id"),
                                name = f.optString("name"),
                                modifiedTime = f.optString("modifiedTime"),
                                sizeBytes = f.optString("size").toLongOrNull() ?: 0L
                            )
                        )
                    }
                }
            }
        }
    }

    suspend fun downloadBackup(accessToken: String, fileId: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files/$fileId?alt=media")
                .addHeader("Authorization", "Bearer $accessToken")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("No se pudo descargar el respaldo desde Drive (${resp.code}).")
                }
                // Fail fast on declared size, then stream with a hard cap so a
                // corrupt/oversized Drive file cannot exhaust app memory.
                resp.header("Content-Length")?.toLongOrNull()?.let { declared ->
                    require(declared <= MAX_BACKUP_BYTES) {
                        "El respaldo en Drive supera el tamaño máximo soportado."
                    }
                }
                val body = resp.body ?: error("Respuesta vacía de Google Drive.")
                val buffer = okio.Buffer()
                body.source().use { source ->
                    var total = 0L
                    while (true) {
                        val read = source.read(buffer, 64L * 1024L)
                        if (read == -1L) break
                        total += read
                        require(total <= MAX_BACKUP_BYTES) {
                            "El respaldo en Drive supera el tamaño máximo soportado."
                        }
                    }
                }
                buffer.readUtf8()
            }
        }
    }

    companion object {
        const val SCOPE_DRIVE_APPDATA = "https://www.googleapis.com/auth/drive.appdata"

        /** Hard cap for downloadable encrypted backups (32 MiB). */
        const val MAX_BACKUP_BYTES: Long = 32L * 1024L * 1024L

        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .build()
    }
}
