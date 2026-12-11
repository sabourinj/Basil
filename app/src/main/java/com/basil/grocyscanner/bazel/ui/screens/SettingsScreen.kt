package com.basil.grocyscanner.bazel.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.BuildConfig
import com.basil.grocyscanner.R
import com.basil.grocyscanner.bazel.ui.BazelUiState

@Composable
fun SettingsScreen(
    uiState: BazelUiState,
    onRefreshBackend: () -> Unit,
    onOpenScannerSettings: () -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onToggleExpiringAlerts: (Boolean) -> Unit,
    onChangeExpiringSoonDays: (Int) -> Unit,
    onToggleAutoLookup: (Boolean) -> Unit,
    onChangeGroceryThreshold: (Int) -> Unit,
    onChangeBatteryThreshold: (Int) -> Unit,
    onTriggerNotificationTest: () -> Unit,
    onTriggerExpiringNotificationTest: () -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Image(
                        painter = painterResource(R.drawable.basil_logo),
                        contentDescription = null,
                        modifier = Modifier.size(44.dp),
                    )
                    Column {
                        Text(
                            text = "Settings",
                            style = MaterialTheme.typography.headlineMedium,
                        )
                        Text(
                            text = "Basil v${BuildConfig.VERSION_NAME} · alerts, lookup & thresholds",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item {
                SettingsCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(Icons.Default.Dns, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Grocy Server", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = uiState.settings.grocyServerUrl.ifBlank { "Not connected" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onRefreshBackend,
                                enabled = !uiState.isRefreshingBackend,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_grocy_sync_button"),
                            ) {
                                if (uiState.isRefreshingBackend) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Sync Now")
                            }
                        }
                    }
                }
            }

            item {
                // Basil's own settings: Gemini, sounds, device location, transfer mode,
                // orientation, Home app and logout
                SettingsCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenScannerSettings),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Scanner & Device", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Gemini AI, sounds, device location, transfer mode, orientation, logout",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                    }
                }
            }
            item {
                SettingsCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text("Low-Stock Notifications", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Notify immediately when removing stock drops below threshold, plus 12h digest",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Switch(
                            checked = uiState.settings.notificationsEnabled,
                            onCheckedChange = onToggleNotifications,
                            modifier = Modifier.testTag("settings_notifications_switch"),
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onTriggerNotificationTest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_test_notification_button"),
                    ) {
                        Text("Check & Send Low-Stock Alert Now")
                    }
                }
            }

            item {
                SettingsCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                Icons.Default.Event,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                            )
                            Column {
                                Text("Expiring-Soon Alerts", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Send graphical alerts with product photos when items expire or are due soon",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Switch(
                            checked = uiState.settings.expiringAlertsEnabled,
                            onCheckedChange = onToggleExpiringAlerts,
                            modifier = Modifier.testTag("settings_expiring_alerts_switch"),
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    ThresholdRow(
                        label = "Warn Days Ahead",
                        value = uiState.settings.expiringSoonDays,
                        maxValue = 30,
                        valueSuffix = "d",
                        onDecrease = { onChangeExpiringSoonDays(uiState.settings.expiringSoonDays - 1) },
                        onIncrease = { onChangeExpiringSoonDays(uiState.settings.expiringSoonDays + 1) },
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onTriggerExpiringNotificationTest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_test_expiring_notification_button"),
                    ) {
                        Text("Check & Send Expiring Alert Now")
                    }
                }
            }

            item {
                SettingsCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(Icons.Default.TravelExplore, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text("Lookup Unknown Barcodes", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Query Open Food Facts, Open Products Facts & UPCitemdb when a barcode isn't in Bazel",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Switch(
                            checked = uiState.settings.autoLookupUnknownBarcodes,
                            onCheckedChange = onToggleAutoLookup,
                            modifier = Modifier.testTag("settings_lookup_switch"),
                        )
                    }
                }
            }

            item {
                SettingsCard {
                    Text("Default Low-Stock Thresholds", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(10.dp))
                    ThresholdRow(
                        label = "House · Groceries",
                        value = uiState.settings.defaultGroceryThreshold,
                        onDecrease = { onChangeGroceryThreshold(uiState.settings.defaultGroceryThreshold - 1) },
                        onIncrease = { onChangeGroceryThreshold(uiState.settings.defaultGroceryThreshold + 1) },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    ThresholdRow(
                        label = "Workshop · Batteries",
                        value = uiState.settings.defaultBatteryThreshold,
                        onDecrease = { onChangeBatteryThreshold(uiState.settings.defaultBatteryThreshold - 1) },
                        onIncrease = { onChangeBatteryThreshold(uiState.settings.defaultBatteryThreshold + 1) },
                    )
                }
            }

            item {
                SettingsCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Text("Automatic Categorization", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Basil inspects product titles, brands, chemistry codes (AA, AAA, 9V, CR2032, 18650, Li-Ion, tool packs) and grocery metadata (Dairy, Produce, Pantry, Beverages, Snacks, Frozen, Condiments) to automatically sort every new item into your House or Workshop.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                SettingsCard {
                    OutlinedButton(
                        onClick = onClearHistory,
                        enabled = uiState.recentScanEvents.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_clear_history_button"),
                    ) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Clear Scan Activity History (${uiState.recentScanEvents.size})")
                    }
                }
            }
        }
    }

}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            content()
        }
    }
}

@Composable
private fun ThresholdRow(
    label: String,
    value: Int,
    maxValue: Int = 50,
    valueSuffix: String = "",
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onDecrease,
                enabled = value > 1,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(Icons.Default.Remove, contentDescription = "Decrease $label")
            }
            Text(
                text = "$value$valueSuffix",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            )
            IconButton(
                onClick = onIncrease,
                enabled = value < maxValue,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(Icons.Default.Add, contentDescription = "Increase $label")
            }
        }
    }
}
