package com.impactflowlabs.cardkeeper.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType
import com.impactflowlabs.cardkeeper.ui.common.AddItemSheet
import com.impactflowlabs.cardkeeper.ui.common.EmptyTabState
import com.impactflowlabs.cardkeeper.ui.common.ExpiringSoonBanner
import com.impactflowlabs.cardkeeper.ui.viewmodel.HomeViewModel
import com.impactflowlabs.cardkeeper.ui.viewmodel.PIN_UPDATE_FAILED_MESSAGE
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.app_name
import kards.shared.generated.resources.home_pin_limit_free
import kards.shared.generated.resources.home_pin_limit_pro
import kards.shared.generated.resources.home_pin_update_failed
import kards.shared.generated.resources.home_add_item_cd
import kards.shared.generated.resources.home_empty_filtered
import kards.shared.generated.resources.home_empty_finance
import kards.shared.generated.resources.home_empty_identity
import kards.shared.generated.resources.home_empty_rewards
import kards.shared.generated.resources.home_empty_travel
import kards.shared.generated.resources.home_filter_all
import kards.shared.generated.resources.home_logo_cd
import kards.shared.generated.resources.home_pro_badge
import kards.shared.generated.resources.home_search_cd
import kards.shared.generated.resources.home_settings_cd
import kards.shared.generated.resources.home_tab_finance
import kards.shared.generated.resources.home_tab_identity
import kards.shared.generated.resources.home_tab_rewards
import kards.shared.generated.resources.home_tab_travel
import kards.shared.generated.resources.ic_app_logo_1
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** App bar title showing the Kards wordmark and a subtle small "Pro" label when Pro is active. */
@Composable
fun KardsAppTitle(isPro: Boolean, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(Res.drawable.ic_app_logo_1),
            contentDescription = stringResource(Res.string.home_logo_cd),
            modifier = Modifier.size(32.dp).padding(end = 8.dp)
        )
        Text(stringResource(Res.string.app_name))
        if (isPro) {
            Spacer(modifier = Modifier.width(6.dp))
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = stringResource(Res.string.home_pro_badge),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    navigateToSearch: () -> Unit = {},
    navigateToSettings: () -> Unit = {},
    navigateToDocumentEntry: (qualifiedTypeId: String) -> Unit = {},
    navigateToScanDocument: () -> Unit = {},
    navigateToDocumentView: (recordId: String) -> Unit = {},
    navigateToDocumentBarcode: (recordId: String) -> Unit = {},
    navigateToDocumentExport: (recordId: String) -> Unit = {},
    onCopyPrimaryNumber: (record: DocumentRecord, number: PrimaryNumber) -> Unit = { _, _ -> },
    viewModel: HomeViewModel,
    initialTab: Int? = null,
    enabledPackIds: Set<String>? = null,
    packCountriesByPackId: Map<String, String> = emptyMap(),
    packDocumentTypes: List<ResolvedDocumentType> = emptyList(),
    localeTag: String? = null,
    isPro: Boolean = false,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() }
) {
    val activeLocaleTag = localeTag ?: Locale.current.toLanguageTag()
    val homeState by viewModel.uiState.collectAsState()
    val dynamicDocuments = homeState.dynamicDocuments
    val expiringSoonItems = homeState.expiringSoonItems
    val packDocumentTypesById = remember(packDocumentTypes) {
        packDocumentTypes.associateBy { it.qualifiedTypeId }
    }
    var selectedRegionCode by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedFolder by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedTag by rememberSaveable { mutableStateOf<String?>(null) }
    var isBannerDismissed by remember(expiringSoonItems) { mutableStateOf(false) }
    var selectedTab by rememberSaveable { mutableStateOf(initialTab ?: 0) }
    var collapsedGroupKeys by rememberSaveable { mutableStateOf(listOf<String>()) }
    var showAddSheet by remember { mutableStateOf(false) }
    var quickActionsRecordId by remember { mutableStateOf<String?>(null) }
    val pinLimitFreeMessage = stringResource(Res.string.home_pin_limit_free)
    val pinLimitProMessage = stringResource(Res.string.home_pin_limit_pro)
    val pinUpdateFailedMessage = stringResource(Res.string.home_pin_update_failed)
    LaunchedEffect(viewModel, snackbarHostState) {
        viewModel.pinErrors.collect { message ->
            snackbarHostState.showSnackbar(
                if (message == PIN_UPDATE_FAILED_MESSAGE) pinUpdateFailedMessage else message
            )
        }
    }

    val scope = rememberCoroutineScope()

    LaunchedEffect(initialTab) {
        if (initialTab != null && initialTab >= 0) {
            selectedTab = initialTab
        }
    }

    val tabs = listOf(
        stringResource(Res.string.home_tab_finance),
        stringResource(Res.string.home_tab_identity),
        stringResource(Res.string.home_tab_travel),
        stringResource(Res.string.home_tab_rewards)
    )
    val availableRegions = remember(dynamicDocuments, packCountriesByPackId) {
        collectAvailableRegionTags(
            dynamicDocuments = dynamicDocuments,
            packCountriesByPackId = packCountriesByPackId
        )
    }
    val dynamicTagsById = remember(dynamicDocuments) {
        dynamicDocuments.associate { doc ->
            val tags = doc.tagsJson
                ?.takeIf { it.isNotBlank() }
                ?.let { raw -> runCatching { Json.decodeFromString<List<String>>(raw) }.getOrNull() }
                .orEmpty()
            doc.id to tags
        }
    }
    val availableFolders = remember(dynamicDocuments) {
        dynamicDocuments.mapNotNull { it.folderName?.takeIf(String::isNotBlank) }
            .distinct()
            .sorted()
    }
    val availableTags = remember(dynamicTagsById) {
        dynamicTagsById.values.flatten().filter(String::isNotBlank).distinct().sorted()
    }
    val hasActiveOrganizationFilter =
        selectedRegionCode != null || selectedFolder != null || selectedTag != null

    LaunchedEffect(availableRegions, availableFolders, availableTags) {
        if (selectedRegionCode != null && availableRegions.none { it.code == selectedRegionCode }) {
            selectedRegionCode = null
        }
        if (selectedFolder !in availableFolders) selectedFolder = null
        if (selectedTag !in availableTags) selectedTag = null
    }

    val filteredDynamicDocuments = dynamicDocuments.filter { doc ->
        val regionMatches = matchesRegionFilter(
            selectedRegionCode,
            packCountriesByPackId[doc.packId] ?: doc.packId
        )
        val folderMatches = selectedFolder == null || doc.folderName == selectedFolder
        val tags = dynamicTagsById[doc.id].orEmpty()
        val tagMatches = selectedTag == null || selectedTag in tags
        regionMatches && folderMatches && tagMatches
    }
    val dynamicForFinance = filteredDynamicDocuments.filter { it.category == "finance" }
    val dynamicForIdentity = filteredDynamicDocuments.filter { it.category == "identity" }
    val dynamicForTravel = filteredDynamicDocuments.filter { it.category == "travel" }
    val dynamicForRewards = filteredDynamicDocuments.filter { it.category == "rewards" }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { KardsAppTitle(isPro = isPro) },
                actions = {
                    IconButton(onClick = navigateToSearch) {
                        Icon(Icons.Filled.Search, contentDescription = stringResource(Res.string.home_search_cd))
                    }
                    IconButton(onClick = navigateToSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = stringResource(Res.string.home_settings_cd))
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddSheet = true }) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(Res.string.home_add_item_cd))
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
            PinnedTripStrip(
                documents = homeState.pinnedDocuments,
                onDocumentClick = navigateToDocumentView,
                onUnpin = { document -> viewModel.togglePin(document) },
                modifier = Modifier.padding(top = 8.dp),
                packDocumentTypesById = packDocumentTypesById,
                packCountriesByPackId = packCountriesByPackId,
                localeTag = activeLocaleTag
            )
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = {
                            Text(
                                title,
                                maxLines = 1,
                                softWrap = false,
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        icon = {
                            Icon(
                                when (index) {
                                    0 -> Icons.Default.Home
                                    1 -> Icons.Default.Badge
                                    2 -> Icons.Default.AccountBox
                                    else -> Icons.Default.CardGiftcard
                                },
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    )
                }
            }

            if (availableRegions.isNotEmpty() || availableFolders.isNotEmpty() || availableTags.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    FilterChip(
                        selected = !hasActiveOrganizationFilter,
                        onClick = {
                            selectedRegionCode = null
                            selectedFolder = null
                            selectedTag = null
                        },
                        label = { Text(stringResource(Res.string.home_filter_all)) }
                    )
                    availableRegions.forEach { region ->
                        FilterChip(
                            selected = selectedRegionCode == region.code,
                            onClick = {
                                selectedRegionCode = if (selectedRegionCode == region.code) null else region.code
                            },
                            label = { Text(region.label) },
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                    availableFolders.forEach { folder ->
                        FilterChip(
                            selected = selectedFolder == folder,
                            onClick = { selectedFolder = if (selectedFolder == folder) null else folder },
                            label = { Text(folder) },
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                    availableTags.forEach { tag ->
                        FilterChip(
                            selected = selectedTag == tag,
                            onClick = { selectedTag = if (selectedTag == tag) null else tag },
                            label = { Text(tag) },
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
            }

            if (expiringSoonItems.isNotEmpty() && !isBannerDismissed) {
                val soonest = expiringSoonItems.first()
                ExpiringSoonBanner(
                    expiringCount = expiringSoonItems.size,
                    soonestTitle = soonest.title,
                    windowDays = homeState.expiringSoonWindowDays,
                    onClick = { soonest.documentId?.let(navigateToDocumentView) },
                    onDismiss = { isBannerDismissed = true },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            val filteredEmptyMessage = stringResource(Res.string.home_empty_filtered)
            val (tabItems, emptyIcon, emptyMessage) = when (selectedTab) {
                0 -> Triple(
                    dynamicForFinance,
                    Icons.Filled.CreditCard,
                    if (hasActiveOrganizationFilter) {
                        filteredEmptyMessage
                    } else {
                        stringResource(Res.string.home_empty_finance)
                    }
                )
                1 -> Triple(
                    dynamicForIdentity,
                    Icons.Filled.Badge,
                    if (hasActiveOrganizationFilter) {
                        filteredEmptyMessage
                    } else {
                        stringResource(Res.string.home_empty_identity)
                    }
                )
                2 -> Triple(
                    dynamicForTravel,
                    Icons.Filled.Book,
                    if (hasActiveOrganizationFilter) {
                        filteredEmptyMessage
                    } else {
                        stringResource(Res.string.home_empty_travel)
                    }
                )
                else -> Triple(
                    dynamicForRewards,
                    Icons.Filled.CardGiftcard,
                    if (hasActiveOrganizationFilter) {
                        filteredEmptyMessage
                    } else {
                        stringResource(Res.string.home_empty_rewards)
                    }
                )
            }
            val activeCategory = when (selectedTab) {
                0 -> "finance"
                1 -> "identity"
                2 -> "travel"
                else -> "rewards"
            }
            if (tabItems.isEmpty()) {
                EmptyTabState(
                    icon = emptyIcon,
                    message = emptyMessage,
                    onAddClick = { showAddSheet = true }
                )
            } else {
                GroupedDocumentList(
                    category = activeCategory,
                    documents = tabItems,
                    collapsedGroupKeys = collapsedGroupKeys.toSet(),
                    onToggleGroup = { key ->
                        collapsedGroupKeys = if (key in collapsedGroupKeys) {
                            collapsedGroupKeys - key
                        } else {
                            collapsedGroupKeys + key
                        }
                    },
                    onDocumentClick = navigateToDocumentView,
                    packDocumentTypesById = packDocumentTypesById,
                    packCountriesByPackId = packCountriesByPackId,
                    onQuickActions = { document -> quickActionsRecordId = document.id },
                    localeTag = activeLocaleTag
                )
            }
        }
    }

    val quickActionsRecord = quickActionsRecordId?.let { id ->
        dynamicDocuments.firstOrNull { it.id == id }
    }
    if (quickActionsRecord != null) {
        DocumentQuickActionsSheet(
            record = quickActionsRecord,
            docType = packDocumentTypesById[quickActionsRecord.qualifiedTypeId],
            localeTag = activeLocaleTag,
            onCopyNumber = { number ->
                quickActionsRecordId = null
                onCopyPrimaryNumber(quickActionsRecord, number)
            },
            onShowBarcode = {
                quickActionsRecordId = null
                navigateToDocumentBarcode(quickActionsRecord.id)
            },
            onExportPdf = {
                quickActionsRecordId = null
                navigateToDocumentExport(quickActionsRecord.id)
            },
            onTogglePin = {
                val pinned = viewModel.togglePin(quickActionsRecord, isPro = isPro)
                quickActionsRecordId = null
                if (!pinned) {
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            if (isPro) pinLimitProMessage else pinLimitFreeMessage
                        )
                    }
                }
            },
            onDismiss = { quickActionsRecordId = null }
        )
    }

    if (showAddSheet) {
        AddItemSheet(
            onDismiss = { showAddSheet = false },
            onScanDocument = {
                showAddSheet = false
                navigateToScanDocument()
            },
            onSelectItem = { item ->
                showAddSheet = false
                navigateToDocumentEntry(item.qualifiedTypeId)
            },
            enabledPackIds = enabledPackIds,
            packDocumentTypes = packDocumentTypes,
            localeTag = activeLocaleTag,
            isPro = isPro,
            savedCardCount = dynamicDocuments.size,
            initialGroupTitle = when (selectedTab) {
                0 -> "Finance"
                1 -> "Identity"
                2 -> "Travel"
                else -> "Gift & Rewards"
            }
        )
    }
}
