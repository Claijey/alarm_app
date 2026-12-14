package com.aaalarm.ui.missions

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aaalarm.ui.components.AppIcons
import com.aaalarm.ui.theme.AAALarmTheme
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

/**
 * Reusable CameraX + ML Kit Barcode / QR Scanner view.
 * Used both for registering a reference bathroom barcode during setup
 * and for verifying the exact barcode during an active alarm.
 */
@Composable
fun BarcodeScannerView(
    onBarcodeDetected: (rawValue: String, formatLabel: String) -> Unit,
    modifier: Modifier = Modifier,
    frameHint: String = "Barkod veya QR kodu çerçeveye hizalayın",
    statusMessage: String? = null,
    isErrorStatus: Boolean = false,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = AAALarmTheme.colors
    val type = AAALarmTheme.type

    val latestOnDetected by rememberUpdatedState(onBarcodeDetected)

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    if (!hasCameraPermission) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(colors.background)
                .padding(28.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Icon(
                    imageVector = AppIcons.QrScan,
                    contentDescription = null,
                    tint = colors.amberAccent,
                    modifier = Modifier.size(36.dp),
                )
                Text(
                    text = "Kamera izni gerekli",
                    style = type.title,
                    color = colors.textPrimary,
                )
                Text(
                    text = "QR veya barkod okutarak alarmı kapatabilmek için kamera erişimine izin verin.",
                    style = type.body,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.amberAccent,
                        contentColor = colors.background,
                    ),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                ) {
                    Text(
                        text = "Kamera İzni Ver",
                        style = type.body.copy(fontWeight = FontWeight.SemiBold),
                    )
                }
            }
        }
        return
    }

    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var torchEnabled by remember { mutableStateOf(false) }

    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val barcodeScanner = remember {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
            .build()
        BarcodeScanning.getClient(options)
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { boundCamera?.cameraControl?.enableTorch(false) }
            runCatching { barcodeScanner.close() }
            analysisExecutor.shutdown()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val previewView = PreviewView(ctx).apply {
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }

                val providerFuture = ProcessCameraProvider.getInstance(ctx)
                providerFuture.addListener(
                    {
                        val cameraProvider = runCatching { providerFuture.get() }.getOrNull()
                            ?: return@addListener

                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }

                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()

                        analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                            processFrame(
                                imageProxy = imageProxy,
                                scanner = barcodeScanner,
                                onDetected = { value, format ->
                                    latestOnDetected(value, format)
                                },
                            )
                        }

                        runCatching {
                            cameraProvider.unbindAll()
                            boundCamera = cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                analysis,
                            )
                        }
                    },
                    ContextCompat.getMainExecutor(ctx),
                )

                previewView
            },
        )

        // Minimalist obsidian scrim + warm amber corner reticle
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen),
        ) {
            val cutoutW = (size.width * 0.76f).coerceAtMost(310.dp.toPx())
            val cutoutH = (cutoutW * 0.68f).coerceAtLeast(180.dp.toPx())
            val left = (size.width - cutoutW) / 2f
            val top = (size.height - cutoutH) / 2f - 24.dp.toPx()
            val radius = 20.dp.toPx()

            drawRect(color = colors.background.copy(alpha = 0.62f))
            drawRoundRect(
                color = Color.Transparent,
                topLeft = Offset(left, top),
                size = Size(cutoutW, cutoutH),
                cornerRadius = CornerRadius(radius, radius),
                blendMode = BlendMode.Clear,
            )

            // Crisp corner bracket lines
            val cornerLen = 28.dp.toPx()
            val strokePx = 2.5.dp.toPx()
            val bracketColor = if (isErrorStatus) colors.amberDeep else colors.amberAccent

            // Top-left
            drawLine(bracketColor, Offset(left, top + cornerLen), Offset(left, top), strokePx, StrokeCap.Round)
            drawLine(bracketColor, Offset(left, top), Offset(left + cornerLen, top), strokePx, StrokeCap.Round)
            // Top-right
            drawLine(bracketColor, Offset(left + cutoutW - cornerLen, top), Offset(left + cutoutW, top), strokePx, StrokeCap.Round)
            drawLine(bracketColor, Offset(left + cutoutW, top), Offset(left + cutoutW, top + cornerLen), strokePx, StrokeCap.Round)
            // Bottom-left
            drawLine(bracketColor, Offset(left, top + cutoutH - cornerLen), Offset(left, top + cutoutH), strokePx, StrokeCap.Round)
            drawLine(bracketColor, Offset(left, top + cutoutH), Offset(left + cornerLen, top + cutoutH), strokePx, StrokeCap.Round)
            // Bottom-right
            drawLine(bracketColor, Offset(left + cutoutW - cornerLen, top + cutoutH), Offset(left + cutoutW, top + cutoutH), strokePx, StrokeCap.Round)
            drawLine(bracketColor, Offset(left + cutoutW, top + cutoutH), Offset(left + cutoutW, top + cutoutH - cornerLen), strokePx, StrokeCap.Round)
        }

        // Bottom hint, live feedback, and flashlight toggle (for dark morning bathrooms)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (!statusMessage.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .background(colors.background.copy(alpha = 0.85f))
                        .border(
                            1.dp,
                            if (isErrorStatus) colors.amberDeep else colors.amberAccent,
                            RoundedCornerShape(100.dp),
                        )
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = statusMessage,
                        style = type.numericCaption.copy(fontWeight = FontWeight.Medium),
                        color = if (isErrorStatus) colors.amberDeep else colors.textPrimary,
                    )
                }
            }

            Text(
                text = frameHint,
                style = type.body,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
            )

            // Flashlight Toggle
            val hasFlash = boundCamera?.cameraInfo?.hasFlashUnit() == true
            if (hasFlash) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (torchEnabled) colors.amberAccent.copy(alpha = 0.22f)
                            else colors.background.copy(alpha = 0.72f),
                        )
                        .border(
                            1.dp,
                            if (torchEnabled) colors.amberAccent else colors.surfaceBorder,
                            CircleShape,
                        )
                        .clickable {
                            val next = !torchEnabled
                            torchEnabled = next
                            runCatching { boundCamera?.cameraControl?.enableTorch(next) }
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = AppIcons.Flashlight,
                        contentDescription = "Flaş",
                        tint = if (torchEnabled) colors.amberAccent else colors.textPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = if (torchEnabled) "FLAŞ AÇIK" else "FLAŞ",
                        style = type.techLabel,
                        color = if (torchEnabled) colors.amberAccent else colors.textPrimary,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalGetImage::class)
private fun processFrame(
    imageProxy: androidx.camera.core.ImageProxy,
    scanner: com.google.mlkit.vision.barcode.BarcodeScanner,
    onDetected: (String, String) -> Unit,
) {
    val mediaImage = imageProxy.image
    if (mediaImage == null) {
        imageProxy.close()
        return
    }

    val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
    scanner.process(inputImage)
        .addOnSuccessListener { barcodes ->
            val match = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }
            if (match != null) {
                val raw = match.rawValue.orEmpty().trim()
                if (raw.isNotEmpty()) {
                    onDetected(raw, formatBarcodeType(match.format))
                }
            }
        }
        .addOnCompleteListener {
            imageProxy.close()
        }
}

private fun formatBarcodeType(format: Int): String = when (format) {
    Barcode.FORMAT_QR_CODE -> "QR"
    Barcode.FORMAT_EAN_13 -> "EAN-13"
    Barcode.FORMAT_EAN_8 -> "EAN-8"
    Barcode.FORMAT_UPC_A -> "UPC-A"
    Barcode.FORMAT_UPC_E -> "UPC-E"
    Barcode.FORMAT_CODE_128 -> "CODE-128"
    Barcode.FORMAT_CODE_39 -> "CODE-39"
    Barcode.FORMAT_DATA_MATRIX -> "DATA MATRIX"
    else -> "BARKOD"
}
