package com.basil.grocyscanner.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.style.TextOverflow
import com.basil.grocyscanner.data.GeminiModelOption
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoveDown
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.basil.grocyscanner.BuildConfig
import com.basil.grocyscanner.R
import com.basil.grocyscanner.data.GrocyLocation
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.heightIn
import com.basil.grocyscanner.ui.theme.DarkerHeaderPurple
import com.basil.grocyscanner.ui.theme.DeepPurple
import com.basil.grocyscanner.ui.theme.ErrorRed
import com.basil.grocyscanner.ui.theme.SuccessGreen
import com.basil.grocyscanner.viewmodel.ScannerViewModel
import com.mikepenz.aboutlibraries.Libs
import com.mikepenz.aboutlibraries.util.withContext
import com.basil.grocyscanner.ScreenOrientation
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.LocalTextStyle
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth

/**
 * First-run setup layout: the Basil logo and name across the top, with the
 * step's own content (scanner choice, Grocy or Gemini) centered in the space
 * below it. With [onBack], a back arrow sits in the top corner.
 */
@Composable
internal fun SetupScaffold(onBack: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    // Basil draws edge to edge, so keep clear of the status bar and any camera cutout
    BoxWithConstraints(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        // Taller screens get more room above the logo; short ones keep the minimum
        val topGap = (maxHeight * 0.08f).coerceIn(24.dp, 96.dp)
        val header: @Composable () -> Unit = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(text = "Basil", style = MaterialTheme.typography.headlineLarge, color = Color.White, fontWeight = FontWeight.Bold)
                Image(painter = painterResource(id = R.drawable.basil_logo), contentDescription = "Basil Logo", modifier = Modifier.size(56.dp))
            }
        }
        if (maxHeight < ScreenLayout.COMPACT_HEIGHT) {
            // Short landscape screens: everything scrolls, so nothing is cut off
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                header()
                Spacer(modifier = Modifier.height(16.dp))
                Column(
                    modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    content = content
                )
            }
        } else Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp).padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(topGap))
            header()

            Column(
                // Kept to a readable width on tablets
                modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth().weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                content = content
            )
        }
        onBack?.let {
            IconButton(onClick = it, modifier = Modifier.align(Alignment.TopStart).padding(8.dp)) {
                Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
        }
    }
}

private val GEMINI_LOGO_SIZE = 80.dp

@Composable
fun AiSetupScreen(onEnableAi: () -> Unit, onSkip: () -> Unit, onCameraScan: ((String) -> Unit)? = null) {
    var step by remember { mutableIntStateOf(1) }

    SetupScaffold {
        if (step == 1) {
            Image(
                painter = painterResource(id = R.drawable.gemini_logo),
                contentDescription = "Gemini Logo",
                modifier = Modifier.size(GEMINI_LOGO_SIZE)
            )
            Spacer(modifier = Modifier.height(24.dp))

            Text("Data Automation", style = MaterialTheme.typography.headlineMedium, color = Color.White, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(16.dp))
            Text("Basil uses Google Gemini to estimate expiration rules, predict prices, and organize new products into your defined categories.", textAlign = TextAlign.Center, color = Color.LightGray)
            Spacer(modifier = Modifier.height(32.dp))

            Button(onClick = {
                onEnableAi()
                step = 2
            }, colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen, contentColor = DeepPurple)) {
                Text("Enable Gemini AI", fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(onClick = onSkip) { Text("Skip for now", color = Color.LightGray) }

        } else {
            Image(
                painter = painterResource(id = R.drawable.gemini_logo),
                contentDescription = "Gemini Logo",
                modifier = Modifier.size(GEMINI_LOGO_SIZE)
            )
            Spacer(modifier = Modifier.height(24.dp))
            Text("API Key Required", style = MaterialTheme.typography.headlineMedium, color = Color.White, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(16.dp))
            Text("1. Create a Gemini API Key.\n2. Generate a QR code for the key.\n3. Scan the QR Code.", textAlign = TextAlign.Left, color = Color.LightGray)
            onCameraScan?.let { SetupScanButton(it) }
            Spacer(modifier = Modifier.height(48.dp))
            TextButton(onClick = onSkip) { Text("Skip for now", color = Color.LightGray) }
        }
    }
}

@Composable
fun UnconfiguredScreen(onCameraScan: ((String) -> Unit)? = null, onBack: (() -> Unit)? = null) {
    SetupScaffold(onBack = onBack) {
        Image(painter = painterResource(id = R.drawable.grocy_logo), contentDescription = "Grocy Logo", modifier = Modifier.size(180.dp))
        Text("API Key Required", style = MaterialTheme.typography.headlineMedium, color = Color.White, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(16.dp))
        Text("1. Generate an API Key in Grocy.\n2. Click the Show QR Code button.\n3. Scan the QR code displayed.", textAlign = TextAlign.Left, color = Color.LightGray)
        onCameraScan?.let { SetupScanButton(it) }
    }
}

/**
 * A "Scan QR Code" button that turns into the camera in the same spot; shown
 * only when scanning with the camera.
 */
@Composable
private fun SetupScanButton(onScan: (String) -> Unit) {
    Spacer(modifier = Modifier.height(32.dp))
    InlineCameraScan(onScan = onScan, width = 280.dp, height = 180.dp) { start ->
        Button(onClick = start, colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen, contentColor = DeepPurple)) {
            Icon(imageVector = Icons.Filled.PhotoCamera, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Text("Scan QR Code", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun RowScope.ModeButton(title: String, isSelected: Boolean, large: Boolean = false, onClick: () -> Unit) {
    // [large]: taller, with bigger text, for roomy screens like the Pi panel
    val modifier = Modifier.weight(1f).then(if (large) Modifier.height(60.dp) else Modifier)
    val textStyle = if (large) MaterialTheme.typography.titleLarge else LocalTextStyle.current
    if (isSelected) {
        Button(
            onClick = onClick, modifier = modifier,
            colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen, contentColor = DeepPurple),
            contentPadding = PaddingValues(0.dp)
        ) { Text(title, fontWeight = FontWeight.Bold, maxLines = 1, style = textStyle) }
    } else {
        OutlinedButton(
            onClick = onClick, modifier = modifier,
            border = BorderStroke(1.dp, Color.LightGray),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.LightGray),
            contentPadding = PaddingValues(0.dp)
        ) { Text(title, maxLines = 1, style = textStyle) }
    }
}

/** A Settings row with a label and an on/off switch, styled like Enable Gemini AI. */
@Composable
private fun SettingsSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(0.8f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium, color = Color.White)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = DeepPurple, checkedTrackColor = Color.LightGray)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    isAiEnabled: Boolean,
    onToggleAi: (Boolean) -> Unit,
    geminiModel: String,
    onGeminiModelChange: (String) -> Unit,
    loadGeminiModels: suspend () -> List<GeminiModelOption>,
    resetDurationSeconds: Int,
    onResetDurationChange: (Int) -> Unit,
    isSoundEnabled: Boolean,
    onToggleSound: (Boolean) -> Unit,
    isVibrationEnabled: Boolean,
    onToggleVibration: (Boolean) -> Unit,
    // Null hides the switch (hardware scanner devices)
    isVolumeScanEnabled: Boolean?,
    onToggleVolumeScan: (Boolean) -> Unit,
    screenOrientation: ScreenOrientation,
    onScreenOrientationChange: (ScreenOrientation) -> Unit,
    // Purchase location: null id is "Item defaults"; the name is what was saved, for
    // showing a location that has since been deleted in Grocy
    purchaseLocationId: Int? = null,
    purchaseLocationName: String? = null,
    onPurchaseLocationChange: (GrocyLocation?) -> Unit = {},
    viewModel: ScannerViewModel,
    onStartBatchMove: (Int, String) -> Unit,
    // Basil is Android's Home app (kiosk); offers the way back out
    isDefaultHome: Boolean = false,
    onOpenAndroidSettings: () -> Unit = {},
    onChangeHomeApp: () -> Unit = {},
    onLogout: () -> Unit,
    onNavigateBack: () -> Unit
) {
    var showCreditsDialog by remember { mutableStateOf(false) }
    var showBatchModal by remember { mutableStateOf(false) }
    var showModelPicker by remember { mutableStateOf(false) }
    var showPurchaseLocationPicker by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val locations by viewModel.locations.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onNavigateBack) { Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DarkerHeaderPurple, titleContentColor = Color.White)
            )
        },
        containerColor = DeepPurple
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(scrollState)
                .padding(16.dp)
                // A readable column in the middle on tablets and landscape screens
                .wrapContentWidth()
                .widthIn(max = 600.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Top
        ) {
            Spacer(modifier = Modifier.height(24.dp))
            Image(painter = painterResource(id = R.drawable.basil_logo), contentDescription = "Basil Logo", modifier = Modifier.size(80.dp))
            Spacer(modifier = Modifier.height(16.dp))
            Text(text = "Basil", style = MaterialTheme.typography.headlineLarge, color = Color.White, fontWeight = FontWeight.Bold)
            Text(text = "v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium, color = Color.LightGray)

            Spacer(modifier = Modifier.height(24.dp))

            // Settings Group 1: Behavior
            //Text("App Behavior", style = MaterialTheme.typography.labelLarge, color = SuccessGreen, modifier = Modifier.fillMaxWidth(0.8f))
            //Spacer(modifier = Modifier.height(8.dp))
            
            Row(
                modifier = Modifier.fillMaxWidth(0.8f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Enable Gemini AI", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Switch(
                    checked = isAiEnabled,
                    onCheckedChange = { onToggleAi(it) },
                    colors = SwitchDefaults.colors(checkedThumbColor = DeepPurple, checkedTrackColor = Color.LightGray)
                )
            }

            if (isAiEnabled) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth(0.8f)
                        .clickable { showModelPicker = true }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Gemini Model", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Text(
                        text = modelLabel(geminiModel),
                        style = MaterialTheme.typography.titleMedium,
                        color = SuccessGreen,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            SettingsSwitchRow("Sounds", isSoundEnabled, onToggleSound)
            Spacer(modifier = Modifier.height(8.dp))
            SettingsSwitchRow("Vibration", isVibrationEnabled, onToggleVibration)
            isVolumeScanEnabled?.let {
                Spacer(modifier = Modifier.height(8.dp))
                SettingsSwitchRow("Volume Buttons Scan", it, onToggleVolumeScan)
            }

            Spacer(modifier = Modifier.height(8.dp))
            // Where this device's purchases go
            val purchaseLocation = purchaseLocationId?.let { id -> locations.find { it.id == id } }
            val locationMissing = purchaseLocationId != null && purchaseLocation == null && locations.isNotEmpty()
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.8f)
                    .clickable { showPurchaseLocationPicker = true }
                    .padding(vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Purchase Location", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Text(
                        text = when {
                            purchaseLocationId == null -> "Item defaults"
                            purchaseLocation != null -> purchaseLocation.name
                            else -> purchaseLocationName ?: "Item defaults"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = if (locationMissing) ErrorRed else SuccessGreen,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 16.dp)
                    )
                }
                if (locationMissing) {
                    Text(
                        "No longer in Grocy; using item defaults",
                        style = MaterialTheme.typography.bodySmall,
                        color = ErrorRed
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Column(modifier = Modifier.fillMaxWidth(0.8f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Auto-Reset Delay", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Text("${resetDurationSeconds}s", style = MaterialTheme.typography.titleMedium, color = SuccessGreen, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = resetDurationSeconds.toFloat(),
                    onValueChange = { onResetDurationChange(it.toInt()) },
                    valueRange = 2f..10f,
                    steps = 7,
                    colors = SliderDefaults.colors(
                        thumbColor = SuccessGreen,
                        activeTrackColor = SuccessGreen,
                        inactiveTrackColor = Color.Gray
                    )
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Column(modifier = Modifier.fillMaxWidth(0.8f)) {
                Text("Screen Orientation", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScreenOrientation.entries.forEach { option ->
                        ModeButton(option.label, option == screenOrientation) { onScreenOrientationChange(option) }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
            HorizontalDivider(color = Color.Gray.copy(alpha = 0.3f), modifier = Modifier.fillMaxWidth(0.8f))
            Spacer(modifier = Modifier.height(24.dp))

            // Settings Group 2: Advanced Tools
            Text("Advanced Tools", style = MaterialTheme.typography.labelLarge, color = SuccessGreen, modifier = Modifier.fillMaxWidth(0.8f))
            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = { showBatchModal = true },
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = DeepPurple),
                modifier = Modifier.fillMaxWidth(0.8f).height(56.dp)
            ) {
                Icon(imageVector = Icons.Default.MoveDown, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Text("Transfer Mode", fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(16.dp))

            // The way out to the rest of Android, which matters when Basil is the Home app
            OutlinedButton(
                onClick = onOpenAndroidSettings,
                border = BorderStroke(1.dp, Color.LightGray),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                modifier = Modifier.fillMaxWidth(0.8f).height(56.dp)
            ) {
                Icon(imageVector = Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Text("Android Settings", fontWeight = FontWeight.Bold)
            }

            if (isDefaultHome) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    "Basil is this device's Home app, so it opens on startup and when Home is pressed.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.LightGray,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(0.8f)
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onChangeHomeApp,
                    border = BorderStroke(1.dp, Color.LightGray),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth(0.8f).height(56.dp)
                ) {
                    Icon(imageVector = Icons.Filled.Home, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("Change Home App", fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(48.dp))

            // Settings Group 3: Account
            Button(
                onClick = onLogout,
                colors = ButtonDefaults.buttonColors(containerColor = ErrorRed, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth(0.8f)
            ) {
                Text("Logout / Disconnect", fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = "Developed with ❤️ in Massachusetts\nby Justin Sabourin",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.Gray,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))
            TextButton(onClick = { showCreditsDialog = true }) { Text("Open Source Licenses", color = Color.Gray) }
            Spacer(modifier = Modifier.height(32.dp))
        }
    }

    if (showPurchaseLocationPicker) {
        PurchaseLocationPicker(
            locations = locations,
            currentId = purchaseLocationId,
            onPick = { location ->
                showPurchaseLocationPicker = false
                onPurchaseLocationChange(location)
            },
            onDismiss = { showPurchaseLocationPicker = false }
        )
    }

    if (showBatchModal) {
        BatchMoveModal(
            locations = locations,
            onConfirm = { locId, locName ->
                showBatchModal = false
                onStartBatchMove(locId, locName)
            },
            onDismiss = { showBatchModal = false }
        )
    }

    if (showModelPicker) {
        GeminiModelPicker(
            current = geminiModel,
            loadModels = loadGeminiModels,
            onSelect = { model ->
                showModelPicker = false
                if (model != geminiModel) onGeminiModelChange(model)
            },
            onDismiss = { showModelPicker = false }
        )
    }

    if (showCreditsDialog) {
        Dialog(
            onDismissRequest = { showCreditsDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(0.8f),
                shape = RoundedCornerShape(16.dp),
                color = Color.LightGray
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Open Source Licenses",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.Black
                        )
                        IconButton(onClick = { showCreditsDialog = false }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close Credits",
                                tint = Color.Black
                            )
                        }
                    }

                    // Generated at build time by the AboutLibraries plugin from Basil's
                    // dependencies; the hand-kept list only covers a build without it
                    val context = LocalContext.current
                    val credits = remember(context) {
                        val generated = try {
                            Libs.Builder().withContext(context).build().libraries
                        } catch (_: Exception) {
                            emptyList()
                        }
                        if (generated.isEmpty()) {
                            FALLBACK_CREDITS
                        } else {
                            generated
                                .map { lib ->
                                    Credit(
                                        // Some Google libraries are named only "common" or "image":
                                        // show their full ID so it's clear what they are
                                        name = if (lib.name == lib.uniqueId.substringAfter(':')) lib.uniqueId else lib.name,
                                        license = lib.licenses.joinToString { it.name }.ifBlank { "License not listed" },
                                        version = lib.artifactVersion
                                    )
                                }
                                .distinctBy { it.name to it.version }
                                .sortedBy { it.name.lowercase() }
                        }
                    }

                    // The dialog's own title already heads this list
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 24.dp)
                    ) {
                        items(credits) { credit ->
                            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                                Text(credit.name, fontWeight = FontWeight.Bold, color = Color.Black, fontSize = 14.sp)
                                Text(
                                    listOfNotNull(credit.license, credit.version).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.DarkGray
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PurchaseLocationPicker(
    locations: List<GrocyLocation>,
    currentId: Int?,
    onPick: (GrocyLocation?) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = DeepPurple,
            border = BorderStroke(2.dp, Color.White),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                Text("Purchase Location", style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Where everything purchased on this device goes. Item defaults uses each product's own location.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.LightGray
                )
                Spacer(modifier = Modifier.height(12.dp))
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        PurchaseLocationOption("Item defaults", null, selected = currentId == null) { onPick(null) }
                    }
                    items(locations) { location ->
                        PurchaseLocationOption(
                            location.name,
                            if (location.is_freezer == 1) "Freezer" else null,
                            selected = location.id == currentId
                        ) { onPick(location) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PurchaseLocationOption(label: String, detail: String?, selected: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) SuccessGreen else Color.White,
            contentColor = DeepPurple
        ),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    ) {
        Text(label, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        detail?.let { Text(it) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchMoveModal(
    locations: List<GrocyLocation>,
    onConfirm: (Int, String) -> Unit,
    onDismiss: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var selectedLocation by remember { mutableStateOf<GrocyLocation?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = DeepPurple,
            border = BorderStroke(2.dp, Color.White)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Select Destination", style = MaterialTheme.typography.headlineSmall, color = Color.White, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(24.dp))

                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = !expanded },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextField(
                        value = selectedLocation?.name ?: "Select Location...",
                        onValueChange = {},
                        readOnly = true,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        colors = ExposedDropdownMenuDefaults.textFieldColors(
                            focusedContainerColor = Color.White.copy(alpha = 0.1f),
                            unfocusedContainerColor = Color.White.copy(alpha = 0.05f),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryEditable, true)
                    )

                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        locations.forEach { location ->
                            DropdownMenuItem(
                                text = { Text(location.name) },
                                onClick = {
                                    selectedLocation = location
                                    expanded = false
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = { selectedLocation?.let { onConfirm(it.id, it.name) } },
                        enabled = selectedLocation != null,
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen, contentColor = DeepPurple)
                    ) {
                        Text("Start Transfer Mode", fontWeight = FontWeight.Bold)
                    }
                    
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = DeepPurple)
                    ) {
                        Text("Cancel", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/** One row of the Open Source Licenses window. */
private data class Credit(val name: String, val license: String, val version: String? = null)

// Shown only if the generated list is missing. Keep in step with app/build.gradle.kts.
private val FALLBACK_CREDITS = listOf(
    Credit("AboutLibraries", "Apache 2.0"),
    Credit("AndroidX Security", "Apache 2.0"),
    Credit("CameraX", "Apache 2.0"),
    Credit("Coil", "Apache 2.0"),
    Credit("Google Gemini AI", "Apache 2.0"),
    Credit("Gson", "Apache 2.0"),
    Credit("Jetpack Compose", "Apache 2.0"),
    Credit("Kotlin Coroutines", "Apache 2.0"),
    Credit("Material Design 3", "Apache 2.0"),
    Credit("ML Kit Barcode Scanning", "ML Kit Terms of Service"),
    Credit("OkHttp", "Apache 2.0"),
    Credit("Retrofit", "Apache 2.0"),
    Credit("WorkManager", "Apache 2.0"),
    Credit("ZXing", "Apache 2.0")
)
