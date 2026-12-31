package com.impactflowlabs.cardkeeper.ui.scanner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.R
import java.util.Locale

private val OverlayScrimColor = Color(0xCC0B0F17)

/**
 * Overlay HUD for [BarcodeScannerScreen]: framing scrim, reticle, instructions, close button,
 * and bottom actions (gallery import, zoom preset toggle, and torch toggle).
 */
@Composable
internal fun BoxScope.BarcodeScannerOverlay(
    mode: BarcodeScanMode,
    subtitle: String,
    isTorchOn: Boolean,
    hasFlashUnit: Boolean,
    zoomRatio: Float,
    canZoom: Boolean,
    isProcessingImage: Boolean,
    onToggleTorch: () -> Unit,
    onCycleZoom: () -> Unit,
    onPickFromGallery: () -> Unit,
    onDismiss: () -> Unit
) {
    ScannerScrimCanvas(mode)

    Box(
        modifier = Modifier
            .align(Alignment.Center)
            .size(mode.frameWidthDp.dp, mode.frameHeightDp.dp)
            .clip(RoundedCornerShape(8.dp))
            .border(2.dp, Color.White, RoundedCornerShape(8.dp))
    )

    ScannerInstructions(stringResource(mode.titleRes), subtitle)

    IconButton(
        onClick = onDismiss,
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(16.dp)
            .size(48.dp)
            .background(OverlayScrimColor, CircleShape)
    ) {
        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.ui_close_scanner), tint = Color.White)
    }

    ScannerBottomControls(
        isTorchOn = isTorchOn,
        hasFlashUnit = hasFlashUnit,
        zoomRatio = zoomRatio,
        canZoom = canZoom,
        isProcessingImage = isProcessingImage,
        onToggleTorch = onToggleTorch,
        onCycleZoom = onCycleZoom,
        onPickFromGallery = onPickFromGallery
    )
}

@Composable
private fun ScannerScrimCanvas(mode: BarcodeScanMode) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val frameWidth = mode.frameWidthDp.dp.toPx()
        val frameHeight = mode.frameHeightDp.dp.toPx()
        val left = (size.width - frameWidth) / 2f
        val top = (size.height - frameHeight) / 2f
        val cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
        val scrimPath = Path().apply {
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
        drawPath(path = scrimPath, color = OverlayScrimColor)
    }
}

@Composable
private fun BoxScope.ScannerInstructions(title: String, subtitle: String) {
    Column(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = 60.dp, start = 24.dp, end = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            color = Color.White,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = subtitle,
            color = Color.White.copy(alpha = 0.8f),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun BoxScope.ScannerBottomControls(
    isTorchOn: Boolean,
    hasFlashUnit: Boolean,
    zoomRatio: Float,
    canZoom: Boolean,
    isProcessingImage: Boolean,
    onToggleTorch: () -> Unit,
    onCycleZoom: () -> Unit,
    onPickFromGallery: () -> Unit
) {
    Row(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .padding(bottom = 48.dp, start = 32.dp, end = 32.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onPickFromGallery,
            enabled = !isProcessingImage,
            modifier = Modifier
                .size(52.dp)
                .background(OverlayScrimColor, CircleShape)
        ) {
            Icon(
                imageVector = Icons.Filled.PhotoLibrary,
                contentDescription = stringResource(R.string.ui_choose_qr_gallery),
                tint = Color.White
            )
        }

        if (canZoom) {
            Surface(
                onClick = onCycleZoom,
                shape = CircleShape,
                color = OverlayScrimColor
            ) {
                Text(
                    text = String.format(Locale.US, "%.1fx", zoomRatio),
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)
                )
            }
        } else {
            Spacer(modifier = Modifier.size(52.dp))
        }

        if (hasFlashUnit) {
            IconButton(
                onClick = onToggleTorch,
                modifier = Modifier
                    .size(52.dp)
                    .background(OverlayScrimColor, CircleShape)
            ) {
                Icon(
                    imageVector = if (isTorchOn) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
                    contentDescription = stringResource(
                        if (isTorchOn) R.string.ui_turn_off_flash else R.string.ui_turn_on_flash
                    ),
                    tint = Color.White
                )
            }
        } else {
            Spacer(modifier = Modifier.size(52.dp))
        }
    }
}

/**
 * Fallback card shown when CameraX initialization or binding fails, keeping the gallery
 * import and manual-entry exits immediately accessible.
 */
@Composable
internal fun BarcodeCameraUnavailableCard(
    statusMessage: String,
    showStatusMessage: Boolean,
    isProcessingImage: Boolean,
    onPickFromGallery: () -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OverlayScrimColor)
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
                    text = stringResource(R.string.camera_unavailable),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (showStatusMessage) {
                        statusMessage
                    } else {
                        stringResource(R.string.ui_camera_unavailable_barcode_hint)
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onPickFromGallery,
                    enabled = !isProcessingImage,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(
                        stringResource(
                            if (isProcessingImage) R.string.ui_reading_image
                            else R.string.ui_choose_from_gallery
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
