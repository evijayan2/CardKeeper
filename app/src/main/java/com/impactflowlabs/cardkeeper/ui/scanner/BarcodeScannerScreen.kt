package com.impactflowlabs.cardkeeper.ui.scanner

import android.Manifest
import android.annotation.SuppressLint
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
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.annotation.StringRes
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.ZoomSuggestionOptions
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

private const val TAG = "BarcodeScannerScreen"
private const val ZXING_FALLBACK_INTERVAL_MS = 1000L
private const val HINT_DELAY_MS = 4500L
private const val MAX_SUGGESTED_ZOOM_RATIO = 5.0f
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

private tailrec fun Context.findActivity(): Activity? = when (this) {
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
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int
) {
    QR_CODE(
        formats = Barcode.FORMAT_QR_CODE,
        frameWidthDp = 260,
        frameHeightDp = 260,
        titleRes = R.string.ui_scanner_title_qr,
        subtitleRes = R.string.ui_scanner_subtitle_qr
    ),
    PDF417(
        formats = Barcode.FORMAT_PDF417 or Barcode.FORMAT_DATA_MATRIX,
        frameWidthDp = 300,
        frameHeightDp = 150,
        titleRes = R.string.ui_scanner_title_barcode,
        subtitleRes = R.string.ui_scanner_subtitle_pdf417
    ),
    ALL_FORMATS(
        formats = Barcode.FORMAT_ALL_FORMATS,
        frameWidthDp = 300,
        frameHeightDp = 180,
        titleRes = R.string.ui_scanner_title_barcode,
        subtitleRes = R.string.ui_scanner_subtitle_any
    )
}

/**
 * Full-screen barcode/QR scanner using CameraX with ML Kit auto-zoom, pinch-to-zoom,
 * tap-to-focus, torch toggle, ZXing fallback for dense QR codes, and gallery import.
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
    val scope = rememberCoroutineScope()
    val activity = remember(context) { context.findActivity() }
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }
    val initialSubtitle = stringResource(mode.subtitleRes)

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasRequestedPermission by remember { mutableStateOf(false) }

    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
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
        val shouldShowRationale = activity?.let {
            ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.CAMERA)
        }
        val permanentlyDenied = isCameraPermissionPermanentlyDenied(
            hasPermission = hasCameraPermission,
            hasRequestedPermission = hasRequestedPermission,
            shouldShowRationale = shouldShowRationale
        )
        CameraPermissionFallbackCard(
            permanentlyDenied = permanentlyDenied,
            onPrimaryAction = {
                if (permanentlyDenied) {
                    openAppSettings(context)
                } else {
                    permissionLauncher.launch(Manifest.permission.CAMERA)
                }
            },
            onDismiss = onDismiss
        )
        return
    }

    var activeCamera by remember { mutableStateOf<Camera?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var isTorchOn by remember { mutableStateOf(false) }
    var hasFlashUnit by remember { mutableStateOf(false) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    var minZoomRatio by remember { mutableFloatStateOf(1f) }
    var maxZoomRatio by remember { mutableFloatStateOf(1f) }
    var isProcessingImage by remember { mutableStateOf(false) }
    var statusMessage by remember(mode) { mutableStateOf(initialSubtitle) }
    var noReadableCode by remember(mode) { mutableStateOf(false) }

    val isScanning = remember(mode) { AtomicBoolean(true) }
    val lastZxingAttemptMs = remember(mode) { AtomicLong(0L) }
    val executor = remember { Executors.newSingleThreadExecutor() }

    val emitResult: (String, Int, Bitmap?) -> Unit = { rawValue, format, bitmap ->
        if (rawValue.isNotEmpty() && isScanning.compareAndSet(true, false)) {
            Log.d(TAG, "Barcode detected: format=$format, length=${rawValue.length}")
            mainExecutor.execute { onBarcodeScanned(rawValue, format, bitmap) }
        }
    }

    val barcodeScanner = remember(mode) {
        val zoomOptions = ZoomSuggestionOptions.Builder { suggestedZoom ->
            val camera = activeCamera ?: return@Builder false
            val zoomState = camera.cameraInfo.zoomState.value ?: return@Builder false
            val target = resolveAutoZoomRatio(
                suggestedZoom = suggestedZoom,
                currentZoom = zoomState.zoomRatio,
                minZoom = zoomState.minZoomRatio,
                maxZoom = zoomState.maxZoomRatio
            ) ?: return@Builder false
            camera.cameraControl.setZoomRatio(target)
            true
        }
            .setMaxSupportedZoomRatio(MAX_SUGGESTED_ZOOM_RATIO)
            .build()

        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(mode.formats)
            .enableAllPotentialBarcodes()
            .setZoomSuggestionOptions(zoomOptions)
            .build()
        BarcodeScanning.getClient(options)
    }

    // Observe camera zoom bounds and flash capability once bound
    DisposableEffect(activeCamera, lifecycleOwner) {
        val camera = activeCamera
        hasFlashUnit = camera?.cameraInfo?.hasFlashUnit() == true
        val observer = androidx.lifecycle.Observer<androidx.camera.core.ZoomState> { state ->
            zoomRatio = state.zoomRatio
            minZoomRatio = state.minZoomRatio
            maxZoomRatio = state.maxZoomRatio
        }
        camera?.cameraInfo?.zoomState?.observe(lifecycleOwner, observer)
        onDispose {
            camera?.cameraInfo?.zoomState?.removeObserver(observer)
        }
    }

    // Surface actionable hint if detection stalls on a dense QR code
    LaunchedEffect(mode, isProcessingImage) {
        if (!isProcessingImage && isScanning.get()) {
            delay(HINT_DELAY_MS)
            if (isScanning.get() && !isProcessingImage) {
                noReadableCode = false
                statusMessage = context.getString(
                    if (mode == BarcodeScanMode.QR_CODE) R.string.ui_scanner_hint_zoom
                    else R.string.ui_scanner_hint_steady
                )
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isProcessingImage = true
            noReadableCode = false
            statusMessage = context.getString(R.string.ui_reading_image)
            val decoded = withContext(Dispatchers.IO) {
                scanGalleryImage(context, uri, barcodeScanner, mode)
            }
            isProcessingImage = false
            if (decoded != null) {
                emitResult(decoded.first, decoded.second, decoded.third)
            } else {
                noReadableCode = true
                statusMessage = context.getString(R.string.ui_no_readable_code)
            }
        }
    }

    DisposableEffect(barcodeScanner) {
        onDispose { barcodeScanner.close() }
    }
    DisposableEffect(executor) {
        onDispose { executor.shutdown() }
    }

    val launchGallery: () -> Unit = {
        (context.applicationContext as? CardKeeperApplication)?.isExternalActionActive = true
        galleryLauncher.launch("image/*")
    }

    if (cameraError != null) {
        BarcodeCameraUnavailableCard(
            statusMessage = statusMessage,
            showStatusMessage = isProcessingImage || noReadableCode,
            isProcessingImage = isProcessingImage,
            onPickFromGallery = launchGallery,
            onDismiss = onDismiss
        )
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx).apply {
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                }

                attachZoomAndFocusGestures(
                    previewView = previewView,
                    cameraProvider = { activeCamera }
                )

                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                cameraProviderFuture.addListener(
                    {
                        try {
                            bindBarcodeCamera(
                                cameraProvider = cameraProviderFuture.get(),
                                lifecycleOwner = lifecycleOwner,
                                previewView = previewView,
                                executor = executor,
                                barcodeScanner = barcodeScanner,
                                mode = mode,
                                isScanning = isScanning,
                                lastZxingAttemptMs = lastZxingAttemptMs,
                                onBarcodeFound = emitResult,
                                onCameraBound = { camera -> activeCamera = camera },
                                onCameraBindFailed = { err -> cameraError = err }
                            )
                        } catch (e: Exception) {
                            Log.e(TAG, "Camera initialization failed: ${e.javaClass.simpleName}")
                            cameraError = e.javaClass.simpleName
                        }
                    },
                    mainExecutor
                )
                previewView
            },
            modifier = Modifier.fillMaxSize()
        )

        BarcodeScannerOverlay(
            mode = mode,
            subtitle = statusMessage,
            isTorchOn = isTorchOn,
            hasFlashUnit = hasFlashUnit,
            zoomRatio = zoomRatio,
            canZoom = maxZoomRatio > minZoomRatio + 0.1f,
            isProcessingImage = isProcessingImage,
            onToggleTorch = {
                val camera = activeCamera ?: return@BarcodeScannerOverlay
                val nextTorch = !isTorchOn
                camera.cameraControl.enableTorch(nextTorch)
                isTorchOn = nextTorch
            },
            onCycleZoom = {
                val camera = activeCamera ?: return@BarcodeScannerOverlay
                val target = nextZoomPreset(zoomRatio, minZoomRatio, maxZoomRatio)
                camera.cameraControl.setZoomRatio(target)
            },
            onPickFromGallery = launchGallery,
            onDismiss = onDismiss
        )
    }
}

@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
private fun bindBarcodeCamera(
    cameraProvider: ProcessCameraProvider,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    previewView: PreviewView,
    executor: java.util.concurrent.Executor,
    barcodeScanner: BarcodeScanner,
    mode: BarcodeScanMode,
    isScanning: AtomicBoolean,
    lastZxingAttemptMs: AtomicLong,
    onBarcodeFound: (String, Int, Bitmap?) -> Unit,
    onCameraBound: (Camera) -> Unit,
    onCameraBindFailed: (String) -> Unit
) {
    val preview = Preview.Builder().build().also {
        it.surfaceProvider = previewView.surfaceProvider
    }

    val imageAnalysis = ImageAnalysis.Builder()
        .setResolutionSelector(
            ResolutionSelector.Builder()
                .setResolutionStrategy(
                    ResolutionStrategy(
                        Size(1920, 1080),
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                    )
                )
                .build()
        )
        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
        .build()

    imageAnalysis.setAnalyzer(executor) { imageProxy ->
        analyzeBarcodeFrame(
            imageProxy = imageProxy,
            barcodeScanner = barcodeScanner,
            mode = mode,
            isScanning = isScanning,
            lastZxingAttemptMs = lastZxingAttemptMs,
            onBarcodeFound = onBarcodeFound
        )
    }

    try {
        cameraProvider.unbindAll()
        val camera = cameraProvider.bindToLifecycle(
            lifecycleOwner,
            CameraSelector.DEFAULT_BACK_CAMERA,
            preview,
            imageAnalysis
        )
        onCameraBound(camera)
    } catch (e: Exception) {
        Log.e(TAG, "Camera binding failed: ${e.javaClass.simpleName}")
        onCameraBindFailed(e.javaClass.simpleName)
    }
}

@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
private fun analyzeBarcodeFrame(
    imageProxy: ImageProxy,
    barcodeScanner: BarcodeScanner,
    mode: BarcodeScanMode,
    isScanning: AtomicBoolean,
    lastZxingAttemptMs: AtomicLong,
    onBarcodeFound: (String, Int, Bitmap?) -> Unit
) {
    if (!isScanning.get()) {
        imageProxy.close()
        return
    }
    val mediaImage = imageProxy.image
    if (mediaImage == null) {
        imageProxy.close()
        return
    }

    val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
    barcodeScanner
        .process(inputImage)
        .addOnSuccessListener { barcodes ->
            val match = barcodes.firstOrNull { !it.rawValue.isNullOrEmpty() }
            if (match != null && isScanning.get()) {
                val rawValue = match.rawValue.orEmpty()
                val capturedBitmap = imageProxyToBitmap(imageProxy)
                onBarcodeFound(rawValue, match.format, capturedBitmap)
                return@addOnSuccessListener
            }

            if (mode == BarcodeScanMode.QR_CODE && isScanning.get()) {
                tryZxingFallbackOnFrame(
                    imageProxy = imageProxy,
                    mode = mode,
                    lastZxingAttemptMs = lastZxingAttemptMs,
                    onBarcodeFound = onBarcodeFound
                )
            }
        }
        .addOnFailureListener { e ->
            Log.e(TAG, "Barcode scan failed: ${e.javaClass.simpleName}")
        }
        .addOnCompleteListener { imageProxy.close() }
}

private fun tryZxingFallbackOnFrame(
    imageProxy: ImageProxy,
    mode: BarcodeScanMode,
    lastZxingAttemptMs: AtomicLong,
    onBarcodeFound: (String, Int, Bitmap?) -> Unit
) {
    val now = System.currentTimeMillis()
    val prev = lastZxingAttemptMs.get()
    if (now - prev < ZXING_FALLBACK_INTERVAL_MS || !lastZxingAttemptMs.compareAndSet(prev, now)) {
        return
    }
    val yPlane = imageProxy.planes.firstOrNull() ?: return
    val luminance = extractYPlaneLuminance(
        buffer = yPlane.buffer,
        width = imageProxy.width,
        height = imageProxy.height,
        rowStride = yPlane.rowStride,
        pixelStride = yPlane.pixelStride
    ) ?: return

    val decoded = decodeZxingFromLuminance(luminance, imageProxy.width, imageProxy.height, mode)
    if (decoded != null) {
        val capturedBitmap = imageProxyToBitmap(imageProxy)
        onBarcodeFound(decoded.first, decoded.second, capturedBitmap)
    }
}

private suspend fun scanGalleryImage(
    context: Context,
    uri: Uri,
    barcodeScanner: BarcodeScanner,
    mode: BarcodeScanMode
): Triple<String, Int, Bitmap>? {
    val bitmap = decodeBarcodeBitmapFromUri(context, uri) ?: return null
    val mlKitMatch = runCatching {
        val barcodes = barcodeScanner.process(InputImage.fromBitmap(bitmap, 0)).await()
        barcodes.firstOrNull { !it.rawValue.isNullOrEmpty() }
            ?.let { it.rawValue.orEmpty() to it.format }
    }.getOrNull()

    if (mlKitMatch != null) {
        return Triple(mlKitMatch.first, mlKitMatch.second, bitmap)
    }

    val zxingMatch = decodeZxingFromBitmap(bitmap, mode)
    if (zxingMatch != null) {
        return Triple(zxingMatch.first, zxingMatch.second, bitmap)
    }

    bitmap.recycle()
    return null
}

@SuppressLint("ClickableViewAccessibility")
private fun attachZoomAndFocusGestures(
    previewView: PreviewView,
    cameraProvider: () -> Camera?
) {
    val scaleDetector = ScaleGestureDetector(
        previewView.context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val camera = cameraProvider() ?: return false
                val zoomState = camera.cameraInfo.zoomState.value ?: return false
                val target = clampZoomRatio(
                    requestedZoom = zoomState.zoomRatio * detector.scaleFactor,
                    minZoom = zoomState.minZoomRatio,
                    maxZoom = zoomState.maxZoomRatio
                )
                camera.cameraControl.setZoomRatio(target)
                return true
            }
        }
    )

    previewView.setOnTouchListener { view, event ->
        scaleDetector.onTouchEvent(event)
        if (event.action == MotionEvent.ACTION_UP && !scaleDetector.isInProgress) {
            val camera = cameraProvider()
            if (camera != null) {
                val point = previewView.meteringPointFactory.createPoint(event.x, event.y)
                val action = FocusMeteringAction.Builder(point).build()
                camera.cameraControl.startFocusAndMetering(action)
            }
            view.performClick()
        }
        true
    }
}

private fun openAppSettings(context: Context) {
    val settingsIntent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null)
    )
    try {
        context.startActivity(settingsIntent)
    } catch (e: Exception) {
        Log.e(TAG, "Failed to open app settings: ${e.javaClass.simpleName}")
    }
}

@Composable
private fun CameraPermissionFallbackCard(
    permanentlyDenied: Boolean,
    onPrimaryAction: () -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ScannerScrimColor)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 400.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.camera_access_needed),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.camera_access_needed_msg),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onPrimaryAction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(
                        stringResource(
                            if (permanentlyDenied) R.string.ui_open_app_settings
                            else R.string.ui_grant_camera_access
                        )
                    )
                }
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(R.string.ui_enter_manually))
                }
            }
        }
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
        val decoded = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size) ?: return null

        val rotationDegrees = imageProxy.imageInfo.rotationDegrees
        val rotated = if (rotationDegrees != 0) {
            val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }

        val cardAspectRatio = 1.586f
        val cropWidthPercent = 0.65f
        val cropWidth = (rotated.width * cropWidthPercent).toInt()
        val cropHeight = (cropWidth / cardAspectRatio).toInt()
        val cropX = (rotated.width - cropWidth) / 2
        val cropY = (rotated.height - cropHeight) / 2

        if (cropX >= 0 &&
            cropY >= 0 &&
            cropX + cropWidth <= rotated.width &&
            cropY + cropHeight <= rotated.height
        ) {
            Bitmap.createBitmap(rotated, cropX, cropY, cropWidth, cropHeight).also {
                if (it !== rotated) rotated.recycle()
            }
        } else {
            rotated
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to convert image to bitmap: ${e.javaClass.simpleName}")
        null
    }
}
