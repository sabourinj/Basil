package com.basil.grocyscanner.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.basilSettingsStore: DataStore<Preferences> by preferencesDataStore(name = "basil_settings")

// Basil is Grocy only; the mode is kept so the tab screens' checks read as before
enum class DatabaseBackendMode {
    GROCY,
}

/** Who looks up a barcode Grocy doesn't know yet. */
enum class UnknownBarcodeLookup(val label: String) {
    // Nobody: a new product is added by hand
    OFF("No"),
    // Grocy's own barcode lookup plugin, which also creates the product
    GROCY("Grocy"),
    // Basil asks Open Food Facts, Open Products Facts and UPCitemdb itself
    BASIL("Basil"),
}

data class BasilSettings(
    val notificationsEnabled: Boolean = true,
    val expiringAlertsEnabled: Boolean = true,
    val expiringSoonDays: Int = 5,
    val unknownBarcodeLookup: UnknownBarcodeLookup = UnknownBarcodeLookup.GROCY,
    val backendMode: DatabaseBackendMode = DatabaseBackendMode.GROCY,
    val grocyServerUrl: String = "",
    val grocyApiKey: String = "",
) {
    val isGrocyConfigured: Boolean
        get() = grocyServerUrl.isNotBlank() && grocyApiKey.isNotBlank()
}

class SettingsDataStore(private val context: Context) {
    private object Keys {
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val EXPIRING_ALERTS_ENABLED = booleanPreferencesKey("expiring_alerts_enabled")
        val EXPIRING_SOON_DAYS = intPreferencesKey("expiring_soon_days")
        // The old on/off switch: read only to carry an "off" over
        val AUTO_LOOKUP_UNKNOWN = booleanPreferencesKey("auto_lookup_unknown")
        val UNKNOWN_BARCODE_LOOKUP = stringPreferencesKey("unknown_barcode_lookup")
        val BACKEND_MODE = stringPreferencesKey("database_backend_mode")
        val GROCY_SERVER_URL = stringPreferencesKey("grocy_server_url")
        val GROCY_API_KEY = stringPreferencesKey("grocy_api_key")
    }

    val settingsFlow: Flow<BasilSettings> = context.basilSettingsStore.data.map { prefs ->
        val serverUrl = prefs[Keys.GROCY_SERVER_URL].orEmpty()
        val apiKey = prefs[Keys.GROCY_API_KEY].orEmpty()

        BasilSettings(
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            expiringAlertsEnabled = prefs[Keys.EXPIRING_ALERTS_ENABLED] ?: true,
            expiringSoonDays = (prefs[Keys.EXPIRING_SOON_DAYS] ?: 5).coerceIn(1, 30),
            unknownBarcodeLookup = prefs[Keys.UNKNOWN_BARCODE_LOOKUP]
                ?.let { saved -> UnknownBarcodeLookup.entries.firstOrNull { it.name == saved } }
                ?: if (prefs[Keys.AUTO_LOOKUP_UNKNOWN] == false) UnknownBarcodeLookup.OFF else UnknownBarcodeLookup.GROCY,
            backendMode = DatabaseBackendMode.GROCY,
            grocyServerUrl = serverUrl,
            grocyApiKey = apiKey,
        )
    }

    suspend fun getCurrentSettings(): BasilSettings = settingsFlow.first()

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.basilSettingsStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setExpiringAlertsEnabled(enabled: Boolean) {
        context.basilSettingsStore.edit { it[Keys.EXPIRING_ALERTS_ENABLED] = enabled }
    }

    suspend fun setExpiringSoonDays(days: Int) {
        context.basilSettingsStore.edit { it[Keys.EXPIRING_SOON_DAYS] = days.coerceIn(1, 30) }
    }

    suspend fun setUnknownBarcodeLookup(lookup: UnknownBarcodeLookup) {
        context.basilSettingsStore.edit { it[Keys.UNKNOWN_BARCODE_LOOKUP] = lookup.name }
    }

    suspend fun setBackendMode(mode: DatabaseBackendMode) {
        context.basilSettingsStore.edit { it[Keys.BACKEND_MODE] = mode.name }
    }

    suspend fun saveGrocyConfig(
        serverUrl: String,
        apiKey: String,
        switchToGrocy: Boolean = true,
    ) {
        context.basilSettingsStore.edit { prefs ->
            prefs[Keys.GROCY_SERVER_URL] = serverUrl.trim()
            prefs[Keys.GROCY_API_KEY] = apiKey.trim()
            if (switchToGrocy) {
                prefs[Keys.BACKEND_MODE] = DatabaseBackendMode.GROCY.name
            }
        }
    }

    suspend fun clearGrocyConfig() {
        context.basilSettingsStore.edit { prefs ->
            prefs.remove(Keys.BACKEND_MODE)
            prefs.remove(Keys.GROCY_SERVER_URL)
            prefs.remove(Keys.GROCY_API_KEY)
        }
    }
}
