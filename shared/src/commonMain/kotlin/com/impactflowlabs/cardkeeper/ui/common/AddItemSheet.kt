package com.impactflowlabs.cardkeeper.ui.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.monetization.EntitlementPolicy
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.form_clear_search
import kards.shared.generated.resources.form_collapse_group
import kards.shared.generated.resources.form_expand_group
import kards.shared.generated.resources.form_free_limit_banner
import kards.shared.generated.resources.form_group_custom
import kards.shared.generated.resources.form_group_finance
import kards.shared.generated.resources.form_group_identity
import kards.shared.generated.resources.form_group_other
import kards.shared.generated.resources.form_group_rewards
import kards.shared.generated.resources.form_group_travel
import kards.shared.generated.resources.form_no_documents_match
import kards.shared.generated.resources.scan_document
import kards.shared.generated.resources.search_documents
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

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
    val qualifiedTypeId: String,
    val countryCode: String = ""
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
 * [selectedPackId] narrows the result to one country pack (Global items always stay).
 * Pass `null` for All, or `"global"` for Global items only.
 * A Custom Card tile is always available and saves as a new-format `custom:card` record.
 */
fun addSheetGroups(
    enabledPackIds: Set<String>? = null,
    packDocumentTypes: List<ResolvedDocumentType> = emptyList(),
    localeTag: String = "en",
    selectedPackId: String? = null
): List<AddSheetGroup> {
    val activePacks = enabledPackIds?.plus("global")
    val visiblePacks = when (selectedPackId) {
        null -> activePacks
        "global" -> setOf("global")
        else -> setOf("global", selectedPackId)
    }
    val grouped = linkedMapOf<String, MutableList<AddSheetItem>>()
    packDocumentTypes
        .asSequence()
        .filter { resolved -> visiblePacks == null || resolved.packId in visiblePacks }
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
        qualifiedTypeId = qualifiedTypeId,
        countryCode = countryCode
    )
    return groupTitle to item
}

private fun AddSheetItem.matchesQuery(needle: String): Boolean {
    val typeWords = type.substringAfter(':').replace('_', ' ')
    return label.contains(needle, ignoreCase = true) ||
        typeWords.contains(needle, ignoreCase = true)
}

/**
 * Filters [groups] by [query] (case-insensitive). A blank query returns [groups] unchanged.
 * An item matches on its label or type id; a group title match keeps all items in that group.
 */
fun filterAddSheetGroups(groups: List<AddSheetGroup>, query: String): List<AddSheetGroup> {
    val needle = query.trim()
    if (needle.isEmpty()) return groups
    return groups.mapNotNull { group ->
        val items = if (group.title.contains(needle, ignoreCase = true)) {
            group.items
        } else {
            group.items.filter { it.matchesQuery(needle) }
        }
        if (items.isEmpty()) null else group.copy(items = items)
    }
}

/**
 * Returns the only item that matches a non-blank [query], for auto-selection while typing.
 * Returns null for a blank query or when zero or several items match.
 */
fun addSheetAutoSelectItem(
    groups: List<AddSheetGroup>,
    query: String
): AddSheetItem? {
    if (query.isBlank()) return null
    return filterAddSheetGroups(groups, query)
        .flatMap { it.items }
        .singleOrNull()
}

/**
 * ModalBottomSheet opened from the Home `+` FAB: Scan Document CTA, region picker, grouped tiles.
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
    isPro: Boolean = true,
    savedCardCount: Int = 0,
    initialGroupTitle: String? = null,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = modifier,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        val packChoices = remember(enabledPackIds, packDocumentTypes) {
            addSheetPackChoices(enabledPackIds, packDocumentTypes)
        }
        val initialPackId = remember(packChoices, localeTag) {
            defaultAddSheetPackId(packChoices, localeTag)
        }
        var selectedPackId by rememberSaveable(initialPackId) { mutableStateOf(initialPackId) }
        // Search clears on every open so a previous query never re-triggers auto-selection.
        var searchQuery by remember { mutableStateOf("") }
        // Open the group that matches the active Home tab (defaults to Finance).
        var expandedGroup by remember(initialGroupTitle) {
            mutableStateOf<String?>(initialGroupTitle ?: "Finance")
        }
        // Searching ignores the region filter so every enabled pack is reachable.
        val allGroups = remember(enabledPackIds, packDocumentTypes, localeTag, selectedPackId, searchQuery) {
            val packId = if (searchQuery.isBlank()) selectedPackId else null
            addSheetGroups(enabledPackIds, packDocumentTypes, localeTag, packId)
        }
        val groups = remember(allGroups, searchQuery) {
            filterAddSheetGroups(allGroups, searchQuery)
        }
        val autoSelectItem = addSheetAutoSelectItem(allGroups, searchQuery)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp)
                .padding(top = 4.dp, bottom = 16.dp)
        ) {
            if (!isPro && savedCardCount >= EntitlementPolicy.FREE_CARD_LIMIT) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                ) {
                    Text(
                        text = stringResource(
                            Res.string.form_free_limit_banner,
                            EntitlementPolicy.FREE_CARD_LIMIT,
                            EntitlementPolicy.FREE_CARD_LIMIT
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
            Button(
                onClick = onScanDocument,
                modifier = Modifier
                    .fillMaxWidth()
                    .sizeIn(minHeight = 44.dp),
                shape = RoundedCornerShape(9999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                )
            ) {
                Icon(
                    imageVector = Icons.Filled.QrCodeScanner,
                    contentDescription = stringResource(Res.string.scan_document),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(Res.string.scan_document),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth().testTag("add_sheet_search"),
                placeholder = {
                    Text(
                        text = stringResource(Res.string.search_documents),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Filled.Clear,
                                contentDescription = stringResource(Res.string.form_clear_search),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else {
                    null
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        val first = filterAddSheetGroups(allGroups, searchQuery)
                            .firstOrNull()
                            ?.items
                            ?.firstOrNull()
                        if (first != null) onSelectItem(first)
                    }
                ),
                colors = cardKeeperTextFieldColors()
            )
            if (packChoices.isNotEmpty() && searchQuery.isBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                AddSheetRegionChips(
                    choices = packChoices,
                    selectedPackId = selectedPackId,
                    onSelect = { selectedPackId = it }
                )
            }
            LaunchedEffect(autoSelectItem) {
                val item = autoSelectItem ?: return@LaunchedEffect
                delay(500)
                onSelectItem(item)
            }
            val showRegionTags = remember(groups) {
                groups.flatMap { it.items }
                    .map { it.requiredPacks.firstOrNull() ?: "global" }
                    .distinct()
                    .size > 1
            }
            if (groups.isEmpty() && searchQuery.isNotBlank()) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(Res.string.form_no_documents_match, searchQuery.trim()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            groups.forEach { group ->
                val isSearching = searchQuery.isNotBlank()
                val isExpanded = isSearching || group.title == expandedGroup
                Spacer(modifier = Modifier.height(10.dp))
                AddSheetGroupSection(
                    group = group,
                    isExpanded = isExpanded,
                    showRegionTags = showRegionTags,
                    onToggle = {
                        if (!isSearching) {
                            expandedGroup = if (group.title == expandedGroup) null else group.title
                        }
                    },
                    onSelectItem = onSelectItem
                )
            }
        }
    }
}

@Composable
private fun AddSheetGroupSection(
    group: AddSheetGroup,
    isExpanded: Boolean,
    showRegionTags: Boolean,
    onToggle: () -> Unit,
    onSelectItem: (AddSheetItem) -> Unit
) {
    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        label = "group_chevron_rotation"
    )
    val displayTitle = when (group.title) {
        "Finance" -> stringResource(Res.string.form_group_finance)
        "Identity" -> stringResource(Res.string.form_group_identity)
        "Travel" -> stringResource(Res.string.form_group_travel)
        "Gift & Rewards" -> stringResource(Res.string.form_group_rewards)
        "Other" -> stringResource(Res.string.form_group_other)
        "Custom Card" -> stringResource(Res.string.form_group_custom)
        else -> group.title
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onToggle)
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .testTag("add_sheet_group_header_${group.title}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = displayTitle,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (!isExpanded) {
            Text(
                text = "${group.items.size}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
        }
        Icon(
            imageVector = Icons.Filled.ExpandMore,
            contentDescription = if (isExpanded) {
                stringResource(Res.string.form_collapse_group, displayTitle)
            } else {
                stringResource(Res.string.form_expand_group, displayTitle)
            },
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .size(18.dp)
                .graphicsLayer { rotationZ = chevronRotation }
        )
    }
    AnimatedVisibility(visible = isExpanded) {
        Column(
            modifier = Modifier.padding(top = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            group.items.chunked(2).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowItems.forEach { item ->
                        AddSheetTile(
                            item = item,
                            onClick = { onSelectItem(item) },
                            modifier = Modifier.weight(1f),
                            regionTag = if (showRegionTags) item.regionTag() else null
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

@Composable
private fun AddSheetTile(
    item: AddSheetItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    regionTag: String? = null
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .sizeIn(minHeight = 48.dp)
            .semantics { contentDescription = item.label },
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = item.label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (regionTag != null) {
                AddSheetRegionTag(regionTag)
            }
        }
    }
}
