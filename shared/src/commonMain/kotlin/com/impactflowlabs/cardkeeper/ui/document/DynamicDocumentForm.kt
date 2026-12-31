package com.impactflowlabs.cardkeeper.ui.document

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.impactflowlabs.cardkeeper.capture.CAPTURE_ENGINE_ICAO_MRZ
import com.impactflowlabs.cardkeeper.pack.DocumentFieldDefinition
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType
import com.impactflowlabs.cardkeeper.ui.common.CardImagePair
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperScanButtons
import com.impactflowlabs.cardkeeper.ui.common.FullScreenImageViewer
import com.impactflowlabs.cardkeeper.ui.common.OrganizationSectionCard
import com.impactflowlabs.cardkeeper.ui.common.RegionTagBadge
import com.impactflowlabs.cardkeeper.ui.common.cardKeeperTextFieldColors
import com.impactflowlabs.cardkeeper.ui.common.resolveRegionTag
import com.impactflowlabs.cardkeeper.ui.common.shouldShowCardImagePair
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.extra_pages_label
import kards.shared.generated.resources.misc_add_page
import kards.shared.generated.resources.misc_add_securely
import kards.shared.generated.resources.misc_additional_pages
import kards.shared.generated.resources.misc_date_placeholder
import kards.shared.generated.resources.misc_delete_page
import kards.shared.generated.resources.misc_extracting_fields
import kards.shared.generated.resources.misc_hide_value
import kards.shared.generated.resources.misc_nfc_not_supported
import kards.shared.generated.resources.misc_no_additional_pages
import kards.shared.generated.resources.misc_page_n
import kards.shared.generated.resources.misc_save_document
import kards.shared.generated.resources.misc_scan_barcode_desc
import kards.shared.generated.resources.misc_scan_mrz
import kards.shared.generated.resources.misc_scan_pdf417_desc
import kards.shared.generated.resources.misc_scan_qr_code
import kards.shared.generated.resources.misc_scan_qr_code_desc
import kards.shared.generated.resources.misc_show_value
import kards.shared.generated.resources.misc_tap_card_nfc
import kards.shared.generated.resources.misc_update_details
import org.jetbrains.compose.resources.stringResource

/**
 * Pure Compose schema-driven Add/Edit form rendered directly from a Region Pack's
 * [ResolvedDocumentType]. Supports front/back scanning, sensitive field masking,
 * required field validation, and zero hardcoded per-card UI branches.
 */
@Composable
fun DynamicDocumentForm(
    docType: ResolvedDocumentType,
    fieldValues: Map<String, String>,
    onFieldChange: (key: String, value: String) -> Unit,
    onScanFront: () -> Unit,
    onScanBack: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
    localeTag: String = "en",
    frontImagePath: String? = null,
    backImagePath: String? = null,
    extraImagePaths: List<String> = emptyList(),
    onScanExtraPage: (() -> Unit)? = null,
    onRemoveExtraPage: ((String) -> Unit)? = null,
    isScanning: Boolean = false,
    isEditing: Boolean = false,
    validationErrors: Map<String, String> = emptyMap(),
    saveButtonLabel: String? = null,
    organizationFolder: String = "",
    onOrganizationFolderChange: (String) -> Unit = {},
    organizationTags: String = "",
    onOrganizationTagsChange: (String) -> Unit = {},
    onScanField: ((DocumentFieldDefinition) -> Unit)? = null,
    onScanMrz: (() -> Unit)? = null,
    onScanNfc: (() -> Unit)? = null,
    nfcSupported: Boolean = true
) {
    val platformContext = LocalPlatformContext.current
    val orderedFields = remember(docType) { docType.orderedFields() }
    val supportsMrz = remember(docType) {
        CAPTURE_ENGINE_ICAO_MRZ in docType.effectiveCaptureModes
    }
    val supportsNfc = remember(docType) {
        docType.definition.supportedScans.any { it.equals("nfc", ignoreCase = true) }
    }
    val qrScanField = remember(orderedFields) {
        orderedFields.firstOrNull { it.scanAction.equals("qr", ignoreCase = true) }
    }
    val regionTag = remember(docType.countryCode, docType.packId) {
        resolveRegionTag(docType.countryCode.ifBlank { docType.packId })
    }
    var visibleSensitiveKeys by remember { mutableStateOf(setOf<String>()) }
    var fullScreenImage by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (isEditing) {
                    stringResource(Res.string.misc_update_details)
                } else {
                    stringResource(Res.string.misc_add_securely)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            if (regionTag != null) {
                RegionTagBadge(regionTag = regionTag)
            }
        }

        // Keep Organization above the form card to match the existing Add/Edit UX.
        OrganizationSectionCard(
            folder = organizationFolder,
            onFolderChange = onOrganizationFolderChange,
            tagsText = organizationTags,
            onTagsTextChange = onOrganizationTagsChange
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CardKeeperScanButtons(
                    hasFrontImage = !frontImagePath.isNullOrBlank(),
                    onScanFront = { if (!isScanning) onScanFront() },
                    hasBackImage = !backImagePath.isNullOrBlank(),
                    onScanBack = { if (!isScanning) onScanBack() },
                    showBack = docType.definition.hasBackSide
                )

                if (supportsMrz && onScanMrz != null) {
                    OutlinedButton(
                        onClick = { if (!isScanning) onScanMrz() },
                        enabled = !isScanning,
                        modifier = Modifier
                            .fillMaxWidth()
                            .sizeIn(minHeight = 48.dp)
                            .testTag("mrz_scan_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DocumentScanner,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(Res.string.misc_scan_mrz))
                    }
                }

                if (qrScanField != null && onScanField != null) {
                    OutlinedButton(
                        onClick = { if (!isScanning) onScanField(qrScanField) },
                        enabled = !isScanning,
                        modifier = Modifier
                            .fillMaxWidth()
                            .sizeIn(minHeight = 48.dp)
                            .testTag("qr_scan_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.QrCodeScanner,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(Res.string.misc_scan_qr_code))
                    }
                }

                if (supportsNfc && onScanNfc != null) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        OutlinedButton(
                            onClick = { if (!isScanning) onScanNfc() },
                            enabled = nfcSupported && !isScanning,
                            modifier = Modifier
                                .fillMaxWidth()
                                .sizeIn(minHeight = 48.dp)
                                .testTag("nfc_scan_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Nfc,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(Res.string.misc_tap_card_nfc))
                        }
                        if (!nfcSupported) {
                            Text(
                                text = stringResource(Res.string.misc_nfc_not_supported),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("nfc_unsupported_hint")
                            )
                        }
                    }
                }

                if (isScanning) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            text = stringResource(Res.string.misc_extracting_fields),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (shouldShowCardImagePair(frontImagePath, backImagePath)) {
                    CardImagePair(
                        frontImagePath = frontImagePath,
                        backImagePath = backImagePath,
                        onImageClick = { path -> fullScreenImage = path }
                    )
                }

                if (docType.definition.supportsExtraPages && onScanExtraPage != null) {
                    val pagesTitle = docType.definition.extraPagesLabel?.takeIf { it.isNotBlank() }
                        ?: stringResource(Res.string.misc_additional_pages)
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(
                                        Res.string.extra_pages_label,
                                        pagesTitle,
                                        extraImagePaths.size
                                    ),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Button(onClick = { if (!isScanning) onScanExtraPage() }, enabled = !isScanning) {
                                    Icon(Icons.Filled.PhotoCamera, contentDescription = null)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(stringResource(Res.string.misc_add_page))
                                }
                            }
                            if (extraImagePaths.isNotEmpty()) {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    itemsIndexed(extraImagePaths) { index, path ->
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Box(modifier = Modifier.size(90.dp, 120.dp)) {
                                                AsyncImage(
                                                    model = ImageRequest.Builder(platformContext)
                                                        .data(path)
                                                        .crossfade(true)
                                                        .build(),
                                                    contentDescription = stringResource(Res.string.misc_page_n, index + 1),
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .clickable { fullScreenImage = path },
                                                    contentScale = ContentScale.Crop
                                                )
                                                if (onRemoveExtraPage != null) {
                                                    IconButton(
                                                        onClick = { onRemoveExtraPage(path) },
                                                        modifier = Modifier
                                                            .align(Alignment.TopEnd)
                                                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                                            .background(Color.Black.copy(alpha = 0.5f))
                                                    ) {
                                                        Icon(
                                                            Icons.Default.Delete,
                                                            contentDescription = stringResource(Res.string.misc_delete_page, index + 1),
                                                            tint = Color.White,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = stringResource(Res.string.misc_page_n, index + 1),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    text = stringResource(Res.string.misc_no_additional_pages),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                orderedFields.forEach { field ->
                    DynamicFormFieldInput(
                        field = field,
                        value = fieldValues[field.key].orEmpty(),
                        localeTag = localeTag,
                        errorText = validationErrors[field.key],
                        isRevealed = field.key in visibleSensitiveKeys,
                        onToggleReveal = {
                            visibleSensitiveKeys = if (field.key in visibleSensitiveKeys) {
                                visibleSensitiveKeys - field.key
                            } else {
                                visibleSensitiveKeys + field.key
                            }
                        },
                        onScanField = onScanField?.takeIf { field.scanAction != null }?.let { handler ->
                            { handler(field) }
                        },
                        onValueChange = { onFieldChange(field.key, it) }
                    )
                }

                Button(
                    onClick = onSave,
                    enabled = !isScanning,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .sizeIn(minHeight = 48.dp)
                ) {
                    Text(saveButtonLabel ?: stringResource(Res.string.misc_save_document))
                }
            }
        }
    }

    fullScreenImage?.let { path ->
        FullScreenImageViewer(
            images = listOfNotNull(
                frontImagePath?.takeIf { it.isNotBlank() },
                backImagePath?.takeIf { it.isNotBlank() }
            ) + extraImagePaths.filter { it.isNotBlank() },
            initialImage = path,
            onDismiss = { fullScreenImage = null }
        )
    }
}

@Composable
private fun DynamicFormFieldInput(
    field: DocumentFieldDefinition,
    value: String,
    localeTag: String,
    errorText: String?,
    isRevealed: Boolean,
    onToggleReveal: () -> Unit,
    onScanField: (() -> Unit)? = null,
    onValueChange: (String) -> Unit
) {
    val labelText = buildString {
        append(field.localizedLabel(localeTag))
        if (field.required) append(" *")
    }
    val keyboardType = when (field.inputType) {
        "phone" -> KeyboardType.Phone
        "date" -> KeyboardType.Text
        "masked_id" -> KeyboardType.Text
        else -> KeyboardType.Text
    }
    val visualTransformation = if (field.sensitive && !isRevealed) {
        PasswordVisualTransformation()
    } else {
        VisualTransformation.None
    }
    val scanIcon = if (field.scanAction.equals("qr", ignoreCase = true)) {
        Icons.Filled.QrCodeScanner
    } else {
        Icons.Filled.PhotoCamera
    }
    val scanDescription = when (field.scanAction) {
        "qr" -> stringResource(Res.string.misc_scan_qr_code_desc)
        "pdf417" -> stringResource(Res.string.misc_scan_pdf417_desc)
        else -> stringResource(Res.string.misc_scan_barcode_desc)
    }

    val isMultiline = field.inputType == "multiline"
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(labelText) },
        placeholder = if (field.inputType == "date") {
            { Text(stringResource(Res.string.misc_date_placeholder)) }
        } else {
            null
        },
        isError = !errorText.isNullOrBlank(),
        supportingText = if (!errorText.isNullOrBlank()) {
            { Text(errorText) }
        } else {
            null
        },
        singleLine = !isMultiline,
        minLines = if (isMultiline) 3 else 1,
        maxLines = if (isMultiline) 5 else 1,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        visualTransformation = visualTransformation,
        trailingIcon = when {
            field.sensitive && onScanField != null -> {
                {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onToggleReveal) {
                            Icon(
                                imageVector = if (isRevealed) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (isRevealed) {
                                    stringResource(Res.string.misc_hide_value)
                                } else {
                                    stringResource(Res.string.misc_show_value)
                                }
                            )
                        }
                        IconButton(onClick = onScanField) {
                            Icon(
                                imageVector = scanIcon,
                                contentDescription = scanDescription
                            )
                        }
                    }
                }
            }
            field.sensitive -> {
                {
                    IconButton(onClick = onToggleReveal) {
                        Icon(
                            imageVector = if (isRevealed) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = if (isRevealed) {
                                stringResource(Res.string.misc_hide_value)
                            } else {
                                stringResource(Res.string.misc_show_value)
                            }
                        )
                    }
                }
            }
            onScanField != null -> {
                {
                    IconButton(onClick = onScanField) {
                        Icon(
                            imageVector = scanIcon,
                            contentDescription = scanDescription
                        )
                    }
                }
            }
            else -> null
        },
        colors = cardKeeperTextFieldColors(),
        modifier = Modifier.fillMaxWidth()
    )
}

/** Validates required fields from [docType] and returns a map of `fieldKey -> errorMessage`. */
fun validateDynamicDocumentFields(
    docType: ResolvedDocumentType,
    fieldValues: Map<String, String>,
    localeTag: String = "en",
    requiredMessage: (label: String) -> String = { label -> "$label is required" }
): Map<String, String> = buildMap {
    for (field in docType.orderedFields()) {
        if (field.required && fieldValues[field.key].isNullOrBlank()) {
            put(field.key, requiredMessage(field.localizedLabel(localeTag)))
        }
    }
}

/** Maps one of the 4 fixed category slugs to its owning Home tab index. */
fun homeTabIndexForCategory(category: String): Int = when (category.lowercase()) {
    "finance" -> 0
    "identity" -> 1
    "travel" -> 2
    "rewards" -> 3
    else -> 0
}
