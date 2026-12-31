package com.caudal.emmanuelmx.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.caudal.emmanuelmx.domain.CurrencyConversionEngine
import com.caudal.emmanuelmx.domain.FxRatesSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

private val Context.fxDataStore: DataStore<Preferences> by preferencesDataStore(name = "caudal_fx_rates")

/**
 * Fetches real live FX rates over HTTPS (zero-API-key public endpoints) and caches them
 * in Jetpack DataStore with a 24h TTL. Never fabricates hardcoded exchange rates when offline.
 */
class ExchangeRateStore(
    private val context: Context,
    private val httpClient: OkHttpClient = defaultClient()
) {
    private val keyRatesJson = stringPreferencesKey("usd_rates_json")
    private val keyUpdatedAt = longPreferencesKey("updated_at_millis")
    private val keyProvider = stringPreferencesKey("provider_name")

    private val _snapshot = MutableStateFlow(FxRatesSnapshot())
    val snapshot: StateFlow<FxRatesSnapshot> = _snapshot.asStateFlow()

    val cachedSnapshotFlow: Flow<FxRatesSnapshot> = context.fxDataStore.data.map { prefs ->
        val rates = CurrencyConversionEngine.decodeRatesMap(prefs[keyRatesJson].orEmpty())
        val updatedAt = prefs[keyUpdatedAt] ?: 0L
        val provider = prefs[keyProvider].orEmpty()
        if (rates.isNotEmpty()) {
            FxRatesSnapshot(
                baseCurrency = "USD",
                usdRates = rates,
                updatedAtMillis = updatedAt,
                source = if (provider.isBlank()) "CACHE" else provider
            )
        } else {
            FxRatesSnapshot()
        }
    }

    suspend fun loadCached() {
        val cached = cachedSnapshotFlow.first()
        if (cached.hasRates) {
            _snapshot.value = cached
        }
    }

    suspend fun refreshIfStale(nowMillis: Long = System.currentTimeMillis()): Result<FxRatesSnapshot> {
        loadCached()
        val current = _snapshot.value
        val age = nowMillis - current.updatedAtMillis
        if (current.hasRates && age in 0L..CACHE_TTL_MILLIS) {
            return Result.success(current)
        }
        return forceRefresh(nowMillis)
    }

    suspend fun forceRefresh(nowMillis: Long = System.currentTimeMillis()): Result<FxRatesSnapshot> =
        withContext(Dispatchers.IO) {
            val endpoints = listOf(
                "open.er-api.com" to "https://open.er-api.com/v6/latest/USD",
                "frankfurter.dev" to "https://api.frankfurter.dev/v1/latest?base=USD"
            )
            var lastFailure: Throwable? = null
            for ((providerName, url) in endpoints) {
                val parsed = runCatching {
                    val req = Request.Builder().url(url).get().build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            error("HTTP ${resp.code}")
                        }
                        val body = resp.body?.string().orEmpty()
                        CurrencyConversionEngine.parseFxRatesJson(body)
                    }
                }.onFailure { lastFailure = it }.getOrNull()

                if (parsed != null && parsed.isNotEmpty()) {
                    val liveSnap = FxRatesSnapshot(
                        baseCurrency = "USD",
                        usdRates = parsed,
                        updatedAtMillis = nowMillis,
                        source = "LIVE ($providerName)",
                        lastError = null
                    )
                    context.fxDataStore.edit { prefs ->
                        prefs[keyRatesJson] = CurrencyConversionEngine.encodeRatesMap(parsed)
                        prefs[keyUpdatedAt] = nowMillis
                        prefs[keyProvider] = liveSnap.source
                    }
                    _snapshot.value = liveSnap
                    return@withContext Result.success(liveSnap)
                }
            }

            // Preserve any previously cached rates with explicit error note; never invent fake numbers.
            val fallbackCached = cachedSnapshotFlow.first()
            val errorMsg = lastFailure?.localizedMessage ?: "No se pudieron obtener tipos de cambio en línea."
            if (fallbackCached.hasRates) {
                val stale = fallbackCached.copy(source = "CACHE", lastError = errorMsg)
                _snapshot.value = stale
                return@withContext Result.failure(IllegalStateException(errorMsg))
            }
            val unavailable = FxRatesSnapshot(source = "UNAVAILABLE", lastError = errorMsg)
            _snapshot.value = unavailable
            Result.failure(IllegalStateException(errorMsg))
        }

    companion object {
        const val CACHE_TTL_MILLIS = 24L * 60L * 60L * 1000L

        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}
