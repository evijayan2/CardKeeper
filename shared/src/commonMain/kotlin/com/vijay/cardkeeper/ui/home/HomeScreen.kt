package com.vijay.cardkeeper.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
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
import com.vijay.cardkeeper.ui.viewmodel.HomeViewModel
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.ic_app_logo_1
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
    navigateToSearch: () -> Unit = {},
    navigateToSettings: () -> Unit = {},
    viewModel: HomeViewModel,
    onCopyContent: (String) -> Unit,
    initialTab: Int? = null,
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
    var selectedTab by rememberSaveable { mutableStateOf(initialTab ?: 0) }

    LaunchedEffect(initialTab) {
        if (initialTab != null && initialTab >= 0) {
            selectedTab = initialTab
        }
    }

    val tabs = listOf("Finance", "Identity", "Passports", "Rewards")
    var showMenu by remember { mutableStateOf(false) }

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
            HomeAddFabMenu(
                expanded = showMenu,
                onExpandedChange = { showMenu = it },
                onSelectEntry = navigateToItemEntry
            )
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

            when (selectedTab) {
                0 -> FinancialList(bankAccounts, navigateToItemView, onCopyContent)
                1 -> IdentityList(
                    identityState,
                    greenCardState,
                    aadharCardState,
                    panCardState,
                    navigateToIdentityView,
                    navigateToGreenCardView,
                    navigateToAadharView,
                    navigateToPanCardView
                )
                2 -> PassportList(passportState, navigateToPassportView)
                3 -> RewardsList(
                    rewardsCards,
                    giftCards,
                    insuranceCards,
                    navigateToRewardsView,
                    navigateToGiftCardView,
                    navigateToInsuranceView
                )
            }
        }
    }
}

@Composable
private fun HomeAddFabMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelectEntry: (Int, String?) -> Unit
) {
    val entries = listOf(
        Triple("Add Credit/Debit Card", 0 to "CREDIT_CARD", Icons.Filled.CreditCard),
        Triple("Bank Account", 0 to "BANK_ACCOUNT", Icons.Filled.AccountBalance),
        Triple("Rewards Card", 3 to "REWARDS_CARD", Icons.Filled.CardGiftcard),
        Triple("Gift Card", 6 to "GIFT_CARD", Icons.Filled.CardGiftcard),
        Triple("Driver License", 1 to "DRIVER_LICENSE", Icons.Filled.DirectionsCar),
        Triple("Passport", 2 to "PASSPORT", Icons.Filled.AccountBox),
        Triple("Green Card", 4 to "GREEN_CARD", Icons.Filled.Badge),
        Triple("Aadhaar Card", 5 to "AADHAR", Icons.Filled.Badge),
        Triple("PAN Card", 7 to "PAN", Icons.Filled.AccountBox),
        Triple("Insurance Card", 8 to "INSURANCE", Icons.Filled.MedicalServices)
    )

    Box {
        FloatingActionButton(onClick = { onExpandedChange(true) }) {
            Icon(Icons.Filled.Add, contentDescription = "Add Item")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { onExpandedChange(false) }) {
            entries.forEachIndexed { index, (label, target, icon) ->
                if (index == 4) {
                    HorizontalDivider()
                }
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        onExpandedChange(false)
                        onSelectEntry(target.first, target.second)
                    },
                    leadingIcon = { Icon(icon, contentDescription = null) }
                )
            }
        }
    }
}
