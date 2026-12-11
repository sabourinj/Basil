package com.basil.grocyscanner.ui.scan

import android.util.Size
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.hypot
import androidx.compose.ui.geometry.Size as GeoSize
import com.basil.grocyscanner.ui.components.rememberBasilMessage

private val LIVE_SCAN_FORMATS = intArrayOf(
    Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E,
    Barcode.FORMAT_CODE_128, Barcode.FORMAT_CODE_39, Barcode.FORMAT_CODE_93, Barcode.FORMAT_ITF,
    Barcode.FORMAT_QR_CODE, Barcode.FORMAT_DATA_MATRIX,
)

/**
 * How long a code that was just delivered must be out of view before the same code
 * counts again. Holding a product under the camera scans it once; take it away and
 * bring it back to scan another of the same.
 */
private const val SAME_CODE_GONE_MS = 1_200L

/**
 * The always-on camera of the Scan tab. Reads continuously and hands each new code to
 * [onScan]. While [paused] (busy, or a prompt is open) frames are still watched, so a
 * product left in view isn't scanned again when the camera resumes.
 */
@Composable
fun LiveScanCamera(
    paused: Boolean,
    accentColor: Color,
    onScan: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val showMessage = rememberBasilMessage()
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnScan by rememberUpdatedState(onScan)
    val pausedFlag = remember { AtomicBoolean(paused) }
    LaunchedEffect(paused) { pausedFlag.set(paused) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var torchOn by remember { mutableStateOf(false) }

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            // TextureView-backed, so the feed clips to the card's rounded shape
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    DisposableEffect(lifecycleOwner) {
        val executor = Executors.newSingleThreadExecutor()
        val scanner = BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder()
                .setBarcodeFormats(LIVE_SCAN_FORMATS[0], *LIVE_SCAN_FORMATS.copyOfRange(1, LIVE_SCAN_FORMATS.size))
                .build()
        )
        val mainExecutor = ContextCompat.getMainExecutor(context)
        val closed = AtomicBoolean(false)
        // Read and written only by the main-thread listeners below
        var lastCandidate: String? = null
        var lastDelivered: String? = null
        var lastDeliveredSeenAt = 0L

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
            if (mediaImage == null || closed.get()) {
                proxy.close()
                return@setAnalyzer
            }
            val rotation = proxy.imageInfo.rotationDegrees
            val image = InputImage.fromMediaImage(mediaImage, rotation)
            scanner.process(image)
                .addOnSuccessListener { barcodes ->
                    val now = System.currentTimeMillis()
                    // Several codes in view: take the one nearest the middle
                    val cx = image.width / 2f
                    val cy = image.height / 2f
                    val (w, h) = if (rotation % 180 == 0) cx to cy else cy to cx
                    val values = barcodes.mapNotNull { it.rawValue?.trim()?.takeIf(String::isNotEmpty) }
                    if (lastDelivered != null && lastDelivered in values) lastDeliveredSeenAt = now
                    val best = barcodes
                        .filter { !it.rawValue.isNullOrBlank() }
                        .minByOrNull { b -> b.boundingBox?.let { hypot(it.exactCenterX() - w, it.exactCenterY() - h) } ?: Float.MAX_VALUE }
                    if (best == null) {
                        lastCandidate = null
                        return@addOnSuccessListener
                    }
                    val value = best.rawValue!!.trim()
                    // QR/Data Matrix carry their own error correction; a 1D code must
                    // read the same in two frames in a row to rule out a misread
                    val is2D = best.format == Barcode.FORMAT_QR_CODE || best.format == Barcode.FORMAT_DATA_MATRIX
                    val confirmed = is2D || value == lastCandidate
                    lastCandidate = value
                    if (!confirmed || pausedFlag.get()) return@addOnSuccessListener
                    val stillInView = value == lastDelivered && now - lastDeliveredSeenAt < SAME_CODE_GONE_MS
                    if (stillInView) return@addOnSuccessListener
                    lastDelivered = value
                    lastDeliveredSeenAt = now
                    mainExecutor.execute { if (!closed.get()) currentOnScan(value) }
                }
                .addOnCompleteListener { proxy.close() }
        }

        val providerFuture = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        providerFuture.addListener({
            if (closed.get()) return@addListener
            try {
                provider = providerFuture.get().also {
                    camera = it.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                }
            } catch (e: Exception) {
                showMessage("Couldn't open the camera", true)
            }
        }, mainExecutor)

        onDispose {
            closed.set(true)
            provider?.unbind(preview, analysis)
            analysis.clearAnalyzer()
            scanner.close()
            executor.shutdown()
            camera = null
            torchOn = false
        }
    }

    Box(modifier = modifier) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        ScannerReticle(accentColor = accentColor, isPaused = paused, modifier = Modifier.fillMaxSize())
        if (camera?.cameraInfo?.hasFlashUnit() == true) {
            IconButton(
                onClick = {
                    torchOn = !torchOn
                    camera?.cameraControl?.enableTorch(torchOn)
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .size(44.dp)
                    .background(Color.Black.copy(alpha = 0.45f), CircleShape),
            ) {
                Icon(
                    imageVector = if (torchOn) Icons.Filled.FlashlightOn else Icons.Filled.FlashlightOff,
                    contentDescription = if (torchOn) "Turn off light" else "Turn on light",
                    tint = if (torchOn) accentColor else Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

/** Dimmed surround, a clear window with corner brackets, and a sweeping beam while live. */
@Composable
private fun ScannerReticle(
    accentColor: Color,
    isPaused: Boolean,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "scanner_beam")
    val beamProgress by transition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1700, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "beam_y",
    )

    Canvas(modifier = modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        val boxWidth = size.width * 0.78f
        val boxHeight = (size.height * 0.5f).coerceAtMost(boxWidth * 0.68f)
        val left = (size.width - boxWidth) / 2f
        val top = (size.height - boxHeight) / 2f
        val radius = CornerRadius(18.dp.toPx(), 18.dp.toPx())

        drawRect(color = Color.Black.copy(alpha = 0.45f))
        drawRoundRect(
            color = Color.Transparent,
            topLeft = Offset(left, top),
            size = GeoSize(boxWidth, boxHeight),
            cornerRadius = radius,
            blendMode = BlendMode.Clear,
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.25f),
            topLeft = Offset(left, top),
            size = GeoSize(boxWidth, boxHeight),
            cornerRadius = radius,
            style = Stroke(width = 1.dp.toPx()),
        )

        val len = 24.dp.toPx()
        val stroke = 3.5.dp.toPx()
        val c = if (isPaused) Color.White.copy(alpha = 0.55f) else accentColor
        val right = left + boxWidth
        val bottom = top + boxHeight
        drawLine(c, Offset(left, top + len), Offset(left, top), stroke, StrokeCap.Round)
        drawLine(c, Offset(left, top), Offset(left + len, top), stroke, StrokeCap.Round)
        drawLine(c, Offset(right - len, top), Offset(right, top), stroke, StrokeCap.Round)
        drawLine(c, Offset(right, top), Offset(right, top + len), stroke, StrokeCap.Round)
        drawLine(c, Offset(left, bottom - len), Offset(left, bottom), stroke, StrokeCap.Round)
        drawLine(c, Offset(left, bottom), Offset(left + len, bottom), stroke, StrokeCap.Round)
        drawLine(c, Offset(right - len, bottom), Offset(right, bottom), stroke, StrokeCap.Round)
        drawLine(c, Offset(right, bottom - len), Offset(right, bottom), stroke, StrokeCap.Round)

        if (!isPaused) {
            val y = top + boxHeight * beamProgress
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, accentColor.copy(alpha = 0.9f), Color.White, accentColor.copy(alpha = 0.9f), Color.Transparent),
                    startX = left + 12f,
                    endX = right - 12f,
                ),
                start = Offset(left + 12f, y),
                end = Offset(right - 12f, y),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}
