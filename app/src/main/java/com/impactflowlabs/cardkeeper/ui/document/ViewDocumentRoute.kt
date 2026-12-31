package com.impactflowlabs.cardkeeper.ui.document

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.R
import com.impactflowlabs.cardkeeper.data.mapper.LegacyDocumentTypeMapper
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.monetization.ProTrigger
import com.impactflowlabs.cardkeeper.pack.FALLBACK_CAPTURE_MODES
import com.impactflowlabs.cardkeeper.pack.RegionPackParser
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType
import com.impactflowlabs.cardkeeper.pack.loadBundledPackRegistry
import com.impactflowlabs.cardkeeper.pipeline.CURRENT_SCHEMA_VERSION
import com.impactflowlabs.cardkeeper.ui.export.ExportOptionsDialog
import com.impactflowlabs.cardkeeper.ui.export.PdfExportRequest
import com.impactflowlabs.cardkeeper.ui.home.buildDocumentDetailTitle
import com.impactflowlabs.cardkeeper.ui.export.ExportableImage
import com.impactflowlabs.cardkeeper.ui.item.generateBarcodeBitmap
import com.impactflowlabs.cardkeeper.ui.item.resolveBarcodeFormat
import com.impactflowlabs.cardkeeper.util.BiometricAuthHelper
import com.impactflowlabs.cardkeeper.util.ExportLocationProvider
import com.impactflowlabs.cardkeeper.util.ItemShareUtils
import com.impactflowlabs.cardkeeper.util.PdfExportSecurityConfig
import com.impactflowlabs.cardkeeper.util.SecureClipboardHelper
import com.impactflowlabs.cardkeeper.util.allImageRefs
import com.impactflowlabs.cardkeeper.util.appCardImagesDirectory
import com.impactflowlabs.cardkeeper.util.deleteUnreferencedImages
import com.impactflowlabs.cardkeeper.util.findFragmentActivity
import com.impactflowlabs.cardkeeper.util.referencedImageKeys
import com.impactflowlabs.cardkeeper.worker.ExpiryIndexStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Unified schema-driven detail route (`view_document/{recordId}`) backed by
 * [DynamicDocumentDetailView] and `DocumentRecordRepository` (`KARDS-217`).
 * Supports Edit navigation, standalone record delete, front/back images, QR/barcodes,
 * PDF sharing, and biometric reveal.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewDocumentRoute(
    recordId: String,
    navigateBack: () -> Unit,
    onEditRoute: ((String) -> Unit)? = null,
    onRequestProUpgrade: (ProTrigger) -> Unit = {},
    initialShowBarcode: Boolean = false,
    initialShowExport: Boolean = false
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

    val contentState by produceState(
        initialValue = ViewDocumentContent(isLoading = true),
        context,
        repository,
        recordId,
        reloadTick
    ) {
        value = withContext(Dispatchers.IO) {
            val loaded = repository?.getById(recordId)
            ViewDocumentContent(
                isLoading = false,
                record = loaded,
                docType = loaded?.let { loadViewDocumentType(context, it) }
            )
        }
    }
    val isContentLoading = contentState.isLoading
    val record = contentState.record
    val resolvedType = contentState.docType
    val editRoute = remember(record?.id, record?.qualifiedTypeId) {
        record?.let {
            "add_document?qualifiedTypeId=${Uri.encode(it.qualifiedTypeId)}&recordId=${Uri.encode(it.id)}"
        }
    }
    var extraImagePaths by remember(recordId) { mutableStateOf<List<String>>(emptyList()) }
    var extraExportImages by remember(recordId) { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    val defaultExtraPagesLabel = stringResource(R.string.ui_additional_pages)
    var extraPagesLabel by remember(recordId) { mutableStateOf(defaultExtraPagesLabel) }
    var showFullscreenBarcode by remember(recordId) { mutableStateOf(initialShowBarcode) }
    var fullscreenQrBitmap by remember(recordId) { mutableStateOf<Bitmap?>(null) }
    val isQrOnly = remember(resolvedType) {
        val scans = resolvedType?.effectiveSupportedScans.orEmpty()
        scans.any { it.equals("qr", ignoreCase = true) } &&
            scans.none {
                it.equals("barcode", ignoreCase = true) || it.equals("pdf417", ignoreCase = true)
            }
    }
    val barcodePayload = record?.barcodePayload?.trim()?.takeIf { it.isNotEmpty() }
    // Structured barcodes (AAMVA PDF417, Aadhaar QR) carry many encoded fields; never show
    // their raw payload text to the user.
    val isStructuredBarcode = remember(resolvedType) {
        resolvedType?.effectiveSupportedScans.orEmpty().any {
            it.equals("qr", ignoreCase = true) || it.equals("pdf417", ignoreCase = true)
        }
    }
    val barcodeFormat = record?.barcodeFormat
    val inlineBarcodeBitmap by produceState<Bitmap?>(
        initialValue = null,
        barcodePayload,
        barcodeFormat,
        isQrOnly
    ) {
        value = if (isQrOnly || barcodePayload == null) {
            null
        } else {
            withContext(Dispatchers.Default) {
                generateBarcodeBitmap(barcodePayload, resolveBarcodeFormat(barcodeFormat))
            }
        }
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

    LaunchedEffect(record, resolvedType, reloadTick) {
        val defaultPagesLabel = resolvedType?.definition?.extraPagesLabel?.takeIf { it.isNotBlank() }
            ?: context.getString(R.string.ui_additional_pages)
        // Legacy converters stored logoImagePath in extraImageRefsJson; only show extra pages
        // for document types that actually support multi-page attachments (e.g. passport, custom).
        val supportsExtraPages = resolvedType?.definition?.supportsExtraPages == true ||
            record?.qualifiedTypeId == "custom:card"
        val extras = if (supportsExtraPages) record?.extraImageRefs().orEmpty() else emptyList()
        extraImagePaths = extras
        extraExportImages = extras.mapIndexed { idx, path ->
            context.getString(R.string.ui_page_number, idx + 1) to path
        }
        extraPagesLabel = defaultPagesLabel
    }

    val exportImages = remember(record, extraExportImages) {
        record?.let(LegacyDocumentTypeMapper::exportImagePairs).orEmpty() + extraExportImages
    }
    var showExportOptionsDialog by remember(recordId) { mutableStateOf(initialShowExport) }
    var showDeleteConfirmation by remember { mutableStateOf(false) }
    // Wait for runtime location permission before opening BiometricPrompt so dialogs do not collide.
    var pendingPdfExport by remember { mutableStateOf<Pair<String, PdfExportRequest>?>(null) }
    val launchPdfExport: (String, PdfExportRequest) -> Unit = { title, request ->
        val securityConfig = if (request.passwordProtect) {
            PdfExportSecurityConfig(userPassword = request.userPassword)
        } else {
            null
        }
        ItemShareUtils.shareSelectedImagesAsPdf(
            context = context,
            itemTitle = title,
            selectedImages = request.selectedImages,
            securityConfig = securityConfig,
            includeLocation = request.includeLocation
        )
    }
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val pending = pendingPdfExport
        pendingPdfExport = null
        if (pending != null) {
            val granted = grants.values.any { it }
            launchPdfExport(
                pending.first,
                if (granted) pending.second else pending.second.copy(includeLocation = false)
            )
        }
    }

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
                if (request.includeLocation && !ExportLocationProvider.hasLocationPermission(context)) {
                    pendingPdfExport = record.displayTitle to request
                    locationPermissionLauncher.launch(ExportLocationProvider.LOCATION_PERMISSIONS)
                } else {
                    launchPdfExport(record.displayTitle, request)
                }
            }
        )
    }

    if (showDeleteConfirmation && record != null && repository != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmation = false },
            title = { Text(stringResource(R.string.ui_delete_document)) },
            text = { Text(stringResource(R.string.ui_delete_document_confirm, record.displayTitle)) },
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
                                    repository.deleteById(record.id)
                                    runCatching { ExpiryIndexStore(context).removeByDocumentId(record.id) }
                                        .onFailure { err ->
                                            android.util.Log.w(
                                                "ViewDocumentRoute",
                                                "Expiry index removal failed: ${err.javaClass.simpleName}"
                                            )
                                        }
                                    val remainingRefs = referencedImageKeys(repository.getAll(), imageDirectory)
                                    deleteUnreferencedImages(
                                        record.allImageRefs(),
                                        imageDirectory,
                                        remainingRefs
                                    )
                                }
                                val lock = container?.vaultWriteLock
                                if (lock != null) lock.runExclusively(deleteBlock) else deleteBlock()
                            }
                            navigateBack()
                        }
                    }
                ) { Text(stringResource(R.string.ui_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmation = false }) { Text(stringResource(R.string.ui_cancel)) }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    // Nicer than the persisted "Credit Card (John Doe)" string: the
                    // identity the user picked in the list is the heading (with the
                    // account name trailing in smaller type), and the document type
                    // becomes a quiet subtitle underneath.
                    val detailTitle = remember(record, resolvedType, localeTag) {
                        record?.let { buildDocumentDetailTitle(it, resolvedType, localeTag) }
                    }
                    val fallbackTitle = stringResource(R.string.ui_document_details)
                    Column {
                        Text(
                            text = buildAnnotatedString {
                                withStyle(
                                    SpanStyle(fontWeight = FontWeight.SemiBold)
                                ) {
                                    append(detailTitle?.title ?: fallbackTitle)
                                }
                                detailTitle?.titleAccessory?.let { accessory ->
                                    append("  ")
                                    withStyle(
                                        SpanStyle(
                                            fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                            fontWeight = FontWeight.Normal,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    ) {
                                        append(accessory)
                                    }
                                }
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        detailTitle?.subtitle?.let { subtitle ->
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = navigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.ui_back))
                    }
                },
                actions = {
                    if (record != null && exportImages.isNotEmpty()) {
                        IconButton(onClick = { showExportOptionsDialog = true }) {
                            Icon(Icons.Default.Share, contentDescription = stringResource(R.string.ui_share_as_pdf))
                        }
                    }
                    if (isQrOnly && barcodePayload != null) {
                        IconButton(onClick = { showFullscreenBarcode = true }) {
                            Icon(Icons.Default.QrCode, contentDescription = stringResource(R.string.ui_show_qr))
                        }
                    }
                    if (record != null && editRoute != null && onEditRoute != null) {
                        IconButton(onClick = { onEditRoute(editRoute) }) {
                            Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.ui_edit))
                        }
                    }
                    if (record != null && repository != null) {
                        IconButton(onClick = { showDeleteConfirmation = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.ui_delete))
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (isContentLoading) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.material3.CircularProgressIndicator()
            }
        } else if (record == null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.document_not_found),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else if (resolvedType == null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.schema_unavailable),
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
                            contentDescription = stringResource(R.string.ui_document_barcode),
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
                        Toast.makeText(context, context.getString(R.string.ui_could_not_dial), Toast.LENGTH_SHORT).show()
                    }
                },
                onLaunchUrl = { url ->
                    val normalizedUrl = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(normalizedUrl)))
                    } catch (e: Exception) {
                        Toast.makeText(context, context.getString(R.string.ui_could_not_open_url), Toast.LENGTH_SHORT).show()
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
                        Toast.makeText(context, context.getString(R.string.ui_auth_unavailable), Toast.LENGTH_SHORT).show()
                    } else {
                        BiometricAuthHelper(
                            activity = activity,
                            onSuccess = onSuccess,
                            onError = { err ->
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.ui_auth_failed_format, err),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        ).authenticate(
                            title = context.getString(R.string.ui_auth_required),
                            subtitle = context.getString(R.string.ui_reveal_sensitive_field)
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
                                        contentDescription = stringResource(
                                            if (isQrOnly) R.string.ui_fullscreen_qr else R.string.ui_fullscreen_barcode
                                        ),
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Text(
                                        text = stringResource(R.string.unable_generate_qr),
                                        color = Color.Black
                                    )
                                }
                            }
                            if (isQrOnly) {
                                Spacer(modifier = Modifier.height(24.dp))
                                Text(
                                    text = stringResource(R.string.scan_qr_for_verification),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White
                                )
                            } else if (isStructuredBarcode) {
                                Spacer(modifier = Modifier.height(24.dp))
                                Text(
                                    text = stringResource(R.string.scan_barcode),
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

private data class ViewDocumentContent(
    val isLoading: Boolean,
    val record: DocumentRecord? = null,
    val docType: ResolvedDocumentType? = null
)

private fun loadViewDocumentType(context: Context, record: DocumentRecord): ResolvedDocumentType? =
    if (record.qualifiedTypeId == "custom:card") {
        runCatching { customCardDocumentType(record.category) }.getOrNull()
    } else {
        loadBundledPackRegistry(context.applicationContext, setOf(record.packId))
            ?.getDocumentType(record.qualifiedTypeId)
            ?: decodeSchemaSnapshot(record)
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
