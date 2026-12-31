package com.impactflowlabs.cardkeeper.ui.item

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperTopBar
import com.impactflowlabs.cardkeeper.ui.item.forms.AadharCardForm
import com.impactflowlabs.cardkeeper.ui.item.forms.AadharCardFormState
import com.impactflowlabs.cardkeeper.ui.item.forms.CustomCardForm
import com.impactflowlabs.cardkeeper.ui.item.forms.CustomCardFormState
import com.impactflowlabs.cardkeeper.ui.item.forms.FinancialForm
import com.impactflowlabs.cardkeeper.ui.item.forms.FinancialFormState
import com.impactflowlabs.cardkeeper.ui.item.forms.GiftCardForm
import com.impactflowlabs.cardkeeper.ui.item.forms.GiftCardFormState
import com.impactflowlabs.cardkeeper.ui.item.forms.GreenCardForm
import com.impactflowlabs.cardkeeper.ui.item.forms.GreenCardFormState
import com.impactflowlabs.cardkeeper.ui.item.forms.IdentityForm
import com.impactflowlabs.cardkeeper.ui.item.forms.IdentityFormState
import com.impactflowlabs.cardkeeper.ui.item.forms.InsuranceCardForm
import com.impactflowlabs.cardkeeper.ui.item.forms.InsuranceCardFormState
import com.impactflowlabs.cardkeeper.ui.item.forms.PanCardForm
import com.impactflowlabs.cardkeeper.ui.item.forms.PanCardFormState
import com.impactflowlabs.cardkeeper.ui.item.forms.PassportForm
import com.impactflowlabs.cardkeeper.ui.item.forms.PassportFormState
import com.impactflowlabs.cardkeeper.ui.item.forms.RewardsForm
import com.impactflowlabs.cardkeeper.ui.item.forms.RewardsFormState
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.form_add
import kards.shared.generated.resources.form_add_item
import kards.shared.generated.resources.form_add_securely
import kards.shared.generated.resources.form_edit_item
import kards.shared.generated.resources.form_folder_optional
import kards.shared.generated.resources.form_hide
import kards.shared.generated.resources.form_organization
import kards.shared.generated.resources.form_optional_folder_tags
import kards.shared.generated.resources.form_save
import kards.shared.generated.resources.form_tab_aadhaar
import kards.shared.generated.resources.form_tab_custom
import kards.shared.generated.resources.form_tab_financial
import kards.shared.generated.resources.form_tab_gift_card
import kards.shared.generated.resources.form_tab_green_card
import kards.shared.generated.resources.form_tab_identity
import kards.shared.generated.resources.form_tab_insurance
import kards.shared.generated.resources.form_tab_pan_card
import kards.shared.generated.resources.form_tab_passport
import kards.shared.generated.resources.form_tab_rewards
import kards.shared.generated.resources.form_tags_comma
import kards.shared.generated.resources.form_title_aadhaar_card
import kards.shared.generated.resources.form_title_custom_card
import kards.shared.generated.resources.form_title_financial_account
import kards.shared.generated.resources.form_title_gift_card
import kards.shared.generated.resources.form_title_green_card
import kards.shared.generated.resources.form_title_identity_document
import kards.shared.generated.resources.form_title_insurance_card
import kards.shared.generated.resources.form_title_item
import kards.shared.generated.resources.form_title_pan_card
import kards.shared.generated.resources.form_title_passport
import kards.shared.generated.resources.form_title_rewards_card
import kards.shared.generated.resources.form_update_details
import org.jetbrains.compose.resources.stringResource

@Composable
fun AddItemScreen(
    financialState: FinancialFormState,
    rewardsState: RewardsFormState,
    identityState: IdentityFormState,
    passportState: PassportFormState,
    greenCardState: GreenCardFormState,
    aadharCardState: AadharCardFormState,
    giftCardState: GiftCardFormState,
    panCardState: PanCardFormState,
    insuranceState: InsuranceCardFormState,
    customCardState: CustomCardFormState,
    selectedCategory: Int,
    onCategorySelected: (Int) -> Unit,
    onScanRequest: (category: Int, requestType: ScanRequestType) -> Unit,
    onSave: () -> Unit,
    onNavigateBack: () -> Unit,
    isEditing: Boolean,
    showCategoryTabs: Boolean = !isEditing,
    title: String = if (isEditing) stringResource(Res.string.form_edit_item) else stringResource(Res.string.form_add_item),
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    organizationFolder: String = "",
    onOrganizationFolderChange: (String) -> Unit = {},
    organizationTags: String = "",
    onOrganizationTagsChange: (String) -> Unit = {}
) {
    var organizationExpanded by remember { mutableStateOf(organizationFolder.isNotBlank() || organizationTags.isNotBlank()) }
    LaunchedEffect(organizationFolder, organizationTags) {
        if (organizationFolder.isNotBlank() || organizationTags.isNotBlank()) {
            organizationExpanded = true
        }
    }
    Scaffold(
        topBar = {
            CardKeeperTopBar(
                title = title,
                onNavigateBack = onNavigateBack,
                actions = {
                    TextButton(onClick = onSave) { Text(stringResource(Res.string.form_save)) }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .padding(paddingValues)
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = if (isEditing) stringResource(Res.string.form_update_details) else stringResource(Res.string.form_add_securely),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 16.dp)
            )

            // Category Tabs
            if (showCategoryTabs) {
                ScrollableTabRow(selectedTabIndex = selectedCategory, modifier = Modifier.fillMaxWidth()) {
                    Tab(selected = selectedCategory == 0, onClick = { onCategorySelected(0) }, text = { Text(stringResource(Res.string.form_tab_financial)) })
                    Tab(selected = selectedCategory == 1, onClick = { onCategorySelected(1) }, text = { Text(stringResource(Res.string.form_tab_identity)) })
                    Tab(selected = selectedCategory == 2, onClick = { onCategorySelected(2) }, text = { Text(stringResource(Res.string.form_tab_passport)) })
                    Tab(selected = selectedCategory == 3, onClick = { onCategorySelected(3) }, text = { Text(stringResource(Res.string.form_tab_rewards)) })
                    Tab(selected = selectedCategory == 4, onClick = { onCategorySelected(4) }, text = { Text(stringResource(Res.string.form_tab_green_card)) })
                    Tab(selected = selectedCategory == 5, onClick = { onCategorySelected(5) }, text = { Text(stringResource(Res.string.form_tab_aadhaar)) })
                    Tab(selected = selectedCategory == 6, onClick = { onCategorySelected(6) }, text = { Text(stringResource(Res.string.form_tab_gift_card)) })
                    Tab(selected = selectedCategory == 7, onClick = { onCategorySelected(7) }, text = { Text(stringResource(Res.string.form_tab_pan_card)) })
                    Tab(selected = selectedCategory == 8, onClick = { onCategorySelected(8) }, text = { Text(stringResource(Res.string.form_tab_insurance)) })
                    Tab(selected = selectedCategory == 9, onClick = { onCategorySelected(9) }, text = { Text(stringResource(Res.string.form_tab_custom)) })
                }
            } else if (isEditing) {
                 // If editing, show the category title as a locked header or just rely on TopBar
                 val title = when(selectedCategory) {
                     0 -> stringResource(Res.string.form_title_financial_account)
                     1 -> stringResource(Res.string.form_title_identity_document)
                     2 -> stringResource(Res.string.form_title_passport)
                     3 -> stringResource(Res.string.form_title_rewards_card)
                     4 -> stringResource(Res.string.form_title_green_card)
                     5 -> stringResource(Res.string.form_title_aadhaar_card)
                     6 -> stringResource(Res.string.form_title_gift_card)
                     7 -> stringResource(Res.string.form_title_pan_card)
                     8 -> stringResource(Res.string.form_title_insurance_card)
                     9 -> stringResource(Res.string.form_title_custom_card)
                     else -> stringResource(Res.string.form_title_item)
                 }
                 Surface(
                     shape = MaterialTheme.shapes.small,
                     color = MaterialTheme.colorScheme.secondaryContainer,
                     contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                     modifier = Modifier.padding(bottom = 16.dp)
                 ) {
                     Text(
                         title,
                         style = MaterialTheme.typography.labelLarge,
                         modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                     )
                 }
            }

            Card(modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(top = 8.dp)) {
                            Text(stringResource(Res.string.form_organization), style = MaterialTheme.typography.titleSmall)
                            Text(
                                stringResource(Res.string.form_optional_folder_tags),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { organizationExpanded = !organizationExpanded }) {
                            Text(
                                if (organizationExpanded) stringResource(Res.string.form_hide)
                                else stringResource(Res.string.form_add)
                            )
                            Icon(
                                imageVector = if (organizationExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null
                            )
                        }
                    }
                    if (organizationExpanded) {
                        OutlinedTextField(
                            value = organizationFolder,
                            onValueChange = onOrganizationFolderChange,
                            label = { Text(stringResource(Res.string.form_folder_optional)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp)
                        )
                        OutlinedTextField(
                            value = organizationTags,
                            onValueChange = onOrganizationTagsChange,
                            label = { Text(stringResource(Res.string.form_tags_comma)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Forms
            when (selectedCategory) {
                0 -> { // Financial
                     FinancialForm(
                         state = financialState,
                         onScanFront = { onScanRequest(selectedCategory, ScanRequestType.FRONT) },
                         onScanBack = { onScanRequest(selectedCategory, ScanRequestType.BACK) },
                         onSave = onSave,
                         onNavigateBack = onNavigateBack
                     )
                }
                3 -> { // Rewards
                     RewardsForm(
                         state = rewardsState,
                         onScanFront = { onScanRequest(selectedCategory, ScanRequestType.FRONT) },
                         onScanBack = { onScanRequest(selectedCategory, ScanRequestType.BACK) },
                         onPickLogo = { onScanRequest(selectedCategory, ScanRequestType.PICK_LOGO) },
                         onScanBarcode = { onScanRequest(selectedCategory, ScanRequestType.BARCODE) },
                         onSave = onSave,
                         onNavigateBack = onNavigateBack
                     )
                }
                1 -> { // Identity
                     IdentityForm(
                         state = identityState,
                         onScanFront = { onScanRequest(1, ScanRequestType.FRONT) },
                         onScanBack = { onScanRequest(1, ScanRequestType.BACK) },
                         onScanBarcode = { onScanRequest(1, ScanRequestType.BARCODE) }, // Driver License Barcode
                         onSave = onSave,
                         onNavigateBack = onNavigateBack
                     )
                }
                2 -> { // Passport
                     PassportForm(
                         state = passportState,
                         onScanFront = { onScanRequest(2, ScanRequestType.FRONT) },
                         onScanBack = { onScanRequest(2, ScanRequestType.BACK) },
                         onScanExtraPage = { onScanRequest(2, ScanRequestType.EXTRA_PAGE) },
                         onRemoveExtraPage = { path -> passportState.extraImagePaths = passportState.extraImagePaths.filter { it != path } },
                         onSave = onSave,
                         onNavigateBack = onNavigateBack
                     )
                }
                4 -> { // Green Card
                     GreenCardForm(
                         state = greenCardState,
                         onScanFront = { onScanRequest(4, ScanRequestType.FRONT) },
                         onScanBack = { onScanRequest(4, ScanRequestType.BACK) },
                         onSave = onSave,
                         onNavigateBack = onNavigateBack
                     )
                }
                5 -> { // Aadhaar
                     AadharCardForm(
                         state = aadharCardState,
                         onScanFront = { onScanRequest(5, ScanRequestType.FRONT) },
                         onScanBack = { onScanRequest(5, ScanRequestType.BACK) },
                         onScanQr = { onScanRequest(5, ScanRequestType.QR) },
                         onSave = onSave,
                         onNavigateBack = onNavigateBack
                     )
                }
                6 -> { // Gift Card
                     GiftCardForm(
                         state = giftCardState,
                         onScanFront = { onScanRequest(6, ScanRequestType.FRONT) },
                         onScanBack = { onScanRequest(6, ScanRequestType.BACK) },
                         onScanBarcode = { onScanRequest(6, ScanRequestType.BARCODE) }, // Code scan
                         onSave = onSave,
                         onNavigateBack = onNavigateBack
                     )
                }
                7 -> { // PAN Card
                     PanCardForm(
                         state = panCardState,
                         onScanOcr = { onScanRequest(7, ScanRequestType.FRONT) }, // Use FRONT for OCR scan
                         onScanFront = { onScanRequest(7, ScanRequestType.FRONT) },
                         onScanBack = { onScanRequest(7, ScanRequestType.BACK) },
                         onSave = onSave,
                         onNavigateBack = onNavigateBack
                     )
                }
                8 -> { // Insurance
                     InsuranceCardForm(
                         state = insuranceState,
                         onScanFront = { onScanRequest(8, ScanRequestType.FRONT) },
                         onScanBack = { onScanRequest(8, ScanRequestType.BACK) },
                         onSave = onSave,
                         onNavigateBack = onNavigateBack
                     )
                }
                9 -> { // Custom Card
                     CustomCardForm(
                         state = customCardState,
                         onScanFront = { onScanRequest(9, ScanRequestType.FRONT) },
                         onScanBack = { onScanRequest(9, ScanRequestType.BACK) },
                         onScanExtraPage = { onScanRequest(9, ScanRequestType.EXTRA_PAGE) },
                         onRemoveExtraPage = { path -> customCardState.extraImagePaths = customCardState.extraImagePaths.filter { it != path } },
                         onScanBarcode = { onScanRequest(9, ScanRequestType.BARCODE) },
                         onSave = onSave,
                         onNavigateBack = onNavigateBack
                     )
                }
            }
        }
    }
}
