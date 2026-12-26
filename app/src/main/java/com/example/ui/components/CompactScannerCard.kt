package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ScannerBezel
import com.example.ui.theme.ScannerBracket

/**
 * Compact inline display scanner — NEVER opens a full-screen camera and
 * NEVER redirects the Scan button to the Gallery picker.
 * Uses CameraX Preview + ImageCapture for reliable 1-tap direct scanning.
 */
@Composable
fun CompactScannerCard(
    profileLabel: String,
    decimalLabel: String,
    cameraEnabled: Boolean,
    isScanning: Boolean,
    batchProgress: String?,
    onToggleCamera: (Boolean) -> Unit,
    onCaptureBitmap: (Bitmap) -> Unit,
    onCameraNotice: (String) -> Unit,
    onPickGallery: () -> Unit,
    onManualAdd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionDeniedOnce by remember { mutableStateOf(false) }
    var cameraUnavailable by remember { mutableStateOf(false) }
    var cameraReady by remember { mutableStateOf(false) }
    var isTakingPicture by remember { mutableStateOf(false) }
    var torchEnabled by remember { mutableStateOf(false) }
    var zoomedIn by remember { mutableStateOf(false) }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var imageCaptureRef by remember { mutableStateOf<ImageCapture?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    LaunchedEffect(cameraEnabled, hasCameraPermission) {
        if (cameraEnabled && hasCameraPermission) {
            cameraUnavailable = false
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) {
            permissionDeniedOnce = true
            onCameraNotice("Camera permission denied. Allow Camera or use Gallery.")
        } else {
            cameraUnavailable = false
        }
    }

    DisposableEffect(cameraEnabled, hasCameraPermission) {
        onDispose {
            runCatching { cameraRef?.cameraControl?.enableTorch(false) }
            torchEnabled = false
            cameraReady = false
            cameraRef = null
            imageCaptureRef = null
            previewViewRef = null
            runCatching {
                ProcessCameraProvider.getInstance(context).get().unbindAll()
            }
        }
    }

    fun triggerDirectCapture() {
        if (!cameraEnabled) {
            onToggleCamera(true)
            return
        }
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
            return
        }
        if (cameraUnavailable) {
            onCameraNotice("No working camera found on this device. Retry Camera ON or use Gallery.")
            return
        }

        // Fast path: grab the live PreviewView frame immediately if available
        val liveFrame = runCatching { previewViewRef?.bitmap }.getOrNull()
        if (liveFrame != null && liveFrame.width > 0 && liveFrame.height > 0) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onCaptureBitmap(cropCenterBand(liveFrame))
            return
        }

        // Reliable path: capture a real frame via CameraX ImageCapture (never opens Gallery!)
        val capture = imageCaptureRef
        if (capture != null && !isTakingPicture) {
            isTakingPicture = true
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            val mainExecutor = ContextCompat.getMainExecutor(context)
            capture.takePicture(
                mainExecutor,
                object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        isTakingPicture = false
                        val bitmap = runCatching {
                            val raw = image.toBitmap()
                            rotateBitmapIfNeeded(raw, image.imageInfo.rotationDegrees)
                        }.getOrNull()
                        image.close()

                        if (bitmap != null) {
                            val cropped = cropCenterBand(bitmap)
                            if (cropped !== bitmap && !bitmap.isRecycled) {
                                bitmap.recycle()
                            }
                            onCaptureBitmap(cropped)
                        } else {
                            onCameraNotice("Could not capture camera frame. Hold steady and tap Scan again.")
                        }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        isTakingPicture = false
                        onCameraNotice("Camera capture failed. Please wait a second and tap Scan again.")
                    }
                }
            )
            return
        }

        onCameraNotice(
            if (isTakingPicture) {
                "Capturing photo…"
            } else {
                "Camera is starting up — please tap Scan again in a moment."
            }
        )
    }

    val busy = isScanning || isTakingPicture

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("compact_scanner_card"),
        shape = RoundedCornerShape(22.dp),
        color = ScannerBezel,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Top bar inside scanner card
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                if (cameraEnabled && hasCameraPermission && cameraReady && !cameraUnavailable) {
                                    ScannerBracket
                                } else {
                                    Color.Gray
                                }
                            )
                    )
                    Text(
                        text = profileLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = ScannerBracket.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = decimalLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = ScannerBracket,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (cameraEnabled && hasCameraPermission && !cameraUnavailable) {
                        IconButton(
                            onClick = {
                                zoomedIn = !zoomedIn
                                cameraRef?.cameraControl?.setZoomRatio(if (zoomedIn) 2.0f else 1.0f)
                            },
                            modifier = Modifier.testTag("scanner_zoom_toggle")
                        ) {
                            Text(
                                text = if (zoomedIn) "2×" else "1×",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                color = if (zoomedIn) ScannerBracket else Color.White.copy(alpha = 0.85f)
                            )
                        }
                        IconButton(
                            onClick = {
                                val next = !torchEnabled
                                torchEnabled = next
                                cameraRef?.cameraControl?.enableTorch(next)
                            },
                            modifier = Modifier.testTag("scanner_flash_toggle")
                        ) {
                            Icon(
                                imageVector = if (torchEnabled) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                                contentDescription = if (torchEnabled) "Turn flash off" else "Turn flash on",
                                tint = if (torchEnabled) ScannerBracket else Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            val next = !cameraEnabled
                            if (!next) {
                                runCatching { cameraRef?.cameraControl?.enableTorch(false) }
                                torchEnabled = false
                                zoomedIn = false
                                cameraReady = false
                            }
                            onToggleCamera(next)
                        },
                        modifier = Modifier.testTag("scanner_camera_power_toggle")
                    ) {
                        Icon(
                            imageVector = if (cameraEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                            contentDescription = if (cameraEnabled) "Turn camera off" else "Turn camera on",
                            tint = if (cameraEnabled) ScannerBracket else Color.White.copy(alpha = 0.55f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Compact Scan Box (168dp height — strictly inline scan window!)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(168.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF0A1115)),
                contentAlignment = Alignment.Center
            ) {
                when {
                    !cameraEnabled -> {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VideocamOff,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.7f),
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = "Camera is Off — saves battery. Use Gallery or + Key below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.8f),
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = { onToggleCamera(true) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ScannerBracket,
                                    contentColor = ScannerBezel
                                ),
                                modifier = Modifier.testTag("turn_camera_on_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Videocam,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Turn Camera On")
                            }
                        }
                    }

                    !hasCameraPermission -> {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CenterFocusStrong,
                                contentDescription = null,
                                tint = ScannerBracket,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = if (permissionDeniedOnce) {
                                    "Camera permission denied. Allow Camera permission to scan directly."
                                } else {
                                    stringResource(R.string.scanner_permission_desc)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.82f),
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ScannerBracket,
                                    contentColor = ScannerBezel
                                ),
                                modifier = Modifier.testTag("enable_camera_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CameraAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.scanner_enable_camera))
                            }
                        }
                    }

                    cameraUnavailable -> {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VideocamOff,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.65f),
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = stringResource(R.string.scanner_unavailable),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.78f),
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = {
                                    cameraUnavailable = false
                                    cameraReady = false
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ScannerBracket,
                                    contentColor = ScannerBezel
                                )
                            ) {
                                Text("Retry Camera")
                            }
                        }
                    }

                    else -> {
                        key(cameraEnabled, hasCameraPermission) {
                            AndroidView(
                                factory = { ctx ->
                                    val previewView = PreviewView(ctx).apply {
                                        scaleType = PreviewView.ScaleType.FILL_CENTER
                                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                    }
                                    previewViewRef = previewView
                                    val providerFuture = ProcessCameraProvider.getInstance(ctx)
                                    providerFuture.addListener(
                                        {
                                            runCatching {
                                                val provider = providerFuture.get()
                                                val preview = Preview.Builder().build().also {
                                                    it.surfaceProvider = previewView.surfaceProvider
                                                }
                                                val imageCapture = ImageCapture.Builder()
                                                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                                    .build()
                                                provider.unbindAll()
                                                val camera = provider.bindToLifecycle(
                                                    lifecycleOwner,
                                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                                    preview,
                                                    imageCapture
                                                )
                                                cameraRef = camera
                                                imageCaptureRef = imageCapture
                                                cameraReady = true
                                                cameraUnavailable = false
                                            }.onFailure {
                                                cameraReady = false
                                                cameraUnavailable = true
                                            }
                                        },
                                        ContextCompat.getMainExecutor(ctx)
                                    )
                                    previewView
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }

                // Crisp amber corner brackets overlay
                ScannerReticleOverlay(isScanning = busy)

                // Scanning progress overlay
                if (busy) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(ScannerBezel.copy(alpha = 0.92f))
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            CircularProgressIndicator(
                                color = ScannerBracket,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = when {
                                    isTakingPicture -> "Capturing…"
                                    else -> batchProgress ?: stringResource(R.string.scanner_scanning)
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 1-Click Direct Scan & Save + Gallery + Manual row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { triggerDirectCapture() },
                    enabled = !busy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ScannerBracket,
                        contentColor = ScannerBezel
                    ),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("scan_and_save_button")
                ) {
                    Icon(
                        imageVector = if (cameraEnabled) Icons.Rounded.CenterFocusStrong else Icons.Rounded.Videocam,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when {
                            !cameraEnabled -> "Camera On"
                            !hasCameraPermission -> "Allow Camera"
                            else -> stringResource(R.string.scanner_capture_save)
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                }

                Surface(
                    onClick = onPickGallery,
                    enabled = !busy,
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White.copy(alpha = 0.1f),
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("gallery_batch_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = "Import multiple photos from gallery",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.scanner_gallery),
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                    }
                }

                Surface(
                    onClick = onManualAdd,
                    enabled = !busy,
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White.copy(alpha = 0.1f),
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("manual_add_button")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "+ Key",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily
                            ),
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScannerReticleOverlay(isScanning: Boolean) {
    val transition = rememberInfiniteTransition(label = "scan_line")
    val lineFraction by transition.animateFloat(
        initialValue = 0.18f,
        targetValue = 0.82f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scan_y"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val padX = size.width * 0.10f
        val padY = size.height * 0.16f
        val arm = 22.dp.toPx()
        val stroke = 3.dp.toPx()
        val left = padX
        val right = size.width - padX
        val top = padY
        val bottom = size.height - padY

        drawLine(ScannerBracket, Offset(left, top), Offset(left + arm, top), stroke, StrokeCap.Round)
        drawLine(ScannerBracket, Offset(left, top), Offset(left, top + arm), stroke, StrokeCap.Round)
        drawLine(ScannerBracket, Offset(right - arm, top), Offset(right, top), stroke, StrokeCap.Round)
        drawLine(ScannerBracket, Offset(right, top), Offset(right, top + arm), stroke, StrokeCap.Round)
        drawLine(ScannerBracket, Offset(left, bottom), Offset(left + arm, bottom), stroke, StrokeCap.Round)
        drawLine(ScannerBracket, Offset(left, bottom - arm), Offset(left, bottom), stroke, StrokeCap.Round)
        drawLine(ScannerBracket, Offset(right - arm, bottom), Offset(right, bottom), stroke, StrokeCap.Round)
        drawLine(ScannerBracket, Offset(right, bottom - arm), Offset(right, bottom), stroke, StrokeCap.Round)

        if (isScanning) {
            val y = size.height * lineFraction
            drawLine(
                color = ScannerBracket.copy(alpha = 0.85f),
                start = Offset(left + 4.dp.toPx(), y),
                end = Offset(right - 4.dp.toPx(), y),
                strokeWidth = 2.dp.toPx()
            )
        }
    }
}

private fun rotateBitmapIfNeeded(source: Bitmap, rotationDegrees: Int): Bitmap {
    if (rotationDegrees == 0) return source
    val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
    return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
}

private fun cropCenterBand(source: Bitmap): Bitmap {
    val w = source.width
    val h = source.height
    val x = (w * 0.06f).toInt().coerceIn(0, w - 1)
    val y = (h * 0.10f).toInt().coerceIn(0, h - 1)
    val cw = (w * 0.88f).toInt().coerceIn(1, w - x)
    val ch = (h * 0.80f).toInt().coerceIn(1, h - y)
    return Bitmap.createBitmap(source, x, y, cw, ch)
}
