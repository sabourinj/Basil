package com.basil.grocyscanner.ui

import android.content.Context
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.AddLink
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.MoveDown
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.TakeoutDining
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.Dialog
import com.basil.grocyscanner.R
import com.basil.grocyscanner.ui.theme.DarkerHeaderPurple
import com.basil.grocyscanner.ui.theme.DeepPurple
import com.basil.grocyscanner.ui.theme.ErrorRed
import com.basil.grocyscanner.ui.theme.SuccessGreen
import com.basil.grocyscanner.viewmodel.AppMode
import com.basil.grocyscanner.viewmodel.ScannerViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GrocyScannerApp(
    viewModel: ScannerViewModel,
    resetDurationSeconds: Int,
    onNavigateToSettings: () -> Unit,
    // Takes camera scans; null when this device uses a hardware scanner
    onCameraScan: ((String) -> Unit)? = null,
    // The Sounds and Vibration settings
    soundEnabled: Boolean = true,
    vibrationEnabled: Boolean = true,
    // Volume-button presses that turn the camera on or off; null when not in use
    cameraTriggers: Flow<Unit>? = null
) {
    val state by viewModel.state.collectAsState()
    val currentMode by viewModel.currentMode.collectAsState()
    val context = LocalContext.current
    // Read through State so effects already running see a change
    val soundOn by rememberUpdatedState(soundEnabled)
    val vibrationOn by rememberUpdatedState(vibrationEnabled)
    // Button haptics, silenced along with every other vibration
    val systemHaptic = LocalHapticFeedback.current
    val haptic = remember(systemHaptic) {
        object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                if (vibrationOn) systemHaptic.performHapticFeedback(hapticFeedbackType)
            }
        }
    }

    // Transfer Mode: once an item is scanned with the camera, the camera turns itself
    // back on for the next one, until its X is tapped, it times out, or the mode ends
    var keepTransferCameraOn by remember { mutableStateOf(false) }
    LaunchedEffect(currentMode) {
        if (currentMode != AppMode.BATCH_MOVE) keepTransferCameraOn = false
    }
    val cameraScan: ((String) -> Unit)? = onCameraScan?.let { sink ->
        { code: String ->
            if (currentMode == AppMode.BATCH_MOVE) keepTransferCameraOn = true
            sink(code)
        }
    }

    // Scan buttons with no "Tap to Scan" box beside them open a pop-up viewfinder
    val openCameraPopup = rememberCameraScanner(
        onScan = { cameraScan?.invoke(it) },
        closeOnVolumeKeys = cameraTriggers != null
    )
    val openCameraCard: (() -> Unit)? = if (onCameraScan != null) openCameraPopup else null

    // Volume buttons: switch the "Tap to Scan" box's camera where there is one,
    // otherwise open the pop-up camera. Ignored while busy or under a prompt.
    val boxCameraToggles = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
    val latestState by rememberUpdatedState(state)
    val latestOpenCameraCard by rememberUpdatedState(openCameraCard)
    LaunchedEffect(cameraTriggers) {
        cameraTriggers?.collect {
            when (latestState) {
                is ScannerViewModel.AppState.Idle,
                is ScannerViewModel.AppState.BatchMoveActive -> boxCameraToggles.tryEmit(Unit)
                is ScannerViewModel.AppState.Success,
                is ScannerViewModel.AppState.InventoryResult,
                is ScannerViewModel.AppState.LinkingChild,
                is ScannerViewModel.AppState.Error,
                is ScannerViewModel.AppState.ShoppingList -> latestOpenCameraCard?.invoke()
                else -> {}
            }
        }
    }

    // Null on devices with nothing to vibrate, like a Raspberry Pi
    val systemVibrator = remember {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
            ?.defaultVibrator
            ?.takeIf { it.hasVibrator() }
    }
    fun vibrate(effect: VibrationEffect) {
        if (vibrationOn) systemVibrator?.vibrate(effect)
    }

    var showClearCompleted by remember { mutableStateOf(false) }

    val scanSounds = remember { ScanSounds(context.applicationContext) }
    DisposableEffect(scanSounds) {
        onDispose { scanSounds.release() }
    }
    LaunchedEffect(viewModel) {
        viewModel.sounds.collect { if (soundOn) scanSounds.play(it) }
    }

    LaunchedEffect(state) {
        when (val currentState = state) {
            is ScannerViewModel.AppState.Success -> {
                if (currentState.isPrinting || currentState.isOpened || currentState.isAddingToList) {
                    val pattern = longArrayOf(0, 200, 100, 200)
                    vibrate(VibrationEffect.createWaveform(pattern, -1))
                } else {
                    vibrate(VibrationEffect.createOneShot(200, VibrationEffect.DEFAULT_AMPLITUDE))
                }
            }
            is ScannerViewModel.AppState.InventoryResult -> {
                if (currentState.isOpened) {
                    val pattern = longArrayOf(0, 200, 100, 200)
                    vibrate(VibrationEffect.createWaveform(pattern, -1))
                } else {
                    vibrate(VibrationEffect.createOneShot(200, VibrationEffect.DEFAULT_AMPLITUDE))
                }
            }
            is ScannerViewModel.AppState.NeedsDate -> {
                if (currentState.scanErrorTrigger > 0) {
                    // Very strong 5-pulse error haptic, spread out
                    val pattern = longArrayOf(0, 250, 200, 250, 200, 250, 200, 250, 200, 250)
                    vibrate(VibrationEffect.createWaveform(pattern, -1))
                } else {
                    // Initial prompt haptic
                    val pattern = longArrayOf(0, 150, 100, 150)
                    vibrate(VibrationEffect.createWaveform(pattern, -1))
                }
            }
            else -> {}
        }
    }

    // The phone's back gesture leaves a mode the same way its bottom-bar
    // button does: the X for shopping, "End Transfer Mode" for transfers.
    BackHandler(enabled = state is ScannerViewModel.AppState.ShoppingList) {
        viewModel.resetState()
    }
    BackHandler(enabled = currentMode == AppMode.BATCH_MOVE && state !is ScannerViewModel.AppState.ShoppingList) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        viewModel.setMode(AppMode.PURCHASE)
    }

    // Shopping list haptics fire per scan outcome, not on every list refresh.
    val shopping = state as? ScannerViewModel.AppState.ShoppingList
    LaunchedEffect(shopping?.scanErrorTrigger) {
        if ((shopping?.scanErrorTrigger ?: 0L) > 0L) {
            val pattern = longArrayOf(0, 250, 200, 250, 200, 250, 200, 250, 200, 250)
            vibrate(VibrationEffect.createWaveform(pattern, -1))
        }
    }
    // Errors clear on the same timer as every other result screen
    LaunchedEffect(shopping?.scanErrorTrigger, shopping?.scanError) {
        val trigger = shopping?.scanErrorTrigger ?: return@LaunchedEffect
        if (shopping.scanError == null) return@LaunchedEffect
        kotlinx.coroutines.delay(resetDurationSeconds * 1000L)
        viewModel.clearShoppingScanError(trigger)
    }
    LaunchedEffect(shopping?.notice) {
        val notice = shopping?.notice ?: return@LaunchedEffect
        vibrate(VibrationEffect.createOneShot(200, VibrationEffect.DEFAULT_AMPLITUDE))
        kotlinx.coroutines.delay(resetDurationSeconds * 1000L)
        viewModel.clearShoppingNotice(notice)
    }
    LaunchedEffect(shopping?.sheet?.id) {
        val sheet = shopping?.sheet ?: return@LaunchedEffect
        if (sheet.isDoNotBuy) {
            vibrate(VibrationEffect.createWaveform(longArrayOf(0, 250, 200, 250), -1))
        } else {
            vibrate(VibrationEffect.createOneShot(200, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Basil", fontWeight = FontWeight.Bold)
                        Image(
                            painter = painterResource(id = R.drawable.basil_logo),
                            contentDescription = "Basil Logo",
                            modifier = Modifier.size(36.dp).padding(start = 8.dp, bottom = 2.dp)
                        )
                    }
                },
                actions = {
                    val shoppingState = state as? ScannerViewModel.AppState.ShoppingList
                    if (shoppingState != null) {
                        // Clear completed: dimmed when nothing is checked off
                        val completedCount = shoppingState.items.count { it.isDone() }
                        IconButton(
                            onClick = { showClearCompleted = true },
                            enabled = completedCount > 0 && !shoppingState.isProcessing
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteSweep,
                                contentDescription = "Clear completed items",
                                tint = if (completedCount > 0) Color.White else Color.White.copy(alpha = 0.3f)
                            )
                        }
                        if (showClearCompleted) {
                            ClearCompletedDialog(
                                count = completedCount,
                                onConfirm = {
                                    showClearCompleted = false
                                    viewModel.clearCompletedShoppingItems()
                                },
                                onDismiss = { showClearCompleted = false }
                            )
                        }
                        // While shopping: arm the next scan to go on the list instead of
                        // being bought. Filled in green while armed; tap again to cancel.
                        FilledIconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.toggleAddNextScanToList()
                                // With the camera, arming goes straight to the scan
                                if (!shoppingState.addNextScan) openCameraCard?.invoke()
                            },
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = if (shoppingState.addNextScan) SuccessGreen else Color.Transparent,
                                contentColor = if (shoppingState.addNextScan) DeepPurple else Color.White
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AddShoppingCart,
                                contentDescription = if (shoppingState.addNextScan) "Cancel adding to list" else "Add next scan to list"
                            )
                        }
                    } else {
                        IconButton(onClick = { viewModel.showShoppingList() }) {
                            Icon(imageVector = Icons.Filled.ShoppingCart, contentDescription = "Shopping List", tint = Color.White)
                        }
                    }
                    // Settings stays out of the way while shopping
                    if (shoppingState == null) {
                        IconButton(onClick = onNavigateToSettings) { Icon(imageVector = Icons.Filled.Settings, contentDescription = "Settings", tint = Color.White) }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DarkerHeaderPurple, titleContentColor = Color.White)
            )
        },
        bottomBar = {
            Surface(color = DarkerHeaderPurple) {
                if (currentMode == AppMode.BATCH_MOVE) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Button(
                            onClick = { 
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.setMode(AppMode.PURCHASE) 
                            },
                            modifier = Modifier.fillMaxWidth(0.8f),
                            colors = ButtonDefaults.buttonColors(containerColor = ErrorRed, contentColor = DeepPurple)
                        ) {
                            Text("End Transfer Mode", fontWeight = FontWeight.Bold)
                        }
                    }
                } else if (state is ScannerViewModel.AppState.ShoppingList) {
                    // Shopping has one job, so the mode buttons give way to its status
                    ShoppingStatusBar(
                        state = state as ScannerViewModel.AppState.ShoppingList,
                        onExit = { viewModel.resetState() },
                        onCameraScan = openCameraCard
                    )
                } else {
                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ModeButton("Purchase", currentMode == AppMode.PURCHASE) {
                            if (currentMode != AppMode.PURCHASE) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.setMode(AppMode.PURCHASE)
                        }
                        ModeButton("Consume", currentMode == AppMode.CONSUME) {
                            if (currentMode != AppMode.CONSUME) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.setMode(AppMode.CONSUME)
                        }
                        ModeButton("Inventory", currentMode == AppMode.INVENTORY) {
                            if (currentMode != AppMode.INVENTORY) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.setMode(AppMode.INVENTORY)
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            // Where a scan does something but there is no "Tap to Scan" box: not under a
            // prompt that rejects scans, not while busy, not while shopping (its status bar has one)
            val scanWelcome = when (state) {
                is ScannerViewModel.AppState.Success,
                is ScannerViewModel.AppState.InventoryResult,
                is ScannerViewModel.AppState.LinkingChild,
                is ScannerViewModel.AppState.Error -> true
                else -> false
            }
            if (openCameraCard != null && scanWelcome) CameraScanFab(onClick = openCameraCard)
        },
        containerColor = Color.Transparent
    ) { paddingValues ->
        Column(
            modifier = Modifier.padding(paddingValues).padding(16.dp).fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (state is ScannerViewModel.AppState.ShoppingList) Arrangement.Top else Arrangement.Center
        ) {
            when (val currentState = state) {
                is ScannerViewModel.AppState.Idle -> {
                    ReadyToScanBox(onCameraScan = cameraScan, cameraToggles = boxCameraToggles)
                }
                is ScannerViewModel.AppState.BatchMoveActive -> {
                    Icon(imageVector = Icons.Default.MoveDown, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(64.dp))
                    Spacer(modifier = Modifier.height(24.dp))
                    Text("Transferring to:", style = MaterialTheme.typography.titleMedium, color = Color.LightGray)
                    Text(text = currentState.locationName, style = MaterialTheme.typography.headlineMedium, color = Color.White, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Spacer(modifier = Modifier.height(24.dp))
                    // After a camera scan, the camera is back on for the next item
                    ReadyToScanBox(
                        width = 220.dp, height = 130.dp, fontSize = 18.sp,
                        onCameraScan = cameraScan,
                        autoStartCamera = keepTransferCameraOn,
                        onCameraStopped = { keepTransferCameraOn = false },
                        cameraToggles = boxCameraToggles
                    )
                }
                is ScannerViewModel.AppState.Loading -> {
                    Box(contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(100.dp), strokeWidth = 2.dp, color = Color.White.copy(alpha = 0.5f))
                        if (currentState.showGemini) {
                            Image(painter = painterResource(id = R.drawable.gemini_logo), contentDescription = null, modifier = Modifier.size(48.dp))
                        } else if (currentState.showOff) {
                            Image(painter = painterResource(id = R.drawable.openfoodfacts_logo), contentDescription = null, modifier = Modifier.size(48.dp))
                        } else if (currentState.showGrocy) {
                            Image(painter = painterResource(id = R.drawable.grocy_g_logo), contentDescription = null, modifier = Modifier.size(48.dp))
                        }
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                    Text(currentState.message, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, color = Color.White)
                }
                is ScannerViewModel.AppState.NeedsDate -> {
                    ExpirationDatePrompt(
                        product = currentState.product,
                        estimatedPrice = currentState.estimatedPrice,
                        scanErrorTrigger = currentState.scanErrorTrigger,
                        onSubmit = { date ->
                            viewModel.confirmAction(currentState.product.id, currentState.amount, date, currentState.estimatedPrice, currentState.autoPrint)
                        },
                        onCancel = { viewModel.resetState() }
                    )
                }
                is ScannerViewModel.AppState.DoNotBuyWarning -> {
                    DoNotBuyWarningDialog(
                        product = currentState.product,
                        onConfirm = {
                            viewModel.proceedAfterDoNotBuyWarning(
                                product = currentState.product,
                                estimatedPrice = currentState.estimatedPrice,
                                amount = currentState.amount,
                                autoPrint = currentState.autoPrint,
                                scannedBarcode = currentState.scannedBarcode
                            )
                        },
                        onCancel = { viewModel.resetState() }
                    )
                }
                is ScannerViewModel.AppState.Success -> {
                    val infiniteTransition = rememberInfiniteTransition(label = "blink")
                    val blinkAlpha by infiniteTransition.animateFloat(
                        initialValue = 1f, targetValue = 0.2f,
                        animationSpec = infiniteRepeatable(animation = tween(400, easing = LinearEasing), repeatMode = RepeatMode.Reverse),
                        label = "blinkAlpha"
                    )
                    var showQuantityPrompt by remember { mutableStateOf(false) }

                    Text(currentState.message, style = MaterialTheme.typography.headlineMedium, color = SuccessGreen, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)

                    if (currentState.stockMessage.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(text = currentState.stockMessage, style = MaterialTheme.typography.titleMedium, color = Color.LightGray, textAlign = TextAlign.Center)
                    }

                    currentState.parentStock?.let {
                        Spacer(modifier = Modifier.height(8.dp))
                        ParentStockBadge(it)
                    }

                    if (currentState.product != null) {
                        val prodId = currentState.product.id
                        if (currentMode == AppMode.PURCHASE && currentState.currentStock > 0.0) {
                            Spacer(modifier = Modifier.height(32.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                // How many identical items were bought; only for a fresh purchase
                                // (a linked multipack has no single stock entry to change)
                                if (currentState.stockId != null) {
                                    FilledIconButton(
                                        onClick = { showQuantityPrompt = true },
                                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.White, contentColor = DeepPurple),
                                        modifier = Modifier.size(64.dp)
                                    ) {
                                        val qty = currentState.addedAmount
                                        Text(
                                            text = "×" + (if (qty % 1.0 == 0.0) qty.toInt().toString() else qty.toString()),
                                            fontSize = 20.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.semantics { contentDescription = "Change quantity" }
                                        )
                                    }
                                }

                                FilledIconButton(
                                    onClick = { viewModel.performQuickAction(prodId, "print", currentState.stockId, currentState.addedAmount) },
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = if (currentState.isPrinting) Color.White.copy(alpha = blinkAlpha) else Color.White,
                                        contentColor = DeepPurple
                                    ),
                                    modifier = Modifier.size(64.dp)
                                ) { Icon(imageVector = Icons.Filled.Print, contentDescription = "Print Label", modifier = Modifier.size(32.dp)) }
                                
                                FilledIconButton(
                                    onClick = { viewModel.performQuickAction(prodId, "open", currentState.stockId) },
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = if (currentState.isOpened) Color.White.copy(alpha = blinkAlpha) else Color.White,
                                        contentColor = DeepPurple
                                    ),
                                    modifier = Modifier.size(64.dp)
                                ) { Icon(imageVector = Icons.Filled.TakeoutDining, contentDescription = "Mark Opened", modifier = Modifier.size(32.dp)) }
                                
                                if (currentState.lastScannedBarcode != null) {
                                    FilledIconButton(
                                        onClick = { viewModel.startLinkingChild(currentState.product, currentState.lastScannedBarcode) },
                                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.White, contentColor = DeepPurple),
                                        modifier = Modifier.size(64.dp)
                                    ) { Icon(imageVector = Icons.Filled.AddLink, contentDescription = "Link Child", modifier = Modifier.size(32.dp)) }
                                }
                            }
                        } else if (currentMode == AppMode.CONSUME && !currentState.isUndone) {
                            Spacer(modifier = Modifier.height(32.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                                if (currentState.transactionId != null) {
                                    FilledIconButton(
                                        onClick = { viewModel.undoConsume() },
                                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.White, contentColor = DeepPurple),
                                        modifier = Modifier.size(64.dp)
                                    ) { Icon(imageVector = Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo Consume", modifier = Modifier.size(32.dp)) }
                                }

                                FilledIconButton(
                                    onClick = { viewModel.performQuickAction(prodId, "shopping_list") },
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = if (currentState.isAddingToList) Color.White.copy(alpha = blinkAlpha) else Color.White,
                                        contentColor = DeepPurple
                                    ),
                                    modifier = Modifier.size(64.dp)
                                ) { Icon(imageVector = Icons.Filled.AddShoppingCart, contentDescription = "Add to Shopping List", modifier = Modifier.size(32.dp)) }

                                FilledIconButton(
                                    onClick = { viewModel.performQuickAction(prodId, "do_not_buy") },
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = if (currentState.isDoNotBuySet) Color.White.copy(alpha = blinkAlpha) else Color.White,
                                        contentColor = DeepPurple
                                    ),
                                    modifier = Modifier.size(64.dp)
                                ) { Icon(imageVector = Icons.Filled.Block, contentDescription = "Mark Do Not Buy", modifier = Modifier.size(32.dp)) }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(32.dp))
                    // Paused while the quantity prompt is open, so the result screen waits for it
                    if (!showQuantityPrompt) {
                        AutoResetCountdown(
                            durationMillis = resetDurationSeconds * 1000L,
                            message = if (currentMode == AppMode.BATCH_MOVE) "Ready for Next..." else "Ready to Scan...",
                            resetTrigger = currentState,
                            onTimeout = { viewModel.resetState() }
                        )
                    }

                    val quantityStockId = currentState.stockId
                    if (showQuantityPrompt && currentState.product != null && quantityStockId != null) {
                        QuantityPrompt(
                            title = "Quantity Purchased",
                            question = "How many of this item did you buy?",
                            product = currentState.product,
                            initialQuantity = currentState.addedAmount,
                            presets = listOf(2.0, 3.0, 4.0, 6.0),
                            confirmLabel = "Save",
                            onConfirm = { total ->
                                showQuantityPrompt = false
                                viewModel.setPurchaseQuantity(quantityStockId, total)
                            },
                            onCancel = { showQuantityPrompt = false }
                        )
                    }
                }
                is ScannerViewModel.AppState.InventoryResult -> {
                    InventoryResultView(currentState = currentState, viewModel = viewModel)
                }
                is ScannerViewModel.AppState.ShoppingList -> {
                    // The purchase sheet floats over the list, so the list stays in view.
                    Box(modifier = Modifier.fillMaxSize()) {
                        // Progress and errors show in the bottom status bar
                        ShoppingListView(
                            items = currentState.items,
                            newlyAddedProductId = currentState.newlyAddedProductId,
                            onToggleDone = { item -> viewModel.markItemAsDone(item) }
                        )
                        currentState.sheet?.let { sheet ->
                            PurchaseSheetCard(
                                sheet = sheet,
                                onUndo = { viewModel.undoShoppingPurchase() },
                                onDismiss = { viewModel.dismissPurchaseSheet(sheet.id) },
                                modifier = Modifier.align(Alignment.BottomCenter)
                            )
                        }
                    }
                }
                is ScannerViewModel.AppState.LinkingChild -> {
                    Text("Linking to: ${currentState.product.name}", style = MaterialTheme.typography.headlineSmall, color = Color.White, textAlign = TextAlign.Center)
                    Spacer(modifier = Modifier.height(24.dp))
                    Text("Now scan the SINGLE ITEM barcode", style = MaterialTheme.typography.titleMedium, color = SuccessGreen, textAlign = TextAlign.Center)
                    Spacer(modifier = Modifier.height(48.dp))
                    Button(
                        onClick = { viewModel.resetState() },
                        modifier = Modifier.fillMaxWidth(0.8f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = DeepPurple)
                    ) {
                        Text("Cancel", fontWeight = FontWeight.Bold)
                    }
                }
                is ScannerViewModel.AppState.ChildQuantityPrompt -> {
                    ChildQuantityPrompt(
                        product = currentState.product,
                        onConfirm = { qty ->
                            viewModel.confirmChildLink(currentState.product.id, currentState.parentBarcode, currentState.childBarcode, qty)
                        },
                        onCancel = { viewModel.resetState() }
                    )
                }
                is ScannerViewModel.AppState.Error -> {
                    Text(text = currentState.error, color = ErrorRed, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(16.dp))
                    if (currentMode == AppMode.CONSUME || currentMode == AppMode.BATCH_MOVE) {
                        AutoResetCountdown(durationMillis = resetDurationSeconds * 1000L, message = "Auto-clearing...", resetTrigger = currentState, onTimeout = { viewModel.resetState() })
                    } else {
                        Button(onClick = { viewModel.resetState() }, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = DeepPurple)) { Text("Clear Error") }
                    }
                }
            }
        }
    }
}

@Composable
fun AutoResetCountdown(durationMillis: Long, message: String, resetTrigger: Any? = Unit, onTimeout: () -> Unit) {
    var progress by remember(resetTrigger) { mutableStateOf(1f) }
    LaunchedEffect(durationMillis, resetTrigger) {
        val startTime = System.currentTimeMillis()
        while (System.currentTimeMillis() - startTime < durationMillis) {
            val elapsed = System.currentTimeMillis() - startTime
            progress = 1f - (elapsed.toFloat() / durationMillis)
            kotlinx.coroutines.delay(16)
        }
        onTimeout()
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center) {
            CircularProgressIndicator(progress = { progress }, color = Color.White, strokeWidth = 4.dp)
            Text(text = ((durationMillis * progress) / 1000).toInt().plus(1).toString(), style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(message)
    }
}

@Composable
fun ReadyToScanBox(
    width: androidx.compose.ui.unit.Dp = 280.dp,
    height: androidx.compose.ui.unit.Dp = 180.dp,
    fontSize: androidx.compose.ui.unit.TextUnit = 24.sp,
    // Set when scanning with the camera: tapping the box turns it into the live camera
    onCameraScan: ((String) -> Unit)? = null,
    // Camera already on when the box appears; [onCameraStopped] runs if it is turned off unused
    autoStartCamera: Boolean = false,
    onCameraStopped: () -> Unit = {},
    // Each emission turns the box's camera on or off (volume buttons)
    cameraToggles: Flow<Unit>? = null
) {
    if (onCameraScan == null) {
        ScanBoxFrame(width, height) {
            Text(text = "Ready to Scan", fontSize = fontSize, fontWeight = FontWeight.SemiBold, color = Color.White)
        }
    } else {
        InlineCameraScan(
            onScan = onCameraScan,
            width = width,
            height = height,
            modifier = Modifier.padding(24.dp),
            autoStart = autoStartCamera,
            onStopped = onCameraStopped,
            toggles = cameraToggles
        ) { start ->
            ScanBoxFrame(width, height, padded = false, onClick = start) {
                Text(text = "Tap to Scan", fontSize = fontSize, fontWeight = FontWeight.SemiBold, color = Color.White)
            }
        }
    }
}

@Composable
private fun ScanBoxFrame(
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    padded: Boolean = true,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .then(if (padded) Modifier.padding(24.dp) else Modifier)
            .size(width = width, height = height)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .scanCornerBrackets(width),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}
