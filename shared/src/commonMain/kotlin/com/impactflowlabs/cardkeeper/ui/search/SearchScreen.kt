package com.impactflowlabs.cardkeeper.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.data.model.SearchResult
import com.impactflowlabs.cardkeeper.ui.common.VaultListItem
import com.impactflowlabs.cardkeeper.ui.home.ExpirationBadge
import com.impactflowlabs.cardkeeper.ui.viewmodel.SearchViewModel
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.misc_back
import kards.shared.generated.resources.misc_category_finance
import kards.shared.generated.resources.misc_category_identity
import kards.shared.generated.resources.misc_category_rewards
import kards.shared.generated.resources.misc_category_travel
import kards.shared.generated.resources.misc_clear_search
import kards.shared.generated.resources.misc_enter_two_chars
import kards.shared.generated.resources.misc_filtering_by
import kards.shared.generated.resources.misc_item_content_description
import kards.shared.generated.resources.misc_no_results
import kards.shared.generated.resources.misc_search
import kards.shared.generated.resources.misc_search_placeholder
import org.jetbrains.compose.resources.stringResource

internal val SEARCH_CATEGORY_CHIPS = listOf("finance", "identity", "travel", "rewards")

@Composable
private fun searchCategoryLabel(category: String): String = when (category) {
    "finance" -> stringResource(Res.string.misc_category_finance)
    "identity" -> stringResource(Res.string.misc_category_identity)
    "travel" -> stringResource(Res.string.misc_category_travel)
    "rewards" -> stringResource(Res.string.misc_category_rewards)
    else -> category
}

/**
 * Formats a raw [SearchResult.type] / [SearchResult.originalType] value into a human-readable
 * `CategoryBadge` label. Unknown or blank values fall back safely to title-cased text or
 * `"Document"`.
 */
fun formatCategoryBadgeLabel(type: String, originalType: String? = null): String {
    val raw = originalType?.takeIf { it.isNotBlank() } ?: type
    if (raw.isBlank()) return "Document"
    return when (raw.trim().uppercase().replace('-', '_').replace(' ', '_')) {
        "CREDIT_CARD" -> "Credit Card"
        "DEBIT_CARD" -> "Debit Card"
        "ATM_CARD" -> "ATM Card"
        "BANK_ACCOUNT" -> "Bank Account"
        "FINANCE" -> "Finance"
        "DRIVER_LICENSE", "DRIVERS_LICENSE" -> "Driver License"
        "STATE_ID" -> "State ID"
        "SSN" -> "SSN"
        "MEDICAL_INSURANCE", "INSURANCE_MEDICAL" -> "Medical Insurance"
        "DENTAL_INSURANCE", "INSURANCE_DENTAL" -> "Dental Insurance"
        "EYE_INSURANCE", "VISION_INSURANCE", "INSURANCE_EYE" -> "Eye Insurance"
        "IDENTITY" -> "Identity"
        "PASSPORT" -> "Passport"
        "GREEN_CARD", "GREENCARD" -> "Green Card"
        "AADHAR", "AADHAAR", "AADHAR_CARD", "AADHAAR_CARD" -> "Aadhaar Card"
        "PAN", "PAN_CARD", "PANCARD" -> "PAN Card"
        "GIFT_CARD", "GIFTCARD" -> "Gift Card"
        "REWARD_CARD", "REWARDS_CARD" -> "Rewards Card"
        "REWARDS" -> "Rewards"
        "LIBRARY_CARD", "LIBRARY" -> "Library Card"
        "MEMBERSHIP", "MEMBERSHIP_CARD" -> "Membership"
        "CUSTOM_CARD", "CUSTOM" -> "Custom"
        else ->
                raw.trim()
                        .split('_', '-', ' ')
                        .filter { it.isNotEmpty() }
                        .joinToString(" ") { word ->
                            word.lowercase().replaceFirstChar { ch -> ch.uppercase() }
                        }
                        .ifEmpty { "Document" }
    }
}

/**
 * Returns `true` when [result] belongs to [selectedCategory], or when [selectedCategory] is
 * `null`/blank.
 */
fun matchesCategoryFilter(result: SearchResult, selectedCategory: String?): Boolean {
    if (selectedCategory.isNullOrBlank()) return true
    if (!result.category.isNullOrBlank()) {
        return when (selectedCategory.trim().lowercase()) {
            "travel", "travels", "passports", "passport" -> result.category.equals("travel", ignoreCase = true)
            "rewards", "reward" -> result.category.equals("rewards", ignoreCase = true)
            else -> result.category.equals(selectedCategory.trim(), ignoreCase = true)
        }
    }
    val typeNorm = result.type.trim().lowercase()
    val origNorm = result.originalType?.trim()?.uppercase().orEmpty()
    return when (selectedCategory.trim().lowercase()) {
        "finance" ->
                typeNorm == "finance" ||
                        origNorm in setOf("CREDIT_CARD", "DEBIT_CARD", "ATM_CARD", "BANK_ACCOUNT")
        "identity" ->
                typeNorm in setOf("identity", "green card", "aadhar", "aadhaar", "pan card") ||
                        origNorm in
                                setOf(
                                        "DRIVER_LICENSE",
                                        "DRIVERS_LICENSE",
                                        "STATE_ID",
                                        "SSN",
                                        "GREEN_CARD",
                                        "AADHAR",
                                        "PAN_CARD",
                                        "MEDICAL_INSURANCE",
                                        "DENTAL_INSURANCE",
                                        "EYE_INSURANCE",
                                        "INSURANCE_MEDICAL",
                                        "INSURANCE_DENTAL",
                                        "INSURANCE_EYE"
                                )
        "travel", "travels", "passports", "passport" -> typeNorm in setOf("travel", "travels", "passport", "passports") || origNorm == "PASSPORT"
        "rewards", "reward" ->
                typeNorm in setOf("rewards", "gift card") ||
                        origNorm in
                                setOf(
                                        "GIFT_CARD",
                                        "REWARD_CARD",
                                        "REWARDS_CARD",
                                        "LIBRARY_CARD",
                                        "MEMBERSHIP"
                                )
        "other", "custom" ->
                typeNorm in setOf("custom", "other") || origNorm == "CUSTOM_CARD"
        else -> result.type.equals(selectedCategory.trim(), ignoreCase = true)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
        onNavigateBack: () -> Unit,
        viewModel: SearchViewModel,
        onDocumentResultClick: (String) -> Unit = {}
) {
    val searchQuery by viewModel.searchQuery.collectAsState()
    val searchResults by viewModel.searchResults.collectAsState()
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    val focusRequester = remember { FocusRequester() }

    val filteredResults =
            remember(searchResults, selectedCategory) {
                searchResults.filter { matchesCategoryFilter(it, selectedCategory) }
            }

    // Auto-focus the search field when the screen opens
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Scaffold(
            topBar = {
                TopAppBar(
                        title = {
                            TextField(
                                    value = searchQuery,
                                    onValueChange = { viewModel.onSearchQueryChange(it) },
                                    placeholder = { Text(stringResource(Res.string.misc_search_placeholder)) },
                                    modifier =
                                            Modifier.fillMaxWidth().focusRequester(focusRequester),
                                    colors =
                                            TextFieldDefaults.colors(
                                                    focusedContainerColor = Color.Transparent,
                                                    unfocusedContainerColor = Color.Transparent,
                                                    disabledContainerColor = Color.Transparent,
                                                    focusedIndicatorColor = Color.Transparent,
                                                    unfocusedIndicatorColor = Color.Transparent,
                                            ),
                                    leadingIcon = {
                                        Icon(Icons.Default.Search, contentDescription = stringResource(Res.string.misc_search))
                                    },
                                    trailingIcon = {
                                        if (searchQuery.isNotEmpty()) {
                                            IconButton(
                                                    onClick = {
                                                        selectedCategory = null
                                                        viewModel.onSearchQueryChange("")
                                                    },
                                                    modifier =
                                                            Modifier.defaultMinSize(
                                                                    minWidth = 48.dp,
                                                                    minHeight = 48.dp
                                                            )
                                            ) {
                                                Icon(
                                                        Icons.Default.Clear,
                                                        contentDescription = stringResource(Res.string.misc_clear_search)
                                                )
                                            }
                                        }
                                    },
                                    singleLine = true
                            )
                        },
                        navigationIcon = {
                            IconButton(
                                    onClick = onNavigateBack,
                                    modifier =
                                            Modifier.defaultMinSize(
                                                    minWidth = 48.dp,
                                                    minHeight = 48.dp
                                            )
                            ) {
                                Icon(
                                        Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = stringResource(Res.string.misc_back)
                                )
                            }
                        }
                )
            }
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
            if (searchQuery.length < 2 && filteredResults.isEmpty()) {
                Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                ) {
                    Text(
                            text =
                                    if (selectedCategory != null) {
                                        stringResource(
                                            Res.string.misc_filtering_by,
                                            searchCategoryLabel(selectedCategory.orEmpty())
                                        )
                                    } else {
                                        stringResource(Res.string.misc_enter_two_chars)
                                    },
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp)
                    ) {
                        items(SEARCH_CATEGORY_CHIPS) { category ->
                            FilterChip(
                                    selected = selectedCategory == category,
                                    onClick = {
                                        selectedCategory =
                                                if (selectedCategory == category) null
                                                else category
                                    },
                                    label = { Text(searchCategoryLabel(category)) },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            )
                        }
                    }
                }
            } else if (filteredResults.isEmpty()) {
                Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                ) {
                    Text(
                            text = stringResource(Res.string.misc_no_results, searchQuery),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                            onClick = {
                                selectedCategory = null
                                viewModel.onSearchQueryChange("")
                            },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(stringResource(Res.string.misc_clear_search))
                    }
                }
            } else {
                LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filteredResults, key = { it.recordId ?: "${it.type}_${it.id}" }) { result ->
                        SearchResultItem(
                                result = result,
                                onClick = { result.recordId?.let(onDocumentResultClick) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CategoryBadge(label: String, modifier: Modifier = Modifier) {
    Surface(
            modifier = modifier,
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun SearchResultItem(result: SearchResult, onClick: () -> Unit) {
    val normalizedType = (result.originalType ?: result.type)
        .trim()
        .uppercase()
        .replace('-', '_')
        .replace(' ', '_')
    val fallbackIcon = when (normalizedType) {
        "BANK_ACCOUNT" -> Icons.Filled.AccountBalance
        "CREDIT_CARD", "DEBIT_CARD", "ATM_CARD" -> Icons.Filled.CreditCard
        "DRIVER_LICENSE", "DRIVERS_LICENSE" -> Icons.Filled.DirectionsCar
        "PASSPORT" -> Icons.Filled.AccountBox
        "GIFT_CARD", "REWARD_CARD", "REWARDS_CARD", "LIBRARY_CARD", "MEMBERSHIP" -> Icons.Filled.CardGiftcard
        "MEDICAL_INSURANCE", "DENTAL_INSURANCE", "EYE_INSURANCE", "VISION_INSURANCE",
        "INSURANCE_MEDICAL", "INSURANCE_DENTAL", "INSURANCE_EYE" -> Icons.Filled.MedicalServices
        "CUSTOM_CARD", "CUSTOM" -> Icons.Filled.Description
        else -> Icons.Filled.Badge
    }
    val categoryLabel = formatCategoryBadgeLabel(result.type, result.originalType)

    VaultListItem(
        title = result.title,
        subtitle = result.subtitle.takeIf { it.isNotBlank() },
        secondaryText = result.secondaryText,
        fallbackIcon = fallbackIcon,
        iconContentDescription = stringResource(
            Res.string.misc_item_content_description,
            categoryLabel,
            result.title
        ),
        imagePath = result.logoUrl,
        onClick = onClick,
        trailingBadge = {
            if (!result.expiryDate.isNullOrBlank()) {
                ExpirationBadge(expiryDateStr = result.expiryDate)
            }
        }
    )
}
