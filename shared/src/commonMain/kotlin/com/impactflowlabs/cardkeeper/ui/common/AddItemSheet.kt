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
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Loyalty
import androidx.compose.material.icons.filled.MedicalServices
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
import com.impactflowlabs.cardkeeper.data.mapper.LegacyDocumentTypeMapper
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType

/**
 * Represents a selectable document/card tile inside [AddItemSheet].
 * When [qualifiedTypeId] is non-null, selecting the tile opens the schema-driven
 * dynamic form/scanner instead of a legacy hardcoded form.
 */
data class AddSheetItem(
    val label: String,
    val category: Int,
    val type: String,
    val icon: ImageVector,
    val requiredPacks: Set<String> = setOf("global"),
    val qualifiedTypeId: String? = null
)

/**
 * Represents a named section of [AddSheetItem] tiles inside [AddItemSheet].
 */
data class AddSheetGroup(
    val title: String,
    val items: List<AddSheetItem>
)

/**
 * Returns grouped category sections for [enabledPackIds] (with `"global"` always active).
 * Pass `null` to return all supported document and card types regardless of enabled packs.
 * Any [ResolvedDocumentType] in [packDocumentTypes] not already represented by a legacy tile
 * is automatically appended under its matching top-level category group.
 */
fun addSheetGroups(
    enabledPackIds: Set<String>? = null,
    packDocumentTypes: List<ResolvedDocumentType> = emptyList(),
    localeTag: String = "en"
): List<AddSheetGroup> {
    val allGroups = listOf(
        AddSheetGroup(
            title = "Finance",
            items = listOf(
                AddSheetItem(
                    label = "Credit / Debit Card",
                    category = 0,
                    type = "CREDIT_CARD",
                    icon = Icons.Filled.CreditCard
                ),
                AddSheetItem(
                    label = "Bank Account",
                    category = 0,
                    type = "BANK_ACCOUNT",
                    icon = Icons.Filled.AccountBalance
                )
            )
        ),
        AddSheetGroup(
            title = "Identity",
            items = listOf(
                AddSheetItem(
                    label = "Driver License",
                    category = 1,
                    type = "DRIVER_LICENSE",
                    icon = Icons.Filled.DirectionsCar,
                    requiredPacks = setOf("in", "us")
                ),
                AddSheetItem(
                    label = "Aadhaar Card",
                    category = 5,
                    type = "AADHAR",
                    icon = Icons.Filled.Fingerprint,
                    requiredPacks = setOf("in")
                ),
                AddSheetItem(
                    label = "PAN Card",
                    category = 7,
                    type = "PAN",
                    icon = Icons.Filled.AccountBox,
                    requiredPacks = setOf("in")
                )
            )
        ),
        AddSheetGroup(
            title = "Travel",
            items = listOf(
                AddSheetItem(
                    label = "Passport",
                    category = 2,
                    type = "PASSPORT",
                    icon = Icons.Filled.Book
                ),
                AddSheetItem(
                    label = "Green Card",
                    category = 4,
                    type = "GREEN_CARD",
                    icon = Icons.Filled.Badge,
                    requiredPacks = setOf("us")
                )
            )
        ),
        AddSheetGroup(
            title = "Health & Insurance",
            items = listOf(
                AddSheetItem(
                    label = "Insurance Card",
                    category = 8,
                    type = "INSURANCE",
                    icon = Icons.Filled.MedicalServices,
                    requiredPacks = setOf("us")
                )
            )
        ),
        AddSheetGroup(
            title = "Gift & Rewards",
            items = listOf(
                AddSheetItem(
                    label = "Rewards Card",
                    category = 3,
                    type = "REWARDS_CARD",
                    icon = Icons.Filled.Loyalty
                ),
                AddSheetItem(
                    label = "Gift Card",
                    category = 6,
                    type = "GIFT_CARD",
                    icon = Icons.Filled.CardGiftcard
                )
            )
        ),
        AddSheetGroup(
            title = "Custom Card",
            items = listOf(
                AddSheetItem(
                    label = "Custom Card",
                    category = 9,
                    type = "CUSTOM_CARD",
                    icon = Icons.Filled.Description
                )
            )
        )
    )
    val activePacks = enabledPackIds?.plus("global")
    val coveredQualifiedIds = buildSet {
        allGroups.flatMap { it.items }.forEach { item ->
            LegacyDocumentTypeMapper.toQualifiedTypeId(item.type)?.let(::add)
        }
        // India's split driving_license schema shares the existing "Driver License" tile.
        add("in:driving_license")
    }
    val dynamicByGroupTitle = packDocumentTypes
        .filter { resolved ->
            resolved.qualifiedTypeId !in coveredQualifiedIds &&
                (activePacks == null || resolved.packId in activePacks)
        }
        .map { resolved -> resolved.toDynamicAddSheetItem(localeTag) }
        .groupBy { (_, groupTitle) -> groupTitle }
        .mapValues { (_, entries) -> entries.map { it.first } }

    return allGroups.mapNotNull { group ->
        val legacyItems = if (activePacks == null) {
            group.items
        } else {
            group.items.filter { item -> item.requiredPacks.any { it in activePacks } }
        }
        val combined = legacyItems + dynamicByGroupTitle[group.title].orEmpty()
        if (combined.isEmpty()) null else group.copy(items = combined)
    }
}

private fun ResolvedDocumentType.toDynamicAddSheetItem(
    localeTag: String
): Pair<AddSheetItem, String> {
    val (groupTitle, categoryIndex, icon) = when (definition.category) {
        "finance" -> Triple("Finance", 0, Icons.Filled.CreditCard)
        "identity" -> Triple("Identity", 1, Icons.Filled.Badge)
        "travel" -> Triple("Travel", 2, Icons.Filled.Book)
        "rewards" -> Triple("Gift & Rewards", 3, Icons.Filled.CardGiftcard)
        else -> Triple("Custom Card", 9, Icons.Filled.Description)
    }
    val item = AddSheetItem(
        label = localizedDisplayName(localeTag),
        category = categoryIndex,
        type = qualifiedTypeId,
        icon = icon,
        requiredPacks = setOf(packId),
        qualifiedTypeId = qualifiedTypeId
    )
    return item to groupTitle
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
                .padding(bottom = 24.dp)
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
