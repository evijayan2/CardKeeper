package com.impactflowlabs.cardkeeper.ui.document

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType
import com.impactflowlabs.cardkeeper.ui.scanner.BarcodeScannerScreen
import com.impactflowlabs.cardkeeper.ui.scanner.DocumentCameraCaptureScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Barcode overlay for a scannable field on the Add/Edit screen. */
@Composable
internal fun DynamicScanFieldOverlay(
    state: DynamicAddCaptureState,
    docType: ResolvedDocumentType?,
    localeTag: String,
    snackbarHostState: SnackbarHostState,
    scope: CoroutineScope
) {
    state.activeScanField?.let { field ->
        BarcodeScannerScreen(
            mode = resolveBarcodeScanMode(field.scanAction),
            onBarcodeScanned = { scannedData, format, _ ->
                state.activeScanField = null
                val payload = scannedData.trim()
                if (payload.isNotEmpty()) {
                    if (docType != null && !isValidScannedFieldValue(docType, field.key, payload)) {
                        val label = field.localizedLabel(localeTag)
                        state.validationErrors = state.validationErrors + (
                            field.key to "Scanned code does not match expected $label format"
                        )
                        scope.launch {
                            snackbarHostState.showSnackbar("Scanned code rejected: invalid $label format.")
                        }
                    } else {
                        state.fieldValues = state.fieldValues + (field.key to payload)
                        state.validationErrors = state.validationErrors - field.key
                        state.barcodePayload = payload
                        state.barcodeFormat = format.toString()
                        state.activeBarcodeFieldKey = field.key
                    }
                }
            },
            onDismiss = { state.activeScanField = null }
        )
    }
}

/** Camera or gallery fallback overlay used when ML Kit document scanning is unavailable. */
@Composable
internal fun DynamicCameraOverlay(
    state: DynamicAddCaptureState,
    capture: DynamicCaptureController
) {
    if (state.showDocumentCamera) {
        DocumentCameraCaptureScreen(
            onImageCaptured = { bitmap ->
                state.showDocumentCamera = false
                capture.processCapturedBitmap(bitmap)
            },
            onPickFromGallery = {
                state.showDocumentCamera = false
                capture.openGallery()
            },
            onDismiss = { state.showDocumentCamera = false }
        )
    }
}
