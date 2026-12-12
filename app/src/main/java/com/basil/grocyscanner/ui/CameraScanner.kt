package com.basil.grocyscanner.ui

import androidx.compose.ui.draw.alpha
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.lifecycle.Observer
import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.basil.grocyscanner.ui.theme.DeepPurple
import com.basil.grocyscanner.ui.theme.SuccessGreen
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.hypot
import com.basil.grocyscanner.ui.components.rememberBasilMessage

/**
 * Whether this device scans with its camera instead of a hardware scanner.
 * Asked on first run, and again after Logout / Disconnect in Settings. Installs from before camera
 * support have no answer saved, and keep using the hardware scanner.
 */
object CameraScanning {
    const val PREF_KEY = "CAMERA_SCAN"

    fun hasCamera(context: Context): Boolean =
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
}

// An open viewfinder that hasn't read anything turns itself off after this long
private const val VIEWFINDER_TIMEOUT_MS = 30_000L

/**
 * Returns a function that runs [onGranted] once camera access is allowed,
 * asking for it first if needed.
 */
@Composable
fun rememberCameraPermission(onGranted: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val showMessage = rememberBasilMessage()
    val currentOnGranted by rememberUpdatedState(onGranted)

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            currentOnGranted()
        } else {
            val activity = context.findActivity()
            val canAskAgain = activity?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == true
            if (canAskAgain) {
                showMessage("Basil needs the camera to scan barcodes", true)
            } else {
                // Refused for good: the only way back is the app's system settings
                showMessage("Allow camera access in Basil's settings to scan", true)
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    return remember {
        {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                currentOnGranted()
            } else {
                permissionLauncher.launch(Manifest.permission.CAMERA)
            }
        }
    }
}

/**
 * A "Tap to Scan" area that becomes the live camera in place. [idle] draws the
 * area while the camera is off and is handed the function that turns it on.
 * The first code read goes to [onScan] and the camera turns off again.
 *
 * With [autoStart], the camera is already on when the area appears (if access
 * was granted before). [onStopped] runs when the camera turns off without a
 * scan: its X was tapped, it timed out, or a [toggles] emission turned it off.
 */
@Composable
fun InlineCameraScan(
    onScan: (String) -> Unit,
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier,
    autoStart: Boolean = false,
    onStopped: () -> Unit = {},
    toggles: Flow<Unit>? = null,
    idle: @Composable (start: () -> Unit) -> Unit
) {
    val context = LocalContext.current
    var active by remember {
        mutableStateOf(
            autoStart && ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val start = rememberCameraPermission { active = true }
    val currentOnStopped by rememberUpdatedState(onStopped)
    val stop = {
        active = false
        currentOnStopped()
    }
    // Volume buttons: each press turns the camera on or off
    if (toggles != null) {
        LaunchedEffect(toggles) {
            toggles.collect { if (active) stop() else start() }
        }
    }

    if (active) {
        LaunchedEffect(Unit) {
            delay(VIEWFINDER_TIMEOUT_MS)
            stop()
        }
        Box(
            modifier = modifier
                .size(width = width, height = height)
                .clip(RoundedCornerShape(4.dp))
                .background(CameraBoxColor)
                .scanCornerBrackets(width)
        ) {
            CameraViewfinder(
                onResult = {
                    active = false
                    onScan(it)
                },
                modifier = Modifier.fillMaxSize()
            )
            IconButton(
                onClick = stop,
                // Top left: the light has the top right, as in every viewfinder
                modifier = Modifier.align(Alignment.TopStart).padding(10.dp).size(44.dp).background(Color.Black.copy(alpha = 0.45f), CircleShape)
            ) {
                Icon(imageVector = Icons.Filled.Close, contentDescription = "Stop camera", tint = Color.White, modifier = Modifier.size(22.dp))
            }
        }
    } else {
        Box(modifier = modifier) { idle(start) }
    }
}

/**
 * Returns a function that opens a small pop-up viewfinder, for scan buttons
 * that have no "Tap to Scan" area beside them. The first code read goes to
 * [onScan] and the pop-up closes. With [closeOnVolumeKeys], a volume button
 * press closes it too (the pop-up is its own window, so it gets those presses).
 */
@Composable
fun rememberCameraScanner(onScan: (String) -> Unit, closeOnVolumeKeys: Boolean = false): () -> Unit {
    var showScanner by remember { mutableStateOf(false) }
    val currentOnScan by rememberUpdatedState(onScan)

    if (showScanner) {
        CameraScanCard(
            onResult = { code ->
                showScanner = false
                currentOnScan(code)
            },
            onDismiss = { showScanner = false },
            closeOnVolumeKeys = closeOnVolumeKeys
        )
    }

    return rememberCameraPermission { showScanner = true }
}

/**
 * The corner brackets of the "Ready to Scan" box, drawn over the content so
 * they stay visible on top of a live camera feed.
 */
fun Modifier.scanCornerBrackets(boxWidth: Dp, color: Color = Color.White.copy(alpha = 0.7f)): Modifier =
    drawWithContent {
        drawContent()
        val strokeWidthPx = 4.dp.toPx()
        val cornerLengthPx = (boxWidth.toPx() * 0.15f).coerceAtLeast(20.dp.toPx())
        val w = size.width
        val h = size.height
        drawLine(color, Offset(0f, 0f), Offset(cornerLengthPx, 0f), strokeWidthPx)
        drawLine(color, Offset(0f, 0f), Offset(0f, cornerLengthPx), strokeWidthPx)
        drawLine(color, Offset(w, 0f), Offset(w - cornerLengthPx, 0f), strokeWidthPx)
        drawLine(color, Offset(w, 0f), Offset(w, cornerLengthPx), strokeWidthPx)
        drawLine(color, Offset(0f, h), Offset(cornerLengthPx, h), strokeWidthPx)
        drawLine(color, Offset(0f, h), Offset(0f, h - cornerLengthPx), strokeWidthPx)
        drawLine(color, Offset(w, h), Offset(w - cornerLengthPx, h), strokeWidthPx)
        drawLine(color, Offset(w, h), Offset(w, h - cornerLengthPx), strokeWidthPx)
    }

/** Pop-up card holding a viewfinder the size of the "Tap to Scan" box, over a dimmed screen. */
@Composable
private fun CameraScanCard(onResult: (String) -> Unit, onDismiss: () -> Unit, closeOnVolumeKeys: Boolean) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        LaunchedEffect(Unit) {
            delay(VIEWFINDER_TIMEOUT_MS)
            onDismiss()
        }
        // Volume buttons close the pop-up, the same press that would have opened it
        val focusRequester = remember { FocusRequester() }
        if (closeOnVolumeKeys) {
            LaunchedEffect(Unit) { focusRequester.requestFocus() }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .background(DeepPurple, RoundedCornerShape(16.dp))
                .padding(16.dp)
                .then(
                    if (!closeOnVolumeKeys) Modifier
                    else Modifier
                        .onPreviewKeyEvent { event ->
                            if (event.key != Key.VolumeUp && event.key != Key.VolumeDown) return@onPreviewKeyEvent false
                            if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) onDismiss()
                            true // consumed, so the volume doesn't change
                        }
                        .focusRequester(focusRequester)
                        .focusable()
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.55f)
                    .clip(RoundedCornerShape(4.dp))
                    .background(CameraBoxColor)
                    .scanCornerBrackets(280.dp)
            ) {
                CameraViewfinder(onResult = onResult, modifier = Modifier.fillMaxSize())
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                "Point the camera at a barcode",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            TextButton(onClick = onDismiss) { Text("Cancel", color = Color.LightGray) }
        }
    }
}

// Retail codes, Grocy's own labels (Code 128 / Data Matrix / QR) and setup QR codes
private val SCAN_FORMATS = intArrayOf(
    Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E,
    Barcode.FORMAT_CODE_128, Barcode.FORMAT_CODE_39, Barcode.FORMAT_CODE_93, Barcode.FORMAT_ITF,
    Barcode.FORMAT_QR_CODE, Barcode.FORMAT_DATA_MATRIX
)

private fun Barcode.is2D() = format == Barcode.FORMAT_QR_CODE || format == Barcode.FORMAT_DATA_MATRIX

/**
 * Live back-camera feed that reads one barcode and hands it to [onResult].
 * The camera runs only while this is on screen. A light toggle sits in the
 * corner when the camera has a flash.
 */
@OptIn(ExperimentalGetImage::class)
@Composable
fun CameraViewfinder(onResult: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val showMessage = rememberBasilMessage()
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnResult by rememberUpdatedState(onResult)
    var camera by remember { mutableStateOf<Camera?>(null) }
    var torchOn by remember { mutableStateOf(false) }

    val previewView = rememberCameraPreviewView()

    DisposableEffect(lifecycleOwner) {
        val executor = Executors.newSingleThreadExecutor()
        val scanner = BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder().setBarcodeFormats(SCAN_FORMATS[0], *SCAN_FORMATS.copyOfRange(1, SCAN_FORMATS.size)).build()
        )
        val delivered = AtomicBoolean(false)
        var lastCandidate: String? = null
        val mainExecutor = ContextCompat.getMainExecutor(context)

        val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
        val analysis = ImageAnalysis.Builder()
            // 1D barcodes need more pixels than ImageAnalysis's 640x480 default
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setResolutionStrategy(ResolutionStrategy(Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                    .build()
            )
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()

        analysis.setAnalyzer(executor) { proxy ->
            val mediaImage = proxy.image
            if (mediaImage == null || delivered.get()) {
                proxy.close()
                return@setAnalyzer
            }
            val rotation = proxy.imageInfo.rotationDegrees
            val image = InputImage.fromMediaImage(mediaImage, rotation)
            scanner.process(image)
                .addOnSuccessListener { barcodes ->
                    // Several codes in view: take the one nearest the middle
                    val cx = image.width / 2f
                    val cy = image.height / 2f
                    val (w, h) = if (rotation % 180 == 0) cx to cy else cy to cx
                    val best = barcodes
                        .filter { !it.rawValue.isNullOrBlank() }
                        .minByOrNull { b -> b.boundingBox?.let { hypot(it.exactCenterX() - w, it.exactCenterY() - h) } ?: Float.MAX_VALUE }
                    if (best == null) {
                        lastCandidate = null
                        return@addOnSuccessListener
                    }
                    val value = best.rawValue!!.trim()
                    // QR/Data Matrix carry their own error correction; a 1D code must
                    // read the same in two frames in a row to rule out a misread.
                    val confirmed = best.is2D() || value == lastCandidate
                    lastCandidate = value
                    if (confirmed && delivered.compareAndSet(false, true)) {
                        mainExecutor.execute { currentOnResult(value) }
                    }
                }
                .addOnCompleteListener { proxy.close() }
        }

        val providerFuture = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        var disposed = false
        providerFuture.addListener({
            if (disposed) return@addListener
            try {
                provider = providerFuture.get().also {
                    camera = it.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                }
            } catch (e: Exception) {
                showMessage("Couldn't open the camera", true)
            }
        }, mainExecutor)

        onDispose {
            disposed = true
            delivered.set(true)
            provider?.unbind(preview, analysis)
            analysis.clearAnalyzer()
            scanner.close()
            executor.shutdown()
        }
    }

    Box(modifier = modifier) {
        CameraFeed(previewView, modifier = Modifier.fillMaxSize())
        if (camera?.cameraInfo?.hasFlashUnit() == true) {
            TorchButton(
                on = torchOn,
                onToggle = {
                    torchOn = !torchOn
                    camera?.cameraControl?.enableTorch(torchOn)
                },
                accentColor = SuccessGreen,
                modifier = Modifier.align(Alignment.TopEnd),
            )
        }
    }
}

/**
 * A camera preview for Basil's viewfinders: it fills and crops to its box, clips to the
 * box's rounded shape (TextureView-backed), and is see-through until the first frame,
 * so the box behind it shows instead of black while the camera starts.
 */
@Composable
fun rememberCameraPreviewView(): PreviewView {
    val context = LocalContext.current
    return remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
        }
    }
}

/**
 * Shows [previewView]'s feed, fading it in once frames arrive rather than flashing black
 * while the camera starts. Put it over the frosted plum box ([CameraBoxColor]).
 */
@Composable
fun CameraFeed(previewView: PreviewView, modifier: Modifier = Modifier) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var streaming by remember { mutableStateOf(false) }
    DisposableEffect(previewView, lifecycleOwner) {
        val observer = Observer<PreviewView.StreamState> { streaming = it == PreviewView.StreamState.STREAMING }
        previewView.previewStreamState.observe(lifecycleOwner, observer)
        onDispose { previewView.previewStreamState.removeObserver(observer) }
    }
    val alpha by animateFloatAsState(if (streaming) 1f else 0f, tween(250), label = "camera feed")
    AndroidView(factory = { previewView }, modifier = modifier.alpha(alpha))
}

/**
 * The flashlight toggle every viewfinder shows when the camera has a flash. Put it in the
 * viewfinder's top right corner.
 */
@Composable
fun TorchButton(on: Boolean, onToggle: () -> Unit, accentColor: Color, modifier: Modifier = Modifier) {
    IconButton(
        onClick = onToggle,
        modifier = modifier
            .padding(10.dp)
            .size(44.dp)
            .background(Color.Black.copy(alpha = 0.45f), CircleShape),
    ) {
        Icon(
            imageVector = if (on) Icons.Filled.FlashlightOn else Icons.Filled.FlashlightOff,
            contentDescription = if (on) "Turn off light" else "Turn on light",
            tint = if (on) accentColor else Color.White,
            modifier = Modifier.size(22.dp),
        )
    }
}

/** The box a viewfinder sits in while its camera starts: the frosted plum of Basil's fields. */
val CameraBoxColor: Color
    @Composable get() = MaterialTheme.colorScheme.surface

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** First-run question: which scanner this device will use. */
@Composable
fun ScannerChoiceScreen(onChoose: (useCamera: Boolean) -> Unit) {
    SetupScaffold {
        Text("How will you scan?", style = MaterialTheme.typography.headlineMedium, color = Color.White, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            "Basil works with a scanner device's built-in barcode reader, a USB or Bluetooth barcode scanner, or this phone's camera. To change this later, use Logout / Disconnect in Settings.",
            textAlign = TextAlign.Center,
            color = Color.LightGray
        )
        Spacer(modifier = Modifier.height(32.dp))
        ScannerChoiceCard(
            title = "Phone camera",
            icon = Icons.Filled.PhotoCamera,
            onClick = { onChoose(true) }
        )
        Spacer(modifier = Modifier.height(16.dp))
        ScannerChoiceCard(
            title = "Hardware scanner (built-in or USB)",
            icon = Icons.Filled.QrCodeScanner,
            onClick = { onChoose(false) }
        )
    }
}

@Composable
private fun ScannerChoiceCard(title: String, icon: ImageVector, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White.copy(alpha = 0.08f), MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .padding(20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(32.dp))
        Spacer(modifier = Modifier.width(16.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
    }
}
