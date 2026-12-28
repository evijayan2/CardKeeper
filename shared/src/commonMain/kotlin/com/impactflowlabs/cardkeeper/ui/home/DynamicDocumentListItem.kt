package com.impactflowlabs.cardkeeper.ui.home

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType
import com.impactflowlabs.cardkeeper.ui.common.VaultListItem
import com.impactflowlabs.cardkeeper.ui.common.resolveRegionTag
import com.impactflowlabs.cardkeeper.ui.document.FieldMaskFormatter

/**
 * Renders any schema-driven [DocumentRecord] on its owning Home tab using [VaultListItem],
 * masking sensitive fields by default and showing the pack's region badge.
 */
@Composable
fun DynamicDocumentListItem(
    record: DocumentRecord,
    onClick: (String) -> Unit,
    packDocumentTypesById: Map<String, ResolvedDocumentType> = emptyMap(),
    packCountriesByPackId: Map<String, String> = emptyMap(),
    onQuickActions: ((DocumentRecord) -> Unit)? = null
) {
    val financeGroup = remember(record.category, record.qualifiedTypeId, record.fieldsJson) {
        if (record.category == "finance") resolveFinanceGroup(record) else null
    }
    val icon = when (record.category) {
        "finance" -> when (financeGroup) {
            FinanceGroup.HEALTH_INSURANCE -> Icons.Filled.MedicalServices
            FinanceGroup.BANK_ACCOUNT -> Icons.Filled.AccountBalance
            else -> Icons.Filled.CreditCard
        }
        "identity" -> Icons.Filled.Badge
        "travel" -> Icons.Filled.Book
        "rewards" -> Icons.Filled.CardGiftcard
        else -> Icons.Filled.Badge
    }
    val regionTag = remember(record.packId, packCountriesByPackId) {
        resolveRegionTag(packCountriesByPackId[record.packId] ?: record.packId)
    }
    val subtitle = remember(record.fieldsJson, record.qualifiedTypeId, packDocumentTypesById) {
        buildDynamicSubtitle(record, packDocumentTypesById[record.qualifiedTypeId])
    }

    VaultListItem(
        title = record.displayTitle,
        subtitle = subtitle,
        fallbackIcon = icon,
        iconContentDescription = record.displayTitle,
        imagePath = record.frontImageRef,
        regionTag = regionTag,
        onClick = { onClick(record.id) },
        trailingBadge = if (onQuickActions != null) {
            {
                IconButton(onClick = { onQuickActions(record) }) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = "Actions for ${record.displayTitle}"
                    )
                }
            }
        } else {
            null
        }
    )
}

private fun buildDynamicSubtitle(
    record: DocumentRecord,
    docType: ResolvedDocumentType?
): String? {
    val fields = runCatching { record.fieldsMap() }.getOrDefault(emptyMap())
    if (fields.isEmpty()) return null
    val orderedDefs = docType?.orderedFields().orEmpty()
    val parts = if (orderedDefs.isNotEmpty()) {
        orderedDefs.take(2).mapNotNull { def ->
            val raw = fields[def.key]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            if (def.sensitive) FieldMaskFormatter.mask(raw, def.maskPattern, sensitive = true) else raw
        }
    } else {
        emptyList()
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" • ")
}
