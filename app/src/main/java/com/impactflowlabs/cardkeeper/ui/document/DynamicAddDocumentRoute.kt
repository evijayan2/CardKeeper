package com.impactflowlabs.cardkeeper.ui.document

import android.Manifest
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.impactflowlabs.cardkeeper.BuildConfig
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.R
import com.impactflowlabs.cardkeeper.capture.EmvCardParser
import com.impactflowlabs.cardkeeper.data.entity.CustomCardCategories
import com.impactflowlabs.cardkeeper.monetization.FeatureGate
import com.impactflowlabs.cardkeeper.monetization.ProTrigger
import com.impactflowlabs.cardkeeper.monetization.SaveOutcome
import com.impactflowlabs.cardkeeper.pack.loadBundledPackRegistry
import com.impactflowlabs.cardkeeper.scanning.nfc.NfcHardwareStatus
import com.impactflowlabs.cardkeeper.scanning.nfc.NfcReadResult
import com.impactflowlabs.cardkeeper.scanning.nfc.hasNfcPermission
import com.impactflowlabs.cardkeeper.scanning.nfc.resolveNfcHardwareStatus
import com.impactflowlabs.cardkeeper.ui.common.parseOrganizationTagsInput
import com.impactflowlabs.cardkeeper.util.appCardImagesDirectory
import com.impactflowlabs.cardkeeper.util.findFragmentActivity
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
    autoScan: Boolean = false,
    navigateBack: (savedTabIndex: Int?) -> Unit,
    onRequestProUpgrade: (ProTrigger) -> Unit = {}
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findFragmentActivity() }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val localeTag = remember { Locale.getDefault().toLanguageTag() }
    val container = remember(context) {
        runCatching { (context.applicationContext as CardKeeperApplication).container }.getOrNull()
    }
    val repository = container?.documentRecordRepository
    val featureGate = remember(container) { container?.entitlementManager ?: FeatureGate.AllowAll }
    val isPro by featureGate.isPro.collectAsState()
    var pendingSaveAfterPro by rememberSaveable { mutableStateOf(false) }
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
    val lifecycleOwner = LocalLifecycleOwner.current
    var nfcStatus by remember(context) { mutableStateOf(resolveNfcHardwareStatus(context)) }
    val nfcPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            nfcStatus = resolveNfcHardwareStatus(context)
            when (nfcStatus) {
                NfcHardwareStatus.ENABLED -> state.showNfcScanDialog = true
                NfcHardwareStatus.DISABLED -> state.showNfcDisabledDialog = true
                NfcHardwareStatus.UNSUPPORTED -> scope.launch {
                    snackbarHostState.showSnackbar(context.getString(R.string.ui_nfc_not_supported))
                }
            }
        } else {
            scope.launch {
                snackbarHostState.showSnackbar(context.getString(R.string.ui_nfc_permission_required))
            }
        }
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                nfcStatus = resolveNfcHardwareStatus(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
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

    var hasAutoLaunchedScan by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(autoScan, docType, recordId) {
        if (autoScan && recordId.isNullOrBlank() && docType != null && !hasAutoLaunchedScan) {
            hasAutoLaunchedScan = true
            capture.launchScan(DynamicCaptureTarget.FRONT)
        }
    }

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
        val baseType = docType ?: return@save
        val repo = repository ?: return@save
        val errors = validateDynamicDocumentFields(baseType, state.fieldValues, localeTag)
        if (errors.isNotEmpty()) {
            state.validationErrors = errors
            return@save
        }
        val isNewRecord = existingRecord == null
        val fieldValuesSnapshot = state.fieldValues
        scope.launch {
            val targetType = withContext(Dispatchers.IO) {
                val packTypes = loadBundledPackRegistry(context.applicationContext, setOf(baseType.packId))
                    ?.documentTypes
                    .orEmpty()
                resolveFundingDocumentType(baseType, fieldValuesSnapshot, packTypes)
            }
            val record = buildDynamicRecordForSave(
                targetType = targetType,
                existingRecord = existingRecord,
                fieldValues = fieldValuesSnapshot,
                localeTag = localeTag,
                organizationFolder = organizationFolder,
                organizationTagsText = organizationTagsText,
                frontImagePath = state.frontImagePath,
                backImagePath = state.backImagePath,
                extraImagePaths = state.extraImagePaths,
                barcodePayload = state.barcodePayload,
                barcodeFormat = state.barcodeFormat
            )
            val savedCategory = record.category
            val safeTypeLabel = targetType.localizedDisplayName(localeTag)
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
                    pendingSaveAfterPro = true
                    onRequestProUpgrade(ProTrigger.CARD_LIMIT)
                } else {
                    pendingSaveAfterPro = false
                    state.sessionCreatedImages = emptySet()
                    navigateBack(homeTabIndexForCategory(savedCategory))
                }
            }
        }
    }

    LaunchedEffect(isPro, pendingSaveAfterPro) {
        if (isPro && pendingSaveAfterPro) {
            pendingSaveAfterPro = false
            onSave()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        val isEdit = existingRecord != null || !recordId.isNullOrBlank()
                        val typeName = docType?.localizedDisplayName(localeTag)
                        Text(
                            if (typeName != null) {
                                stringResource(
                                    if (isEdit) R.string.ui_title_edit_named else R.string.ui_title_add_named,
                                    typeName
                                )
                            } else {
                                stringResource(
                                    if (isEdit) R.string.ui_title_edit_document else R.string.ui_title_add_document
                                )
                            }
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = {
                            cleanupSessionImages()
                            navigateBack(null)
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.ui_back))
                        }
                    },
                    actions = {
                        TextButton(
                            onClick = onSave,
                            enabled = !state.isScanning && docType != null
                        ) {
                            Text(stringResource(R.string.ui_save))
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
                        text = stringResource(R.string.document_type_schema_unavailable),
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
                    saveButtonLabel = stringResource(
                        if (existingRecord != null) R.string.ui_update_named else R.string.ui_save_named,
                        docType.localizedDisplayName(localeTag)
                    ),
                    organizationFolder = organizationFolder,
                    onOrganizationFolderChange = { organizationFolder = it },
                    organizationTags = organizationTagsText,
                    onOrganizationTagsChange = { organizationTagsText = it },
                    onScanField = { field -> state.activeScanField = field },
                    onScanMrz = { capture.launchScan(DynamicCaptureTarget.FRONT) },
                    onScanNfc = {
                        if (!hasNfcPermission(context)) {
                            try {
                                nfcPermissionLauncher.launch(Manifest.permission.NFC)
                            } catch (e: Exception) {
                                if (BuildConfig.DEBUG) {
                                    Log.w(DYNAMIC_ADD_TAG, "NFC permission launch failed: ${e.javaClass.simpleName}")
                                }
                                scope.launch {
                                    snackbarHostState.showSnackbar(context.getString(R.string.ui_nfc_permission_required))
                                }
                            }
                        } else {
                            nfcStatus = resolveNfcHardwareStatus(context)
                            when (nfcStatus) {
                                NfcHardwareStatus.ENABLED -> state.showNfcScanDialog = true
                                NfcHardwareStatus.DISABLED -> state.showNfcDisabledDialog = true
                                NfcHardwareStatus.UNSUPPORTED -> Unit
                            }
                        }
                    },
                    nfcSupported = nfcStatus != NfcHardwareStatus.UNSUPPORTED && activity != null,
                    modifier = Modifier.padding(padding)
                )
            }
        }

        DynamicScanFieldOverlay(state, docType, localeTag, snackbarHostState, scope)
        DynamicCameraOverlay(state, capture)
        if (state.showNfcScanDialog && activity != null) {
            NfcCardScanDialog(
                activity = activity,
                onResult = { result ->
                    state.showNfcScanDialog = false
                    when (result) {
                        is NfcReadResult.Success -> {
                            val merge = EmvCardParser.mergeNfcFields(
                                existing = state.fieldValues,
                                nfcFields = result.data.toFieldMap()
                            )
                            state.fieldValues = merge.merged
                            state.validationErrors = state.validationErrors - merge.updatedKeys
                            val hasCvvField = docType?.definition?.fields?.any { it.key == "cvv" } == true
                            val needsCvvReminder = hasCvvField && merge.merged["cvv"].isNullOrBlank()
                            val base = when {
                                merge.totalUpdated == 0 ->
                                    context.getString(R.string.ui_nfc_merge_matches)
                                merge.replacedCount > 0 ->
                                    context.getString(
                                        R.string.ui_nfc_merge_updated,
                                        merge.totalUpdated,
                                        merge.replacedCount
                                    )
                                else ->
                                    context.getString(R.string.ui_nfc_merge_filled, merge.addedCount)
                            }
                            val message = if (needsCvvReminder) {
                                base + " " + context.getString(R.string.ui_nfc_cvv_reminder)
                            } else {
                                base
                            }
                            scope.launch { snackbarHostState.showSnackbar(message) }
                        }
                        is NfcReadResult.Failure -> {
                            val message = context.getString(nfcFailureRes(result.reason))
                            scope.launch { snackbarHostState.showSnackbar(message) }
                        }
                    }
                },
                onDismiss = { state.showNfcScanDialog = false }
            )
        }
        if (state.showNfcDisabledDialog) {
            NfcDisabledDialog(
                context = context,
                onSettingsLaunchFailed = {
                    scope.launch {
                        snackbarHostState.showSnackbar(context.getString(R.string.ui_nfc_settings_failed))
                    }
                },
                onDismiss = { state.showNfcDisabledDialog = false }
            )
        }
    }
}
