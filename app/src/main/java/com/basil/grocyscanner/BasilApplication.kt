package com.basil.grocyscanner

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.basil.grocyscanner.data.local.SettingsDataStore
import com.basil.grocyscanner.data.remote.BarcodeLookupRepository
import com.basil.grocyscanner.data.remote.GrocyUrlValidator
import com.basil.grocyscanner.data.repository.InventoryRepository
import com.basil.grocyscanner.notifications.LowStockCheckWorker
import com.basil.grocyscanner.notifications.LowStockNotifier
import com.basil.grocyscanner.data.local.BasilSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Holds what the Scan, Stock, Plan and Shop screens and the alerts share. The Grocy server
 * and key still come from Basil's own setup; [syncGrocyConnection] copies them over.
 */
class BasilApplication : Application(), ImageLoaderFactory {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Read by the image loader on every request, so kept in memory
    @Volatile private var latestSettings: BasilSettings? = null

    val settingsStore: SettingsDataStore by lazy { SettingsDataStore(this) }
    val lowStockNotifier: LowStockNotifier by lazy { LowStockNotifier(this) }
    private val lookupRepository: BarcodeLookupRepository by lazy { BarcodeLookupRepository() }

    val inventoryRepository: InventoryRepository by lazy {
        InventoryRepository(
            lookupRepository = lookupRepository,
            settingsStore = settingsStore,
            lowStockNotifier = lowStockNotifier,
            // Grocy's last replies, so the tabs open showing something
            cacheDir = java.io.File(cacheDir, "grocy"),
        )
    }

    override fun onCreate() {
        super.onCreate()
        lowStockNotifier.ensureChannel()
        appScope.launch { settingsStore.settingsFlow.collect { latestSettings = it } }
    }

    /** Points the tab screens at the Grocy server Basil was set up with. */
    suspend fun syncGrocyConnection(url: String, apiKey: String) {
        val normalized = (GrocyUrlValidator.validateAndNormalize(url) as? GrocyUrlValidator.ValidationResult.Valid)
            ?.normalizedBaseUrl ?: return
        val current = settingsStore.getCurrentSettings()
        if (current.grocyServerUrl != normalized || current.grocyApiKey != apiKey.trim()) {
            settingsStore.saveGrocyConfig(serverUrl = normalized, apiKey = apiKey)
        }
        LowStockCheckWorker.schedule(this)
    }

    /** Logout: forget the server, so the next one connected starts clean. */
    suspend fun clearGrocyConnection() {
        settingsStore.clearGrocyConfig()
    }

    // Grocy serves product pictures only with the API key. The scanner's screens add the
    // header themselves; this covers the tab screens and notifications too.
    override fun newImageLoader(): ImageLoader {
        val imageClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val request = chain.request()
                val settings = latestSettings
                val apiKey = settings?.grocyApiKey?.trim().orEmpty()
                // Stored already normalized (see syncGrocyConnection)
                val baseUrl = settings?.grocyServerUrl?.takeIf { it.isNotBlank() }?.toHttpUrlOrNull()
                val isGrocyRequest = baseUrl != null && apiKey.isNotEmpty() &&
                    request.header("GROCY-API-KEY") == null &&
                    request.url.scheme == baseUrl.scheme &&
                    request.url.host.equals(baseUrl.host, ignoreCase = true) &&
                    request.url.port == baseUrl.port &&
                    request.url.encodedPath.startsWith(baseUrl.encodedPath)
                chain.proceed(
                    if (isGrocyRequest) request.newBuilder().header("GROCY-API-KEY", apiKey).build() else request
                )
            }
            .build()

        return ImageLoader.Builder(this)
            .okHttpClient(imageClient)
            .crossfade(true)
            .build()
    }
}
