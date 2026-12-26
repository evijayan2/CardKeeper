package com.impactflowlabs.cardkeeper.ui.document

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.mlkit.vision.documentscanner.GmsDocumentScanner
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.pack.DocumentFieldDefinition
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType
import com.impactflowlabs.cardkeeper.pack.loadBundledPackRegistry
import com.impactflowlabs.cardkeeper.pipeline.PipelineJsonParser
import com.impactflowlabs.cardkeeper.pipeline.PipelineStep
import com.impactflowlabs.cardkeeper.pipeline.ValidateEvaluator
import com.impactflowlabs.cardkeeper.scanning.DynamicDocumentScanner
import com.impactflowlabs.cardkeeper.ui.common.parseOrganizationTagsInput
import com.impactflowlabs.cardkeeper.ui.scanner.BarcodeScanMode
import com.impactflowlabs.cardkeeper.ui.scanner.BarcodeScannerScreen
import com.impactflowlabs.cardkeeper.ui.scanner.DocumentCameraCaptureScreen
import com.impactflowlabs.cardkeeper.util.saveImageToInternalStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import java.util.Locale
import java.util.UUID

private const val TAG = "DynamicAddDocument"

private enum class DynamicCaptureTarget { FRONT, BACK, EXTRA }

/**
 * Generic Android Add/Edit route for any Region Pack document type (`qualifiedTypeId`).
 * Runs the type's declarative `extractions` pipeline via [DynamicDocumentScanner] when
 * capturing front/back images and persists directly to `DocumentRecordRepository`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DynamicAddDocumentRoute(
    qualifiedTypeId: String,
    recordId: String? = null,
    navigateBack: (savedTabIndex: Int?) -> Unit
) {
    val context = LocalContext.current
    val activity = context as Activity
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val localeTag = remember { Locale.getDefault().toLanguageTag() }
    val container = remember(context) {
        runCatching { (context.applicationContext as CardKeeperApplication).container }.getOrNull()
    }
    val repository = container?.documentRecordRepository
    val packId = remember(qualifiedTypeId) { qualifiedTypeId.substringBefore(':', "") }

    val docType = remember(context, packId, qualifiedTypeId) {
        if (packId.isBlank()) null
        else loadBundledPackRegistry(context, setOf(packId))?.getDocumentType(qualifiedTypeId)
    }
    val existingRecord = remember(repository, recordId) {
        recordId?.takeIf { it.isNotBlank() }?.let { repository?.getById(it) }
    }

    var fieldValues by remember(existingRecord?.id) {
        mutableStateOf(
            existingRecord?.let { runCatching { it.fieldsMap() }.getOrDefault(emptyMap()) }.orEmpty()
        )
    }
    var frontImagePath by remember(existingRecord?.id) { mutableStateOf(existingRecord?.frontImageRef) }
    var backImagePath by remember(existingRecord?.id) { mutableStateOf(existingRecord?.backImageRef) }
    var extraImagePaths by remember(existingRecord?.id) {
        mutableStateOf(existingRecord?.extraImageRefs().orEmpty())
    }
    var barcodePayload by remember(existingRecord?.id) { mutableStateOf(existingRecord?.barcodePayload) }
    var barcodeFormat by remember(existingRecord?.id) { mutableStateOf(existingRecord?.barcodeFormat) }
    var organizationFolder by remember(existingRecord?.id) {
        mutableStateOf(existingRecord?.folderName.orEmpty())
    }
    var organizationTagsText by remember(existingRecord?.id) {
        val decoded = existingRecord?.tagsJson
            ?.takeIf { it.isNotBlank() }
            ?.let { raw -> runCatching { Json.decodeFromString<List<String>>(raw) }.getOrNull() }
            .orEmpty()
        mutableStateOf(decoded.joinToString(", "))
    }
    var validationErrors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var isScanning by remember { mutableStateOf(false) }
    var captureTarget by remember { mutableStateOf(DynamicCaptureTarget.FRONT) }
    var showDocumentCamera by remember { mutableStateOf(false) }
    var activeScanField by remember { mutableStateOf<DocumentFieldDefinition?>(null) }
    var activeBarcodeFieldKey by remember(existingRecord?.id) { mutableStateOf<String?>(null) }
    var documentScanner by remember { mutableStateOf<GmsDocumentScanner?>(null) }

    val dynamicScanner = remember(context) { DynamicDocumentScanner(context.applicationContext) }
    DisposableEffect(dynamicScanner) {
        onDispose { dynamicScanner.close() }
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
        val target = captureTarget
        scope.launch {
            isScanning = true
            try {
                val path = withContext(Dispatchers.IO) {
                    saveImageToInternalStorage(context, bitmap, "doc_${System.currentTimeMillis()}")
                }
                when (target) {
                    DynamicCaptureTarget.FRONT -> frontImagePath = path
                    DynamicCaptureTarget.BACK -> backImagePath = path
                    DynamicCaptureTarget.EXTRA -> {
                        extraImagePaths = extraImagePaths + path
                        return@launch
                    }
                }

                if (targetType != null && targetType.definition.extractions != null) {
                    val extracted = dynamicScanner.scan(targetType.qualifiedTypeId, bitmap)
                    if (extracted.isNotEmpty()) {
                        val merged = fieldValues.toMutableMap()
                        var filledCount = 0
                        for ((key, value) in extracted) {
                            if (value.isNotBlank() && merged[key].isNullOrBlank()) {
                                merged[key] = value
                                filledCount += 1
                            }
                        }
                        fieldValues = merged
                        validationErrors = validationErrors - extracted.keys
                        if (filledCount > 0) {
                            snackbarHostState.showSnackbar("Extracted $filledCount field(s)")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Capture failed for $qualifiedTypeId: ${e.javaClass.simpleName}")
                snackbarHostState.showSnackbar("Could not process image")
            } finally {
                isScanning = false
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
                snackbarHostState.showSnackbar("Camera permission is required to scan documents.")
            }
        }
    }

    val launchScan: (DynamicCaptureTarget) -> Unit = { target ->
        captureTarget = target
        val startScanner: () -> Unit = start@{
            val playServicesOk =
                GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) ==
                    ConnectionResult.SUCCESS
            if (!playServicesOk) {
                showDocumentCamera = true
                return@start
            }
            runCatching {
                val scanner = documentScanner ?: GmsDocumentScanning.getClient(scannerOptions).also {
                    documentScanner = it
                }
                scanner.getStartScanIntent(activity)
                    .addOnSuccessListener { intentSender ->
                        (context.applicationContext as CardKeeperApplication).isExternalActionActive = true
                        scannerLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                    }
                    .addOnFailureListener { showDocumentCamera = true }
            }.onFailure { showDocumentCamera = true }
        }

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            startScanner()
        } else {
            pendingScanAction = startScanner
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val onSave: () -> Unit = save@{
        val targetType = docType ?: return@save
        val repo = repository ?: return@save
        val errors = validateDynamicDocumentFields(targetType, fieldValues, localeTag)
        if (errors.isNotEmpty()) {
            validationErrors = errors
            return@save
        }
        val now = System.currentTimeMillis()
        val displayTitle = buildDisplayTitle(targetType, fieldValues, localeTag)
        val normalizedFolder = organizationFolder.trim().takeIf { it.isNotEmpty() }
        val normalizedTags = parseOrganizationTagsInput(organizationTagsText)
        val encodedTags = normalizedTags.takeIf { it.isNotEmpty() }?.let { Json.encodeToString(it) }
        val record = DocumentRecord(
            id = existingRecord?.id ?: "doc:${UUID.randomUUID()}",
            profileId = existingRecord?.profileId ?: DocumentRecord.DEFAULT_PROFILE_ID,
            qualifiedTypeId = targetType.qualifiedTypeId,
            packId = targetType.packId,
            category = targetType.definition.category,
            displayTitle = displayTitle,
            fieldsJson = DocumentRecord.encodeFields(fieldValues),
            frontImageRef = frontImagePath,
            backImageRef = backImagePath,
            extraImageRefsJson = DocumentRecord.encodeExtraImageRefs(extraImagePaths),
            barcodePayload = barcodePayload,
            barcodeFormat = barcodeFormat,
            folderName = normalizedFolder,
            tagsJson = encodedTags,
            createdAt = existingRecord?.createdAt ?: now,
            updatedAt = now
        )
        scope.launch {
            withContext(Dispatchers.IO) { repo.upsert(record) }
            navigateBack(homeTabIndexForCategory(targetType.definition.category))
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        val verb = if (existingRecord != null) "Edit" else "Add"
                        Text(docType?.localizedDisplayName(localeTag)?.let { "$verb $it" } ?: "$verb Document")
                    },
                    navigationIcon = {
                        IconButton(onClick = { navigateBack(null) }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        TextButton(
                            onClick = onSave,
                            enabled = !isScanning && docType != null
                        ) {
                            Text("Save")
                        }
                    }
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { padding ->
            if (docType == null) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Document type schema unavailable.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                DynamicDocumentForm(
                    docType = docType,
                    fieldValues = fieldValues,
                    onFieldChange = { key, value ->
                        val previousValue = fieldValues[key]
                        fieldValues = fieldValues + (key to value)
                        if (key in validationErrors && value.isNotBlank()) {
                            validationErrors = validationErrors - key
                        }
                        val isScannableField = docType.definition.fields.any { it.key == key && it.scanAction != null }
                        if (isScannableField && (activeBarcodeFieldKey == key || barcodePayload == null || barcodePayload == previousValue)) {
                            barcodePayload = value.trim().takeIf { it.isNotEmpty() }
                            activeBarcodeFieldKey = key
                        }
                    },
                    onScanFront = { launchScan(DynamicCaptureTarget.FRONT) },
                    onScanBack = { launchScan(DynamicCaptureTarget.BACK) },
                    onSave = onSave,
                    localeTag = localeTag,
                    frontImagePath = frontImagePath,
                    backImagePath = backImagePath,
                    extraImagePaths = extraImagePaths,
                    onScanExtraPage = { launchScan(DynamicCaptureTarget.EXTRA) },
                    onRemoveExtraPage = { path -> extraImagePaths = extraImagePaths.filterNot { it == path } },
                    isScanning = isScanning,
                    isEditing = existingRecord != null,
                    validationErrors = validationErrors,
                    saveButtonLabel = if (existingRecord != null) {
                        "Update ${docType.localizedDisplayName(localeTag)}"
                    } else {
                        "Save ${docType.localizedDisplayName(localeTag)}"
                    },
                    organizationFolder = organizationFolder,
                    onOrganizationFolderChange = { organizationFolder = it },
                    organizationTags = organizationTagsText,
                    onOrganizationTagsChange = { organizationTagsText = it },
                    onScanField = { field -> activeScanField = field },
                    modifier = Modifier.padding(padding)
                )
            }
        }

        activeScanField?.let { field ->
            BarcodeScannerScreen(
                mode = resolveBarcodeScanMode(field.scanAction),
                onBarcodeScanned = { scannedData, format, _ ->
                    activeScanField = null
                    val payload = scannedData.trim()
                    if (payload.isNotEmpty()) {
                        val targetType = docType
                        if (targetType != null && !isValidScannedFieldValue(targetType, field.key, payload)) {
                            val label = field.localizedLabel(localeTag)
                            validationErrors = validationErrors + (
                                field.key to "Scanned code does not match expected $label format"
                            )
                            scope.launch {
                                snackbarHostState.showSnackbar("Scanned code rejected: invalid $label format.")
                            }
                        } else {
                            fieldValues = fieldValues + (field.key to payload)
                            validationErrors = validationErrors - field.key
                            barcodePayload = payload
                            barcodeFormat = format.toString()
                            activeBarcodeFieldKey = field.key
                        }
                    }
                },
                onDismiss = { activeScanField = null }
            )
        }

        if (showDocumentCamera) {
            DocumentCameraCaptureScreen(
                onImageCaptured = { bitmap ->
                    showDocumentCamera = false
                    processCapturedBitmap(bitmap)
                },
                onPickFromGallery = {
                    showDocumentCamera = false
                    galleryLauncher.launch("image/*")
                },
                onDismiss = { showDocumentCamera = false }
            )
        }
    }
}

internal fun resolveBarcodeScanMode(scanAction: String?): BarcodeScanMode = when (scanAction) {
    "qr" -> BarcodeScanMode.QR_CODE
    "pdf417" -> BarcodeScanMode.PDF417
    else -> BarcodeScanMode.ALL_FORMATS
}

/**
 * Generically validates a field-level scanned barcode payload against any `validate` (`rule = "regex"`)
 * steps declared for [fieldKey] in [docType]'s extraction pipeline. Returns `true` when no regex
 * validator is declared (passthrough fields). Never logs raw scanned values.
 */
internal fun isValidScannedFieldValue(
    docType: ResolvedDocumentType,
    fieldKey: String,
    value: String
): Boolean {
    val rawExtractions = docType.definition.extractions ?: return true
    val spec = runCatching {
        val envelope = buildJsonObject {
            put("schemaVersion", JsonPrimitive(docType.definition.extractionSchemaVersion))
            put("extractions", rawExtractions)
        }
        PipelineJsonParser.parse(envelope.toString())
    }.getOrNull() ?: return true

    val regexValidators = spec.extractions[fieldKey]
        ?.steps
        ?.filterIsInstance<PipelineStep.Validate>()
        ?.filter { it.rule.equals("regex", ignoreCase = true) }
        .orEmpty()
    if (regexValidators.isEmpty()) return true
    return regexValidators.all { step -> ValidateEvaluator.isValid(value, step) }
}

private fun buildDisplayTitle(
    docType: ResolvedDocumentType,
    fieldValues: Map<String, String>,
    localeTag: String
): String {
    val typeLabel = docType.localizedDisplayName(localeTag)
    val labelValue = docType.orderedFields()
        .firstOrNull { !it.sensitive && it.inputType == "text" && !fieldValues[it.key].isNullOrBlank() }
        ?.let { fieldValues[it.key]?.trim() }
    return if (!labelValue.isNullOrBlank()) "$typeLabel ($labelValue)" else typeLabel
}
