package com.impactflowlabs.cardkeeper.ui.navigation

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.R
import com.impactflowlabs.cardkeeper.monetization.ProTrigger
import com.impactflowlabs.cardkeeper.pack.SharedPrefsRegionPackPreferences
import com.impactflowlabs.cardkeeper.ui.settings.PasswordDialog
import com.impactflowlabs.cardkeeper.ui.settings.SettingsRoute
import com.impactflowlabs.cardkeeper.ui.settings.regionExportPaywallTrigger
import kotlinx.coroutines.launch

/**
 * Settings destination: backup export/import launchers, password prompts, and the
 * enable-region-packs prompt shown after a restore.
 */
internal fun NavGraphBuilder.settingsDestination(
    navController: NavHostController,
    onProUpsell: (ProTrigger) -> Unit
) {
    composable(route = CardKeeperDestinations.SETTINGS_ROUTE) {
        val settingsViewModel: com.impactflowlabs.cardkeeper.ui.viewmodel.SettingsViewModel =
            androidx.lifecycle.viewmodel.compose.viewModel(
                factory = com.impactflowlabs.cardkeeper.ui.viewmodel.AppViewModelProvider.Factory
            )
        val context = LocalContext.current
        val scope = rememberCoroutineScope()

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
        val packPrefs = remember(context) { SharedPrefsRegionPackPreferences(context) }

        val exportLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/zip")
        ) { uri ->
            val password = currentPassword.take()
            if (uri == null || password == null) {
                return@rememberLauncherForActivityResult
            }
            scope.launch {
                try {
                    Toast.makeText(context, context.getString(R.string.ui_backing_up), Toast.LENGTH_SHORT).show()
                    val app = context.applicationContext as CardKeeperApplication
                    val result = app.container.backupManager.exportData(password, uri)
                    if (result.isSuccess) {
                        Toast.makeText(context, context.getString(R.string.ui_backup_successful), Toast.LENGTH_LONG).show()
                    } else {
                        val reason = userFacingBackupError(
                            result.exceptionOrNull(),
                            context.getString(R.string.ui_backup_failed_generic)
                        )
                        Toast.makeText(context, context.getString(R.string.ui_backup_failed_format, reason), Toast.LENGTH_LONG).show()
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
                    Toast.makeText(context, context.getString(R.string.ui_backing_up_regions), Toast.LENGTH_SHORT).show()
                    val app = context.applicationContext as CardKeeperApplication
                    val result = app.container.backupManager.exportDataV2(password, uri, selectedPackIds)
                    if (result.isSuccess) {
                        Toast.makeText(context, context.getString(R.string.ui_backup_successful), Toast.LENGTH_LONG).show()
                    } else {
                        val reason = userFacingBackupError(
                            result.exceptionOrNull(),
                            context.getString(R.string.ui_backup_failed_generic)
                        )
                        Toast.makeText(context, context.getString(R.string.ui_backup_failed_format, reason), Toast.LENGTH_LONG).show()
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
            PasswordDialog(
                isExport = false,
                externalError = importErrorMessage.value,
                onDismiss = {
                    pendingImportUri.value = null
                    importErrorMessage.value = null
                },
                onConfirm = { password ->
                    importErrorMessage.value = null
                    scope.launch {
                        Toast.makeText(context, context.getString(R.string.ui_restoring), Toast.LENGTH_SHORT).show()
                        val app = context.applicationContext as CardKeeperApplication
                        val result = app.container.backupManager.importData(password, inputUri)
                        result.fold(
                            onSuccess = { importedRegionPackIds ->
                                pendingImportUri.value = null
                                importErrorMessage.value = null
                                Toast.makeText(context, context.getString(R.string.ui_restore_successful), Toast.LENGTH_LONG).show()
                                val disabledPacks = (importedRegionPackIds - packPrefs.getEnabledPackIds()).sorted()
                                if (disabledPacks.isNotEmpty()) {
                                    pendingRegionPacksToEnable.value = disabledPacks
                                }
                            },
                            onFailure = { error ->
                                val msg = userFacingBackupError(
                                    error,
                                    context.getString(R.string.ui_restore_failed_generic)
                                )
                                importErrorMessage.value = msg
                                Toast.makeText(context, context.getString(R.string.ui_restore_failed_format, msg), Toast.LENGTH_LONG).show()
                            }
                        )
                    }
                }
            )
        }

        if (pendingRegionPacksToEnable.value.isNotEmpty()) {
            RestorePackPrompt(
                packsToPrompt = pendingRegionPacksToEnable.value,
                context = context,
                packPrefs = packPrefs,
                onFinished = { pendingRegionPacksToEnable.value = emptyList() },
                onBlocked = { onProUpsell(ProTrigger.SECOND_REGION_PACK) }
            )
        }

        SettingsRoute(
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
                val paywallTrigger = regionExportPaywallTrigger(
                    selectedPackIds,
                    app.container.entitlementManager
                )
                if (paywallTrigger != null) {
                    onProUpsell(paywallTrigger)
                } else {
                    app.isExternalActionActive = true
                    pendingV2ExportPassword.store(password)
                    pendingV2ExportPacks.value = selectedPackIds
                    exportSelectedRegionsLauncher.launch(backupFileName("kards_backup_v2"))
                }
            },
            onRequestProUpgrade = { trigger -> onProUpsell(trigger) },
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
}
