package com.impactflowlabs.cardkeeper.ui.document

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.data.mapper.LegacyDocumentTypeMapper
import com.impactflowlabs.cardkeeper.data.mapper.LegacyRecordRouteResolver
import com.impactflowlabs.cardkeeper.di.AppContainer
import com.impactflowlabs.cardkeeper.monetization.ProTrigger
import com.impactflowlabs.cardkeeper.pack.FALLBACK_CAPTURE_MODES
import com.impactflowlabs.cardkeeper.pack.RegionPackParser
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType
import com.impactflowlabs.cardkeeper.pack.loadBundledPackRegistry
import com.impactflowlabs.cardkeeper.pipeline.CURRENT_SCHEMA_VERSION
import com.impactflowlabs.cardkeeper.ui.export.ExportOptionsDialog
import com.impactflowlabs.cardkeeper.ui.export.ExportableImage
import com.impactflowlabs.cardkeeper.ui.item.generateBarcodeBitmap
import com.impactflowlabs.cardkeeper.ui.item.resolveBarcodeFormat
import com.impactflowlabs.cardkeeper.util.BiometricAuthHelper
import com.impactflowlabs.cardkeeper.util.ItemShareUtils
import com.impactflowlabs.cardkeeper.util.PdfExportSecurityConfig
import com.impactflowlabs.cardkeeper.util.SecureClipboardHelper
import com.impactflowlabs.cardkeeper.util.allImageRefs
import com.impactflowlabs.cardkeeper.util.appCardImagesDirectory
import com.impactflowlabs.cardkeeper.util.canonicalImageKey
import com.impactflowlabs.cardkeeper.util.deleteOwnedImageIfUnreferenced
import com.impactflowlabs.cardkeeper.util.passportExtraExportImagePaths
import com.impactflowlabs.cardkeeper.worker.ExpiryIndexStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Unified schema-driven detail route (`view_document/{recordId}`) backed by
 * [DynamicDocumentDetailView] and `DocumentRecordRepository` (`KARDS-217`).
 * Supports Edit navigation, legacy-table delete sync, front/back images, QR/barcodes,
 * PDF sharing, and biometric reveal.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewDocumentRoute(
    recordId: String,
    navigateBack: () -> Unit,
    onEditRoute: ((String) -> Unit)? = null,
    onRequestProUpgrade: (ProTrigger) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val localeTag = remember { Locale.getDefault().toLanguageTag() }
    val container = remember(context) {
        runCatching { (context.applicationContext as CardKeeperApplication).container }.getOrNull()
    }
    val repository = container?.documentRecordRepository
    val entitlementManager = remember(container) { container?.entitlementManager }
    val fallbackProFlow = remember { MutableStateFlow(false) }
    val isPro by (entitlementManager?.isPro ?: fallbackProFlow).collectAsState()
    var reloadTick by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                reloadTick += 1
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val record = remember(repository, recordId, reloadTick) { repository?.getById(recordId) }
    val editRoute = remember(recordId, record?.qualifiedTypeId) {
        LegacyRecordRouteResolver.editRouteFor(recordId)
            ?: record?.takeIf { it.qualifiedTypeId != "custom:card" }?.let {
                "add_document?qualifiedTypeId=${Uri.encode(it.qualifiedTypeId)}&recordId=${Uri.encode(it.id)}"
            }
    }
    val resolvedTypeState by produceState<Pair<Boolean, ResolvedDocumentType?>>(
        initialValue = (record != null) to null,
        context,
        record?.packId,
        record?.qualifiedTypeId,
        record?.category,
        record?.schemaSnapshotJson
    ) {
        val target = record
        if (target == null) {
            value = false to null
            return@produceState
        }
        val loaded = withContext(Dispatchers.IO) {
            if (target.qualifiedTypeId == "custom:card") {
                runCatching { customCardDocumentType(target.category) }.getOrNull()
            } else {
                loadBundledPackRegistry(context.applicationContext, setOf(target.packId))
                    ?.getDocumentType(target.qualifiedTypeId)
                    ?: decodeSchemaSnapshot(target)
            }
        }
        value = false to loaded
    }
    val isSchemaLoading = resolvedTypeState.first
    val resolvedType = resolvedTypeState.second
    var extraImagePaths by remember(recordId) { mutableStateOf<List<String>>(emptyList()) }
    var extraExportImages by remember(recordId) { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var extraPagesLabel by remember(recordId) { mutableStateOf("Additional pages") }
    var showFullscreenBarcode by remember(recordId) { mutableStateOf(false) }
    var fullscreenQrBitmap by remember(recordId) { mutableStateOf<Bitmap?>(null) }
    val isQrOnly = remember(resolvedType) {
        val scans = resolvedType?.effectiveSupportedScans.orEmpty()
        scans.any { it.equals("qr", ignoreCase = true) } &&
            scans.none {
                it.equals("barcode", ignoreCase = true) || it.equals("pdf417", ignoreCase = true)
            }
    }
    val barcodePayload = record?.barcodePayload?.trim()?.takeIf { it.isNotEmpty() }
    val inlineBarcodeBitmap = remember(barcodePayload, record?.barcodeFormat, isQrOnly) {
        if (isQrOnly || barcodePayload == null) null
        else generateBarcodeBitmap(barcodePayload, resolveBarcodeFormat(record.barcodeFormat))
    }

    LaunchedEffect(showFullscreenBarcode, barcodePayload, isQrOnly) {
        fullscreenQrBitmap = if (showFullscreenBarcode && isQrOnly && barcodePayload != null) {
            withContext(Dispatchers.Default) {
                generateBarcodeBitmap(barcodePayload, resolveBarcodeFormat(qrOnly = true))
            }
        } else {
            null
        }
    }

    LaunchedEffect(container, recordId, record, resolvedType, reloadTick) {
        val appContainer = container ?: return@LaunchedEffect
        val defaultPagesLabel = resolvedType?.definition?.extraPagesLabel?.takeIf { it.isNotBlank() }
            ?: "Additional pages"
        val key = LegacyRecordRouteResolver.parse(recordId)
        val (pages, exports, sectionLabel) = withContext(Dispatchers.IO) {
            when (key?.kind) {
                LegacyRecordRouteResolver.KIND_PASSPORT -> {
                    val passport = appContainer.passportRepository.getPassport(key.id).firstOrNull()
                    val recordExtras = record?.extraImageRefs().orEmpty()
                    val extras = recordExtras.ifEmpty {
                        passport?.extraImagePaths.orEmpty().filter { it.isNotBlank() }
                    }
                    val exportPairs = if (recordExtras.isNotEmpty()) {
                        recordExtras.mapIndexed { idx, path -> "Visa / Stamping Page ${idx + 1}" to path }
                    } else {
                        passport?.let(::passportExtraExportImagePaths).orEmpty()
                    }
                    Triple(
                        extras,
                        exportPairs,
                        resolvedType?.definition?.extraPagesLabel?.takeIf { it.isNotBlank() }
                            ?: "Visa & Stamping Pages"
                    )
                }
                LegacyRecordRouteResolver.KIND_CUSTOM_CARD -> {
                    val recordExtras = record?.extraImageRefs().orEmpty()
                    val extras = recordExtras.ifEmpty {
                        appContainer.customCardRepository.getCustomCardById(key.id)
                            ?.extraImagePaths.orEmpty().filter { it.isNotBlank() }
                    }
                    Triple(
                        extras,
                        extras.mapIndexed { idx, path -> "Page ${idx + 1}" to path },
                        defaultPagesLabel
                    )
                }
                LegacyRecordRouteResolver.KIND_FINANCIAL -> {
                    val logo = appContainer.financialRepository.getAccountById(key.id)?.logoImagePath
                        ?.takeIf { it.isNotBlank() }
                    Triple(emptyList<String>(), listOfNotNull(logo?.let { "Logo" to it }), defaultPagesLabel)
                }
                LegacyRecordRouteResolver.KIND_GIFT_CARD -> {
                    val logo = appContainer.giftCardRepository.getGiftCardById(key.id)?.logoImagePath
                        ?.takeIf { it.isNotBlank() }
                    Triple(emptyList<String>(), listOfNotNull(logo?.let { "Logo" to it }), defaultPagesLabel)
                }
                LegacyRecordRouteResolver.KIND_REWARDS -> {
                    val logo = appContainer.rewardCardRepository.getRewardCardById(key.id)?.logoImagePath
                        ?.takeIf { it.isNotBlank() }
                    Triple(emptyList<String>(), listOfNotNull(logo?.let { "Logo" to it }), defaultPagesLabel)
                }
                else -> {
                    val extras = record?.extraImageRefs().orEmpty()
                    Triple(
                        extras,
                        extras.mapIndexed { idx, path -> "Page ${idx + 1}" to path },
                        defaultPagesLabel
                    )
                }
            }
        }
        extraImagePaths = pages
        extraExportImages = exports
        extraPagesLabel = sectionLabel
    }

    val exportImages = remember(record, extraExportImages) {
        record?.let(LegacyDocumentTypeMapper::exportImagePairs).orEmpty() + extraExportImages
    }
    var showExportOptionsDialog by remember(recordId) { mutableStateOf(false) }
    var showDeleteConfirmation by remember { mutableStateOf(false) }

    if (showExportOptionsDialog && record != null) {
        val exportableImages = remember(exportImages) {
            exportImages.mapIndexed { idx, (label, path) ->
                ExportableImage(id = "img_$idx", label = label, encryptedPath = path)
            }
        }
        ExportOptionsDialog(
            itemTitle = record.displayTitle,
            availableImages = exportableImages,
            isProUser = isPro,
            onDismiss = { showExportOptionsDialog = false },
            onRequestProUpsell = {
                showExportOptionsDialog = false
                onRequestProUpgrade(ProTrigger.SELECTIVE_PDF_EXPORT)
            },
            onConfirmExport = { request ->
                showExportOptionsDialog = false
                val securityConfig = if (request.passwordProtect) {
                    PdfExportSecurityConfig(userPassword = request.userPassword)
                } else {
                    null
                }
                ItemShareUtils.shareSelectedImagesAsPdf(
                    context = context,
                    itemTitle = record.displayTitle,
                    selectedImages = request.selectedImages,
                    securityConfig = securityConfig,
                    includeLocation = request.includeLocation
                )
            }
        )
    }

    if (showDeleteConfirmation && record != null && repository != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmation = false },
            title = { Text("Delete Document") },
            text = { Text("Are you sure you want to delete ${record.displayTitle}?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirmation = false
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                val imageDirectory = appCardImagesDirectory(context)
                                val deleteBlock: suspend () -> Unit = {
                                    // Delete DB rows before files so an interrupted cleanup can
                                    // only leave orphaned files, never dangling record references.
                                    val legacyImagePaths = container
                                        ?.let { deleteLegacyBackingRecord(it, record.id) }
                                        .orEmpty()
                                    repository.deleteById(record.id)
                                    runCatching { ExpiryIndexStore(context).removeByDocumentId(record.id) }
                                        .onFailure { err ->
                                            android.util.Log.w(
                                                "ViewDocumentRoute",
                                                "Expiry index removal failed: ${err.javaClass.simpleName}"
                                            )
                                        }
                                    val remainingRefs = repository.getAll()
                                        .flatMap { it.allImageRefs() }
                                        .mapTo(mutableSetOf()) { canonicalImageKey(it, imageDirectory) }
                                    (record.allImageRefs() + legacyImagePaths).forEach { path ->
                                        deleteOwnedImageIfUnreferenced(path, imageDirectory, remainingRefs)
                                    }
                                }
                                val lock = container?.vaultWriteLock
                                if (lock != null) lock.runExclusively(deleteBlock) else deleteBlock()
                            }
                            navigateBack()
                        }
                    }
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmation = false }) { Text("Cancel") }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(record?.displayTitle ?: "Document Details") },
                navigationIcon = {
                    IconButton(onClick = navigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (record != null && exportImages.isNotEmpty()) {
                        IconButton(onClick = { showExportOptionsDialog = true }) {
                            Icon(Icons.Default.Share, contentDescription = "Share as PDF")
                        }
                    }
                    if (isQrOnly && barcodePayload != null) {
                        IconButton(onClick = { showFullscreenBarcode = true }) {
                            Icon(Icons.Default.QrCode, contentDescription = "Show QR")
                        }
                    }
                    if (record != null && editRoute != null && onEditRoute != null) {
                        IconButton(onClick = { onEditRoute(editRoute) }) {
                            Icon(Icons.Filled.Edit, contentDescription = "Edit")
                        }
                    }
                    if (record != null && repository != null) {
                        IconButton(onClick = { showDeleteConfirmation = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete")
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (record != null && isSchemaLoading) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.material3.CircularProgressIndicator()
            }
        } else if (record == null || resolvedType == null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (record == null) "Document not found." else "Schema unavailable for this document type.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            val fields = remember(record.fieldsJson) { record.fieldsMap() }
            DynamicDocumentDetailView(
                docType = resolvedType,
                fieldValues = fields,
                localeTag = localeTag,
                frontImagePath = record.frontImageRef,
                backImagePath = record.backImageRef,
                extraImagePaths = extraImagePaths,
                extraPagesLabel = extraPagesLabel,
                barcodeContent = inlineBarcodeBitmap?.let { bmp ->
                    {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Document barcode",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth().height(120.dp)
                        )
                    }
                },
                onOpenFullscreenBarcode = if (inlineBarcodeBitmap != null) {
                    { showFullscreenBarcode = true }
                } else {
                    null
                },
                onDialNumber = { number ->
                    try {
                        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")))
                    } catch (e: Exception) {
                        Toast.makeText(context, "Could not dial number", Toast.LENGTH_SHORT).show()
                    }
                },
                onLaunchUrl = { url ->
                    val normalizedUrl = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(normalizedUrl)))
                    } catch (e: Exception) {
                        Toast.makeText(context, "Could not open URL", Toast.LENGTH_SHORT).show()
                    }
                },
                onCopyField = { value, label, sensitive ->
                    SecureClipboardHelper.copy(
                        context = context,
                        label = label,
                        text = value,
                        sensitive = sensitive
                    )
                },
                onRequestBiometricReveal = { onSuccess ->
                    val activity = context.findFragmentActivity()
                    if (activity == null) {
                        Toast.makeText(context, "Authentication unavailable", Toast.LENGTH_SHORT).show()
                    } else {
                        BiometricAuthHelper(
                            activity = activity,
                            onSuccess = onSuccess,
                            onError = { err ->
                                Toast.makeText(context, "Authentication failed: $err", Toast.LENGTH_SHORT).show()
                            }
                        ).authenticate(
                            title = "Authentication Required",
                            subtitle = "Reveal sensitive field"
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            )

            val fullscreenBitmap = if (isQrOnly) fullscreenQrBitmap else inlineBarcodeBitmap
            if (showFullscreenBarcode && (isQrOnly || fullscreenBitmap != null)) {
                DisposableEffect(Unit) {
                    val window = (context as? Activity)?.window
                    val previousBrightness = window?.attributes?.screenBrightness ?: -1f
                    window?.attributes = window?.attributes?.apply { screenBrightness = 1.0f }
                    onDispose {
                        window?.attributes = window?.attributes?.apply { screenBrightness = previousBrightness }
                    }
                }
                Dialog(
                    onDismissRequest = { showFullscreenBarcode = false },
                    properties = DialogProperties(usePlatformDefaultWidth = false)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black)
                            .clickable { showFullscreenBarcode = false },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(300.dp)
                                    .background(Color.White)
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (fullscreenBitmap != null) {
                                    Image(
                                        bitmap = fullscreenBitmap.asImageBitmap(),
                                        contentDescription = if (isQrOnly) "Full screen QR code" else "Full screen barcode",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Text(
                                        text = "Unable to generate QR code",
                                        color = Color.Black
                                    )
                                }
                            }
                            if (isQrOnly) {
                                Spacer(modifier = Modifier.height(24.dp))
                                Text(
                                    text = "Scan this QR for verification",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White
                                )
                            } else {
                                record.barcodePayload?.trim()?.takeIf { it.isNotEmpty() }?.let { payload ->
                                    Spacer(modifier = Modifier.height(24.dp))
                                    Text(
                                        text = payload,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = Color.White,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Deletes the legacy-table backing row for a legacy route and returns all image paths it
 * referenced so the caller can safely clean up files after DB deletion.
 */
private suspend fun deleteLegacyBackingRecord(container: AppContainer, recordId: String): Set<String> {
    val key = LegacyRecordRouteResolver.parse(recordId) ?: return emptySet()
    fun paths(
        front: String? = null,
        back: String? = null,
        logo: String? = null,
        extras: List<String> = emptyList()
    ): Set<String> = buildSet {
        front?.takeIf { it.isNotBlank() }?.let(::add)
        back?.takeIf { it.isNotBlank() }?.let(::add)
        logo?.takeIf { it.isNotBlank() }?.let(::add)
        extras.filter { it.isNotBlank() }.forEach(::add)
    }
    return when (key.kind) {
        LegacyRecordRouteResolver.KIND_IDENTITY -> {
            val entity = container.identityRepository.getDocumentById(key.id)
            entity?.let { container.identityRepository.deleteDocument(it) }
            container.organizationRepository.deleteAssignment("identity", key.id)
            paths(entity?.frontImagePath, entity?.backImagePath)
        }
        LegacyRecordRouteResolver.KIND_PASSPORT -> {
            val entity = container.passportRepository.getPassport(key.id).firstOrNull()
            entity?.let { container.passportRepository.delete(it) }
            container.organizationRepository.deleteAssignment("passport", key.id)
            paths(entity?.frontImagePath, entity?.backImagePath, extras = entity?.extraImagePaths.orEmpty())
        }
        LegacyRecordRouteResolver.KIND_GREEN_CARD -> {
            val entity = container.greenCardRepository.getGreenCard(key.id).firstOrNull()
            entity?.let { container.greenCardRepository.delete(it) }
            container.organizationRepository.deleteAssignment("greencard", key.id)
            paths(entity?.frontImagePath, entity?.backImagePath)
        }
        LegacyRecordRouteResolver.KIND_AADHAAR -> {
            val entity = container.aadharCardRepository.getAadharCard(key.id).firstOrNull()
            entity?.let { container.aadharCardRepository.delete(it) }
            container.organizationRepository.deleteAssignment("aadhar", key.id)
            paths(entity?.frontImagePath, entity?.backImagePath)
        }
        LegacyRecordRouteResolver.KIND_PAN -> {
            val entity = container.panCardRepository.getPanCard(key.id).firstOrNull()
            entity?.let { container.panCardRepository.delete(it) }
            container.organizationRepository.deleteAssignment("pancard", key.id)
            paths(entity?.frontImagePath, entity?.backImagePath)
        }
        LegacyRecordRouteResolver.KIND_INSURANCE -> {
            val entity = container.insuranceCardRepository.getInsuranceCard(key.id).firstOrNull()
            entity?.let { container.insuranceCardRepository.delete(it) }
            container.organizationRepository.deleteAssignment("insurance", key.id)
            paths(entity?.frontImagePath, entity?.backImagePath)
        }
        LegacyRecordRouteResolver.KIND_FINANCIAL -> {
            val entity = container.financialRepository.getAccountById(key.id)
            entity?.let { container.financialRepository.deleteAccount(it) }
            container.organizationRepository.deleteAssignment("financial", key.id)
            paths(entity?.frontImagePath, entity?.backImagePath, entity?.logoImagePath)
        }
        LegacyRecordRouteResolver.KIND_GIFT_CARD -> {
            val entity = container.giftCardRepository.getGiftCardById(key.id)
            entity?.let { container.giftCardRepository.deleteGiftCard(it) }
            container.organizationRepository.deleteAssignment("giftcard", key.id)
            paths(entity?.frontImagePath, entity?.backImagePath, entity?.logoImagePath)
        }
        LegacyRecordRouteResolver.KIND_REWARDS -> {
            val entity = container.rewardCardRepository.getRewardCardById(key.id)
            entity?.let { container.rewardCardRepository.deleteRewardCard(it) }
            container.organizationRepository.deleteAssignment("rewards", key.id)
            paths(entity?.frontImagePath, entity?.backImagePath, entity?.logoImagePath)
        }
        LegacyRecordRouteResolver.KIND_CUSTOM_CARD -> {
            val entity = container.customCardRepository.getCustomCardById(key.id)
            entity?.let { container.customCardRepository.deleteCustomCard(it) }
            container.organizationRepository.deleteAssignment("customcard", key.id)
            paths(
                entity?.frontImagePath,
                entity?.backImagePath,
                entity?.logoImagePath,
                entity?.extraImagePaths.orEmpty()
            )
        }
        else -> emptySet()
    }
}

private fun Context.findFragmentActivity(): FragmentActivity? {
    var ctx: Context? = this
    while (ctx != null) {
        if (ctx is FragmentActivity) return ctx
        ctx = if (ctx is ContextWrapper) ctx.baseContext else null
    }
    return null
}

/** Falls back to a record's stored `schemaSnapshotJson` when its pack definition is unavailable. */
internal fun decodeSchemaSnapshot(
    record: com.impactflowlabs.cardkeeper.data.model.DocumentRecord
): ResolvedDocumentType? {
    val raw = record.schemaSnapshotJson?.takeIf { it.isNotBlank() } ?: return null
    val definition = runCatching {
        RegionPackParser.parseSchemaSnapshot(
            packId = record.packId,
            qualifiedTypeId = record.qualifiedTypeId,
            rawJson = raw
        )
    }.getOrNull() ?: return null
    if (definition.category != record.category) return null
    if (definition.extractionSchemaVersion < 1) return null
    val schemaUnsupported = definition.extractionSchemaVersion > CURRENT_SCHEMA_VERSION
    return ResolvedDocumentType(
        packId = record.packId,
        packVersion = "snapshot",
        qualifiedTypeId = record.qualifiedTypeId,
        definition = definition,
        effectiveCaptureModes = if (schemaUnsupported) FALLBACK_CAPTURE_MODES else definition.captureModes,
        effectiveSupportedScans = if (schemaUnsupported) listOf("photo") else definition.supportedScans,
        isDegraded = schemaUnsupported,
        degradationReason = if (schemaUnsupported) {
            "Requires schema v${definition.extractionSchemaVersion} (client supports v$CURRENT_SCHEMA_VERSION)"
        } else {
            null
        }
    )
}
