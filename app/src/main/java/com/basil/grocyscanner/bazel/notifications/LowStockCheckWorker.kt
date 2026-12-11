package com.basil.grocyscanner.bazel.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.basil.grocyscanner.R
import com.basil.grocyscanner.bazel.data.local.BazelSettings
import com.basil.grocyscanner.bazel.data.local.DatabaseBackendMode
import com.basil.grocyscanner.bazel.data.local.SettingsDataStore
import com.basil.grocyscanner.bazel.data.remote.GrocyClientFactory
import com.basil.grocyscanner.bazel.data.remote.GrocyMapper
import com.basil.grocyscanner.bazel.domain.model.ExpirationHelper
import com.basil.grocyscanner.bazel.domain.model.InventoryItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.util.concurrent.TimeUnit

class LowStockCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val settings = SettingsDataStore(applicationContext).getCurrentSettings()
        if (!settings.notificationsEnabled && !settings.expiringAlertsEnabled) {
            return Result.success()
        }

        return checkGrocyAlerts(settings)
    }

    private suspend fun checkGrocyAlerts(settings: BazelSettings): Result {
        if (!settings.isGrocyConfigured) return Result.success()
        return try {
            val api = GrocyClientFactory.create(settings.grocyServerUrl, settings.grocyApiKey)
            val items = coroutineScope {
                val stockDeferred = async { api.getCurrentStock() }
                val productsDeferred = async { api.getProducts() }
                val locationsDeferred = async { api.getLocations() }
                val groupsDeferred = async { api.getProductGroups() }
                val unitsDeferred = async { api.getQuantityUnits() }
                val barcodesDeferred = async { api.getProductBarcodes() }

                val stock = stockDeferred.await()
                val products = productsDeferred.await()
                val locations = locationsDeferred.await()
                val groups = groupsDeferred.await()
                val units = unitsDeferred.await()
                val barcodes = barcodesDeferred.await()

                val locationStockEntries = locations
                    .filter { it.id > 0 }
                    .map { loc ->
                        async {
                            runCatching {
                                api.getLocationStockEntries(loc.id).map { entry ->
                                    if ((entry.locationId ?: 0) <= 0) {
                                        entry.copy(locationId = loc.id)
                                    } else {
                                        entry
                                    }
                                }
                            }.getOrElse { emptyList() }
                        }
                    }
                    .awaitAll()
                    .flatten()

                GrocyMapper.toDomainItems(
                    products = products,
                    stockEntries = stock,
                    locations = locations,
                    productGroups = groups,
                    quantityUnits = units,
                    productBarcodes = barcodes,
                    settings = settings,
                    locationStockEntries = locationStockEntries,
                )
            }

            dispatchAlerts(items, settings)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.retry()
        }
    }

    private suspend fun dispatchAlerts(items: List<InventoryItem>, settings: BazelSettings) {
        val notifier = LowStockNotifier(applicationContext)
        if (settings.notificationsEnabled) {
            val lowItems = items.filter { it.isLowStock }.distinctBy { it.productKey }
            if (lowItems.isNotEmpty()) {
                notifier.notifyLowStockSummary(lowItems)
            }
        }
        if (settings.expiringAlertsEnabled) {
            val expiringItems = items.filter {
                ExpirationHelper.isExpiringSoon(it, settings.expiringSoonDays)
            }
            if (expiringItems.isNotEmpty()) {
                notifier.notifyExpiringSoonSummary(expiringItems, settings.expiringSoonDays)
            }
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "bazel_low_stock_periodic_check"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<LowStockCheckWorker>(
                repeatInterval = 12,
                repeatIntervalTimeUnit = TimeUnit.HOURS,
            ).build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
