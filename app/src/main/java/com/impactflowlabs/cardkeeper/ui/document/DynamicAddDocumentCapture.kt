package com.impactflowlabs.cardkeeper.ui.document

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.R
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType
import com.impactflowlabs.cardkeeper.scanning.DynamicDocumentScanner
import com.impactflowlabs.cardkeeper.scanning.createInputImage
import com.impactflowlabs.cardkeeper.scanning.router.createDefaultDocumentCaptureRouter
import com.impactflowlabs.cardkeeper.util.saveImageToInternalStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** Callbacks that start a scan or process a captured page for the Add/Edit screen. */
internal class DynamicCaptureController(
    val launchScan: (DynamicCaptureTarget) -> Unit,
    val processCapturedBitmap: (Bitmap) -> Unit,
    val openGallery: () -> Unit
)

/**
 * Owns the document scanner, camera/gallery launchers, and image field extraction for the
 * Add/Edit screen, and writes captured values into [state].
 */
@Composable
internal fun rememberDynamicDocumentCapture(
    context: Context,
    activity: Activity?,
    scope: CoroutineScope,
    snackbarHostState: SnackbarHostState,
    qualifiedTypeId: String,
    docType: ResolvedDocumentType?,
    existingRecord: DocumentRecord?,
    imageDirectory: File,
    state: DynamicAddCaptureState
): DynamicCaptureController {
    val dynamicScanner = remember(context) { DynamicDocumentScanner(context.applicationContext) }
    val mrzTextRecognizer = remember { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    val captureRouter = remember(context) { createDefaultDocumentCaptureRouter(context.applicationContext) }
    DisposableEffect(dynamicScanner, mrzTextRecognizer) {
        onDispose {
            dynamicScanner.close()
            runCatching { mrzTextRecognizer.close() }
        }
    }

    val scannerOptions = remember {
        GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(1)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
    }

    val processCapturedBitmap: (Bitmap) -> Unit = { bitmap ->
        val targetType = docType
        val target = state.captureTarget
        scope.launch {
            state.isScanning = true
            try {
                val path = withContext(Dispatchers.IO) {
                    saveImageToInternalStorage(context, bitmap, "doc_${UUID.randomUUID()}")
                }
                state.sessionCreatedImages = state.sessionCreatedImages + path
                when (target) {
                    DynamicCaptureTarget.FRONT -> {
                        val previous = state.frontImagePath
                        state.frontImagePath = path
                        if (previous != path) {
                            discardUnpersistedSessionImage(previous, existingRecord, imageDirectory)
                            previous?.let { state.sessionCreatedImages = state.sessionCreatedImages - it }
                        }
                    }
                    DynamicCaptureTarget.BACK -> {
                        val previous = state.backImagePath
                        state.backImagePath = path
                        if (previous != path) {
                            discardUnpersistedSessionImage(previous, existingRecord, imageDirectory)
                            previous?.let { state.sessionCreatedImages = state.sessionCreatedImages - it }
                        }
                    }
                    DynamicCaptureTarget.EXTRA -> {
                        state.extraImagePaths = state.extraImagePaths + path
                        return@launch
                    }
                }

                var totalFilled = 0
                val extractedKeys = mutableSetOf<String>()
                if (targetType != null && supportsMrzCapture(targetType)) {
                    val visionText = mrzTextRecognizer.process(createInputImage(bitmap, 0)).await()
                    val mrzFields = resolveMrzScanFields(targetType, visionText.text, captureRouter)
                    if (mrzFields.isNotEmpty()) {
                        val merged = state.fieldValues.toMutableMap()
                        for ((key, value) in mrzFields) {
                            if (value.isNotBlank() && merged[key].isNullOrBlank()) {
                                merged[key] = value
                                totalFilled += 1
                            }
                        }
                        state.fieldValues = merged
                        extractedKeys += mrzFields.keys
                    }
                }
                if (targetType != null && targetType.definition.extractions != null) {
                    val extracted = dynamicScanner.scan(targetType.qualifiedTypeId, bitmap)
                    if (extracted.isNotEmpty()) {
                        val merged = state.fieldValues.toMutableMap()
                        for ((key, value) in extracted) {
                            if (value.isNotBlank() && merged[key].isNullOrBlank()) {
                                merged[key] = value
                                totalFilled += 1
                            }
                        }
                        state.fieldValues = merged
                        extractedKeys += extracted.keys
                    }
                }
                if (extractedKeys.isNotEmpty()) {
                    state.validationErrors = state.validationErrors - extractedKeys
                }
                if (totalFilled > 0) {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.ui_extracted_fields, totalFilled)
                    )
                } else if (targetType != null && supportsMrzCapture(targetType) && target == DynamicCaptureTarget.FRONT && targetType.definition.extractions == null) {
                    snackbarHostState.showSnackbar(context.getString(R.string.ui_no_mrz_detected))
                } else if (targetType != null && (targetType.definition.extractions != null || supportsMrzCapture(targetType))) {
                    snackbarHostState.showSnackbar(context.getString(R.string.ui_no_new_fields))
                }
            } catch (e: Exception) {
                Log.w(DYNAMIC_ADD_TAG, "Capture failed for $qualifiedTypeId: ${e.javaClass.simpleName}")
                snackbarHostState.showSnackbar(context.getString(R.string.ui_could_not_process_image))
            } finally {
                state.isScanning = false
            }
        }
    }

    val scannerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val scanResult = GmsDocumentScanningResult.fromActivityResultIntent(result.data)
            scanResult?.pages?.firstOrNull()?.imageUri?.let { uri ->
                scope.launch(Dispatchers.IO) {
                    val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(
                            stream,
                            null,
                            BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
                        )
                    }
                    withContext(Dispatchers.Main) {
                        bitmap?.let(processCapturedBitmap)
                    }
                }
            }
        }
    }

    // The scanner launcher unregisters when this composable leaves composition. Play Services
    // callbacks can arrive after that, so track registration and fall back to the in-app camera.
    var isScannerLauncherActive by remember { mutableStateOf(false) }
    DisposableEffect(scannerLauncher) {
        isScannerLauncherActive = true
        onDispose { isScannerLauncherActive = false }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(
                    stream,
                    null,
                    BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
                )
            }
            withContext(Dispatchers.Main) {
                bitmap?.let(processCapturedBitmap)
            }
        }
    }

    var pendingScanAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingScanAction
        pendingScanAction = null
        if (granted) {
            action?.invoke()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar(context.getString(R.string.ui_camera_permission_required))
            }
        }
    }

    val launchScan: (DynamicCaptureTarget) -> Unit = { target ->
        state.captureTarget = target
        val startScanner: () -> Unit = start@{
            val playServicesOk =
                GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) ==
                    ConnectionResult.SUCCESS
            if (!playServicesOk || activity == null) {
                state.showDocumentCamera = true
                return@start
            }
            runCatching {
                val scanner = state.documentScanner ?: GmsDocumentScanning.getClient(scannerOptions).also {
                    state.documentScanner = it
                }
                scanner.getStartScanIntent(activity)
                    .addOnSuccessListener { intentSender ->
                        (context.applicationContext as CardKeeperApplication).isExternalActionActive = true
                        if (!isScannerLauncherActive) {
                            state.showDocumentCamera = true
                            return@addOnSuccessListener
                        }
                        runCatching {
                            scannerLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                        }.onFailure { state.showDocumentCamera = true }
                    }
                    .addOnFailureListener { state.showDocumentCamera = true }
            }.onFailure { state.showDocumentCamera = true }
        }

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            startScanner()
        } else {
            pendingScanAction = startScanner
            // The system permission dialog is an external screen: skip auto-lock once so
            // granting camera access does not lock or close this route before the scan starts.
            (context.applicationContext as? CardKeeperApplication)?.isExternalActionActive = true
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    return DynamicCaptureController(
        launchScan = launchScan,
        processCapturedBitmap = processCapturedBitmap,
        openGallery = { galleryLauncher.launch("image/*") }
    )
}
