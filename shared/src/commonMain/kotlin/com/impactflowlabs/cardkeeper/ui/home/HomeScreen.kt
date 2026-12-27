package com.impactflowlabs.cardkeeper.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.data.entity.CustomCardCategories
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType
import com.impactflowlabs.cardkeeper.ui.common.AddItemSheet
import com.impactflowlabs.cardkeeper.ui.common.EmptyTabState
import com.impactflowlabs.cardkeeper.ui.common.ExpiringSoonBanner
import com.impactflowlabs.cardkeeper.ui.viewmodel.ExpiringCategory
import com.impactflowlabs.cardkeeper.ui.viewmodel.HomeViewModel
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.ic_app_logo_1
import kotlinx.serialization.json.Json
import org.jetbrains.compose.resources.painterResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    navigateToItemEntry: (Int, String?) -> Unit,
    navigateToItemView: (Int) -> Unit,
    navigateToIdentityView: (Int) -> Unit,
    navigateToPassportView: (Int) -> Unit = {},
    navigateToGreenCardView: (Int) -> Unit = {},
    navigateToAadharView: (Int) -> Unit = {},
    navigateToPanCardView: (Int) -> Unit = {},
    navigateToGiftCardView: (Int) -> Unit = {},
    navigateToRewardsView: (Int) -> Unit = {},
    navigateToInsuranceView: (Int) -> Unit = {},
    navigateToCustomCardView: (Int) -> Unit = {},
    navigateToSearch: () -> Unit = {},
    navigateToSettings: () -> Unit = {},
    navigateToDocumentEntry: (qualifiedTypeId: String) -> Unit = {},
    navigateToDocumentView: (recordId: String) -> Unit = {},
    viewModel: HomeViewModel,
    onCopyContent: (String) -> Unit,
    initialTab: Int? = null,
    enabledPackIds: Set<String>? = null,
    packCountriesByPackId: Map<String, String> = emptyMap(),
    packDocumentTypes: List<ResolvedDocumentType> = emptyList(),
    localeTag: String = "en",
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() }
) {
    val bankAccounts by viewModel.bankAccounts.collectAsState()
    val rewardsCards by viewModel.rewardsCards.collectAsState()
    val identityState by viewModel.identityDocuments.collectAsState()
    val passportState by viewModel.passports.collectAsState()
    val greenCardState by viewModel.greenCards.collectAsState()
    val aadharCardState by viewModel.aadharCards.collectAsState()
    val panCardState by viewModel.panCards.collectAsState()
    val insuranceCards by viewModel.insuranceCards.collectAsState()
    val giftCards by viewModel.giftCards.collectAsState()
    val customCards by viewModel.customCards.collectAsState()
    val dynamicDocuments by viewModel.dynamicDocuments.collectAsState()
    val expiringSoonItems by viewModel.expiringSoonItems.collectAsState()
    val organizationAssignments by viewModel.organizationAssignments.collectAsState()
    val packDocumentTypesById = remember(packDocumentTypes) {
        packDocumentTypes.associateBy { it.qualifiedTypeId }
    }
    var selectedRegionCode by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedFolder by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedTag by rememberSaveable { mutableStateOf<String?>(null) }
    var isBannerDismissed by remember(expiringSoonItems) { mutableStateOf(false) }
    var selectedTab by rememberSaveable { mutableStateOf(initialTab ?: 0) }
    var showAddSheet by remember { mutableStateOf(false) }

    LaunchedEffect(initialTab) {
        if (initialTab != null && initialTab >= 0) {
            selectedTab = initialTab
        }
    }

    val tabs = listOf("Finance", "Identity", "Travel", "Rewards")
    val availableRegions = remember(
        identityState,
        greenCardState,
        aadharCardState,
        panCardState,
        insuranceCards,
        passportState,
        dynamicDocuments,
        packCountriesByPackId
    ) {
        collectAvailableRegionTags(
            identityDocuments = identityState,
            greenCards = greenCardState,
            aadharCards = aadharCardState,
            panCards = panCardState,
            insuranceCards = insuranceCards,
            passports = passportState,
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
    val availableFolders = (
        organizationAssignments.mapNotNull { it.folderName } +
            dynamicDocuments.mapNotNull { it.folderName?.takeIf(String::isNotBlank) }
        ).distinct().sorted()
    val availableTags = (
        organizationAssignments.flatMap { it.tags } +
            dynamicTagsById.values.flatten().filter(String::isNotBlank)
        ).distinct().sorted()
    val hasActiveOrganizationFilter =
        selectedRegionCode != null || selectedFolder != null || selectedTag != null

    LaunchedEffect(availableRegions, availableFolders, availableTags) {
        if (selectedRegionCode != null && availableRegions.none { it.code == selectedRegionCode }) {
            selectedRegionCode = null
        }
        if (selectedFolder !in availableFolders) selectedFolder = null
        if (selectedTag !in availableTags) selectedTag = null
    }

    fun matches(itemType: String, itemId: Int, region: String? = null): Boolean {
        val assignment = organizationAssignments.firstOrNull {
            it.itemType == itemType && it.itemId == itemId
        }
        val regionMatches = matchesRegionFilter(selectedRegionCode, region)
        val folderMatches = selectedFolder == null || assignment?.folderName == selectedFolder
        val tagMatches = selectedTag == null || assignment?.tags?.contains(selectedTag) == true
        return regionMatches && folderMatches && tagMatches
    }

    val filteredBankAccounts = bankAccounts.filter { matches("financial", it.id) }
    val filteredIdentity = identityState.filter { matches("identity", it.id, it.country) }
    val greenCardRegion = remember(packCountriesByPackId) {
        com.impactflowlabs.cardkeeper.ui.common.resolveRegionForLegacyType("GREEN_CARD", packCountriesByPackId)
    }
    val aadharRegion = remember(packCountriesByPackId) {
        com.impactflowlabs.cardkeeper.ui.common.resolveRegionForLegacyType("AADHAR", packCountriesByPackId)
    }
    val panRegion = remember(packCountriesByPackId) {
        com.impactflowlabs.cardkeeper.ui.common.resolveRegionForLegacyType("PAN", packCountriesByPackId)
    }
    val insuranceRegion = remember(packCountriesByPackId) {
        com.impactflowlabs.cardkeeper.ui.common.resolveRegionForLegacyType("INSURANCE", packCountriesByPackId)
    }
    val filteredGreenCards = greenCardState.filter { matches("greencard", it.id, greenCardRegion) }
    val filteredAadharCards = aadharCardState.filter { matches("aadhar", it.id, aadharRegion) }
    val filteredPanCards = panCardState.filter { matches("pancard", it.id, panRegion) }
    val filteredInsuranceCards = insuranceCards.filter { matches("insurance", it.id, insuranceRegion) }
    val filteredPassports = passportState.filter { matches("passport", it.id, it.countryCode) }
    val filteredRewards = rewardsCards.filter { matches("rewards", it.id) }
    val filteredGiftCards = giftCards.filter { matches("giftcard", it.id) }
    val filteredCustomCards = customCards.filter { matches("customcard", it.id) }

    // Custom cards appear under the Home tab matching their selected high-level category.
    val customForFinance = filteredCustomCards.filter {
        CustomCardCategories.normalize(it.category) == CustomCardCategories.FINANCE
    }
    val customForIdentity = filteredCustomCards.filter {
        CustomCardCategories.normalize(it.category) == CustomCardCategories.IDENTITY
    }
    val customForPassport = filteredCustomCards.filter {
        CustomCardCategories.normalize(it.category) == CustomCardCategories.TRAVEL
    }
    val customForRewards = filteredCustomCards.filter {
        CustomCardCategories.normalize(it.category) == CustomCardCategories.REWARDS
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
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(Res.drawable.ic_app_logo_1),
                            contentDescription = "Kards logo",
                            modifier = Modifier.size(32.dp).padding(end = 8.dp)
                        )
                        Text("Kards")
                    }
                },
                actions = {
                    IconButton(onClick = navigateToSearch) {
                        Icon(Icons.Filled.Search, contentDescription = "Search")
                    }
                    IconButton(onClick = navigateToSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddSheet = true }) {
                Icon(Icons.Filled.Add, contentDescription = "Add Item")
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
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
                        label = { Text("All") }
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
                    onClick = {
                        when (soonest.category) {
                            ExpiringCategory.FINANCIAL -> navigateToItemView(soonest.id)
                            ExpiringCategory.IDENTITY -> navigateToIdentityView(soonest.id)
                            ExpiringCategory.PASSPORT -> navigateToPassportView(soonest.id)
                            ExpiringCategory.GREEN_CARD -> navigateToGreenCardView(soonest.id)
                            ExpiringCategory.INSURANCE -> navigateToInsuranceView(soonest.id)
                            ExpiringCategory.CUSTOM -> navigateToCustomCardView(soonest.id)
                            ExpiringCategory.DOCUMENT -> soonest.documentId?.let(navigateToDocumentView)
                        }
                    },
                    onDismiss = { isBannerDismissed = true },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            when (selectedTab) {
                0 -> {
                    if (filteredBankAccounts.isEmpty() && dynamicForFinance.isEmpty() && customForFinance.isEmpty()) {
                        EmptyTabState(
                            icon = Icons.Filled.CreditCard,
                            message = if (hasActiveOrganizationFilter) {
                                "No items match these filters. Tap All to clear the filters."
                            } else {
                                "No financial cards yet. Scan or add a card to get started."
                            },
                            onAddClick = { showAddSheet = true }
                        )
                    } else {
                        FinancialList(
                            list = filteredBankAccounts,
                            onItemClick = navigateToItemView,
                            onCopyContent = onCopyContent,
                            customCards = customForFinance,
                            onCustomCardClick = navigateToCustomCardView,
                            dynamicDocuments = dynamicForFinance,
                            onDynamicDocumentClick = navigateToDocumentView,
                            packDocumentTypesById = packDocumentTypesById,
                            packCountriesByPackId = packCountriesByPackId
                        )
                    }
                }
                1 -> {
                    val isIdentityEmpty = filteredIdentity.isEmpty() &&
                        filteredGreenCards.isEmpty() &&
                        filteredAadharCards.isEmpty() &&
                        filteredPanCards.isEmpty() &&
                        filteredInsuranceCards.isEmpty() &&
                        dynamicForIdentity.isEmpty() &&
                        customForIdentity.isEmpty()
                    if (isIdentityEmpty) {
                        EmptyTabState(
                            icon = Icons.Filled.Badge,
                            message = if (hasActiveOrganizationFilter) {
                                "No items match these filters. Tap All to clear the filters."
                            } else {
                                "No identity or insurance cards yet. Scan or add a document to get started."
                            },
                            onAddClick = { showAddSheet = true }
                        )
                    } else {
                        IdentityList(
                            identityList = filteredIdentity,
                            greenCardList = filteredGreenCards,
                            aadharCardList = filteredAadharCards,
                            panCardList = filteredPanCards,
                            insuranceCardList = filteredInsuranceCards,
                            onIdentityClick = navigateToIdentityView,
                            onGreenCardClick = navigateToGreenCardView,
                            onAadharClick = navigateToAadharView,
                            onPanCardClick = navigateToPanCardView,
                            onInsuranceCardClick = navigateToInsuranceView,
                            customCards = customForIdentity,
                            onCustomCardClick = navigateToCustomCardView,
                            packCountriesByPackId = packCountriesByPackId,
                            dynamicDocuments = dynamicForIdentity,
                            onDynamicDocumentClick = navigateToDocumentView,
                            packDocumentTypesById = packDocumentTypesById
                        )
                    }
                }
                2 -> {
                    if (filteredPassports.isEmpty() && dynamicForTravel.isEmpty() && customForPassport.isEmpty()) {
                        EmptyTabState(
                            icon = Icons.Filled.Book,
                            message = if (hasActiveOrganizationFilter) {
                                "No items match these filters. Tap All to clear the filters."
                            } else {
                                "No travel documents or passports yet. Scan or add a document to get started."
                            },
                            onAddClick = { showAddSheet = true }
                        )
                    } else {
                        PassportList(
                            list = filteredPassports,
                            onItemClick = navigateToPassportView,
                            customCards = customForPassport,
                            onCustomCardClick = navigateToCustomCardView,
                            dynamicDocuments = dynamicForTravel,
                            onDynamicDocumentClick = navigateToDocumentView,
                            packDocumentTypesById = packDocumentTypesById,
                            packCountriesByPackId = packCountriesByPackId
                        )
                    }
                }
                3 -> {
                    if (filteredRewards.isEmpty() && filteredGiftCards.isEmpty() && dynamicForRewards.isEmpty() && customForRewards.isEmpty()) {
                        EmptyTabState(
                            icon = Icons.Filled.CardGiftcard,
                            message = if (hasActiveOrganizationFilter) {
                                "No items match these filters. Tap All to clear the filters."
                            } else {
                                "No rewards or gift cards yet. Scan or add a card to get started."
                            },
                            onAddClick = { showAddSheet = true }
                        )
                    } else {
                        RewardsList(
                            rewardsCards = filteredRewards,
                            giftCards = filteredGiftCards,
                            onRewardClick = navigateToRewardsView,
                            onGiftCardClick = navigateToGiftCardView,
                            customCards = customForRewards,
                            onCustomCardClick = navigateToCustomCardView,
                            dynamicDocuments = dynamicForRewards,
                            onDynamicDocumentClick = navigateToDocumentView,
                            packDocumentTypesById = packDocumentTypesById,
                            packCountriesByPackId = packCountriesByPackId
                        )
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        AddItemSheet(
            onDismiss = { showAddSheet = false },
            onScanDocument = {
                showAddSheet = false
                navigateToItemEntry(0, "SCAN_DOCUMENT")
            },
            onSelectItem = { item ->
                showAddSheet = false
                val qId = item.qualifiedTypeId
                if (qId != null) {
                    navigateToDocumentEntry(qId)
                } else {
                    navigateToItemEntry(item.category, item.type)
                }
            },
            enabledPackIds = enabledPackIds,
            packDocumentTypes = packDocumentTypes,
            localeTag = localeTag
        )
    }
}
