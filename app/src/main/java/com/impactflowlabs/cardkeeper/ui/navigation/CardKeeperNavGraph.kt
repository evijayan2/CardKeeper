package com.impactflowlabs.cardkeeper.ui.navigation

import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.data.mapper.LegacyRecordRouteResolver
import com.impactflowlabs.cardkeeper.monetization.ProTrigger
import com.impactflowlabs.cardkeeper.ui.item.AddItemRoute
import kotlinx.coroutines.launch

object CardKeeperDestinations {
    const val HOME_ROUTE = "home?tab={tab}"
    const val ADD_ITEM_ROUTE =
            "add_item?category={category}&itemId={itemId}&initialType={initialType}" // Support
    // params
    const val ADD_DOCUMENT_ROUTE =
            "add_document?qualifiedTypeId={qualifiedTypeId}&recordId={recordId}"
    const val VIEW_DOCUMENT_ROUTE = "view_document/{recordId}"
    const val SEARCH_ROUTE = "search"
    const val SETTINGS_ROUTE = "settings"
    const val EXPIRATIONS_ROUTE = "expirations"
    const val REGION_PACKS_ROUTE = "region_packs"
}

@Composable
fun CardKeeperNavHost(navController: NavHostController, modifier: Modifier = Modifier) {
    var proUpsellTrigger by remember { mutableStateOf<ProTrigger?>(null) }
    Box(modifier = modifier) {
    NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier.fillMaxSize()
    ) {
        composable(
            route = CardKeeperDestinations.HOME_ROUTE,
            arguments = listOf(navArgument("tab") { 
                type = NavType.IntType
                defaultValue = -1  // -1 means no tab change
            })
        ) { backStackEntry ->
            val targetTab = backStackEntry.arguments?.getInt("tab") ?: -1
            val homeViewModel: com.impactflowlabs.cardkeeper.ui.viewmodel.HomeViewModel = androidx.lifecycle.viewmodel.compose.viewModel(factory = com.impactflowlabs.cardkeeper.ui.viewmodel.AppViewModelProvider.Factory)
            val context = androidx.compose.ui.platform.LocalContext.current
            val enabledPackIds = com.impactflowlabs.cardkeeper.pack.rememberEnabledRegionPackIds(context)
            val packCountriesByPackId = com.impactflowlabs.cardkeeper.pack.rememberPackCountriesByPackId(context)
            val packDocumentTypes = com.impactflowlabs.cardkeeper.pack.rememberBundledPackDocumentTypes(context, enabledPackIds)
            val localeTag = remember { java.util.Locale.getDefault().toLanguageTag() }
            val snackbarHostState = androidx.compose.runtime.remember { androidx.compose.material3.SnackbarHostState() }
            val scope = androidx.compose.runtime.rememberCoroutineScope()

            // Observe global snackbar messages
            androidx.compose.runtime.LaunchedEffect(Unit) {
                com.impactflowlabs.cardkeeper.ui.common.SnackbarManager.messages.collect { message ->
                    snackbarHostState.showSnackbar(
                        message = message.message,
                        actionLabel = message.actionLabel,
                        withDismissAction = message.withDismissAction,
                        duration = androidx.compose.material3.SnackbarDuration.Short
                    )
                }
            }
            
            // Use key() to force stable composition and prevent rendering glitches
            androidx.compose.runtime.key("home_screen_stable") {
                com.impactflowlabs.cardkeeper.ui.home.HomeScreen(
                        navigateToItemEntry = { category, type ->
                            navController.navigate(
                                    "add_item?category=$category&initialType=${type ?: ""}"
                            )
                        },
                        navigateToDocumentEntry = { qualifiedTypeId ->
                            navController.navigate(
                                    "add_document?qualifiedTypeId=${android.net.Uri.encode(qualifiedTypeId)}"
                            )
                        },
                        navigateToDocumentView = { recordId ->
                            navController.navigate("view_document/${android.net.Uri.encode(recordId)}")
                        },
                        viewModel = homeViewModel,
                        initialTab = if (targetTab >= 0) targetTab else null,
                        enabledPackIds = enabledPackIds,
                        packCountriesByPackId = packCountriesByPackId,
                        packDocumentTypes = packDocumentTypes,
                        localeTag = localeTag,
                        snackbarHostState = snackbarHostState,
                        onCopyContent = { text ->
                            com.impactflowlabs.cardkeeper.util.SecureClipboardHelper.copy(
                                context = context,
                                label = "Copied Text",
                                text = text,
                                showCopiedToast = false
                            )
                            scope.launch {
                                com.impactflowlabs.cardkeeper.ui.common.SnackbarManager.showMessage("Copied")
                            }
                        },
                        navigateToItemView = { itemId ->
                            navController.navigate(
                                LegacyRecordRouteResolver.viewRoute(LegacyRecordRouteResolver.KIND_FINANCIAL, itemId)
                            )
                        },
                        navigateToIdentityView = { docId ->
                            navController.navigate(
                                LegacyRecordRouteResolver.viewRoute(LegacyRecordRouteResolver.KIND_IDENTITY, docId)
                            )
                        },
                        navigateToPassportView = { passportId ->
                            navController.navigate(
                                LegacyRecordRouteResolver.viewRoute(LegacyRecordRouteResolver.KIND_PASSPORT, passportId)
                            )
                        },
                        navigateToGreenCardView = { gcId ->
                            navController.navigate(
                                LegacyRecordRouteResolver.viewRoute(LegacyRecordRouteResolver.KIND_GREEN_CARD, gcId)
                            )
                        },
                        navigateToAadharView = { aadharId ->
                            navController.navigate(
                                LegacyRecordRouteResolver.viewRoute(LegacyRecordRouteResolver.KIND_AADHAAR, aadharId)
                            )
                        },
                        navigateToPanCardView = { panCardId ->
                            navController.navigate(
                                LegacyRecordRouteResolver.viewRoute(LegacyRecordRouteResolver.KIND_PAN, panCardId)
                            )
                        },
                        navigateToGiftCardView = { giftCardId ->
                            navController.navigate(
                                LegacyRecordRouteResolver.viewRoute(LegacyRecordRouteResolver.KIND_GIFT_CARD, giftCardId)
                            )
                        },
                        navigateToRewardsView = { accountId ->
                            navController.navigate(
                                LegacyRecordRouteResolver.viewRoute(LegacyRecordRouteResolver.KIND_REWARDS, accountId)
                            )
                        },
                        navigateToInsuranceView = { cardId ->
                            navController.navigate(
                                LegacyRecordRouteResolver.viewRoute(LegacyRecordRouteResolver.KIND_INSURANCE, cardId)
                            )
                        },
                        navigateToCustomCardView = { customCardId ->
                            navController.navigate(
                                LegacyRecordRouteResolver.viewRoute(LegacyRecordRouteResolver.KIND_CUSTOM_CARD, customCardId)
                            )
                        },
                        navigateToSearch = {
                            navController.navigate(CardKeeperDestinations.SEARCH_ROUTE)
                        },
                        navigateToSettings = {
                            navController.navigate(CardKeeperDestinations.SETTINGS_ROUTE)
                        }
                )
            }
        }
        composable(route = CardKeeperDestinations.SEARCH_ROUTE) {
            val searchViewModel: com.impactflowlabs.cardkeeper.ui.viewmodel.SearchViewModel = androidx.lifecycle.viewmodel.compose.viewModel(factory = com.impactflowlabs.cardkeeper.ui.viewmodel.AppViewModelProvider.Factory)
            com.impactflowlabs.cardkeeper.ui.search.SearchRoute(
                    onNavigateBack = { 
                    navController.popBackStack()
                },
                    onResultClick = { id, type ->
                        val route =
                                when (type) {
                                    "Finance" -> LegacyRecordRouteResolver.viewRoute(LegacyRecordRouteResolver.KIND_FINANCIAL, id)
                                    "Identity" -> LegacyRecordRouteResolver.viewRoute(LegacyRecordRouteResolver.KIND_IDENTITY, id)
                                    "Passport" -> LegacyRecordRouteResolver.viewRoute(LegacyRecordRouteResolver.KIND_PASSPORT, id)
                                    "Green Card" -> LegacyRecordRouteResolver.viewRoute(LegacyRecordRouteResolver.KIND_GREEN_CARD, id)
                                    "Aadhar" -> LegacyRecordRouteResolver.viewRoute(LegacyRecordRouteResolver.KIND_AADHAAR, id)
                                    "PAN", "PAN Card" -> LegacyRecordRouteResolver.viewRoute(LegacyRecordRouteResolver.KIND_PAN, id)
                                    "Insurance" -> LegacyRecordRouteResolver.viewRoute(LegacyRecordRouteResolver.KIND_INSURANCE, id)
                                    "Gift Card" -> LegacyRecordRouteResolver.viewRoute(LegacyRecordRouteResolver.KIND_GIFT_CARD, id)
                                    "Custom" -> LegacyRecordRouteResolver.viewRoute(LegacyRecordRouteResolver.KIND_CUSTOM_CARD, id)
                                    "Rewards" -> LegacyRecordRouteResolver.viewRoute(LegacyRecordRouteResolver.KIND_REWARDS, id)
                                    else -> null
                                }
                        route?.let { navController.navigate(it) }
                    },
                    onDocumentResultClick = { recordId ->
                        navController.navigate("view_document/${android.net.Uri.encode(recordId)}")
                    },
                    viewModel = searchViewModel
            )
        }
        composable(route = CardKeeperDestinations.SETTINGS_ROUTE) {
            val settingsViewModel: com.impactflowlabs.cardkeeper.ui.viewmodel.SettingsViewModel = androidx.lifecycle.viewmodel.compose.viewModel(factory = com.impactflowlabs.cardkeeper.ui.viewmodel.AppViewModelProvider.Factory)
            val context = LocalContext.current
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            
            // State to hold password temporarily during export file picker interaction
            val currentPassword = remember { mutableStateOf<String?>(null) }
            // State to hold selected backup file while prompting for import password
            val pendingImportUri = remember { mutableStateOf<android.net.Uri?>(null) }
            val importErrorMessage = remember { mutableStateOf<String?>(null) }
            val pendingRegionPacksToEnable = remember { mutableStateOf<List<String>>(emptyList()) }
            val pendingV2ExportPassword = remember { mutableStateOf<String?>(null) }
            val pendingV2ExportPacks = remember { mutableStateOf<Set<String>?>(null) }
            val packPrefs = remember(context) {
                com.impactflowlabs.cardkeeper.pack.SharedPrefsRegionPackPreferences(context)
            }
            
            val exportLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/zip")
            ) { uri ->
                if (uri == null) {
                    currentPassword.value = null
                    return@rememberLauncherForActivityResult
                }
                currentPassword.value?.let { password ->
                    scope.launch {
                        try {
                            Toast.makeText(context, "Backing up...", Toast.LENGTH_SHORT).show()
                            val app = context.applicationContext as CardKeeperApplication
                            val result = app.container.backupManager.exportData(password, uri)
                            if (result.isSuccess) {
                                Toast.makeText(context, "Backup Successful!", Toast.LENGTH_LONG).show()
                            } else {
                                Toast.makeText(context, "Backup Failed: ${result.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                            }
                        } finally {
                            currentPassword.value = null // Always clear password
                        }
                    }
                }
            }

            val exportSelectedRegionsLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/zip")
            ) { uri ->
                val password = pendingV2ExportPassword.value
                val selectedPackIds = pendingV2ExportPacks.value
                pendingV2ExportPassword.value = null
                pendingV2ExportPacks.value = null
                if (uri == null || password == null || selectedPackIds == null) {
                    return@rememberLauncherForActivityResult
                }
                scope.launch {
                    try {
                        Toast.makeText(context, "Backing up selected regions...", Toast.LENGTH_SHORT).show()
                        val app = context.applicationContext as CardKeeperApplication
                        val result = app.container.backupManager.exportDataV2(password, uri, selectedPackIds)
                        if (result.isSuccess) {
                            Toast.makeText(context, "Backup Successful!", Toast.LENGTH_LONG).show()
                        } else {
                            Toast.makeText(
                                context,
                                "Backup Failed: ${result.exceptionOrNull()?.message}",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    } finally {
                        pendingV2ExportPassword.value = null
                        pendingV2ExportPacks.value = null
                    }
                }
            }

            val importLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    importErrorMessage.value = null
                    pendingImportUri.value = uri
                }
            }

            pendingImportUri.value?.let { inputUri ->
                com.impactflowlabs.cardkeeper.ui.settings.PasswordDialog(
                    isExport = false,
                    externalError = importErrorMessage.value,
                    onDismiss = {
                        pendingImportUri.value = null
                        importErrorMessage.value = null
                    },
                    onConfirm = { password ->
                        importErrorMessage.value = null
                        scope.launch {
                            Toast.makeText(context, "Restoring...", Toast.LENGTH_SHORT).show()
                            val app = context.applicationContext as CardKeeperApplication
                            val result = app.container.backupManager.importData(password, inputUri)
                            result.fold(
                                onSuccess = { importedRegionPackIds ->
                                    pendingImportUri.value = null
                                    importErrorMessage.value = null
                                    Toast.makeText(context, "Restore Successful!", Toast.LENGTH_LONG).show()
                                    val disabledPacks = (importedRegionPackIds - packPrefs.getEnabledPackIds()).sorted()
                                    if (disabledPacks.isNotEmpty()) {
                                        pendingRegionPacksToEnable.value = disabledPacks
                                    }
                                },
                                onFailure = { error ->
                                    val msg = error.message ?: "Restore failed"
                                    importErrorMessage.value = msg
                                    Toast.makeText(context, "Restore Failed: $msg", Toast.LENGTH_LONG).show()
                                }
                            )
                        }
                    }
                )
            }

            if (pendingRegionPacksToEnable.value.isNotEmpty()) {
                val packsToPrompt = pendingRegionPacksToEnable.value
                val packNames = packsToPrompt.joinToString(", ") { packId ->
                    when (packId) {
                        "in" -> "India"
                        "us" -> "United States"
                        else -> packId.uppercase()
                    }
                }
                val isSingle = packsToPrompt.size == 1
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { pendingRegionPacksToEnable.value = emptyList() },
                    title = { androidx.compose.material3.Text("Enable Region Packs?") },
                    text = {
                        androidx.compose.material3.Text(
                            "This backup contains documents from $packNames. Your imported documents are already visible. " +
                                "Enable ${if (isSingle) "this region pack" else "these region packs"} to add new documents for ${if (isSingle) "it" else "them"}?"
                        )
                    },
                    confirmButton = {
                        androidx.compose.material3.TextButton(
                            onClick = {
                                val app = context.applicationContext as CardKeeperApplication
                                val gate = app.container.entitlementManager
                                val enabledPacks = packPrefs.getEnabledPackIds().toMutableSet()
                                var blockedCount = 0
                                packsToPrompt.forEach { packId ->
                                    if (gate.canEnableRegionPack(enabledPacks, packId)) {
                                        packPrefs.setPackEnabled(packId, true)
                                        enabledPacks.add(packId)
                                    } else {
                                        blockedCount += 1
                                    }
                                }
                                pendingRegionPacksToEnable.value = emptyList()
                                if (blockedCount > 0) {
                                    Toast.makeText(
                                        context,
                                        "Upgrade to Kards Pro to enable more region packs.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                    proUpsellTrigger = ProTrigger.SECOND_REGION_PACK
                                } else {
                                    Toast.makeText(context, "Enabled: $packNames", Toast.LENGTH_SHORT).show()
                                }
                            }
                        ) {
                            androidx.compose.material3.Text("Enable")
                        }
                    },
                    dismissButton = {
                        androidx.compose.material3.TextButton(
                            onClick = { pendingRegionPacksToEnable.value = emptyList() }
                        ) {
                            androidx.compose.material3.Text("Not Now")
                        }
                    }
                )
            }

            com.impactflowlabs.cardkeeper.ui.settings.SettingsRoute(
                navigateBack = { navController.popBackStack() },
                viewModel = settingsViewModel,
                onExport = { password ->
                    currentPassword.value = password
                    val app = context.applicationContext as CardKeeperApplication
                    app.isExternalActionActive = true
                    val timestamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.getDefault()).format(java.util.Date())
                    exportLauncher.launch("kards_backup_$timestamp.zip")
                },
                onExportSelectedRegions = { password, selectedPackIds ->
                    val app = context.applicationContext as CardKeeperApplication
                    val paywallTrigger = com.impactflowlabs.cardkeeper.ui.settings.regionExportPaywallTrigger(
                        selectedPackIds,
                        app.container.entitlementManager
                    )
                    if (paywallTrigger != null) {
                        proUpsellTrigger = paywallTrigger
                    } else {
                        app.isExternalActionActive = true
                        pendingV2ExportPassword.value = password
                        pendingV2ExportPacks.value = selectedPackIds
                        val timestamp = java.text.SimpleDateFormat(
                            "yyyyMMdd_HHmmss",
                            java.util.Locale.getDefault()
                        ).format(java.util.Date())
                        exportSelectedRegionsLauncher.launch("kards_backup_v2_$timestamp.zip")
                    }
                },
                onRequestProUpgrade = { trigger -> proUpsellTrigger = trigger },
                onPickImportFile = {
                    val app = context.applicationContext as CardKeeperApplication
                    app.isExternalActionActive = true
                    importLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
                },
                onOpenExpirations = {
                    navController.navigate(CardKeeperDestinations.EXPIRATIONS_ROUTE)
                },
                onOpenRegionPacks = {
                    navController.navigate(CardKeeperDestinations.REGION_PACKS_ROUTE)
                }
            )
        }
        composable(route = CardKeeperDestinations.REGION_PACKS_ROUTE) {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val pendingBackupRequest = remember {
                mutableStateOf<Pair<String, () -> Unit>?>(null)
            }
            val pendingBackupPassword = remember { mutableStateOf<String?>(null) }

            val regionBackupLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/zip")
            ) { uri ->
                val request = pendingBackupRequest.value
                val password = pendingBackupPassword.value
                if (uri == null || request == null || password == null) {
                    if (uri == null && request != null) {
                        Toast.makeText(
                            context,
                            "Backup canceled. Region pack was not disabled.",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    pendingBackupRequest.value = null
                    pendingBackupPassword.value = null
                    return@rememberLauncherForActivityResult
                }
                val (_, onVerified) = request
                scope.launch {
                    try {
                        Toast.makeText(context, "Backing up before disabling...", Toast.LENGTH_SHORT).show()
                        val app = context.applicationContext as CardKeeperApplication
                        // Full v1 backup includes legacy repositories plus non-legacy dynamic records,
                        // so a backup-before-disable can restore every card in the app.
                        val result = app.container.backupManager.exportData(password, uri)
                        val nonEmpty = result.isSuccess && isBackupOutputNonEmpty(context, uri)
                        if (nonEmpty) {
                            Toast.makeText(context, "Backup verified. Disabling region pack.", Toast.LENGTH_LONG).show()
                            onVerified()
                        } else {
                            val reason = result.exceptionOrNull()?.message ?: "backup file was empty"
                            Toast.makeText(
                                context,
                                "Backup failed ($reason). Region pack was not disabled.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    } finally {
                        pendingBackupRequest.value = null
                        pendingBackupPassword.value = null
                    }
                }
            }

            pendingBackupRequest.value?.let { (packId, _) ->
                if (pendingBackupPassword.value == null) {
                    com.impactflowlabs.cardkeeper.ui.settings.PasswordDialog(
                        isExport = true,
                        onDismiss = {
                            pendingBackupRequest.value = null
                            pendingBackupPassword.value = null
                        },
                        onConfirm = { password ->
                            pendingBackupPassword.value = password
                            val app = context.applicationContext as CardKeeperApplication
                            app.isExternalActionActive = true
                            val timestamp = java.text.SimpleDateFormat(
                                "yyyyMMdd_HHmmss",
                                java.util.Locale.getDefault()
                            ).format(java.util.Date())
                            regionBackupLauncher.launch("kards_backup_${packId}_$timestamp.zip")
                        }
                    )
                }
            }

            com.impactflowlabs.cardkeeper.ui.settings.RegionPacksRoute(
                navigateBack = { navController.popBackStack() },
                onRequestBackupAndDisable = { packId, onVerified ->
                    pendingBackupRequest.value = packId to onVerified
                },
                onRequestProUpgrade = { trigger -> proUpsellTrigger = trigger }
            )
        }
        composable(route = CardKeeperDestinations.EXPIRATIONS_ROUTE) {
            com.impactflowlabs.cardkeeper.ui.settings.ExpirationsRoute(
                navigateBack = { navController.popBackStack() },
                onItemClick = { route -> navController.navigate(route) }
            )
        }
        composable(
                route = CardKeeperDestinations.ADD_ITEM_ROUTE,
                arguments =
                        listOf(
                                navArgument("category") {
                                    type = NavType.IntType
                                    defaultValue = 0
                                },
                                navArgument("itemId") {
                                    type = NavType.IntType
                                    defaultValue = 0
                                },
                                navArgument("initialType") {
                                    type = NavType.StringType
                                    defaultValue = ""
                                    nullable = true
                                }
                        )
        ) { backStackEntry ->
            val category = backStackEntry.arguments?.getInt("category") ?: 0
            val itemId = backStackEntry.arguments?.getInt("itemId") ?: 0
            val initialType = backStackEntry.arguments?.getString("initialType")

            AddItemRoute(
                    navigateBack = { savedCategory ->
                        // Map category to tab: 0=Finance, 1=Identity, 2=Passport, 3=Rewards
                        val targetTab = when (savedCategory) {
                            0 -> 0  // Finance → Finance tab
                            1 -> 1  // Identity → Identity tab
                            2 -> 2  // Passport → Passports tab
                            3 -> 3  // Rewards Card → Rewards tab
                            4 -> 1  // Green Card → Identity tab
                            5 -> 1  // Aadhar → Identity tab
                            6 -> 3  // Gift Card → Rewards tab
                            7 -> 1  // PAN Card → Identity tab
                            8 -> 3  // Insurance Card → Rewards tab
                            9 -> 0  // Custom Card (legacy) → Finance tab
                            else -> 0
                        }
                        navController.navigate("home?tab=$targetTab") {
                            popUpTo("home") { inclusive = false }
                            launchSingleTop = true
                        }
                    },
                    initialCategory = category,
                    documentId = if (itemId > 0) itemId else null,
                    documentType = initialType,
                    onRequestProUpgrade = { trigger -> proUpsellTrigger = trigger }
            )
        }

        composable(
                route = CardKeeperDestinations.ADD_DOCUMENT_ROUTE,
                arguments = listOf(
                        navArgument("qualifiedTypeId") {
                            type = NavType.StringType
                            defaultValue = ""
                        },
                        navArgument("recordId") {
                            type = NavType.StringType
                            defaultValue = ""
                            nullable = true
                        }
                )
        ) { backStackEntry ->
            val qualifiedTypeId = backStackEntry.arguments?.getString("qualifiedTypeId").orEmpty()
            val recordId = backStackEntry.arguments?.getString("recordId")?.takeIf { it.isNotBlank() }
            com.impactflowlabs.cardkeeper.ui.document.DynamicAddDocumentRoute(
                    qualifiedTypeId = qualifiedTypeId,
                    recordId = recordId,
                    navigateBack = { savedTab ->
                        if (savedTab != null) {
                            navController.navigate("home?tab=$savedTab") {
                                popUpTo("home") { inclusive = false }
                                launchSingleTop = true
                            }
                        } else {
                            navController.popBackStack()
                        }
                    },
                    onRequestProUpgrade = { trigger -> proUpsellTrigger = trigger }
            )
        }

        composable(
                route = CardKeeperDestinations.VIEW_DOCUMENT_ROUTE,
                arguments = listOf(navArgument("recordId") { type = NavType.StringType })
        ) { backStackEntry ->
            val recordId = backStackEntry.arguments?.getString("recordId").orEmpty()
            com.impactflowlabs.cardkeeper.ui.document.ViewDocumentRoute(
                    recordId = recordId,
                    navigateBack = { navController.popBackStack() },
                    onEditRoute = { route -> navController.navigate(route) },
                    onRequestProUpgrade = { trigger -> proUpsellTrigger = trigger }
            )
        }
    }

        proUpsellTrigger?.let { trigger ->
            val context = LocalContext.current
            val app = context.applicationContext as CardKeeperApplication
            val billingRepository = remember(app) { app.container.billingRepository }
            val proState by billingRepository.state.collectAsState()
            val scope = rememberCoroutineScope()
            val hostActivity = remember(context) { context.findFragmentActivity() }
            val staleMessage = remember(trigger) { proState.message }
            LaunchedEffect(trigger) {
                if (staleMessage != null) billingRepository.clearMessageIf(staleMessage)
            }
            com.impactflowlabs.cardkeeper.ui.monetization.ProUpgradeBottomSheet(
                trigger = trigger,
                proState = proState,
                onBuy = {
                    hostActivity?.let { activity ->
                        scope.launch { billingRepository.startPurchase(activity) }
                    }
                },
                onRestore = { scope.launch { billingRepository.restorePurchases() } },
                onDismiss = { proUpsellTrigger = null }
            )
        }
    }
}

private tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}

private fun isBackupOutputNonEmpty(
    context: android.content.Context,
    uri: android.net.Uri
): Boolean = runCatching {
    val fdLength = context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
    if (fdLength > 0L) {
        true
    } else if (fdLength == 0L) {
        false
    } else {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            stream.read() >= 0
        } ?: false
    }
}.getOrDefault(false)
