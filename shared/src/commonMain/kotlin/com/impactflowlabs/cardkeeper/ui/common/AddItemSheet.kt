package com.impactflowlabs.cardkeeper.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType

/**
 * Represents a selectable document/card tile inside [AddItemSheet].
 * Every tile opens the schema-driven dynamic add/edit form via [qualifiedTypeId].
 */
data class AddSheetItem(
    val label: String,
    val category: Int,
    val type: String,
    val icon: ImageVector,
    val requiredPacks: Set<String> = setOf("global"),
    val qualifiedTypeId: String
)

/**
 * Represents a named section of [AddSheetItem] tiles inside [AddItemSheet].
 */
data class AddSheetGroup(
    val title: String,
    val items: List<AddSheetItem>
)

private val addSheetGroupOrder = listOf(
    "Finance",
    "Identity",
    "Travel",
    "Gift & Rewards",
    "Other",
    "Custom Card"
)

/**
 * Returns grouped schema-driven add tiles for [enabledPackIds] (with `"global"` always active).
 * Pass `null` to include every pack in [packDocumentTypes] regardless of enabled packs.
 * A Custom Card tile is always available and saves as a new-format `custom:card` record.
 */
fun addSheetGroups(
    enabledPackIds: Set<String>? = null,
    packDocumentTypes: List<ResolvedDocumentType> = emptyList(),
    localeTag: String = "en"
): List<AddSheetGroup> {
    val activePacks = enabledPackIds?.plus("global")
    val grouped = linkedMapOf<String, MutableList<AddSheetItem>>()
    packDocumentTypes
        .asSequence()
        .filter { resolved -> activePacks == null || resolved.packId in activePacks }
        .distinctBy { it.qualifiedTypeId }
        .forEach { resolved ->
            val (groupTitle, item) = resolved.toDynamicAddSheetItem(localeTag)
            grouped.getOrPut(groupTitle) { mutableListOf() }.add(item)
        }
    grouped.getOrPut("Custom Card") { mutableListOf() }.add(
        AddSheetItem(
            label = "Custom Card",
            category = 9,
            type = "custom:card",
            icon = Icons.Filled.Description,
            requiredPacks = setOf("global"),
            qualifiedTypeId = "custom:card"
        )
    )
    return addSheetGroupOrder.mapNotNull { title ->
        grouped[title]
            ?.takeIf { it.isNotEmpty() }
            ?.let { items -> AddSheetGroup(title = title, items = items.toList()) }
    }
}

private fun ResolvedDocumentType.toDynamicAddSheetItem(
    localeTag: String
): Pair<String, AddSheetItem> {
    val (groupTitle, categoryIndex, icon) = when (definition.category) {
        "finance" -> Triple("Finance", 0, Icons.Filled.CreditCard)
        "identity" -> Triple("Identity", 1, Icons.Filled.Badge)
        "travel" -> Triple("Travel", 2, Icons.Filled.Book)
        "rewards" -> Triple("Gift & Rewards", 3, Icons.Filled.CardGiftcard)
        else -> Triple("Other", 9, Icons.Filled.Description)
    }
    val item = AddSheetItem(
        label = localizedDisplayName(localeTag),
        category = categoryIndex,
        type = qualifiedTypeId,
        icon = icon,
        requiredPacks = setOf(packId),
        qualifiedTypeId = qualifiedTypeId
    )
    return groupTitle to item
}

/**
 * 2-step ModalBottomSheet opened from the Home `+` FAB and empty-state CTAs.
 * Surfaces a primary "Scan Document" CTA and grouped 2-column category sections.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddItemSheet(
    onDismiss: () -> Unit,
    onScanDocument: () -> Unit,
    onSelectItem: (AddSheetItem) -> Unit,
    modifier: Modifier = Modifier,
    enabledPackIds: Set<String>? = null,
    packDocumentTypes: List<ResolvedDocumentType> = emptyList(),
    localeTag: String = "en",
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = modifier,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 8.dp, bottom = 24.dp)
        ) {
            Button(
                onClick = onScanDocument,
                modifier = Modifier
                    .fillMaxWidth()
                    .sizeIn(minHeight = 48.dp),
                shape = RoundedCornerShape(9999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                )
            ) {
                Icon(
                    imageVector = Icons.Filled.QrCodeScanner,
                    contentDescription = "Scan Document",
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Scan Document",
                    style = MaterialTheme.typography.titleSmall
                )
            }

            addSheetGroups(enabledPackIds, packDocumentTypes, localeTag).forEach { group ->
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = group.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    group.items.chunked(2).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            rowItems.forEach { item ->
                                AddSheetTile(
                                    item = item,
                                    onClick = { onSelectItem(item) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (rowItems.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddSheetTile(
    item: AddSheetItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.sizeIn(minHeight = 48.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = item.label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = item.label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2
            )
        }
    }
}
