package com.impactflowlabs.cardkeeper.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType
import com.impactflowlabs.cardkeeper.ui.document.isSensitiveExtraFieldKey
import com.impactflowlabs.cardkeeper.ui.document.resolveRevealValue

/** Card-face value that the quick "Copy Number" action copies. */
data class PrimaryNumber(
    val value: String,
    val label: String,
    val sensitive: Boolean
)

/** Field keys that usually hold a card or document's primary number (KARDS-307). */
private val PRIMARY_NUMBER_KEYS = listOf(
    "card_number",
    "number",
    "account_number",
    "policy_number",
    "passport_number",
    "license_number",
    "document_number",
    "id_number",
    "member_id",
    "ktn",
    "uid",
    "pan_number"
)

/** True when [record] has at least one encrypted image that a PDF export can include. */
fun documentHasExportableImages(record: DocumentRecord): Boolean =
    !record.frontImageRef.isNullOrBlank() ||
        !record.backImageRef.isNullOrBlank() ||
        record.extraImageRefs().isNotEmpty()

/** True when [record] stores a barcode or QR payload for the fullscreen view. */
fun documentHasBarcode(record: DocumentRecord): Boolean =
    !record.barcodePayload.isNullOrBlank()

/**
 * Resolves the number to copy for a card tile. Prefers schema-declared primary fields and
 * well-known number keys, then falls back to the first non-blank stored field. Returns `null`
 * when the record has no usable value.
 */
fun resolvePrimaryNumber(
    docType: ResolvedDocumentType?,
    fields: Map<String, String>,
    localeTag: String = "en"
): PrimaryNumber? {
    val declared = docType?.orderedFields().orEmpty()

    PRIMARY_NUMBER_KEYS.firstNotNullOfOrNull { key ->
        val raw = fields[key]?.takeIf { it.isNotBlank() } ?: return@firstNotNullOfOrNull null
        val definition = declared.firstOrNull { it.key == key }
        val fullValue = definition?.let { resolveRevealValue(it, raw, fields) } ?: raw
        PrimaryNumber(
            value = fullValue.trim(),
            label = definition?.localizedLabel(localeTag) ?: formatFieldLabel(key),
            sensitive = definition?.sensitive ?: isSensitiveExtraFieldKey(key)
        )
    }?.let { return it }

    declared.asSequence()
        .filter { it.cardFaceSlot == "primary" }
        .mapNotNull { definition ->
            val raw = fields[definition.key]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val fullValue = resolveRevealValue(definition, raw, fields) ?: raw
            PrimaryNumber(
                value = fullValue.trim(),
                label = definition.localizedLabel(localeTag),
                sensitive = definition.sensitive
            )
        }
        .firstOrNull()
        ?.let { return it }

    val fallback = fields.entries.firstOrNull { (_, value) -> value.isNotBlank() } ?: return null
    return PrimaryNumber(
        value = fallback.value.trim(),
        label = formatFieldLabel(fallback.key),
        sensitive = isSensitiveExtraFieldKey(fallback.key)
    )
}

internal fun formatFieldLabel(key: String): String =
    key.split('_', '-')
        .filter { it.isNotBlank() }
        .joinToString(" ") { part -> part.replaceFirstChar { it.uppercase() } }

/**
 * Bottom sheet with the one-tap card actions: copy number, fullscreen barcode, encrypted
 * PDF export, and pin/unpin from the Home "Active Trip" strip (KARDS-307).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentQuickActionsSheet(
    record: DocumentRecord,
    docType: ResolvedDocumentType?,
    localeTag: String = "en",
    onCopyNumber: (PrimaryNumber) -> Unit,
    onShowBarcode: () -> Unit,
    onExportPdf: () -> Unit,
    onTogglePin: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val fields = remember(record.fieldsJson) {
        runCatching { record.fieldsMap() }.getOrDefault(emptyMap())
    }
    val primaryNumber = remember(docType, fields, localeTag) {
        resolvePrimaryNumber(docType, fields, localeTag)
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = record.displayTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
            )
            if (primaryNumber != null) {
                QuickActionRow(
                    icon = Icons.Filled.ContentCopy,
                    label = "Copy ${primaryNumber.label}",
                    onClick = { onCopyNumber(primaryNumber) }
                )
            }
            if (documentHasBarcode(record)) {
                QuickActionRow(
                    icon = Icons.Filled.QrCode,
                    label = "Show Fullscreen Barcode",
                    onClick = onShowBarcode
                )
            }
            if (documentHasExportableImages(record)) {
                QuickActionRow(
                    icon = Icons.Filled.Share,
                    label = "Export Encrypted PDF",
                    onClick = onExportPdf
                )
            }
            QuickActionRow(
                icon = Icons.Filled.PushPin,
                label = if (record.isPinned) "Unpin from Active Trip" else "Pin to Active Trip",
                onClick = onTogglePin
            )
        }
    }
}

@Composable
private fun QuickActionRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        RowContent(icon = icon, label = label)
    }
}

@Composable
private fun RowContent(icon: ImageVector, label: String) {
    Icon(imageVector = icon, contentDescription = null)
    Text(
        text = label,
        modifier = Modifier.padding(start = 12.dp),
        style = MaterialTheme.typography.bodyLarge
    )
}
