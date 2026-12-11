package com.basil.grocyscanner.bazel.data.local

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

private val Context.bazelSettingsStore: DataStore<Preferences> by preferencesDataStore(name = "bazel_settings")

// Basil's Bazel UI is Grocy only; the mode is kept so Bazel's screens read as before
enum class DatabaseBackendMode {
    GROCY,
}

data class BazelSettings(
    val notificationsEnabled: Boolean = true,
    val expiringAlertsEnabled: Boolean = true,
    val expiringSoonDays: Int = 5,
    val defaultGroceryThreshold: Int = 2,
    val defaultBatteryThreshold: Int = 4,
    val autoLookupUnknownBarcodes: Boolean = true,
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
        val DEFAULT_GROCERY_THRESHOLD = intPreferencesKey("default_grocery_threshold")
        val DEFAULT_BATTERY_THRESHOLD = intPreferencesKey("default_battery_threshold")
        val AUTO_LOOKUP_UNKNOWN = booleanPreferencesKey("auto_lookup_unknown")
        val BACKEND_MODE = stringPreferencesKey("database_backend_mode")
        val GROCY_SERVER_URL = stringPreferencesKey("grocy_server_url")
        val GROCY_API_KEY = stringPreferencesKey("grocy_api_key")
    }

    val settingsFlow: Flow<BazelSettings> = context.bazelSettingsStore.data.map { prefs ->
        val serverUrl = prefs[Keys.GROCY_SERVER_URL].orEmpty()
        val apiKey = prefs[Keys.GROCY_API_KEY].orEmpty()

        BazelSettings(
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            expiringAlertsEnabled = prefs[Keys.EXPIRING_ALERTS_ENABLED] ?: true,
            expiringSoonDays = (prefs[Keys.EXPIRING_SOON_DAYS] ?: 5).coerceIn(1, 30),
            defaultGroceryThreshold = prefs[Keys.DEFAULT_GROCERY_THRESHOLD] ?: 2,
            defaultBatteryThreshold = prefs[Keys.DEFAULT_BATTERY_THRESHOLD] ?: 4,
            autoLookupUnknownBarcodes = prefs[Keys.AUTO_LOOKUP_UNKNOWN] ?: true,
            backendMode = DatabaseBackendMode.GROCY,
            grocyServerUrl = serverUrl,
            grocyApiKey = apiKey,
        )
    }

    suspend fun getCurrentSettings(): BazelSettings = settingsFlow.first()

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.bazelSettingsStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setExpiringAlertsEnabled(enabled: Boolean) {
        context.bazelSettingsStore.edit { it[Keys.EXPIRING_ALERTS_ENABLED] = enabled }
    }

    suspend fun setExpiringSoonDays(days: Int) {
        context.bazelSettingsStore.edit { it[Keys.EXPIRING_SOON_DAYS] = days.coerceIn(1, 30) }
    }

    suspend fun setDefaultGroceryThreshold(threshold: Int) {
        context.bazelSettingsStore.edit { it[Keys.DEFAULT_GROCERY_THRESHOLD] = threshold.coerceIn(1, 50) }
    }

    suspend fun setDefaultBatteryThreshold(threshold: Int) {
        context.bazelSettingsStore.edit { it[Keys.DEFAULT_BATTERY_THRESHOLD] = threshold.coerceIn(1, 50) }
    }

    suspend fun setAutoLookupUnknown(enabled: Boolean) {
        context.bazelSettingsStore.edit { it[Keys.AUTO_LOOKUP_UNKNOWN] = enabled }
    }

    suspend fun setBackendMode(mode: DatabaseBackendMode) {
        context.bazelSettingsStore.edit { it[Keys.BACKEND_MODE] = mode.name }
    }

    suspend fun saveGrocyConfig(
        serverUrl: String,
        apiKey: String,
        switchToGrocy: Boolean = true,
    ) {
        context.bazelSettingsStore.edit { prefs ->
            prefs[Keys.GROCY_SERVER_URL] = serverUrl.trim()
            prefs[Keys.GROCY_API_KEY] = apiKey.trim()
            if (switchToGrocy) {
                prefs[Keys.BACKEND_MODE] = DatabaseBackendMode.GROCY.name
            }
        }
    }

    suspend fun clearGrocyConfig() {
        context.bazelSettingsStore.edit { prefs ->
            prefs.remove(Keys.BACKEND_MODE)
            prefs.remove(Keys.GROCY_SERVER_URL)
            prefs.remove(Keys.GROCY_API_KEY)
        }
    }
}
