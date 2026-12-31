package com.impactflowlabs.cardkeeper.ui.document

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.impactflowlabs.cardkeeper.R
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType
import com.impactflowlabs.cardkeeper.scanning.router.createDefaultDocumentCaptureRouter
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
    val context = LocalContext.current
    val router = remember(context) { createDefaultDocumentCaptureRouter(context.applicationContext) }
    state.activeScanField?.let { field ->
        BarcodeScannerScreen(
            mode = resolveBarcodeScanMode(field.scanAction),
            onBarcodeScanned = { scannedData, format, _ ->
                state.activeScanField = null
                val payload = scannedData.trim()
                if (payload.isNotEmpty()) {
                    val structured = docType?.let {
                        resolveStructuredScanFields(it, field.scanAction, payload, format.toString(), router)
                    }
                    when {
                        structured?.appliedFields?.isNotEmpty() == true -> {
                            state.fieldValues = state.fieldValues + structured.appliedFields
                            state.validationErrors = state.validationErrors - structured.appliedFields.keys - field.key
                            state.barcodePayload = payload
                            state.barcodeFormat = format.toString()
                            state.activeBarcodeFieldKey = field.key
                        }
                        structured?.rejected == true -> {
                            val label = field.localizedLabel(localeTag)
                            state.validationErrors = state.validationErrors + (
                                field.key to context.getString(R.string.ui_scanned_code_mismatch, label)
                            )
                            val rejected = context.getString(R.string.ui_scanned_code_rejected, label)
                            scope.launch {
                                snackbarHostState.showSnackbar(rejected)
                            }
                        }
                        docType != null && normalizeScannedFieldValue(docType, field.key, payload) == null -> {
                            val label = field.localizedLabel(localeTag)
                            state.validationErrors = state.validationErrors + (
                                field.key to context.getString(R.string.ui_scanned_code_mismatch, label)
                            )
                            val rejected = context.getString(R.string.ui_scanned_code_rejected, label)
                            scope.launch {
                                snackbarHostState.showSnackbar(rejected)
                            }
                        }
                        else -> {
                            val value = docType?.let { normalizeScannedFieldValue(it, field.key, payload) } ?: payload
                            state.fieldValues = state.fieldValues + (field.key to value)
                            state.validationErrors = state.validationErrors - field.key
                            state.barcodePayload = payload
                            state.barcodeFormat = format.toString()
                            state.activeBarcodeFieldKey = field.key
                        }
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
