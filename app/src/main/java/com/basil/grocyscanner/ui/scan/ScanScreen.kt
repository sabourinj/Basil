package com.basil.grocyscanner.ui.scan

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import androidx.compose.ui.focus.onFocusChanged
import com.basil.grocyscanner.ui.components.clearFocusOnKeyboardClose
import com.basil.grocyscanner.ui.components.clearFocusOnTap
import androidx.compose.foundation.border
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddLink
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoveDown
import androidx.compose.material.icons.filled.NoPhotography
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.RemoveShoppingCart
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.ShoppingCartCheckout
import androidx.compose.material.icons.filled.TakeoutDining
import androidx.compose.material.icons.filled.WarningAmber
import com.basil.grocyscanner.ui.components.StockIcons
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.basil.grocyscanner.R
import com.basil.grocyscanner.data.ProductDetails
import com.basil.grocyscanner.ui.ChildQuantityPrompt
import com.basil.grocyscanner.ui.DoNotBuyWarningDialog
import com.basil.grocyscanner.ui.ExpirationDatePrompt
import com.basil.grocyscanner.ui.InventoryResultView
import com.basil.grocyscanner.ui.ParentStockBadge
import com.basil.grocyscanner.ui.ProductImage
import com.basil.grocyscanner.ui.QuantityPrompt
import com.basil.grocyscanner.ui.ScanSounds
import com.basil.grocyscanner.ui.ScreenLayout
import com.basil.grocyscanner.ui.rememberCameraPermission
import com.basil.grocyscanner.ui.theme.ErrorRed
import com.basil.grocyscanner.ui.theme.SuccessGreen
import com.basil.grocyscanner.viewmodel.AppMode
import com.basil.grocyscanner.viewmodel.ScannerViewModel
import com.basil.grocyscanner.viewmodel.ScannerViewModel.AppState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import com.basil.grocyscanner.ui.components.ActionPill
import com.basil.grocyscanner.ui.components.trimVertically

private val ConsumeAmber = Color(0xFFFFB74D)
private val InventoryBlue = Color(0xFF81D4FA)
private val TransferLavender = Color(0xFFCE93D8)

/** The colour of each mode: the reticle, the selected mode and its result. */
private fun AppMode.accent(): Color = when (this) {
    AppMode.PURCHASE -> SuccessGreen
    AppMode.CONSUME -> ConsumeAmber
    AppMode.INVENTORY -> InventoryBlue
    AppMode.BATCH_MOVE -> TransferLavender
}

/** With no scan for this long the camera rests, to save battery; a tap wakes it. */
private const val CAMERA_IDLE_MS = 120_000L

/**
 * The Scan tab: the mode, a live camera (or a ready card for hardware scanners), and
 * results that slide up from the bottom while the camera keeps running for the next item.
 */
@Composable
fun ScanScreen(
    viewModel: ScannerViewModel,
    resetDurationSeconds: Int,
    // Takes camera and typed scans; null when this device uses a hardware scanner
    onCameraScan: ((String) -> Unit)?,
    onManualScan: (String) -> Unit,
    soundEnabled: Boolean,
    vibrationEnabled: Boolean,
    // Volume-button presses that turn the camera on or off; null when not in use
    cameraTriggers: Flow<Unit>?,
    // A dedicated scanner: no typing a barcode, and a third mode, Stock, that opens the
    // scanned product's stock sheet
    scanOnly: Boolean = false,
    // Start the camera on arrival (a volume press elsewhere); [onCameraStarted] clears it
    startCamera: Boolean = false,
    onCameraStarted: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    val currentMode by viewModel.currentMode.collectAsState()
    val deviceLocationId by viewModel.deviceLocationId.collectAsState()
    val locations by viewModel.locations.collectAsState()
    val deviceLocationName = deviceLocationId?.let { id -> locations.find { it.id == id }?.name }

    // A new product with no picture from its source: offer to take one, once the scan's
    // own questions (the date) are out of the way
    val photoPrompt by viewModel.photoPrompt.collectAsState()
    photoPrompt?.takeIf { state !is AppState.Loading && state !is AppState.NeedsDate }?.let { prompt ->
        ProductPhotoPrompt(
            prompt = prompt,
            onPhotoTaken = viewModel::onProductPhotoTaken,
            onDismiss = viewModel::dismissPhotoPrompt,
        )
    }
    val context = LocalContext.current
    val soundOn by rememberUpdatedState(soundEnabled)
    val vibrationOn by rememberUpdatedState(vibrationEnabled)
    val systemHaptic = LocalHapticFeedback.current
    fun tick() {
        if (vibrationOn) systemHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    // ---- Sounds and vibration, as on Basil's scanner ----
    val systemVibrator = remember {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
            ?.defaultVibrator
            ?.takeIf { it.hasVibrator() }
    }
    fun vibrate(effect: VibrationEffect) {
        if (vibrationOn) systemVibrator?.vibrate(effect)
    }
    val errorPulse = longArrayOf(0, 250, 200, 250, 200, 250, 200, 250, 200, 250)
    val scanSounds = remember { ScanSounds(context.applicationContext) }
    DisposableEffect(scanSounds) { onDispose { scanSounds.release() } }
    LaunchedEffect(viewModel) {
        viewModel.sounds.collect { if (soundOn) scanSounds.play(it) }
    }
    LaunchedEffect(state) {
        when (val s = state) {
            is AppState.Success -> if (s.isPrinting || s.isOpened || s.isAddingToList) {
                vibrate(VibrationEffect.createWaveform(longArrayOf(0, 200, 100, 200), -1))
            } else {
                vibrate(VibrationEffect.createOneShot(200, VibrationEffect.DEFAULT_AMPLITUDE))
            }
            is AppState.NeedsDate -> if (s.scanErrorTrigger > 0) {
                vibrate(VibrationEffect.createWaveform(errorPulse, -1))
            } else {
                vibrate(VibrationEffect.createWaveform(longArrayOf(0, 150, 100, 150), -1))
            }
            else -> {}
        }
    }
    // ---- The camera: live unless off, refused, or a hardware scanner device ----
    val hasCameraScanning = onCameraScan != null
    var permissionGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val requestPermission = rememberCameraPermission(onGranted = { permissionGranted = true })
    // Off until asked for: a tap, or a volume button with that setting on
    var cameraOn by rememberSaveable { mutableStateOf(false) }
    var lastActivity by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state) { lastActivity = System.currentTimeMillis() }
    LaunchedEffect(cameraOn, lastActivity) {
        if (!cameraOn) return@LaunchedEffect
        delay(CAMERA_IDLE_MS)
        cameraOn = false
    }
    LaunchedEffect(cameraTriggers) {
        cameraTriggers?.collect {
            cameraOn = !cameraOn
            lastActivity = System.currentTimeMillis()
        }
    }
    // A volume press on another screen brought Basil here: start the camera
    LaunchedEffect(startCamera) {
        if (startCamera) {
            cameraOn = true
            lastActivity = System.currentTimeMillis()
            onCameraStarted()
        }
    }
    var showQuantityPrompt by remember { mutableStateOf(false) }
    LaunchedEffect(state) { if (state !is AppState.Success) showQuantityPrompt = false }
    // Busy or asking something: the camera watches but doesn't scan
    val paused = state is AppState.Loading ||
        state is AppState.NeedsDate ||
        state is AppState.DoNotBuyWarning ||
        state is AppState.ChildQuantityPrompt ||
        showQuantityPrompt
    val accent = currentMode.accent()

    // ---- Back: a result or mode closes before the tab bar's back ----
    val hasResult = state is AppState.Success || state is AppState.LinkingChild || state is AppState.Error
    BackHandler(enabled = hasResult) { viewModel.resetState() }
    BackHandler(enabled = currentMode == AppMode.BATCH_MOVE && !hasResult) {
        tick()
        viewModel.setMode(AppMode.PURCHASE)
    }

    // 12dp under the header, as on Stock, so the two boxes sit in the same place. Below
    // that, one even 20dp gap between the entry, the camera, the modes and the tab bar:
    // the 12dp spacing plus 8dp under the entry, 8dp over the modes and 20dp under them.
    val focusManager = LocalFocusManager.current
    Column(
        modifier = modifier
            .fillMaxSize()
            // A tap anywhere else lets go of the barcode field
            .clearFocusOnTap()
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Top: typing a barcode, for one that won't scan (a dedicated scanner has no need)
        if (!scanOnly) {
            ManualEntryRow(accent = accent, enabled = !paused, onSubmit = onManualScan)
        }

        // Middle: the camera, with results sliding up over its lower part
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            val areaHeight = maxHeight
            val sheetMaxHeight = areaHeight * 0.78f
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ViewfinderCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    hasCameraScanning = hasCameraScanning,
                    permissionGranted = permissionGranted,
                    onRequestPermission = requestPermission,
                    cameraOn = cameraOn,
                    onWakeCamera = {
                        focusManager.clearFocus()
                        cameraOn = true
                        lastActivity = System.currentTimeMillis()
                    },
                    paused = paused,
                    accent = accent,
                    loading = state as? AppState.Loading,
                    linkingProduct = (state as? AppState.LinkingChild)?.product?.name,
                    onScan = { code ->
                        lastActivity = System.currentTimeMillis()
                        onCameraScan?.invoke(code)
                    },
                )
            }

            val result = state.takeIf { hasResult }
            androidx.compose.animation.AnimatedVisibility(
                visible = result != null,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                // Keeps showing the last result while it slides away
                var shown by remember { mutableStateOf(result) }
                if (result != null) shown = result
                ResultSheet(
                    state = shown,
                    currentMode = currentMode,
                    resetDurationSeconds = resetDurationSeconds,
                    countdownPaused = showQuantityPrompt,
                    viewModel = viewModel,
                    onChangeQuantity = { showQuantityPrompt = true },
                    maxHeight = sheetMaxHeight,
                )
            }

        }

        // Bottom, under the thumb: what a scan will do
        Column(
            modifier = Modifier.padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
        when {
            currentMode == AppMode.BATCH_MOVE -> TransferBanner(
                locationName = (state as? AppState.BatchMoveActive)?.locationName,
                onEnd = {
                    tick()
                    viewModel.setMode(AppMode.PURCHASE)
                },
            )
            else -> {
                if (deviceLocationName != null && (currentMode == AppMode.PURCHASE || currentMode == AppMode.CONSUME)) {
                    LocationLine(
                        text = if (currentMode == AppMode.PURCHASE) "Purchases go to $deviceLocationName" else "Consumes from $deviceLocationName first",
                    )
                }
                ModeSelector(currentMode, withStock = scanOnly) { mode ->
                    if (mode != currentMode) tick()
                    viewModel.setMode(mode)
                }
            }
        }
        }
    }

    // ---- Prompts slide up as sheets over everything ----
    when (val s = state) {
        is AppState.NeedsDate -> ExpirationDatePrompt(
            product = s.product,
            estimatedPrice = s.estimatedPrice,
            scanErrorTrigger = s.scanErrorTrigger,
            defaultDays = s.shelfLifeDays,
            onSubmit = { date -> viewModel.confirmAction(s.product.id, s.amount, date, s.estimatedPrice, s.autoPrint) },
            onCancel = { viewModel.resetState() },
        )
        is AppState.DoNotBuyWarning -> DoNotBuyWarningDialog(
            productName = s.product.name,
            onConfirm = {
                viewModel.proceedAfterDoNotBuyWarning(
                    product = s.product,
                    estimatedPrice = s.estimatedPrice,
                    amount = s.amount,
                    autoPrint = s.autoPrint,
                    scannedBarcode = s.scannedBarcode,
                )
            },
            onCancel = { viewModel.resetState() },
        )
        is AppState.ChildQuantityPrompt -> ChildQuantityPrompt(
            product = s.product,
            onConfirm = { qty -> viewModel.confirmChildLink(s.product.id, s.parentBarcode, s.childBarcode, qty) },
            onCancel = { viewModel.resetState() },
        )
        is AppState.Success -> {
            val stockId = s.stockId
            if (showQuantityPrompt && s.product != null && stockId != null) {
                QuantityPrompt(
                    title = "Quantity Purchased",
                    question = "How many of this item did you buy?",
                    product = s.product,
                    initialQuantity = s.addedAmount,
                    presets = listOf(2.0, 3.0, 4.0, 6.0),
                    confirmLabel = "Save",
                    onConfirm = { total ->
                        showQuantityPrompt = false
                        viewModel.setPurchaseQuantity(stockId, total)
                    },
                    onCancel = { showQuantityPrompt = false },
                )
            }
        }
        else -> {}
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModeSelector(current: AppMode, withStock: Boolean, onSelect: (AppMode) -> Unit) {
    // The buttons pad themselves to a 48dp touch target around 40dp of button; trimming
    // that 4dp keeps the target but lets the gaps above and below be the ones drawn
    // Stock rides on the scanner's Inventory mode; MainActivity sends its scans to the
    // product's stock sheet instead of the scanner
    val modes = listOfNotNull(
        Triple(AppMode.PURCHASE, "Purchase", Icons.Filled.ShoppingCart),
        Triple(AppMode.CONSUME, "Consume", Icons.Filled.TakeoutDining),
        Triple(AppMode.INVENTORY, "Stock", StockIcons.Filled).takeIf { withStock },
    )
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().trimVertically(4.dp)) {
        modes.forEachIndexed { index, (mode, label, icon) ->
            val accent = mode.accent()
            SegmentedButton(
                selected = mode == current,
                onClick = { onSelect(mode) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = accent.copy(alpha = 0.22f),
                    activeContentColor = accent,
                    activeBorderColor = accent.copy(alpha = 0.7f),
                ),
                icon = { SegmentedButtonDefaults.Icon(active = mode == current) { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) } },
            ) {
                Text(label, maxLines = 1, fontWeight = if (mode == current) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}

@Composable
private fun LocationLine(text: String) {
    Row(
        modifier = Modifier.padding(start = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Filled.Place, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(16.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TransferBanner(locationName: String?, onEnd: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = TransferLavender.copy(alpha = 0.18f),
        border = BorderStroke(1.dp, TransferLavender.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Filled.MoveDown, contentDescription = null, tint = TransferLavender)
            Column(modifier = Modifier.weight(1f)) {
                Text("Moving scanned items to", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    locationName ?: "another location",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Button(
                onClick = onEnd,
                colors = ButtonDefaults.buttonColors(containerColor = ErrorRed, contentColor = Color.White),
            ) { Text("End", fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun ViewfinderCard(
    modifier: Modifier,
    hasCameraScanning: Boolean,
    permissionGranted: Boolean,
    onRequestPermission: () -> Unit,
    cameraOn: Boolean,
    onWakeCamera: () -> Unit,
    paused: Boolean,
    accent: Color,
    loading: AppState.Loading?,
    linkingProduct: String?,
    onScan: (String) -> Unit,
) {
    // The frosted plum of the barcode field above, which the camera's picture fades in
    // over once it starts; a scanner-only device shows its messages straight on the page,
    // and steps aside while a status takes the middle
    val shape = RoundedCornerShape(24.dp)
    val cameraLive = hasCameraScanning && permissionGranted && cameraOn
    Box(
        modifier = modifier
            .clip(shape)
            .then(
                if (hasCameraScanning) {
                    Modifier
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline, shape)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        when {
            !hasCameraScanning -> if (loading == null) CardMessage(
                icon = Icons.Filled.QrCodeScanner,
                title = "Ready to Scan",
                body = null,
                accent = accent,
            )
            !permissionGranted -> CardMessage(
                icon = Icons.Filled.NoPhotography,
                title = "Camera access needed",
                body = "Basil scans barcodes with the camera. Nothing is recorded or sent anywhere.",
                accent = accent,
                actionLabel = "Allow camera",
                onAction = onRequestPermission,
            )
            !cameraOn -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(onClick = onWakeCamera),
                contentAlignment = Alignment.Center,
            ) {
                CardMessage(
                    icon = Icons.Filled.PhotoCamera,
                    title = "Tap to Scan",
                    body = null,
                    accent = accent,
                )
            }
            else -> LiveScanCamera(
                paused = paused,
                accentColor = accent,
                onScan = onScan,
                modifier = Modifier.fillMaxSize(),
            )
        }

        linkingProduct?.let {
            CardBanner(
                icon = Icons.Filled.Link,
                text = "Linking to $it: scan the single item's barcode",
                color = InventoryBlue,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }

        if (loading != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (cameraLive) Modifier.background(Color.Black.copy(alpha = 0.6f)) else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(88.dp), strokeWidth = 2.dp, color = Color.White.copy(alpha = 0.6f))
                        val logo = when {
                            loading.showGemini -> R.drawable.gemini_logo
                            loading.showOff -> R.drawable.openfoodfacts_logo
                            loading.showGrocy -> R.drawable.grocy_g_logo
                            else -> null
                        }
                        logo?.let { Image(painter = painterResource(it), contentDescription = null, modifier = Modifier.size(40.dp)) }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        loading.message,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CardMessage(
    icon: ImageVector,
    title: String,
    body: String?,
    accent: Color,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(56.dp))
        Spacer(modifier = Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
        if (body != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.7f), textAlign = TextAlign.Center)
        }
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(16.dp))
            Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
private fun CardBanner(icon: ImageVector, text: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.Black.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.7f)),
        modifier = modifier.padding(12.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            Text(text, style = MaterialTheme.typography.labelLarge, color = Color.White)
        }
    }
}

@Composable
private fun ManualEntryRow(accent: Color, enabled: Boolean, onSubmit: (String) -> Unit) {
    var code by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    fun submit(keepFocus: Boolean = false) {
        val trimmed = code.trim()
        if (!enabled || trimmed.isEmpty()) return
        onSubmit(trimmed)
        code = ""
        if (!keepFocus) focus.clearFocus()
    }
    OutlinedTextField(
        value = code,
        onValueChange = { code = it },
        // Typing it in, the digits people leave off are the small ones outside the bars
        placeholder = { Text(if (focused) "Every digit, even the small end ones" else "Type a barcode", maxLines = 1) },
        leadingIcon = { Icon(Icons.Filled.Keyboard, contentDescription = null) },
        trailingIcon = {
            when {
                code.isNotBlank() -> IconButton(onClick = { submit() }, enabled = enabled) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Look up barcode",
                        tint = accent,
                    )
                }
                focused -> BarcodeDigitsExample(accent = accent)
            }
        },
        singleLine = true,
        // Read-only, not disabled, while a result shows: a disabled field drops focus,
        // which (after a key press) lands on the Transfer button for the next Enter
        readOnly = !enabled,
        // Drawn like Stock's search box: same shape and fill
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
        ),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { submit() }),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .onFocusChanged { focused = it.isFocused }
            .clearFocusOnKeyboardClose()
            .onPreviewKeyEvent { event ->
                // A physical Enter (a keyboard, or a scanner typing into the field) is taken
                // here, whole: submitted on release, with the field keeping focus for the next
                // code. Left to the field, it cleared focus mid-press; out of touch mode
                // Android then gave focus to the first button, Transfer, and the release
                // clicked it.
                if (event.key != Key.Enter && event.key != Key.NumPadEnter) return@onPreviewKeyEvent false
                if (event.type == KeyEventType.KeyUp) submit(keepFocus = true)
                true
            },
    )
}

/**
 * A little barcode with its digits under it, the small first and last ones (outside the
 * bars, and the easiest to miss) in [accent]: shown in the barcode field while typing.
 */
@Composable
private fun BarcodeDigitsExample(accent: Color) {
    val ink = Color.White.copy(alpha = 0.85f)
    Row(
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier
            .padding(end = 12.dp)
            .semantics { contentDescription = "Example: include the small digits at each end" },
    ) {
        Text("0", color = accent, fontSize = 10.sp, lineHeight = 10.sp, fontWeight = FontWeight.Bold)
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 2.dp)) {
            Canvas(modifier = Modifier.size(width = 46.dp, height = 16.dp)) {
                // Bar widths in thin units, alternating bar and gap
                val pattern = intArrayOf(1, 1, 1, 2, 2, 1, 1, 1, 3, 1, 1, 2, 1, 1, 2, 1, 1, 3, 1, 1, 2, 2, 1, 1, 1, 1, 1)
                val unit = size.width / pattern.sum()
                var x = 0f
                pattern.forEachIndexed { i, w ->
                    if (i % 2 == 0) drawRect(ink, topLeft = Offset(x, 0f), size = Size(w * unit, size.height))
                    x += w * unit
                }
            }
            Text("12345 67890", color = ink, fontSize = 7.sp, lineHeight = 8.sp, maxLines = 1)
        }
        Text("5", color = accent, fontSize = 10.sp, lineHeight = 10.sp, fontWeight = FontWeight.Bold)
    }
}

// ---------------------------------------------------------------- Result sheet

@Composable
private fun ResultSheet(
    state: AppState?,
    currentMode: AppMode,
    resetDurationSeconds: Int,
    countdownPaused: Boolean,
    viewModel: ScannerViewModel,
    onChangeQuantity: () -> Unit,
    maxHeight: androidx.compose.ui.unit.Dp,
) {
    val accent = when (state) {
        is AppState.Error -> ErrorRed
        else -> currentMode.accent()
    }
    Surface(
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 24.dp, bottomEnd = 24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
        shadowElevation = 12.dp,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = maxHeight),
    ) {
        Column {
            // Counts down to the scanner being ready again, as a ring around the close button.
            // Linking waits for its second scan, so it doesn't.
            val autoReset = state is AppState.Success || state is AppState.Error
            val countdown = if (autoReset) {
                rememberCountdown(
                    durationMillis = resetDurationSeconds * 1000L,
                    restartKey = state,
                    paused = countdownPaused,
                    onDone = { viewModel.resetState() },
                )
            } else {
                null
            }
            Spacer(modifier = Modifier.height(4.dp))
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    // An error is one line beside a 48dp close button: as much below it as above
                    .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = if (state is AppState.Error) 12.dp else 16.dp),
            ) {
                when (state) {
                    is AppState.Success -> SuccessSheetContent(state, currentMode, viewModel, onChangeQuantity, countdown)
                    is AppState.LinkingChild -> {
                        SheetCloseRow(title = "Link a single item", onClose = { viewModel.resetState() })
                        Text(
                            "Scan the barcode of one ${state.product.name} to link it to this pack.",
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                    }
                    is AppState.Error -> {
                        // Centred on the close button, so a one-line message isn't left at the top
                        // of the button's 48dp with a blank line's worth of space below it
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = ErrorRed, modifier = Modifier.size(28.dp))
                            Text(
                                state.error,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                modifier = Modifier.weight(1f),
                            )
                            CountdownCloseButton(countdown, ErrorRed) { viewModel.resetState() }
                        }
                    }
                    else -> {}
                }
            }
        }
    }
}

@Composable
private fun SheetCloseRow(title: String, onClose: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            title.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Close") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.SuccessSheetContent(
    state: AppState.Success,
    currentMode: AppMode,
    viewModel: ScannerViewModel,
    onChangeQuantity: () -> Unit,
    countdown: (() -> Float)?,
) {
    val product: ProductDetails? = state.product
    val accent = currentMode.accent()
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        if (product != null) {
            Box(modifier = Modifier.clip(RoundedCornerShape(14.dp))) {
                ProductImage(product, size = 72.dp, placeholder = true)
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(state.message, style = MaterialTheme.typography.titleLarge, color = accent, fontWeight = FontWeight.Bold)
            if (state.stockMessage.isNotEmpty()) {
                Text(state.stockMessage, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            state.locationNote?.let {
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Filled.Place, contentDescription = "Location", tint = SuccessGreen, modifier = Modifier.size(16.dp))
                    Text(it, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        CountdownCloseButton(countdown, accent) { viewModel.resetState() }
    }
    state.parentStock?.let {
        Spacer(modifier = Modifier.height(8.dp))
        ParentStockBadge(it)
    }
    if (state.freezeWarning) {
        Spacer(modifier = Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = ConsumeAmber, modifier = Modifier.size(18.dp))
            Text("This product is marked \"should not be frozen\"", style = MaterialTheme.typography.bodyMedium, color = ConsumeAmber)
        }
    }
    if (product == null) return

    // The mode's follow-up actions: the same one-word pills as the stock quick card
    val actions = buildList {
        if (currentMode == AppMode.PURCHASE && state.currentStock > 0.0) {
            if (state.stockId != null) {
                val qty = state.addedAmount
                val count = if (qty % 1.0 == 0.0) qty.toInt().toString() else qty.toString()
                add(SheetAction("Quantity $count", null, false, description = "Quantity: $count, change", onClick = onChangeQuantity))
            }
            add(SheetAction("Print", Icons.Filled.Print, state.isPrinting) {
                viewModel.performQuickAction(product.id, "print", state.stockId, state.addedAmount)
            })
            add(SheetAction("Open", Icons.Filled.TakeoutDining, state.isOpened) {
                viewModel.performQuickAction(product.id, "open", state.stockId)
            })
            state.lastScannedBarcode?.let { code ->
                add(SheetAction("Link", Icons.Filled.AddLink, false, description = "Link a single item") { viewModel.startLinkingChild(product, code) })
            }
        } else if (currentMode == AppMode.CONSUME && !state.isUndone) {
            if (state.transactionId != null) {
                add(SheetAction("Undo", Icons.AutoMirrored.Filled.Undo, false) { viewModel.undoConsume() })
            }
            add(SheetAction("Shop", Icons.Filled.AddShoppingCart, state.isAddingToList, description = "Add to shopping list") {
                viewModel.performQuickAction(product.id, "shopping_list")
            })
            add(SheetAction("Block", Icons.Filled.Block, state.isDoNotBuySet, description = "Mark do not buy") {
                viewModel.performQuickAction(product.id, "do_not_buy")
            })
        }
    }
    if (actions.isNotEmpty()) {
        Spacer(modifier = Modifier.height(12.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(end = 8.dp),
        ) {
            actions.forEach { action ->
                ActionPill(
                    label = action.label,
                    icon = action.icon,
                    onClick = { if (!action.busy) action.onClick() },
                    busy = action.busy,
                    description = action.description,
                    modifier = Modifier.height(48.dp),
                )
            }
        }
    }
}

private class SheetAction(
    val label: String,
    val icon: ImageVector?,
    val busy: Boolean,
    // Read out instead of the one-word label where that's too terse
    val description: String = label,
    val onClick: () -> Unit,
)

@Composable
private fun rememberCountdown(
    durationMillis: Long,
    restartKey: Any?,
    paused: Boolean,
    onDone: () -> Unit,
): () -> Float {
    val progress = remember(restartKey) { Animatable(1f) }
    val currentOnDone by rememberUpdatedState(onDone)
    LaunchedEffect(restartKey, paused) {
        if (paused) {
            progress.stop()
            return@LaunchedEffect
        }
        val remaining = (progress.value * durationMillis).toLong()
        progress.animateTo(0f, tween(durationMillis = remaining.toInt().coerceAtLeast(1), easing = LinearEasing))
        currentOnDone()
    }
    return { progress.value }
}

/**
 * The result card's close button. With a [countdown] (1 down to 0), a ring around the
 * X empties as the card's time runs out, clockwise from the top.
 */
@Composable
private fun CountdownCloseButton(countdown: (() -> Float)?, color: Color, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = if (countdown == null) Modifier else Modifier.drawBehind {
            val stroke = 2.5.dp.toPx()
            val diameter = 36.dp.toPx()
            val topLeft = Offset((size.width - diameter) / 2, (size.height - diameter) / 2)
            val arcSize = Size(diameter, diameter)
            drawArc(
                color = color.copy(alpha = 0.18f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke),
            )
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 360f * countdown(),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        },
    ) {
        Icon(Icons.Filled.Close, contentDescription = "Dismiss")
    }
}
