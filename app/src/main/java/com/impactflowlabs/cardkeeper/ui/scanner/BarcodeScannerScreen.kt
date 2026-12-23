package com.impactflowlabs.cardkeeper.ui.scanner

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors

private val ScannerScrimColor = Color(0xCC0B0F17)

/**
 * Determines whether camera permission has been permanently denied ("Don't ask again" or
 * system-blocked after a prior request). Falls back to `false` when [shouldShowRationale]
 * is unavailable (e.g. missing [Activity] context).
 */
internal fun isCameraPermissionPermanentlyDenied(
        hasPermission: Boolean,
        hasRequestedPermission: Boolean,
        shouldShowRationale: Boolean?
): Boolean {
    if (hasPermission || !hasRequestedPermission) return false
    return shouldShowRationale == false
}

private tailrec fun Context.findActivity(): Activity? =
        when (this) {
            is Activity -> this
            is ContextWrapper -> baseContext.findActivity()
            else -> null
        }

/**
 * Scan mode controlling the ML Kit format filter, reticle shape, and user instructions.
 */
enum class BarcodeScanMode(
    val formats: Int,
    val frameWidthDp: Int,
    val frameHeightDp: Int,
    val title: String,
    val subtitle: String
) {
    QR_CODE(
        formats = Barcode.FORMAT_QR_CODE,
        frameWidthDp = 260,
        frameHeightDp = 260,
        title = "Position the QR code within the frame",
        subtitle = "Scanning for QR code..."
    ),
    PDF417(
        formats = Barcode.FORMAT_PDF417 or Barcode.FORMAT_DATA_MATRIX,
        frameWidthDp = 300,
        frameHeightDp = 150,
        title = "Position the barcode within the frame",
        subtitle = "Scanning for PDF417 barcode..."
    ),
    ALL_FORMATS(
        formats = Barcode.FORMAT_ALL_FORMATS,
        frameWidthDp = 300,
        frameHeightDp = 180,
        title = "Position the barcode within the frame",
        subtitle = "Scanning for barcode or QR code..."
    )
}

/**
 * Full-screen barcode/QR scanner using CameraX with real-time ML Kit detection.
 * Adapts format filter, framing reticle, and copy to [mode].
 */
@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
@Composable
fun BarcodeScannerScreen(
        onBarcodeScanned: (barcodeData: String, format: Int, capturedImage: Bitmap?) -> Unit,
        onDismiss: () -> Unit,
        mode: BarcodeScanMode = BarcodeScanMode.ALL_FORMATS
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val activity = remember(context) { context.findActivity() }

    var hasCameraPermission by remember {
        mutableStateOf(
                ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                        PackageManager.PERMISSION_GRANTED
        )
    }
    var hasRequestedPermission by remember { mutableStateOf(false) }

    val permissionLauncher =
            rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted
                ->
                hasCameraPermission = granted
                hasRequestedPermission = true
            }

    // Re-check camera permission when returning from system App Settings
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasCameraPermission =
                        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                                PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    if (!hasCameraPermission) {
        val shouldShowRationale =
                activity?.let {
                    ActivityCompat.shouldShowRequestPermissionRationale(
                            it,
                            Manifest.permission.CAMERA
                    )
                }
        val permanentlyDenied =
                isCameraPermissionPermanentlyDenied(
                        hasPermission = hasCameraPermission,
                        hasRequestedPermission = hasRequestedPermission,
                        shouldShowRationale = shouldShowRationale
                )

        Box(
                modifier = Modifier.fillMaxSize().background(ScannerScrimColor).padding(24.dp),
                contentAlignment = Alignment.Center
        ) {
            Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth().widthIn(max = 400.dp)
            ) {
                Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                            text = "Camera Access Needed",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                    )
                    Text(
                            text =
                                    "Camera access is needed to scan cards. You can still enter details manually.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                            onClick = {
                                if (permanentlyDenied) {
                                    val settingsIntent =
                                            Intent(
                                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                    Uri.fromParts("package", context.packageName, null)
                                            )
                                    try {
                                        context.startActivity(settingsIntent)
                                    } catch (e: Exception) {
                                        Log.e(
                                                "BarcodeScannerScreen",
                                                "Failed to open app settings",
                                                e
                                        )
                                    }
                                } else {
                                    permissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            },
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(
                                if (permanentlyDenied) "Open App Settings"
                                else "Grant Camera Access"
                        )
                    }
                    OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Enter Manually")
                    }
                }
            }
        }
        return
    }

    // Barcode scanner setup
    val barcodeScanner = remember(mode) {
        val options =
                BarcodeScannerOptions.Builder()
                        .setBarcodeFormats(mode.formats)
                        .build()
        BarcodeScanning.getClient(options)
    }
    val executor = remember { Executors.newSingleThreadExecutor() }
    var isScanning by remember(mode) { mutableStateOf(true) }

    DisposableEffect(barcodeScanner) {
        onDispose { barcodeScanner.close() }
    }
    DisposableEffect(executor) {
        onDispose { executor.shutdown() }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Camera Preview
        AndroidView(
                factory = { ctx ->
                    val previewView =
                            PreviewView(ctx).apply {
                                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            }

                    val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)

                    cameraProviderFuture.addListener(
                            {
                                val cameraProvider = cameraProviderFuture.get()

                                val preview =
                                        Preview.Builder().build().also {
                                            it.surfaceProvider = previewView.surfaceProvider
                                        }

                                val imageAnalysis =
                                        ImageAnalysis.Builder()
                                                .setResolutionSelector(
                                                        androidx.camera.core.resolutionselector
                                                                .ResolutionSelector.Builder()
                                                                .setResolutionStrategy(
                                                                        androidx.camera.core
                                                                                .resolutionselector
                                                                                .ResolutionStrategy(
                                                                                        Size(
                                                                                                1920,
                                                                                                1080
                                                                                        ),
                                                                                        androidx.camera
                                                                                                .core
                                                                                                .resolutionselector
                                                                                                .ResolutionStrategy
                                                                                                .FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                                                                                )
                                                                )
                                                                .build()
                                                )
                                                .setBackpressureStrategy(
                                                        ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
                                                )
                                                .build()

                                imageAnalysis.setAnalyzer(executor) { imageProxy ->
                                    if (!isScanning) {
                                        imageProxy.close()
                                        return@setAnalyzer
                                    }

                                    val mediaImage = imageProxy.image
                                    if (mediaImage != null) {
                                        val inputImage =
                                                InputImage.fromMediaImage(
                                                        mediaImage,
                                                        imageProxy.imageInfo.rotationDegrees
                                                )

                                        barcodeScanner
                                                .process(inputImage)
                                                .addOnSuccessListener { barcodes ->
                                                    for (barcode in barcodes) {
                                                        barcode.rawValue?.let { rawValue ->
                                                            if (rawValue.isNotEmpty() && isScanning
                                                            ) {
                                                                isScanning = false
                                                                Log.d(
                                                                        "BarcodeScannerScreen",
                                                                        "Barcode detected: format=${barcode.format}, length=${rawValue.length}"
                                                                )

                                                                // Capture the current frame as
                                                                // bitmap
                                                                val capturedBitmap =
                                                                        imageProxyToBitmap(
                                                                                imageProxy
                                                                        )

                                                                onBarcodeScanned(
                                                                        rawValue,
                                                                        barcode.format,
                                                                        capturedBitmap
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                                .addOnFailureListener { e ->
                                                    Log.e(
                                                            "BarcodeScannerScreen",
                                                            "Barcode scan failed",
                                                            e
                                                    )
                                                }
                                                .addOnCompleteListener { imageProxy.close() }
                                    } else {
                                        imageProxy.close()
                                    }
                                }

                                try {
                                    cameraProvider.unbindAll()
                                    cameraProvider.bindToLifecycle(
                                            lifecycleOwner,
                                            CameraSelector.DEFAULT_BACK_CAMERA,
                                            preview,
                                            imageAnalysis
                                    )
                                } catch (e: Exception) {
                                    Log.e("BarcodeScannerScreen", "Camera binding failed", e)
                                }
                            },
                            ContextCompat.getMainExecutor(ctx)
                    )

                    previewView
                },
                modifier = Modifier.fillMaxSize()
        )

        // Framing scrim outside the scan area
        Canvas(modifier = Modifier.fillMaxSize()) {
            val frameWidth = mode.frameWidthDp.dp.toPx()
            val frameHeight = mode.frameHeightDp.dp.toPx()
            val left = (size.width - frameWidth) / 2f
            val top = (size.height - frameHeight) / 2f
            val cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
            val scrimPath =
                    Path().apply {
                        fillType = PathFillType.EvenOdd
                        addRect(androidx.compose.ui.geometry.Rect(Offset.Zero, size))
                        addRoundRect(
                                RoundRect(
                                        left = left,
                                        top = top,
                                        right = left + frameWidth,
                                        bottom = top + frameHeight,
                                        cornerRadius = cornerRadius
                                )
                        )
                    }
            drawPath(path = scrimPath, color = ScannerScrimColor)
        }

        // Scan area overlay
        Box(
                modifier =
                        Modifier.align(Alignment.Center)
                                .size(mode.frameWidthDp.dp, mode.frameHeightDp.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(2.dp, Color.White, RoundedCornerShape(8.dp))
        )

        // Instructions
        Column(
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 60.dp),
                horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                    mode.title,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLarge
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                    mode.subtitle,
                    color = Color.White.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.bodyMedium
            )
        }

        // Close button
        IconButton(
                onClick = onDismiss,
                modifier =
                        Modifier.align(Alignment.TopEnd)
                                .padding(16.dp)
                                .size(48.dp)
                                .background(ScannerScrimColor, CircleShape)
        ) { Icon(Icons.Filled.Close, contentDescription = "Close scanner", tint = Color.White) }
    }
}

/** Converts an ImageProxy to a Bitmap for saving, cropped to center card area. */
@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
private fun imageProxyToBitmap(imageProxy: ImageProxy): Bitmap? {
    return try {
        val image = imageProxy.image ?: return null

        val yBuffer = image.planes[0].buffer
        val uBuffer = image.planes[1].buffer
        val vBuffer = image.planes[2].buffer

        val ySize = yBuffer.remaining()
        val uSize = uBuffer.remaining()
        val vSize = vBuffer.remaining()

        val nv21 = ByteArray(ySize + uSize + vSize)
        yBuffer.get(nv21, 0, ySize)
        vBuffer.get(nv21, ySize, vSize)
        uBuffer.get(nv21, ySize + vSize, uSize)

        val yuvImage = YuvImage(nv21, ImageFormat.NV21, image.width, image.height, null)
        val out = ByteArrayOutputStream()
        yuvImage.compressToJpeg(Rect(0, 0, image.width, image.height), 90, out)
        val imageBytes = out.toByteArray()
        var bitmap = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)

        // Rotate bitmap based on rotation degrees
        val rotationDegrees = imageProxy.imageInfo.rotationDegrees
        if (rotationDegrees != 0) {
            val matrix = Matrix()
            matrix.postRotate(rotationDegrees.toFloat())
            bitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }

        // Crop to center area matching driver license aspect ratio (credit card: 85.6mm × 53.98mm ≈
        // 1.586:1)
        // Take about 60% of the image width centered, with card aspect ratio
        val cardAspectRatio = 1.586f
        val cropWidthPercent = 0.65f // Take 65% of width

        val cropWidth = (bitmap.width * cropWidthPercent).toInt()
        val cropHeight = (cropWidth / cardAspectRatio).toInt()

        // Center the crop
        val cropX = (bitmap.width - cropWidth) / 2
        val cropY = (bitmap.height - cropHeight) / 2

        // Make sure crop is within bounds
        if (cropX >= 0 &&
                        cropY >= 0 &&
                        cropX + cropWidth <= bitmap.width &&
                        cropY + cropHeight <= bitmap.height
        ) {
            Bitmap.createBitmap(bitmap, cropX, cropY, cropWidth, cropHeight)
        } else {
            bitmap // Return uncropped if crop is out of bounds
        }
    } catch (e: Exception) {
        Log.e("BarcodeScannerScreen", "Failed to convert image to bitmap", e)
        null
    }
}
