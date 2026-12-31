package com.impactflowlabs.cardkeeper.ui.scanner

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.impactflowlabs.cardkeeper.R
import java.util.concurrent.Executors

private const val TAG = "DocumentCameraCapture"
private const val CARD_ASPECT_RATIO = 1.586f // ISO/IEC 7810 ID-1 (85.6mm x 53.98mm)
private val CaptureScrimColor = Color(0xB30B0F17)

/**
 * Full-screen CameraX photo capture fallback used when the Play Services ML Kit
 * Document Scanner is unavailable or fails to initialize.
 *
 * Captures frames in memory (no unencrypted temp files written to disk) and offers
 * a gallery picker action as the final fallback.
 */
@Composable
fun DocumentCameraCaptureScreen(
    title: String? = null,
    onImageCaptured: (Bitmap) -> Unit,
    onPickFromGallery: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val displayTitle = title ?: stringResource(R.string.ui_position_card_in_frame)
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }

    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }

    var isCapturing by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(executor) {
        onDispose { executor.shutdown() }
    }

    if (cameraError != null) {
        CameraUnavailableFallback(
            onPickFromGallery = onPickFromGallery,
            onDismiss = onDismiss
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        val frameWidthDp = (maxWidth * 0.88f).coerceAtMost(360.dp)
        val frameHeightDp = frameWidthDp / CARD_ASPECT_RATIO

        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx).apply {
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                }

                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                cameraProviderFuture.addListener(
                    {
                        try {
                            val cameraProvider = cameraProviderFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }

                            cameraProvider.unbindAll()
                            cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                imageCapture
                            )
                        } catch (e: Exception) {
                            Log.w(TAG, "CameraX binding failed: ${e.javaClass.simpleName}")
                            cameraError = e.javaClass.simpleName
                        }
                    },
                    ContextCompat.getMainExecutor(ctx)
                )

                previewView
            },
            modifier = Modifier.fillMaxSize()
        )

        // Scrim with centered card cutout
        Canvas(modifier = Modifier.fillMaxSize()) {
            val frameWidthPx = frameWidthDp.toPx()
            val frameHeightPx = frameHeightDp.toPx()
            val left = (size.width - frameWidthPx) / 2f
            val top = (size.height - frameHeightPx) / 2f
            val scrimPath = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(androidx.compose.ui.geometry.Rect(Offset.Zero, size))
                addRoundRect(
                    RoundRect(
                        left = left,
                        top = top,
                        right = left + frameWidthPx,
                        bottom = top + frameHeightPx,
                        cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx())
                    )
                )
            }
            drawPath(path = scrimPath, color = CaptureScrimColor)
        }

        // Card frame border
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(frameWidthDp, frameHeightDp)
                .clip(RoundedCornerShape(12.dp))
                .border(2.dp, Color.White, RoundedCornerShape(12.dp))
        )

        // Header instructions
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 60.dp, start = 24.dp, end = 64.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = displayTitle,
                color = Color.White,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.tap_shutter_ready),
                color = Color.White.copy(alpha = 0.75f),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
        }

        // Close button
        IconButton(
            onClick = onDismiss,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp)
                .size(48.dp)
                .background(CaptureScrimColor, CircleShape)
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = stringResource(R.string.ui_close_camera),
                tint = Color.White
            )
        }

        // Bottom controls: gallery fallback + shutter button
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 48.dp, start = 32.dp, end = 32.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    if (!isCapturing) onPickFromGallery()
                },
                modifier = Modifier
                    .size(52.dp)
                    .background(CaptureScrimColor, CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Filled.PhotoLibrary,
                    contentDescription = stringResource(R.string.ui_choose_from_gallery),
                    tint = Color.White
                )
            }

            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .border(4.dp, Color.White, CircleShape)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(if (isCapturing) Color.Gray else Color.White)
                    .clickable(enabled = !isCapturing) {
                        isCapturing = true
                        imageCapture.takePicture(
                            executor,
                            object : ImageCapture.OnImageCapturedCallback() {
                                override fun onCaptureSuccess(image: ImageProxy) {
                                    val bitmap = try {
                                        decodeAndCropCardBitmap(image)
                                    } finally {
                                        image.close()
                                    }
                                    ContextCompat.getMainExecutor(context).execute {
                                        isCapturing = false
                                        if (bitmap != null) {
                                            onImageCaptured(bitmap)
                                        } else {
                                            Log.w(TAG, "Captured frame could not be decoded")
                                        }
                                    }
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    Log.w(
                                        TAG,
                                        "Image capture failed: code=${exception.imageCaptureError}"
                                    )
                                    ContextCompat.getMainExecutor(context).execute {
                                        isCapturing = false
                                    }
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                if (isCapturing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        color = Color.White,
                        strokeWidth = 3.dp
                    )
                }
            }

            // Spacer to keep shutter centered opposite the gallery button
            Spacer(modifier = Modifier.size(52.dp))
        }
    }
}

@Composable
private fun CameraUnavailableFallback(
    onPickFromGallery: () -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CaptureScrimColor)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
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
                    text = stringResource(R.string.camera_unavailable),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.unable_start_camera),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onPickFromGallery,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(R.string.ui_choose_from_gallery))
                }
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(R.string.ui_cancel))
                }
            }
        }
    }
}

/**
 * Decodes an in-memory JPEG [ImageProxy], applies sensor rotation, and crops to the
 * centered card aspect ratio. Intermediate bitmaps are recycled immediately.
 */
private fun decodeAndCropCardBitmap(imageProxy: ImageProxy): Bitmap? {
    val buffer = imageProxy.planes.firstOrNull()?.buffer ?: return null
    val bytes = ByteArray(buffer.remaining())
    buffer.get(bytes)

    val options = BitmapFactory.Options().apply {
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
    val rotationDegrees = imageProxy.imageInfo.rotationDegrees

    val rotated = if (rotationDegrees != 0) {
        val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
        Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
            if (it !== decoded) decoded.recycle()
        }
    } else {
        decoded
    }

    val cropped = cropToCardBounds(rotated, CARD_ASPECT_RATIO, widthFraction = 0.88f)
    if (cropped !== rotated) {
        rotated.recycle()
    }
    return cropped
}

/** Pixel rectangle for a centered card crop clamped within source image bounds. */
internal data class CardCropBounds(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int
)

/**
 * Computes a centered crop rectangle matching [aspectRatio], clamped safely to `[0, maxWidth]`
 * and `[0, maxHeight]`. Returns `null` for non-positive dimensions or aspect ratios.
 */
internal fun calculateCardCropBounds(
    maxWidth: Int,
    maxHeight: Int,
    aspectRatio: Float = CARD_ASPECT_RATIO,
    widthFraction: Float = 0.88f
): CardCropBounds? {
    if (maxWidth <= 0 || maxHeight <= 0 || aspectRatio <= 0f) return null

    val clampedFraction = widthFraction.coerceIn(0.1f, 1f)
    var cropWidth = (maxWidth * clampedFraction).toInt()
    var cropHeight = (cropWidth / aspectRatio).toInt()

    if (cropHeight > maxHeight) {
        cropHeight = (maxHeight * clampedFraction).toInt()
        cropWidth = (cropHeight * aspectRatio).toInt()
    }

    val safeWidth = cropWidth.coerceIn(1, maxWidth)
    val safeHeight = cropHeight.coerceIn(1, maxHeight)
    val cropX = ((maxWidth - safeWidth) / 2).coerceIn(0, maxWidth - safeWidth)
    val cropY = ((maxHeight - safeHeight) / 2).coerceIn(0, maxHeight - safeHeight)

    return CardCropBounds(x = cropX, y = cropY, width = safeWidth, height = safeHeight)
}

/**
 * Crops [source] to a centered rectangle matching [aspectRatio], clamped safely to image bounds.
 */
internal fun cropToCardBounds(
    source: Bitmap,
    aspectRatio: Float,
    widthFraction: Float
): Bitmap {
    val bounds = calculateCardCropBounds(source.width, source.height, aspectRatio, widthFraction)
        ?: return source
    return Bitmap.createBitmap(source, bounds.x, bounds.y, bounds.width, bounds.height)
}
