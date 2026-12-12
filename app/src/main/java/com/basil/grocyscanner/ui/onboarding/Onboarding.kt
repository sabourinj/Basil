package com.basil.grocyscanner.ui.onboarding

import androidx.compose.foundation.background
import com.basil.grocyscanner.ui.CameraBoxColor
import com.basil.grocyscanner.ui.theme.SheetPurple
import com.basil.grocyscanner.ui.theme.SheetScrim
import com.basil.grocyscanner.ui.theme.DarkerHeaderPurple
import com.basil.grocyscanner.ui.components.ForwardScannerKeys
import com.basil.grocyscanner.ui.components.basilWordmark
import com.basil.grocyscanner.ui.sheetBelowHeader
import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.basil.grocyscanner.R
import com.basil.grocyscanner.data.remote.GrocyConnectionTestResult
import com.basil.grocyscanner.data.remote.GrocyQrParser
import com.basil.grocyscanner.ui.scan.LiveScanCamera
import com.basil.grocyscanner.ui.rememberCameraPermission
import com.basil.grocyscanner.ui.theme.SuccessGreen
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

// ------------------------------------------------------------------ Welcome

/** First run, and after Disconnect: what Basil is, and the way into setup. */
@Composable
fun WelcomeScreen(onGetStarted: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                painter = painterResource(R.drawable.basil_logo),
                contentDescription = null,
                modifier = Modifier.size(112.dp),
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text("Basil", style = basilWordmark(MaterialTheme.typography.displaySmall))
            Text(
                "Your pantry, scanned into Grocy",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.secondary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(32.dp))
            Feature(Icons.Filled.QrCodeScanner, "Scan as you unpack", "Purchase, consume or look up stock with the camera or a barcode scanner")
            Feature(Icons.Filled.Inventory2, "See what you have", "Every location, with expiry dates and how long each item has left")
            Feature(Icons.Filled.ShoppingCart, "Shop with it", "Your Grocy shopping list, checked off as you scan")
            Feature(Icons.Filled.NotificationsActive, "Hear about it", "Alerts when stock runs low or food is about to expire")
            Spacer(modifier = Modifier.height(32.dp))
            Button(
                onClick = onGetStarted,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
            ) {
                Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Text("Connect to Grocy", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                "Basil needs a Grocy server. Your data stays on it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun Feature(icon: ImageVector, title: String, body: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(10.dp).size(22.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ------------------------------------------------------------------ Grocy sheet

/**
 * Connecting a Grocy server: its API key QR code, read by the camera or by a hardware
 * scanner ([incomingScans]), or the URL and key typed in. Tested before it's used.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GrocyConnectSheet(
    hasCamera: Boolean,
    incomingScans: Flow<String>,
    onTest: suspend (url: String, apiKey: String) -> Result<GrocyConnectionTestResult>,
    onConnected: (url: String, apiKey: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var serverUrl by rememberSaveable { mutableStateOf("") }
    var apiKey by rememberSaveable { mutableStateOf("") }
    var showManual by rememberSaveable { mutableStateOf(false) }
    var showKey by remember { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var tested by remember { mutableStateOf<GrocyConnectionTestResult?>(null) }
    val currentOnTest by rememberUpdatedState(onTest)

    fun test(then: ((GrocyConnectionTestResult) -> Unit)? = null) {
        if (serverUrl.isBlank() || apiKey.isBlank()) return
        testing = true
        error = null
        scope.launch {
            currentOnTest(serverUrl.trim(), apiKey.trim())
                .onSuccess {
                    tested = it
                    then?.invoke(it)
                }
                .onFailure { error = it.localizedMessage ?: "Couldn't reach Grocy." }
            testing = false
        }
    }

    fun takeQr(raw: String) {
        when (val parsed = GrocyQrParser.parse(raw)) {
            is GrocyQrParser.ParseResult.Success -> {
                scanning = false
                serverUrl = parsed.normalizedServerUrl
                apiKey = parsed.apiKey
                tested = null
                test()
            }
            is GrocyQrParser.ParseResult.Error -> error = parsed.message
        }
    }
    LaunchedEffect(incomingScans) { incomingScans.collect { takeQr(it) } }

    BasilSheet(onDismiss = onDismiss, enabled = !testing) {
        SheetTitle("Connect to Grocy", "In Grocy, open Manage API keys and show the QR code for a key.")

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (hasCamera && scanning) {
                    InlineCamera(onScan = ::takeQr, onClose = { scanning = false })
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Filled.QrCodeScanner, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(32.dp))
                        Text(
                            if (hasCamera) "Scan the QR code with the camera, or with a barcode scanner" else "Scan the QR code with this device's scanner, or a USB or Bluetooth scanner",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (hasCamera) {
                        Button(onClick = { scanning = true; error = null }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                            Icon(Icons.Filled.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (tested != null) "Scan again" else "Scan QR code")
                        }
                    }
                }
            }
        }

        if (!showManual && serverUrl.isNotBlank() && apiKey.isNotBlank()) {
            Text(
                serverUrl,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        TextButton(onClick = { showManual = !showManual }) {
            Icon(if (showManual) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (showManual) "Hide the URL and key" else "Or type the URL and API key")
        }
        AnimatedVisibility(visible = showManual) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it; tested = null; error = null },
                    label = { Text("Grocy server URL") },
                    placeholder = { Text("https://grocy.example.com") },
                    leadingIcon = { Icon(Icons.Filled.Link, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it; tested = null; error = null },
                    label = { Text("API key") },
                    leadingIcon = { Icon(Icons.Filled.Key, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                if (showKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (showKey) "Hide API key" else "Show API key",
                            )
                        }
                    },
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (serverUrl.trim().startsWith("http://", ignoreCase = true)) {
            Notice(Icons.Filled.WarningAmber, "Unencrypted HTTP. Fine on your home network; use HTTPS for remote access.", Color(0xFFFFB74D))
        }
        error?.let { Notice(Icons.Filled.WarningAmber, it, MaterialTheme.colorScheme.error) }
        tested?.let {
            Notice(
                Icons.Filled.CheckCircle,
                "Connected to Grocy ${it.grocyVersion}\n${it.productCount} products · ${it.locations.size} locations",
                SuccessGreen,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = { test() },
                enabled = !testing && serverUrl.isNotBlank() && apiKey.isNotBlank(),
                modifier = Modifier.weight(1f).height(52.dp),
            ) { Text("Test") }
            Button(
                onClick = {
                    val ok = tested
                    if (ok != null) onConnected(ok.normalizedUrl, apiKey.trim())
                    else test { onConnected(it.normalizedUrl, apiKey.trim()) }
                },
                enabled = !testing && serverUrl.isNotBlank() && apiKey.isNotBlank(),
                modifier = Modifier.weight(1.6f).height(52.dp),
            ) {
                if (testing) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Checking…")
                } else {
                    Text("Connect")
                }
            }
        }
    }
}

// ------------------------------------------------------------------ Extras sheet

/**
 * The last setup questions: how this device scans (only asked where there's a camera),
 * whether it's a dedicated scanner that only needs the Scan screen (asked in setup
 * whenever it scans with a barcode scanner), and an optional Gemini key, scanned or
 * pasted. [onDone] gets null for what wasn't asked or was skipped.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupExtrasSheet(
    askScanner: Boolean,
    hasCamera: Boolean,
    defaultUseCamera: Boolean,
    incomingScans: Flow<String>,
    onDone: (useCamera: Boolean?, geminiKey: String?, scanOnly: Boolean?) -> Unit,
    // First-run setup, rather than Settings turning Gemini on
    inSetup: Boolean = askScanner,
    defaultScanOnly: Boolean = false,
) {
    var useCamera by rememberSaveable { mutableStateOf(defaultUseCamera) }
    var scanOnly by rememberSaveable { mutableStateOf(defaultScanOnly) }
    // Scan only suits a dedicated scanner, so it's asked once the camera is out of the picture
    val askScanOnly = inSetup && (!hasCamera || (askScanner && !useCamera))
    var geminiKey by rememberSaveable { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    LaunchedEffect(incomingScans) {
        incomingScans.collect {
            geminiKey = it.trim()
            scanning = false
        }
    }
    fun finish(skipGemini: Boolean) {
        onDone(
            if (askScanner) useCamera else null,
            geminiKey.trim().takeIf { !skipGemini && it.isNotEmpty() },
            if (askScanOnly) scanOnly else if (inSetup) false else null,
        )
    }

    BasilSheet(onDismiss = { finish(skipGemini = true) }) {
        SheetTitle(
            if (inSetup) "Almost done" else "Gemini AI",
            if (inSetup) "A few quick choices, all changeable later in Settings." else "Add a Gemini API key to turn it on.",
        )

        if (askScanner) {
            Text("How will you scan?", style = MaterialTheme.typography.titleMedium)
            ChoiceCard(
                icon = Icons.Filled.PhotoCamera,
                title = "This phone's camera",
                body = "Always on in the Scan tab",
                selected = useCamera,
                onClick = { useCamera = true },
            )
            ChoiceCard(
                icon = Icons.Filled.QrCodeScanner,
                title = "A barcode scanner",
                body = "Built into this device, or USB or Bluetooth",
                selected = !useCamera,
                onClick = { useCamera = false },
            )
            Spacer(modifier = Modifier.height(4.dp))
        }

        if (askScanOnly) {
            Text("Is this a dedicated scanner?", style = MaterialTheme.typography.titleMedium)
            ChoiceCard(
                icon = Icons.Filled.QrCodeScanner,
                title = "Scan only",
                body = "Just the Scan screen, with no Stock, Plan or Shop tabs",
                selected = scanOnly,
                onClick = { scanOnly = true },
            )
            ChoiceCard(
                icon = Icons.Filled.Apps,
                title = "Everything",
                body = "Scan, Stock, Plan and Shop",
                selected = !scanOnly,
                onClick = { scanOnly = false },
            )
            Spacer(modifier = Modifier.height(4.dp))
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
            Text(if (inSetup) "Gemini AI (optional)" else "Gemini API key", style = MaterialTheme.typography.titleMedium)
        }
        Text(
            "Names unknown products, reads expiry dates off packaging and estimates prices. Get a free key at aistudio.google.com.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (hasCamera && scanning) {
            InlineCamera(onScan = { geminiKey = it.trim(); scanning = false }, onClose = { scanning = false })
        }
        OutlinedTextField(
            value = geminiKey,
            onValueChange = { geminiKey = it },
            label = { Text("Gemini API key") },
            leadingIcon = { Icon(Icons.Filled.Key, contentDescription = null) },
            trailingIcon = {
                Row {
                    IconButton(onClick = { clipboard.getText()?.text?.let { geminiKey = it.trim() } }) {
                        Icon(Icons.Filled.ContentPaste, contentDescription = "Paste key")
                    }
                    if (hasCamera) {
                        IconButton(onClick = { scanning = true }) {
                            Icon(Icons.Filled.QrCodeScanner, contentDescription = "Scan key QR code")
                        }
                    }
                    if (geminiKey.isNotEmpty()) {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(if (showKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = if (showKey) "Hide key" else "Show key")
                        }
                    }
                }
            },
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            if (hasCamera) "A barcode scanner can read a QR code of the key too." else "Scanning a QR code of the key fills it in.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (inSetup) {
            // A key, if one was entered, turns Gemini on; none leaves it off
            Button(onClick = { finish(skipGemini = false) }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text("Start scanning")
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { finish(skipGemini = true) }, modifier = Modifier.weight(1f).height(52.dp)) {
                    Text("Not now")
                }
                Button(
                    onClick = { finish(skipGemini = false) },
                    enabled = geminiKey.isNotBlank(),
                    modifier = Modifier.weight(1.6f).height(52.dp),
                ) { Text("Turn on Gemini") }
            }
        }
    }
}

// ------------------------------------------------------------------ Shared pieces

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BasilSheet(onDismiss: () -> Unit, enabled: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = { if (enabled) onDismiss() },
        modifier = Modifier.sheetBelowHeader(),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SheetPurple,
        scrimColor = SheetScrim,
        tonalElevation = 0.dp,
    ) {
        // A USB scanner's keys reach this sheet's window, not the activity
        ForwardScannerKeys()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
private fun SheetTitle(title: String, body: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Image(painter = painterResource(R.drawable.basil_logo), contentDescription = null, modifier = Modifier.size(36.dp))
        Column {
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Notice(icon: ImageVector, text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun ChoiceCard(icon: ImageVector, title: String, body: String, selected: Boolean, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.secondary
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(icon, contentDescription = null, tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant)
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (selected) Icon(Icons.Filled.CheckCircle, contentDescription = "Selected", tint = accent)
        }
    }
}

/** A small live camera inside a sheet, for reading a setup QR code. */
@Composable
private fun InlineCamera(onScan: (String) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val request = rememberCameraPermission(onGranted = { granted = true })
    LaunchedEffect(Unit) { if (!granted) request() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(240.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(CameraBoxColor),
        contentAlignment = Alignment.Center,
    ) {
        if (granted) {
            LiveScanCamera(paused = false, accentColor = SuccessGreen, onScan = onScan, modifier = Modifier.fillMaxSize())
        } else {
            Text("Allow camera access to scan", style = MaterialTheme.typography.bodyMedium)
        }
        IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopStart)) {
            Icon(Icons.Filled.Close, contentDescription = "Stop scanning", tint = Color.White)
        }
    }
}
