package com.impactflowlabs.cardkeeper.ui.document

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.mlkit.vision.documentscanner.GmsDocumentScanner
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.pack.DocumentFieldDefinition
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType

internal const val DYNAMIC_ADD_TAG = "DynamicAddDocument"

internal enum class DynamicCaptureTarget { FRONT, BACK, EXTRA }

internal data class DynamicAddLoadedState(
    val isLoading: Boolean = true,
    val record: DocumentRecord? = null,
    val docType: ResolvedDocumentType? = null
)

/**
 * Form and capture state for one Add/Edit session. The caller creates it with
 * `remember(existingRecord?.id)` so it resets when the edited record finishes loading.
 */
internal class DynamicAddCaptureState(existingRecord: DocumentRecord?) {
    var sessionCreatedImages by mutableStateOf<Set<String>>(emptySet())
    var fieldValues by mutableStateOf(
        existingRecord?.let { runCatching { it.fieldsMap() }.getOrDefault(emptyMap()) }.orEmpty()
    )
    var frontImagePath by mutableStateOf(existingRecord?.frontImageRef)
    var backImagePath by mutableStateOf(existingRecord?.backImageRef)
    var extraImagePaths by mutableStateOf(existingRecord?.extraImageRefs().orEmpty())
    var barcodePayload by mutableStateOf(existingRecord?.barcodePayload)
    var barcodeFormat by mutableStateOf(existingRecord?.barcodeFormat)
    var validationErrors by mutableStateOf<Map<String, String>>(emptyMap())
    var isScanning by mutableStateOf(false)
    var captureTarget by mutableStateOf(DynamicCaptureTarget.FRONT)
    var showDocumentCamera by mutableStateOf(false)
    var activeScanField by mutableStateOf<DocumentFieldDefinition?>(null)
    var activeBarcodeFieldKey by mutableStateOf<String?>(null)
    var documentScanner by mutableStateOf<GmsDocumentScanner?>(null)
    var showNfcScanDialog by mutableStateOf(false)
    var showNfcDisabledDialog by mutableStateOf(false)
}
