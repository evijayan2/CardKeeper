package com.impactflowlabs.cardkeeper.ui.navigation

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.monetization.ProTrigger
import com.impactflowlabs.cardkeeper.pack.RegionPackParser
import com.impactflowlabs.cardkeeper.util.findFragmentActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CardKeeperDestinations {
    const val HOME_ROUTE = "home?tab={tab}"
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
                        navigateToSearch = {
                            navController.navigate(CardKeeperDestinations.SEARCH_ROUTE)
                        },
                        navigateToSettings = {
                            navController.navigate(CardKeeperDestinations.SETTINGS_ROUTE)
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
                        snackbarHostState = snackbarHostState
                )
            }
        }
        composable(route = CardKeeperDestinations.SEARCH_ROUTE) {
            val searchViewModel: com.impactflowlabs.cardkeeper.ui.viewmodel.SearchViewModel = androidx.lifecycle.viewmodel.compose.viewModel(factory = com.impactflowlabs.cardkeeper.ui.viewmodel.AppViewModelProvider.Factory)
            com.impactflowlabs.cardkeeper.ui.search.SearchRoute(
                    onNavigateBack = { 
                    navController.popBackStack()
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
            
            // Passwords live in zeroable holders and are cleared when consumed or on dispose.
            val currentPassword = remember { EphemeralPassword() }
            val pendingV2ExportPassword = remember { EphemeralPassword() }
            DisposableEffect(Unit) {
                onDispose {
                    currentPassword.clear()
                    pendingV2ExportPassword.clear()
                }
            }
            // State to hold selected backup file while prompting for import password
            val pendingImportUri = remember { mutableStateOf<android.net.Uri?>(null) }
            val importErrorMessage = remember { mutableStateOf<String?>(null) }
            val pendingRegionPacksToEnable = remember { mutableStateOf<List<String>>(emptyList()) }
            val pendingV2ExportPacks = remember { mutableStateOf<Set<String>?>(null) }
            val packPrefs = remember(context) {
                com.impactflowlabs.cardkeeper.pack.SharedPrefsRegionPackPreferences(context)
            }

            val exportLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/zip")
            ) { uri ->
                val password = currentPassword.take()
                if (uri == null || password == null) {
                    return@rememberLauncherForActivityResult
                }
                scope.launch {
                    try {
                        Toast.makeText(context, "Backing up...", Toast.LENGTH_SHORT).show()
                        val app = context.applicationContext as CardKeeperApplication
                        val result = app.container.backupManager.exportData(password, uri)
                        if (result.isSuccess) {
                            Toast.makeText(context, "Backup Successful!", Toast.LENGTH_LONG).show()
                        } else {
                            val reason = userFacingBackupError(
                                result.exceptionOrNull(),
                                "Backup failed. Check free storage and try again."
                            )
                            Toast.makeText(context, "Backup Failed: $reason", Toast.LENGTH_LONG).show()
                        }
                    } finally {
                        currentPassword.clear()
                    }
                }
            }

            val exportSelectedRegionsLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/zip")
            ) { uri ->
                val password = pendingV2ExportPassword.take()
                val selectedPackIds = pendingV2ExportPacks.value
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
                            val reason = userFacingBackupError(
                                result.exceptionOrNull(),
                                "Backup failed. Check free storage and try again."
                            )
                            Toast.makeText(context, "Backup Failed: $reason", Toast.LENGTH_LONG).show()
                        }
                    } finally {
                        pendingV2ExportPassword.clear()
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
                                    val msg = userFacingBackupError(
                                        error,
                                        "Restore failed. Check the file and password, then try again."
                                    )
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
                // Wait for localized names so the dialog never flashes raw pack IDs.
                val packNamesById by produceState<Map<String, String>?>(
                    initialValue = null,
                    context,
                    packsToPrompt
                ) {
                    value = withContext(Dispatchers.IO) {
                        loadPackDisplayNames(context, packsToPrompt)
                    }
                }
                val resolvedNames = packNamesById
                if (resolvedNames != null) {
                    val packNames = packsToPrompt.joinToString(", ") { packId ->
                        resolvedNames[packId] ?: packId.uppercase()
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
            }

            com.impactflowlabs.cardkeeper.ui.settings.SettingsRoute(
                navigateBack = { navController.popBackStack() },
                viewModel = settingsViewModel,
                onExport = { password ->
                    currentPassword.store(password)
                    val app = context.applicationContext as CardKeeperApplication
                    app.isExternalActionActive = true
                    exportLauncher.launch(backupFileName("kards_backup"))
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
                        pendingV2ExportPassword.store(password)
                        pendingV2ExportPacks.value = selectedPackIds
                        exportSelectedRegionsLauncher.launch(backupFileName("kards_backup_v2"))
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
            val pendingBackupPassword = remember { EphemeralPassword() }
            var awaitingBackupUri by remember { mutableStateOf(false) }
            DisposableEffect(Unit) {
                onDispose { pendingBackupPassword.clear() }
            }

            val regionBackupLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/zip")
            ) { uri ->
                val request = pendingBackupRequest.value
                val password = pendingBackupPassword.take()
                // Clear the request before the export coroutine starts so the password dialog
                // cannot render again while the backup is being written.
                pendingBackupRequest.value = null
                awaitingBackupUri = false
                if (uri == null || request == null || password == null) {
                    if (uri == null && request != null) {
                        Toast.makeText(
                            context,
                            "Backup canceled. Region pack was not disabled.",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    pendingBackupPassword.clear()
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
                        val nonEmpty = result.isSuccess &&
                            withContext(Dispatchers.IO) { isBackupOutputNonEmpty(context, uri) }
                        if (nonEmpty) {
                            Toast.makeText(context, "Backup verified. Disabling region pack.", Toast.LENGTH_LONG).show()
                            onVerified()
                        } else {
                            val reason = if (result.isSuccess) {
                                "backup file was empty"
                            } else {
                                userFacingBackupError(
                                    result.exceptionOrNull(),
                                    "backup could not be created"
                                )
                            }
                            Toast.makeText(
                                context,
                                "Backup failed ($reason). Region pack was not disabled.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    } finally {
                        pendingBackupRequest.value = null
                        pendingBackupPassword.clear()
                        awaitingBackupUri = false
                    }
                }
            }

            pendingBackupRequest.value?.let { (packId, _) ->
                if (!awaitingBackupUri) {
                    com.impactflowlabs.cardkeeper.ui.settings.PasswordDialog(
                        isExport = true,
                        onDismiss = {
                            pendingBackupRequest.value = null
                            pendingBackupPassword.clear()
                            awaitingBackupUri = false
                        },
                        onConfirm = { password ->
                            pendingBackupPassword.store(password)
                            awaitingBackupUri = true
                            val app = context.applicationContext as CardKeeperApplication
                            app.isExternalActionActive = true
                            regionBackupLauncher.launch(backupFileName("kards_backup_$packId"))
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

private fun backupFileName(prefix: String): String {
    val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
    return "${prefix}_$timestamp.zip"
}

private val USER_SAFE_BACKUP_MESSAGES = setOf(
    "Incorrect backup password or corrupted backup file.",
    "Cannot open file stream",
    "Cannot open output file stream",
    "Backup passphrase must not be empty",
    "Input is not a valid .kards v2 archive",
    "Backup contains an unknown region pack.",
    "Backup contains invalid document field data.",
    "Backup contains an invalid document schema snapshot.",
    "Backup archive exceeds the maximum allowed size.",
    "Backup metadata entry exceeds the maximum allowed size.",
    "Backup image entry exceeds the maximum allowed size.",
    "Invalid Backup: Missing data.json",
    "Invalid backup file (too short)",
    "Unable to resolve an image for backup",
    "An image file is missing from backup",
    "Unable to decrypt an image for backup",
    "Duplicate image name in backup",
    "Unable to resolve a document image for backup",
    "A document image file is missing from backup",
    "Duplicate document image name in backup",
    "Unable to decrypt a document image for backup"
)

/** Maps unexpected backup exceptions to user-safe copy so internals never reach the UI. */
internal fun userFacingBackupError(error: Throwable?, fallback: String): String {
    val message = error?.message?.trim().orEmpty()
    return if (message in USER_SAFE_BACKUP_MESSAGES) message else fallback
}

/** Resolves localized pack names from the bundled index instead of hardcoded per-pack labels. */
internal fun loadPackDisplayNames(context: Context, packIds: List<String>): Map<String, String> =
    runCatching {
        val raw = context.assets.open("packs/pack-index.json").bufferedReader().use { it.readText() }
        val localeTag = Locale.getDefault().toLanguageTag()
        RegionPackParser.parseIndex(raw).packs
            .filter { it.packId in packIds }
            .associate { it.packId to it.localizedDisplayName(localeTag) }
    }.getOrDefault(emptyMap())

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
