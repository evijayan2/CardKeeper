package com.impactflowlabs.cardkeeper.ui.document

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.impactflowlabs.cardkeeper.pack.DocumentFieldDefinition
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType
import com.impactflowlabs.cardkeeper.ui.common.CardImagePair
import com.impactflowlabs.cardkeeper.ui.common.FullScreenImageViewer
import com.impactflowlabs.cardkeeper.ui.common.RegionTagBadge
import com.impactflowlabs.cardkeeper.ui.common.resolveRegionTag
import com.impactflowlabs.cardkeeper.ui.common.shouldShowCardImagePair
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.extra_pages_label
import kards.shared.generated.resources.misc_additional_pages
import kards.shared.generated.resources.misc_call_field
import kards.shared.generated.resources.misc_copy
import kards.shared.generated.resources.misc_full_number_not_stored
import kards.shared.generated.resources.misc_hide
import kards.shared.generated.resources.misc_open_field
import kards.shared.generated.resources.misc_page_n
import kards.shared.generated.resources.misc_reveal
import kards.shared.generated.resources.misc_tap_full_screen
import org.jetbrains.compose.resources.stringResource

/**
 * Resolves declarative `cardColorToken` values from Region Packs to Compose colors.
 */
fun resolveCardColorToken(token: String?, fallback: Color): Color = when (token?.lowercase()) {
    "midnight_blue" -> Color(0xFF1A2A4A)
    "navy_gold" -> Color(0xFF162447)
    "royal_navy" -> Color(0xFF142850)
    "cobalt" -> Color(0xFF1D4E89)
    "sky_blue" -> Color(0xFF0277BD)
    "emerald" -> Color(0xFF1B5E20)
    "forest_green" -> Color(0xFF1E5631)
    "ocean_teal", "teal" -> Color(0xFF00695C)
    "crimson" -> Color(0xFF8E2430)
    "amber" -> Color(0xFFB45309)
    "indigo" -> Color(0xFF283593)
    "saffron_white" -> Color(0xFF9A3412)
    "slate" -> Color(0xFF334155)
    else -> fallback
}

private fun formatExtraFieldLabel(key: String): String =
    key.split('_')
        .filter { it.isNotBlank() }
        .joinToString(" ") { part -> part.replaceFirstChar { it.uppercase() } }

/** Migrated payloads kept for lossless storage but not shown as a field in the detail view. */
private val HIDDEN_PRESERVED_EXTRA_KEYS = setOf(
    "photo_base64",
    "legacy_account_type",
    "legacy_document_type",
    "bank_brand_color",
    "color_theme"
)

/**
 * Schema-driven Compose detail renderer honoring `displayOrder`, `cardFaceSlot`,
 * `maskPattern`, `quickCopy`, `cardColorToken`, pack/record region badge,
 * optional front/back images, barcode/QR display, extra fields, and biometric gating.
 */
@Composable
fun DynamicDocumentDetailView(
    docType: ResolvedDocumentType,
    fieldValues: Map<String, String>,
    localeTag: String = "en",
    onCopyField: (value: String, label: String, sensitive: Boolean) -> Unit,
    onRequestBiometricReveal: ((onSuccess: () -> Unit) -> Unit)? = null,
    onOpenFullscreenBarcode: (() -> Unit)? = null,
    onDialNumber: ((String) -> Unit)? = null,
    onLaunchUrl: ((String) -> Unit)? = null,
    barcodeContent: (@Composable () -> Unit)? = null,
    frontImagePath: String? = null,
    backImagePath: String? = null,
    extraImagePaths: List<String> = emptyList(),
    extraPagesLabel: String? = null,
    modifier: Modifier = Modifier
) {
    val platformContext = LocalPlatformContext.current
    val grouped = remember(docType) { docType.groupedFields() }
    val declaredKeys = remember(docType) { docType.definition.fields.map { it.key }.toSet() }
    val extraFields = remember(declaredKeys, fieldValues) {
        fieldValues.entries
            .filter { (key, value) ->
                key !in declaredKeys && key !in HIDDEN_PRESERVED_EXTRA_KEYS && value.isNotBlank()
            }
            .sortedBy { it.key }
            .map { (key, value) ->
                val sensitive = isSensitiveExtraFieldKey(key)
                DocumentFieldDefinition(
                    key = key,
                    label = formatExtraFieldLabel(key),
                    sensitive = sensitive,
                    cardFaceSlot = "secondary",
                    inputType = when {
                        key.contains("phone") || key.contains("contact") || key.contains("mobile") -> "phone"
                        key.contains("url") || key.contains("website") -> "url"
                        else -> "text"
                    },
                    quickCopy = false
                ) to value
            }
    }
    val cardColor = resolveCardColorToken(
        docType.definition.cardColorToken,
        MaterialTheme.colorScheme.primaryContainer
    )
    var revealedKeys by remember { mutableStateOf(setOf<String>()) }
    var fullScreenImage by remember { mutableStateOf<String?>(null) }

    val explicitCountry = fieldValues["country"]?.takeIf { it.isNotBlank() }
        ?: fieldValues["country_code"]?.takeIf { it.isNotBlank() }
    val regionTag = remember(explicitCountry, docType.countryCode, docType.packId) {
        resolveRegionTag(explicitCountry ?: docType.countryCode.ifBlank { docType.packId })
    }

    val handleToggleReveal: (DocumentFieldDefinition) -> Unit = { field ->
        if (field.key in revealedKeys) {
            revealedKeys = revealedKeys - field.key
        } else if (
            CategorySecurityPolicy.requiresBiometricForReveal(
                docType.definition.category,
                field.sensitive
            ) && onRequestBiometricReveal != null
        ) {
            onRequestBiometricReveal { revealedKeys = revealedKeys + field.key }
        } else {
            revealedKeys = revealedKeys + field.key
        }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Primary card face
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = cardColor,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (regionTag != null) {
                        RegionTagBadge(
                            regionTag = regionTag,
                            containerColor = Color.White.copy(alpha = 0.2f),
                            contentColor = Color.White
                        )
                    }
                    Text(
                        text = docType.localizedDisplayName(localeTag),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                grouped.primary.forEach { field ->
                    val rawValue = fieldValues[field.key].orEmpty()
                    if (rawValue.isNotBlank()) {
                        val revealValue = resolveRevealValue(field, rawValue, fieldValues)
                        DynamicFieldRow(
                            field = field,
                            rawValue = rawValue,
                            revealValue = revealValue,
                            category = docType.definition.category,
                            localeTag = localeTag,
                            revealed = field.key in revealedKeys,
                            onToggleReveal = { handleToggleReveal(field) },
                            onCopy = {
                                onCopyField(
                                    revealValue ?: rawValue,
                                    field.localizedLabel(localeTag),
                                    field.sensitive
                                )
                            },
                            contentColor = Color.White
                        )
                    }
                }
            }
        }

        // Front / back encrypted card images
        if (shouldShowCardImagePair(frontImagePath, backImagePath)) {
            CardImagePair(
                frontImagePath = frontImagePath,
                backImagePath = backImagePath,
                onImageClick = { path -> fullScreenImage = path }
            )
        }

        // Additional pages (e.g., passport visa/stamping or custom card pages)
        if (extraImagePaths.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(
                        Res.string.extra_pages_label,
                        extraPagesLabel ?: stringResource(Res.string.misc_additional_pages),
                        extraImagePaths.size
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    itemsIndexed(extraImagePaths) { index, path ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.clickable { fullScreenImage = path }
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(platformContext).data(path).crossfade(true).build(),
                                contentDescription = stringResource(Res.string.misc_page_n, index + 1),
                                modifier = Modifier.size(90.dp, 120.dp),
                                contentScale = ContentScale.Crop
                            )
                            Text(
                                text = stringResource(Res.string.misc_page_n, index + 1),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Barcode / QR code block (tap to view fullscreen with max brightness)
        if (barcodeContent != null) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .let { mod ->
                        if (onOpenFullscreenBarcode != null) {
                            mod.clickable { onOpenFullscreenBarcode() }
                        } else {
                            mod
                        }
                    },
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    barcodeContent()
                    if (onOpenFullscreenBarcode != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(Res.string.misc_tap_full_screen),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF475569)
                        )
                    }
                }
            }
        }

        // Secondary details (declared schema fields + any extra legacy fields)
        val hasSecondarySchemaFields = grouped.secondary.any { !fieldValues[it.key].isNullOrBlank() }
        if (hasSecondarySchemaFields || extraFields.isNotEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    grouped.secondary.forEach { field ->
                        val rawValue = fieldValues[field.key].orEmpty()
                        if (rawValue.isNotBlank()) {
                            val revealValue = resolveRevealValue(field, rawValue, fieldValues)
                            DynamicFieldRow(
                                field = field,
                                rawValue = rawValue,
                                revealValue = revealValue,
                                category = docType.definition.category,
                                localeTag = localeTag,
                                revealed = field.key in revealedKeys,
                                onToggleReveal = { handleToggleReveal(field) },
                                onCopy = {
                                    onCopyField(
                                        revealValue ?: rawValue,
                                        field.localizedLabel(localeTag),
                                        field.sensitive
                                    )
                                },
                                onDial = onDialNumber?.takeIf { field.inputType == "phone" }?.let { dial ->
                                    { dial(rawValue) }
                                },
                                onOpenUrl = onLaunchUrl?.takeIf {
                                    field.inputType == "url" || field.key.contains("url") || field.key.contains("website")
                                }?.let { launch ->
                                    { launch(rawValue) }
                                },
                                contentColor = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    extraFields.forEach { (field, rawValue) ->
                        DynamicFieldRow(
                            field = field,
                            rawValue = rawValue,
                            revealValue = rawValue,
                            category = docType.definition.category,
                            localeTag = localeTag,
                            revealed = !field.sensitive || field.key in revealedKeys,
                            onToggleReveal = { handleToggleReveal(field) },
                            onCopy = {
                                onCopyField(rawValue, field.label, field.sensitive)
                            },
                            onDial = onDialNumber?.takeIf { field.inputType == "phone" }?.let { dial ->
                                { dial(rawValue) }
                            },
                            onOpenUrl = onLaunchUrl?.takeIf { field.inputType == "url" }?.let { launch ->
                                { launch(rawValue) }
                            },
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }

    fullScreenImage?.let { initial ->
        FullScreenImageViewer(
            images = listOfNotNull(frontImagePath, backImagePath) + extraImagePaths,
            initialImage = initial,
            onDismiss = { fullScreenImage = null }
        )
    }
}

@Composable
private fun DynamicFieldRow(
    field: DocumentFieldDefinition,
    rawValue: String,
    revealValue: String?,
    category: String,
    localeTag: String,
    revealed: Boolean,
    onToggleReveal: () -> Unit,
    onCopy: () -> Unit,
    onDial: (() -> Unit)? = null,
    onOpenUrl: (() -> Unit)? = null,
    contentColor: Color
) {
    val displayed = if (field.sensitive && !revealed) {
        FieldMaskFormatter.mask(rawValue, field.maskPattern, sensitive = true)
    } else {
        formatRevealedValue(revealValue ?: rawValue)
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = field.localizedLabel(localeTag),
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.75f)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = displayed,
                style = MaterialTheme.typography.bodyLarge,
                color = contentColor,
                fontWeight = FontWeight.Medium
            )
            if (field.sensitive && revealValue == null && !revealed) {
                Text(
                    text = stringResource(Res.string.misc_full_number_not_stored),
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor.copy(alpha = 0.7f)
                )
            }
        }
        Row {
            if (onDial != null && (!field.sensitive || revealed)) {
                IconButton(onClick = onDial) {
                    Icon(
                        imageVector = Icons.Filled.Call,
                        contentDescription = stringResource(
                            Res.string.misc_call_field,
                            field.localizedLabel(localeTag)
                        ),
                        tint = contentColor
                    )
                }
            }
            if (onOpenUrl != null && (!field.sensitive || revealed)) {
                IconButton(onClick = onOpenUrl) {
                    Icon(
                        imageVector = Icons.Filled.OpenInBrowser,
                        contentDescription = stringResource(
                            Res.string.misc_open_field,
                            field.localizedLabel(localeTag)
                        ),
                        tint = contentColor
                    )
                }
            }
            if (field.sensitive && (revealed || revealValue != null)) {
                IconButton(onClick = onToggleReveal) {
                    Icon(
                        imageVector = if (revealed) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = if (revealed) {
                            stringResource(Res.string.misc_hide)
                        } else {
                            stringResource(Res.string.misc_reveal)
                        },
                        tint = contentColor
                    )
                }
            }
            if (field.quickCopy || field.sensitive || category == "rewards") {
                IconButton(onClick = onCopy) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = stringResource(Res.string.misc_copy),
                        tint = contentColor
                    )
                }
            }
        }
    }
}

/**
 * Schema-driven Compose form fields honoring `displayOrder`, `localizedLabel`, and `inputType`.
 */
@Composable
fun DynamicDocumentFormFields(
    docType: ResolvedDocumentType,
    values: Map<String, String>,
    onValueChange: (key: String, value: String) -> Unit,
    localeTag: String = "en",
    modifier: Modifier = Modifier
) {
    val ordered = remember(docType) { docType.orderedFields() }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ordered.forEach { field ->
            val keyboardType = when (field.inputType) {
                "phone" -> KeyboardType.Phone
                "date" -> KeyboardType.Text
                "masked_id" -> KeyboardType.Ascii
                else -> KeyboardType.Text
            }
            OutlinedTextField(
                value = values[field.key].orEmpty(),
                onValueChange = { onValueChange(field.key, it) },
                label = {
                    val base = field.localizedLabel(localeTag)
                    Text(if (field.required) "$base *" else base)
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
