package com.impactflowlabs.cardkeeper.ui.document

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.data.mapper.LegacyDocumentTypeMapper
import com.impactflowlabs.cardkeeper.pack.RegionPackLoader
import com.impactflowlabs.cardkeeper.pack.RegionPackParser
import com.impactflowlabs.cardkeeper.pipeline.CURRENT_SCHEMA_VERSION
import com.impactflowlabs.cardkeeper.ui.item.generateBarcodeBitmap
import com.impactflowlabs.cardkeeper.util.BiometricAuthHelper
import com.impactflowlabs.cardkeeper.util.ItemShareUtils
import com.impactflowlabs.cardkeeper.util.SecureClipboardHelper
import java.util.Locale

/**
 * Unified schema-driven detail route (`view_document/{recordId}`) backed by
 * [DynamicDocumentDetailView] and `DocumentRecordRepository` (`KARDS-217`).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewDocumentRoute(
    recordId: String,
    navigateBack: () -> Unit
) {
    val context = LocalContext.current
    val localeTag = remember { Locale.getDefault().toLanguageTag() }
    val repository = remember(context) {
        runCatching {
            (context.applicationContext as CardKeeperApplication).container.documentRecordRepository
        }.getOrNull()
    }
    val record = remember(repository, recordId) { repository?.getById(recordId) }
    val resolvedType = remember(context, record?.packId, record?.qualifiedTypeId) {
        val target = record ?: return@remember null
        runCatching {
            val indexRaw = context.assets.open("packs/pack-index.json").bufferedReader().use { it.readText() }
            val index = RegionPackParser.parseIndex(indexRaw)
            val registry = RegionPackLoader(
                clientSchemaVersion = CURRENT_SCHEMA_VERSION,
                clientCapabilities = setOf("aadhaar_secure_qr", "aamva_pdf417", "icao_mrz"),
                verifyChecksums = true
            ).loadEnabledPacks(
                index = index,
                enabledPackIds = setOf(target.packId),
                readDocumentTypeBytes = { relPath ->
                    context.assets.open("packs/$relPath").bufferedReader().use { it.readText() }.toByteArray()
                }
            ) { entry ->
                context.assets.open("packs/${entry.file}").bufferedReader().use { it.readText() }.toByteArray()
            }
            registry.getDocumentType(target.qualifiedTypeId)
        }.getOrNull()
    }
    val exportImages = remember(record) {
        record?.let(LegacyDocumentTypeMapper::exportImagePairs).orEmpty()
    }
    var showDeleteConfirmation by remember { mutableStateOf(false) }

    if (showDeleteConfirmation && record != null && repository != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmation = false },
            title = { Text("Delete Document") },
            text = { Text("Are you sure you want to delete ${record.displayTitle}?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        repository.deleteById(record.id)
                        showDeleteConfirmation = false
                        navigateBack()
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
                        IconButton(onClick = {
                            ItemShareUtils.shareItemAsPdf(
                                context = context,
                                itemTitle = record.displayTitle,
                                imagePaths = exportImages
                            )
                        }) {
                            Icon(Icons.Default.Share, contentDescription = "Share as PDF")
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
        if (record == null || resolvedType == null) {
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
            val barcodeBitmap = remember(record.barcodePayload, record.barcodeFormat) {
                val payload = record.barcodePayload?.takeIf { it.isNotBlank() } ?: return@remember null
                generateBarcodeBitmap(payload, record.barcodeFormat?.toIntOrNull())
            }
            DynamicDocumentDetailView(
                docType = resolvedType,
                fieldValues = fields,
                localeTag = localeTag,
                barcodeContent = barcodeBitmap?.let { bmp ->
                    {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Document barcode",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth().height(120.dp)
                        )
                    }
                },
                onOpenFullscreenBarcode = if (barcodeBitmap != null) {
                    {
                        val window = (context as? Activity)?.window
                        val attrs = window?.attributes
                        if (attrs != null) {
                            attrs.screenBrightness = 1.0f
                            window.attributes = attrs
                        }
                    }
                } else {
                    null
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
        }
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
