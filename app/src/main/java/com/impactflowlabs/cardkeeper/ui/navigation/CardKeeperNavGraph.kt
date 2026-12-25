package com.impactflowlabs.cardkeeper.ui.navigation

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.ui.item.AddItemRoute
import com.impactflowlabs.cardkeeper.ui.item.ViewIdentityRoute
import kotlinx.coroutines.launch

object CardKeeperDestinations {
    const val HOME_ROUTE = "home?tab={tab}"
    const val ADD_ITEM_ROUTE =
            "add_item?category={category}&itemId={itemId}&initialType={initialType}" // Support
    // params
    const val VIEW_ITEM_ROUTE = "view_item/{accountId}"
    const val VIEW_IDENTITY_ROUTE = "view_identity/{documentId}"
    const val VIEW_PASSPORT_ROUTE = "view_passport/{passportId}"
    const val VIEW_GREEN_CARD_ROUTE = "view_greencard/{gcId}"
    const val VIEW_AADHAR_ROUTE = "view_aadhar/{aadharId}"
    const val VIEW_PAN_CARD_ROUTE = "view_pancard/{panCardId}"
    const val VIEW_GIFT_CARD_ROUTE = "view_gift_card/{giftCardId}"
    const val VIEW_CUSTOM_CARD_ROUTE = "view_custom_card/{customCardId}"
    const val VIEW_REWARDS_ROUTE = "view_rewards/{accountId}"
    const val VIEW_DOCUMENT_ROUTE = "view_document/{recordId}"
    const val SEARCH_ROUTE = "search"
    const val SETTINGS_ROUTE = "settings"
    const val EXPIRATIONS_ROUTE = "expirations"
    const val REGION_PACKS_ROUTE = "region_packs"
}

@Composable
fun CardKeeperNavHost(navController: NavHostController, modifier: Modifier = Modifier) {
    NavHost(
            navController = navController,
            startDestination = "home",
            modifier = modifier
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
                        viewModel = homeViewModel,
                        initialTab = if (targetTab >= 0) targetTab else null,
                        enabledPackIds = enabledPackIds,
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
                        navigateToItemView = { itemId -> navController.navigate("view_item/$itemId") },
                        navigateToIdentityView = { docId ->
                            navController.navigate("view_identity/$docId")
                        },
                        navigateToPassportView = { passportId ->
                            navController.navigate("view_passport/$passportId")
                        },
                        navigateToGreenCardView = { gcId ->
                            navController.navigate("view_greencard/$gcId")
                        },
                        navigateToAadharView = { aadharId ->
                            navController.navigate("view_aadhar/$aadharId")
                        },
                        navigateToPanCardView = { panCardId ->
                            navController.navigate("view_pancard/$panCardId")
                        },
                        navigateToGiftCardView = { giftCardId ->
                            navController.navigate("view_gift_card/$giftCardId")
                        },
                        navigateToRewardsView = { accountId ->
                            navController.navigate("view_rewards/$accountId")
                        },
                        navigateToInsuranceView = { cardId ->
                            navController.navigate("view_insurance/$cardId")
                        },
                        navigateToCustomCardView = { customCardId ->
                            navController.navigate("view_custom_card/$customCardId")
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
                                    "Finance" -> "view_item/$id"
                                    "Identity" -> "view_identity/$id"
                                    "Passport" -> "view_passport/$id"
                                    "Green Card" -> "view_greencard/$id"
                                    "Aadhar" -> "view_aadhar/$id"
                                    "PAN" -> "view_pancard/$id"
                                    "PAN Card" -> "view_pancard/$id"
                                    "Gift Card" -> "view_gift_card/$id"
                                    "Custom" -> "view_custom_card/$id"

                                    "Rewards" -> "view_rewards/$id"
                                    else -> null
                                }
                        route?.let { navController.navigate(it) }
                    },
                    viewModel = searchViewModel
            )
        }
        composable(route = CardKeeperDestinations.SETTINGS_ROUTE) {
            val settingsViewModel: com.impactflowlabs.cardkeeper.ui.viewmodel.SettingsViewModel = androidx.lifecycle.viewmodel.compose.viewModel(factory = com.impactflowlabs.cardkeeper.ui.viewmodel.AppViewModelProvider.Factory)
            val context = LocalContext.current
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            
            // State to hold password temporarily during file picker interaction
            val currentPassword = remember { mutableStateOf<String?>(null) }
            val pendingRegionPacksToEnable = remember { mutableStateOf<List<String>>(emptyList()) }
            val packPrefs = remember(context) {
                com.impactflowlabs.cardkeeper.pack.SharedPrefsRegionPackPreferences(context)
            }
            
            val exportLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/zip")
            ) { uri ->
                uri?.let { outputUri ->
                    currentPassword.value?.let { password ->
                         scope.launch {
                             Toast.makeText(context, "Backing up...", Toast.LENGTH_SHORT).show()
                             val app = context.applicationContext as CardKeeperApplication
                             val result = app.container.backupManager.exportData(password, outputUri)
                             if (result.isSuccess) {
                                 Toast.makeText(context, "Backup Successful!", Toast.LENGTH_LONG).show()
                             } else {
                                 Toast.makeText(context, "Backup Failed: ${result.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                             }
                             currentPassword.value = null // Clear password
                         }
                    }
                }
            }

            val importLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                uri?.let { inputUri ->
                    currentPassword.value?.let { password ->
                        scope.launch {
                            Toast.makeText(context, "Restoring...", Toast.LENGTH_SHORT).show()
                            val app = context.applicationContext as CardKeeperApplication
                            val result = app.container.backupManager.importData(password, inputUri)
                            result.fold(
                                onSuccess = { importedRegionPackIds ->
                                    Toast.makeText(context, "Restore Successful!", Toast.LENGTH_LONG).show()
                                    val disabledPacks = (importedRegionPackIds - packPrefs.getEnabledPackIds()).sorted()
                                    if (disabledPacks.isNotEmpty()) {
                                        pendingRegionPacksToEnable.value = disabledPacks
                                    }
                                },
                                onFailure = { error ->
                                    Toast.makeText(context, "Restore Failed: ${error.message}", Toast.LENGTH_LONG).show()
                                }
                            )
                            currentPassword.value = null
                        }
                    }
                }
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
                                packsToPrompt.forEach { packId ->
                                    packPrefs.setPackEnabled(packId, true)
                                }
                                Toast.makeText(context, "Enabled: $packNames", Toast.LENGTH_SHORT).show()
                                pendingRegionPacksToEnable.value = emptyList()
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
                onImport = { password ->
                    currentPassword.value = password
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
                    Toast.makeText(context, "Backing up before disabling...", Toast.LENGTH_SHORT).show()
                    val app = context.applicationContext as CardKeeperApplication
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
                    pendingBackupRequest.value = null
                    pendingBackupPassword.value = null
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
                }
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
                    documentType = initialType
            )
        }

        composable(
                route = CardKeeperDestinations.VIEW_IDENTITY_ROUTE,
                arguments = listOf(navArgument("documentId") { type = NavType.IntType })
        ) { backStackEntry ->
            val documentId = backStackEntry.arguments?.getInt("documentId") ?: 0
            ViewIdentityRoute(
                    documentId = documentId,
                    navigateBack = { navController.popBackStack() },
                    onEditClick = { id -> navController.navigate("add_item?category=1&itemId=$id") }
            )
        }
        composable(
                route = CardKeeperDestinations.VIEW_ITEM_ROUTE,
                arguments = listOf(navArgument("accountId") { type = NavType.IntType })
        ) { backStackEntry ->
            val itemId = backStackEntry.arguments?.getInt("accountId") ?: 0
            com.impactflowlabs.cardkeeper.ui.item.ViewItemRoute(
                    itemId = itemId,
                    navigateBack = { navController.popBackStack() },
                    onEditClick = { id -> navController.navigate("add_item?category=0&itemId=$id") }
            )
        }
        composable(
                route = CardKeeperDestinations.VIEW_PASSPORT_ROUTE,
                arguments = listOf(navArgument("passportId") { type = NavType.IntType })
        ) { backStackEntry ->
            val passportId = backStackEntry.arguments?.getInt("passportId") ?: 0
            com.impactflowlabs.cardkeeper.ui.item.ViewPassportRoute(
                    passportId = passportId,
                    navigateBack = { navController.popBackStack() },
                    onEditClick = { id -> navController.navigate("add_item?category=2&itemId=$id") }
            )
        }
        composable(
                route = CardKeeperDestinations.VIEW_GREEN_CARD_ROUTE,
                arguments = listOf(navArgument("gcId") { type = NavType.IntType })
        ) { backStackEntry ->
            val gcId = backStackEntry.arguments?.getInt("gcId") ?: 0
            com.impactflowlabs.cardkeeper.ui.item.ViewGreenCardRoute(
                    greenCardId = gcId,
                    navigateBack = { navController.popBackStack() },
                    onEditClick = { id -> navController.navigate("add_item?category=4&itemId=$id") }
            )
        }
        composable(
                route = CardKeeperDestinations.VIEW_AADHAR_ROUTE,
                arguments = listOf(navArgument("aadharId") { type = NavType.IntType })
        ) { backStackEntry ->
            val aadharId = backStackEntry.arguments?.getInt("aadharId") ?: 0
            com.impactflowlabs.cardkeeper.ui.item.ViewAadharCardRoute(
                    aadharCardId = aadharId,
                    navigateBack = { navController.popBackStack() },
                    onEditClick = { id -> navController.navigate("add_item?category=5&itemId=$id") }
            )
        }
        composable(
                route = CardKeeperDestinations.VIEW_PAN_CARD_ROUTE,
                arguments = listOf(navArgument("panCardId") { type = NavType.IntType })
        ) { backStackEntry ->
            val panCardId = backStackEntry.arguments?.getInt("panCardId") ?: 0
            com.impactflowlabs.cardkeeper.ui.item.ViewPanCardRoute(
                    panCardId = panCardId,
                    navigateBack = { navController.popBackStack() },
                    onEditClick = { id -> navController.navigate("add_item?category=7&itemId=$id") }
            )
        }
        composable(
                route = CardKeeperDestinations.VIEW_GIFT_CARD_ROUTE,
                arguments = listOf(navArgument("giftCardId") { type = NavType.IntType })
        ) { backStackEntry ->
            val giftCardId = backStackEntry.arguments?.getInt("giftCardId") ?: 0
            com.impactflowlabs.cardkeeper.ui.item.ViewGiftCardRoute(
                    giftCardId = giftCardId,
                    navigateBack = { navController.popBackStack() },
                    onEdit = { id -> navController.navigate("add_item?category=6&itemId=$id") }
            )
        }
        composable(
                route = CardKeeperDestinations.VIEW_REWARDS_ROUTE,
                arguments = listOf(navArgument("accountId") { type = NavType.IntType })
        ) { backStackEntry ->
            val accountId = backStackEntry.arguments?.getInt("accountId") ?: 0
            com.impactflowlabs.cardkeeper.ui.item.ViewRewardsRoute(
                    itemId = accountId,
                    navigateBack = { navController.popBackStack() },
                    onEditClick = { id -> navController.navigate("add_item?category=3&itemId=$id") }
            )
        }
        composable(
                route = "view_insurance/{cardId}",
                arguments = listOf(navArgument("cardId") { type = NavType.IntType })
        ) { backStackEntry ->
            val cardId = backStackEntry.arguments?.getInt("cardId") ?: 0
            com.impactflowlabs.cardkeeper.ui.item.ViewInsuranceCardRoute(
                    cardId = cardId,
                    navigateBack = { navController.popBackStack() },
                    onEdit = { id -> navController.navigate("add_item?category=8&itemId=$id") }
            )
        }
        composable(
                route = CardKeeperDestinations.VIEW_CUSTOM_CARD_ROUTE,
                arguments = listOf(navArgument("customCardId") { type = NavType.IntType })
        ) { backStackEntry ->
            val customCardId = backStackEntry.arguments?.getInt("customCardId") ?: 0
            com.impactflowlabs.cardkeeper.ui.item.ViewCustomCardRoute(
                    customCardId = customCardId,
                    navigateBack = { navController.popBackStack() },
                    onEdit = { id ->
                        navController.navigate("add_item?category=9&itemId=$id&initialType=customcard")
                    }
            )
        }
        composable(
                route = CardKeeperDestinations.VIEW_DOCUMENT_ROUTE,
                arguments = listOf(navArgument("recordId") { type = NavType.StringType })
        ) { backStackEntry ->
            val recordId = backStackEntry.arguments?.getString("recordId").orEmpty()
            com.impactflowlabs.cardkeeper.ui.document.ViewDocumentRoute(
                    recordId = recordId,
                    navigateBack = { navController.popBackStack() }
            )
        }
    }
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
