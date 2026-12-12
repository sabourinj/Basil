package com.basil.grocyscanner.ui.screens

import com.basil.grocyscanner.ui.components.ChoiceChips
import com.basil.grocyscanner.ui.components.ChoiceChip
import com.basil.grocyscanner.data.local.UnknownBarcodeLookup
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.BuildConfig
import com.basil.grocyscanner.R
import androidx.compose.ui.res.painterResource
import com.basil.grocyscanner.ScreenOrientation
import com.basil.grocyscanner.ScreenTimeout
import com.basil.grocyscanner.ui.components.FitText
import com.basil.grocyscanner.ui.BasilUiState
import com.basil.grocyscanner.data.GeminiModelOption
import com.basil.grocyscanner.data.GrocyLocation
import com.basil.grocyscanner.ui.DeviceLocationPicker
import com.basil.grocyscanner.ui.GeminiModelPicker
import com.basil.grocyscanner.ui.OpenSourceLicensesDialog
import com.basil.grocyscanner.ui.modelLabel

/**
 * Basil's own scanner and device settings, kept in SecurePrefs by MainActivity.
 * Built there and handed to the Settings tab, so every setting lives on one screen.
 */
class DeviceSettings(
    val isAiEnabled: Boolean,
    val onToggleAi: (Boolean) -> Unit,
    val geminiModel: String,
    val onGeminiModelChange: (String) -> Unit,
    // A Gemini key is saved on this device, whether or not AI is switched on
    val hasGeminiKey: Boolean,
    val onForgetGeminiKey: () -> Unit,
    val loadGeminiModels: suspend () -> List<GeminiModelOption>,
    val resetDurationSeconds: Int,
    val onResetDurationChange: (Int) -> Unit,
    val isSoundEnabled: Boolean,
    val onToggleSound: (Boolean) -> Unit,
    val isVibrationEnabled: Boolean,
    val onToggleVibration: (Boolean) -> Unit,
    // Null hides the switch (hardware scanner devices)
    val isVolumeScanEnabled: Boolean?,
    val onToggleVolumeScan: (Boolean) -> Unit,
    // Camera or a hardware/keyboard scanner; null on devices without a camera
    val useCamera: Boolean?,
    val onUseCameraChange: (Boolean) -> Unit,
    val screenOrientation: ScreenOrientation,
    val onScreenOrientationChange: (ScreenOrientation) -> Unit,
    // The last few characters of the API key this device uses, and the Grocy user it
    // belongs to: Grocy keeps settings like new-product presets per user
    val apiKeyEnding: String?,
    val apiKeyUser: String?,
    val screenTimeout: ScreenTimeout,
    val onScreenTimeoutChange: (ScreenTimeout) -> Unit,
    // A dedicated scanner (PDA): only the Scan screen, without the tab bar
    val isScanOnly: Boolean,
    val onToggleScanOnly: (Boolean) -> Unit,
    val locations: List<GrocyLocation>,
    // Null id is "Item defaults"; the name is what was saved, for showing a location
    // that has since been deleted in Grocy
    val deviceLocationId: Int?,
    val deviceLocationName: String?,
    val onDeviceLocationChange: (GrocyLocation?) -> Unit,
    val onStartBatchMove: (Int, String) -> Unit,
    // Basil is Android's Home app (kiosk); offers the way back out
    val isDefaultHome: Boolean,
    val onOpenAndroidSettings: () -> Unit,
    val onChangeHomeApp: () -> Unit,
    val onLogout: () -> Unit,
)


@Composable
fun SettingsScreen(
    uiState: BasilUiState,
    device: DeviceSettings,
    onRefreshBackend: () -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onToggleExpiringAlerts: (Boolean) -> Unit,
    onChangeExpiringSoonDays: (Int) -> Unit,
    onUnknownLookupChange: (UnknownBarcodeLookup) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showModelPicker by remember { mutableStateOf(false) }
    var showDeviceLocationPicker by remember { mutableStateOf(false) }
    var showScreenTimeoutPicker by remember { mutableStateOf(false) }
    var showLicenses by remember { mutableStateOf(false) }
    var confirmDisconnect by remember { mutableStateOf(false) }
    var confirmForgetGemini by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Scanning: how barcodes come in, and what a scan does with them
            item { SectionLabel("Scanning") }
            item {
                SettingsCard {
                    device.useCamera?.let { useCamera ->
                        ScannerChoiceRow(useCamera, device.onUseCameraChange)
                        RowDivider()
                    }
                    SwitchRow(
                        icon = Icons.Default.Apps,
                        title = "Scan only",
                        subtitle = "For a dedicated scanner: just the Scan screen, with no tab bar. Settings stays behind the gear.",
                        checked = device.isScanOnly,
                        onCheckedChange = device.onToggleScanOnly,
                        testTag = "settings_scan_only_switch",
                    )
                    RowDivider()
                    val deviceLocation = device.deviceLocationId?.let { id -> device.locations.find { it.id == id } }
                    val locationMissing = device.deviceLocationId != null && deviceLocation == null && device.locations.isNotEmpty()
                    ValueRow(
                        icon = Icons.Default.Place,
                        title = "Device location",
                        subtitle = if (locationMissing) {
                            "No longer in Grocy; using item defaults"
                        } else {
                            "Purchases go here, and consumes take from here first"
                        },
                        subtitleColor = if (locationMissing) MaterialTheme.colorScheme.error else null,
                        value = when {
                            device.deviceLocationId == null -> "Item defaults"
                            deviceLocation != null -> deviceLocation.name
                            else -> device.deviceLocationName ?: "Item defaults"
                        },
                        valueColor = if (locationMissing) MaterialTheme.colorScheme.error else null,
                        onClick = { showDeviceLocationPicker = true },
                    )
                    RowDivider()
                    UnknownLookupRow(uiState.settings.unknownBarcodeLookup, onUnknownLookupChange)
                    RowDivider()
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            RowIcon(Icons.Default.Timer)
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Result stays on screen", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Then the scanner is ready again",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                "${device.resetDurationSeconds}s",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Slider(
                            value = device.resetDurationSeconds.toFloat(),
                            onValueChange = { device.onResetDurationChange(it.toInt()) },
                            valueRange = 2f..10f,
                            steps = 7,
                            modifier = Modifier.padding(start = 38.dp),
                        )
                    }
                    RowDivider()
                    SwitchRow(
                        icon = Icons.AutoMirrored.Filled.VolumeUp,
                        title = "Sounds",
                        checked = device.isSoundEnabled,
                        onCheckedChange = device.onToggleSound,
                    )
                    RowDivider()
                    SwitchRow(
                        icon = Icons.Default.Vibration,
                        title = "Vibration",
                        checked = device.isVibrationEnabled,
                        onCheckedChange = device.onToggleVibration,
                    )
                    device.isVolumeScanEnabled?.let { enabled ->
                        RowDivider()
                        SwitchRow(
                            icon = Icons.Default.VolumeDown,
                            title = "Volume buttons scan",
                            subtitle = "Press a volume button to start the camera",
                            checked = enabled,
                            onCheckedChange = device.onToggleVolumeScan,
                        )
                    }
                }
            }

            // Intelligence: what Basil asks Gemini
            item { SectionLabel("Intelligence") }
            item {
                SettingsCard {
                    SwitchRow(
                        icon = Icons.Default.Psychology,
                        title = "Gemini AI",
                        subtitle = "Names products, reads expiry dates and estimates prices",
                        checked = device.isAiEnabled,
                        onCheckedChange = device.onToggleAi,
                    )
                    if (device.isAiEnabled) {
                        RowDivider()
                        ValueRow(
                            icon = Icons.Default.AutoAwesome,
                            title = "Gemini model",
                            value = modelLabel(device.geminiModel),
                            onClick = { showModelPicker = true },
                        )
                    }
                    if (device.hasGeminiKey) {
                        RowDivider()
                        NavRow(
                            icon = Icons.Default.LinkOff,
                            title = "Remove Gemini key",
                            subtitle = "Forget the API key saved on this device",
                            onClick = { confirmForgetGemini = true },
                            showChevron = false,
                            testTag = "settings_forget_gemini",
                        )
                    }
                }
            }

            // This device: its screen, and the way out to Android
            item { SectionLabel("This device") }
            item {
                SettingsCard {
                    OrientationRow(device.screenOrientation, device.onScreenOrientationChange)
                    RowDivider()
                    ValueRow(
                        icon = Icons.Default.LightMode,
                        title = "Screen timeout",
                        subtitle = "How long the screen stays on without use while Basil is open",
                        value = device.screenTimeout.label,
                        onClick = { showScreenTimeoutPicker = true },
                    )
                    RowDivider()
                    NavRow(
                        icon = Icons.Default.Settings,
                        title = "Android settings",
                        onClick = device.onOpenAndroidSettings,
                    )
                    if (device.isDefaultHome) {
                        RowDivider()
                        NavRow(
                            icon = Icons.Default.Home,
                            title = "Change Home app",
                            subtitle = "Basil is this device's Home app, so it opens on startup and when Home is pressed",
                            onClick = device.onChangeHomeApp,
                        )
                    }
                }
            }

            // Notifications: what Basil tells you about on its own
            item { SectionLabel("Notifications") }
            item {
                SettingsCard {
                    SwitchRow(
                        icon = Icons.Default.NotificationsActive,
                        title = "Low stock",
                        subtitle = "When a product drops below its minimum stock, plus a 12-hour digest",
                        checked = uiState.settings.notificationsEnabled,
                        onCheckedChange = onToggleNotifications,
                        testTag = "settings_notifications_switch",
                    )
                    RowDivider()
                    SwitchRow(
                        icon = Icons.Default.Event,
                        title = "Expiring soon",
                        subtitle = "With product photos, for items that are expired or due",
                        checked = uiState.settings.expiringAlertsEnabled,
                        onCheckedChange = onToggleExpiringAlerts,
                        testTag = "settings_expiring_alerts_switch",
                    )
                    DayStepperRow(
                        // Also what Shop, Stock and meal ideas count as expiring soon
                        label = "Expiring soon means within",
                        value = uiState.settings.expiringSoonDays,
                        maxValue = 30,
                        onDecrease = { onChangeExpiringSoonDays(uiState.settings.expiringSoonDays - 1) },
                        onIncrease = { onChangeExpiringSoonDays(uiState.settings.expiringSoonDays + 1) },
                    )
                }
            }

            // Grocy: where everything is stored
            item { SectionLabel("Grocy") }
            item {
                SettingsCard {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        // Grocy's G, tinted like the other section icons so it blends in
                        Icon(
                            painter = painterResource(R.drawable.grocy_g_logo),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Server", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = uiState.settings.grocyServerUrl.ifBlank { "Not connected" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            device.apiKeyEnding?.let { ending ->
                                Text(
                                    text = listOfNotNull(
                                        device.apiKeyUser?.takeIf { it.isNotBlank() }?.let { "User: $it" },
                                        "API Key: ****$ending",
                                    ).joinToString(" | "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onRefreshBackend,
                            enabled = !uiState.isRefreshingBackend,
                            contentPadding = PaddingValues(horizontal = 12.dp),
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
                            Spacer(modifier = Modifier.width(8.dp))
                            FitText("Sync now")
                        }
                        OutlinedButton(
                            onClick = { confirmDisconnect = true },
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            FitText("Disconnect")
                        }
                    }
                }
            }

            item { SectionLabel("About") }
            item {
                SettingsCard {
                    ValueRow(
                        icon = Icons.Default.Info,
                        title = "Basil",
                        subtitle = "Developed with ❤️ in Massachusetts\nby Justin Sabourin",
                        value = "v${BuildConfig.VERSION_NAME}",
                        onClick = null,
                    )
                    RowDivider()
                    NavRow(
                        icon = null,
                        title = "Open source licenses",
                        onClick = { showLicenses = true },
                    )
                }
            }
        }
    }

    if (showModelPicker) {
        GeminiModelPicker(
            current = device.geminiModel,
            loadModels = device.loadGeminiModels,
            onSelect = { model ->
                showModelPicker = false
                if (model != device.geminiModel) device.onGeminiModelChange(model)
            },
            onDismiss = { showModelPicker = false },
        )
    }
    if (showScreenTimeoutPicker) {
        AlertDialog(
            onDismissRequest = { showScreenTimeoutPicker = false },
            title = { Text("Screen timeout") },
            text = {
                Column {
                    Text(
                        "While Basil is open, the screen stays on this long after the last touch or scan. Device setting leaves it to Android.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    ChoiceChips(
                        options = ScreenTimeout.entries.map { ChoiceChip(it, it.label) },
                        selected = device.screenTimeout,
                        onSelect = { option ->
                            showScreenTimeoutPicker = false
                            device.onScreenTimeoutChange(option)
                        },
                        testTagPrefix = "screen_timeout",
                    )
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showScreenTimeoutPicker = false }) { Text("Cancel") } },
        )
    }

    if (showDeviceLocationPicker) {
        DeviceLocationPicker(
            locations = device.locations,
            currentId = device.deviceLocationId,
            onPick = { location ->
                showDeviceLocationPicker = false
                device.onDeviceLocationChange(location)
            },
            onDismiss = { showDeviceLocationPicker = false },
        )
    }
    if (showLicenses) {
        OpenSourceLicensesDialog(onDismiss = { showLicenses = false })
    }
    if (confirmForgetGemini) {
        AlertDialog(
            onDismissRequest = { confirmForgetGemini = false },
            icon = { Icon(Icons.Default.LinkOff, contentDescription = null) },
            title = { Text("Remove Gemini key?") },
            text = {
                Text("Basil forgets your Gemini API key and turns Gemini AI off. To use it again, you'll enter or scan a key.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmForgetGemini = false
                        device.onForgetGeminiKey()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { confirmForgetGemini = false }) { Text("Cancel") }
            },
        )
    }
    if (confirmDisconnect) {
        AlertDialog(
            onDismissRequest = { confirmDisconnect = false },
            icon = { Icon(Icons.Default.LinkOff, contentDescription = null) },
            title = { Text("Disconnect from Grocy?") },
            text = {
                Text("Basil forgets this server, its API key and this device's settings. Your Grocy data isn't touched.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDisconnect = false
                        device.onLogout()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Disconnect") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDisconnect = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.secondary,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 6.dp, top = 12.dp, bottom = 2.dp),
    )
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(vertical = 4.dp), content = content)
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
        modifier = Modifier.padding(start = 54.dp),
    )
}

@Composable
private fun RowIcon(icon: ImageVector?) {
    Box(modifier = Modifier.size(24.dp), contentAlignment = Alignment.Center) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun RowText(title: String, subtitle: String?, subtitleColor: Color? = null, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        subtitle?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = subtitleColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SwitchRow(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    testTag: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        RowIcon(icon)
        RowText(title, subtitle, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier,
        )
    }
}

@Composable
private fun ValueRow(
    icon: ImageVector,
    title: String,
    value: String,
    onClick: (() -> Unit)?,
    subtitle: String? = null,
    subtitleColor: Color? = null,
    valueColor: Color? = null,
) {
    BoxWithConstraints {
        // A small screen (a PDA) gives the title most of the row and lets the value wrap
        val narrow = maxWidth < 360.dp
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            RowIcon(icon)
            RowText(title, subtitle, subtitleColor, modifier = Modifier.weight(1f))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                color = valueColor ?: MaterialTheme.colorScheme.secondary,
                fontWeight = FontWeight.Bold,
                maxLines = if (narrow) 2 else 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = if (narrow) Modifier.weight(0.6f, fill = false) else Modifier.widthIn(max = 160.dp),
            )
        }
    }
}

@Composable
private fun NavRow(
    icon: ImageVector?,
    title: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    enabled: Boolean = true,
    showChevron: Boolean = true,
    testTag: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        RowIcon(icon)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            subtitle?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (showChevron) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OrientationRow(current: ScreenOrientation, onChange: (ScreenOrientation) -> Unit) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            RowIcon(Icons.Default.ScreenRotation)
            Text("Screen orientation", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(modifier = Modifier.height(10.dp))
        val options = ScreenOrientation.entries
        ChoiceSegments(
            labels = options.map { it.label },
            selectedIndex = options.indexOf(current),
            onSelect = { onChange(options[it]) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnknownLookupRow(current: UnknownBarcodeLookup, onChange: (UnknownBarcodeLookup) -> Unit) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            RowIcon(Icons.Default.TravelExplore)
            Column {
                Text("Look up unknown barcodes", style = MaterialTheme.typography.titleMedium)
                Text(
                    when (current) {
                        UnknownBarcodeLookup.OFF -> "No: a barcode Grocy doesn't know is added by hand"
                        UnknownBarcodeLookup.GROCY -> "Using Grocy's own barcode lookup"
                        UnknownBarcodeLookup.BASIL -> "Using Basil: Open Food Facts, Open Products Facts and UPCitemdb"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        val options = UnknownBarcodeLookup.entries
        ChoiceSegments(
            labels = options.map { it.label },
            selectedIndex = options.indexOf(current),
            onSelect = { onChange(options[it]) },
            modifier = Modifier.testTag("settings_lookup_choice"),
        )
    }
}

@Composable
private fun ScannerChoiceRow(useCamera: Boolean, onChange: (Boolean) -> Unit) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            RowIcon(Icons.Default.QrCodeScanner)
            Column {
                Text("Scan with", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (useCamera) "This device's camera" else "A built-in, USB or Bluetooth barcode scanner",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        ChoiceSegments(
            labels = listOf("Camera", "Barcode scanner"),
            selectedIndex = if (useCamera) 0 else 1,
            onSelect = { onChange(it == 0) },
            modifier = Modifier.testTag("settings_scanner_choice"),
        )
    }
}

/**
 * A pick-one row of segments, indented under its setting's title. Where a segment is
 * too narrow for its label and the selected tick (a small screen), the tick goes, the
 * fill still marks the choice, and a label that's still too long shrinks to fit.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChoiceSegments(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = Modifier.padding(start = 38.dp)) {
        val roomy = maxWidth / labels.size >= 120.dp
        SingleChoiceSegmentedButtonRow(modifier = modifier.fillMaxWidth()) {
            labels.forEachIndexed { index, label ->
                SegmentedButton(
                    selected = index == selectedIndex,
                    onClick = { onSelect(index) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = labels.size),
                    icon = { if (roomy) SegmentedButtonDefaults.Icon(active = index == selectedIndex) },
                ) {
                    FitText(label)
                }
            }
        }
    }
}

@Composable
private fun DayStepperRow(
    label: String,
    value: Int,
    maxValue: Int,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 54.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onDecrease, enabled = value > 1, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Default.Remove, contentDescription = "Fewer days")
        }
        Text(
            text = "${value}d",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        )
        IconButton(onClick = onIncrease, enabled = value < maxValue, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Default.Add, contentDescription = "More days")
        }
    }
}
