package com.impactflowlabs.cardkeeper.ui.document

import android.app.Activity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.data.entity.CustomCardCategories
import com.impactflowlabs.cardkeeper.monetization.FeatureGate
import com.impactflowlabs.cardkeeper.monetization.ProTrigger
import com.impactflowlabs.cardkeeper.monetization.SaveOutcome
import com.impactflowlabs.cardkeeper.pack.loadBundledPackRegistry
import com.impactflowlabs.cardkeeper.ui.common.parseOrganizationTagsInput
import com.impactflowlabs.cardkeeper.util.appCardImagesDirectory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.util.Locale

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
    navigateBack: (savedTabIndex: Int?) -> Unit,
    onRequestProUpgrade: (ProTrigger) -> Unit = {}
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
    val featureGate = remember(container) { container?.entitlementManager ?: FeatureGate.AllowAll }
    val packId = remember(qualifiedTypeId) { qualifiedTypeId.substringBefore(':', "") }
    // Load the existing record and its schema off the main thread in one pass so the form
    // never reads SQLCipher synchronously during composition.
    val loadedState by produceState(
        initialValue = DynamicAddLoadedState(),
        context,
        repository,
        recordId,
        packId,
        qualifiedTypeId
    ) {
        value = if (packId.isBlank()) {
            DynamicAddLoadedState(isLoading = false)
        } else {
            withContext(Dispatchers.IO) {
                val loadedRecord = recordId?.takeIf { it.isNotBlank() }?.let { repository?.getById(it) }
                val loadedType = if (qualifiedTypeId == "custom:card") {
                    val category = loadedRecord
                        ?.takeIf { it.packId == "global" && it.qualifiedTypeId == qualifiedTypeId }
                        ?.category
                        ?: CustomCardCategories.FINANCE
                    runCatching { customCardDocumentType(category) }.getOrNull()
                } else {
                    loadBundledPackRegistry(context.applicationContext, setOf(packId))
                        ?.getDocumentType(qualifiedTypeId)
                        ?: loadedRecord
                            ?.takeIf { it.packId == packId && it.qualifiedTypeId == qualifiedTypeId }
                            ?.let { decodeSchemaSnapshot(it) }
                }
                DynamicAddLoadedState(
                    isLoading = false,
                    record = loadedRecord,
                    docType = loadedType
                )
            }
        }
    }
    val isSchemaLoading = loadedState.isLoading
    val existingRecord = loadedState.record
    val docType = loadedState.docType
    val imageDirectory = remember(context) { appCardImagesDirectory(context) }
    val state = remember(existingRecord?.id) { DynamicAddCaptureState(existingRecord) }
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

    val capture = rememberDynamicDocumentCapture(
        context = context,
        activity = activity,
        scope = scope,
        snackbarHostState = snackbarHostState,
        qualifiedTypeId = qualifiedTypeId,
        docType = docType,
        existingRecord = existingRecord,
        imageDirectory = imageDirectory,
        state = state
    )

    val cleanupSessionImages: () -> Unit = {
        val paths = state.sessionCreatedImages
        if (paths.isNotEmpty()) {
            state.sessionCreatedImages = emptySet()
            scheduleSessionImageCleanup(
                sessionPaths = paths,
                imageDirectory = imageDirectory,
                vaultWriteLock = container?.vaultWriteLock,
                repository = repository
            )
        }
    }
    val latestCleanupSessionImages by rememberUpdatedState(cleanupSessionImages)
    DisposableEffect(existingRecord?.id) {
        onDispose { latestCleanupSessionImages() }
    }

    val onSave: () -> Unit = save@{
        val targetType = docType ?: return@save
        val repo = repository ?: return@save
        val errors = validateDynamicDocumentFields(targetType, state.fieldValues, localeTag)
        if (errors.isNotEmpty()) {
            state.validationErrors = errors
            return@save
        }
        val record = buildDynamicRecordForSave(
            targetType = targetType,
            existingRecord = existingRecord,
            fieldValues = state.fieldValues,
            localeTag = localeTag,
            organizationFolder = organizationFolder,
            organizationTagsText = organizationTagsText,
            frontImagePath = state.frontImagePath,
            backImagePath = state.backImagePath,
            extraImagePaths = state.extraImagePaths,
            barcodePayload = state.barcodePayload,
            barcodeFormat = state.barcodeFormat
        )
        val isNewRecord = existingRecord == null
        val savedCategory = record.category
        val safeTypeLabel = targetType.localizedDisplayName(localeTag)
        scope.launch {
            val outcome = saveDynamicRecord(
                record = record,
                isNewRecord = isNewRecord,
                featureGate = featureGate,
                repository = repo,
                imageDirectory = imageDirectory,
                obsoleteImagePaths = obsoleteDocumentImagePaths(existingRecord, record),
                context = context,
                safeTypeLabel = safeTypeLabel,
                vaultWriteLock = container?.vaultWriteLock
            )
            withContext(Dispatchers.Main.immediate) {
                if (outcome == SaveOutcome.PRO_REQUIRED) {
                    onRequestProUpgrade(ProTrigger.CARD_LIMIT)
                } else {
                    state.sessionCreatedImages = emptySet()
                    navigateBack(homeTabIndexForCategory(savedCategory))
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        val verb = if (existingRecord != null || !recordId.isNullOrBlank()) "Edit" else "Add"
                        Text(docType?.localizedDisplayName(localeTag)?.let { "$verb $it" } ?: "$verb Document")
                    },
                    navigationIcon = {
                        IconButton(onClick = {
                            cleanupSessionImages()
                            navigateBack(null)
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        TextButton(
                            onClick = onSave,
                            enabled = !state.isScanning && docType != null
                        ) {
                            Text("Save")
                        }
                    }
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { padding ->
            if (isSchemaLoading) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (docType == null) {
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
                    fieldValues = state.fieldValues,
                    onFieldChange = { key, value ->
                        val previousValue = state.fieldValues[key]
                        state.fieldValues = state.fieldValues + (key to value)
                        if (key in state.validationErrors && value.isNotBlank()) {
                            state.validationErrors = state.validationErrors - key
                        }
                        val isScannableField = docType.definition.fields.any { it.key == key && it.scanAction != null }
                        if (isScannableField && (state.activeBarcodeFieldKey == key || state.barcodePayload == null || state.barcodePayload == previousValue)) {
                            state.barcodePayload = value.trim().takeIf { it.isNotEmpty() }
                            state.activeBarcodeFieldKey = key
                        }
                    },
                    onScanFront = { capture.launchScan(DynamicCaptureTarget.FRONT) },
                    onScanBack = { capture.launchScan(DynamicCaptureTarget.BACK) },
                    onSave = onSave,
                    localeTag = localeTag,
                    frontImagePath = state.frontImagePath,
                    backImagePath = state.backImagePath,
                    extraImagePaths = state.extraImagePaths,
                    onScanExtraPage = { capture.launchScan(DynamicCaptureTarget.EXTRA) },
                    onRemoveExtraPage = { path ->
                        state.extraImagePaths = state.extraImagePaths.filterNot { it == path }
                        discardUnpersistedSessionImage(path, existingRecord, imageDirectory)
                        state.sessionCreatedImages = state.sessionCreatedImages - path
                    },
                    isScanning = state.isScanning,
                    isEditing = existingRecord != null,
                    validationErrors = state.validationErrors,
                    saveButtonLabel = if (existingRecord != null) {
                        "Update ${docType.localizedDisplayName(localeTag)}"
                    } else {
                        "Save ${docType.localizedDisplayName(localeTag)}"
                    },
                    organizationFolder = organizationFolder,
                    onOrganizationFolderChange = { organizationFolder = it },
                    organizationTags = organizationTagsText,
                    onOrganizationTagsChange = { organizationTagsText = it },
                    onScanField = { field -> state.activeScanField = field },
                    modifier = Modifier.padding(padding)
                )
            }
        }

        DynamicScanFieldOverlay(state, docType, localeTag, snackbarHostState, scope)
        DynamicCameraOverlay(state, capture)
    }
}
