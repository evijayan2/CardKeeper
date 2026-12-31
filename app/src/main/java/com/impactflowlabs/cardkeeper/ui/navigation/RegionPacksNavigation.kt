package com.impactflowlabs.cardkeeper.ui.navigation

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.R
import com.impactflowlabs.cardkeeper.monetization.ProTrigger
import com.impactflowlabs.cardkeeper.ui.settings.PasswordDialog
import com.impactflowlabs.cardkeeper.ui.settings.RegionPacksRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Region packs destination, including the backup-before-disable flow. */
internal fun NavGraphBuilder.regionPacksDestination(
    navController: NavHostController,
    onProUpsell: (ProTrigger) -> Unit
) {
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
                        context.getString(R.string.ui_backup_canceled_pack_not_disabled),
                        Toast.LENGTH_SHORT
                    ).show()
                }
                pendingBackupPassword.clear()
                return@rememberLauncherForActivityResult
            }
            val (_, onVerified) = request
            scope.launch {
                try {
                    Toast.makeText(context, context.getString(R.string.ui_backing_up_before_disable), Toast.LENGTH_SHORT).show()
                    val app = context.applicationContext as CardKeeperApplication
                    // Full v1 backup includes legacy repositories plus non-legacy dynamic records,
                    // so a backup-before-disable can restore every card in the app.
                    val result = app.container.backupManager.exportData(password, uri)
                    val nonEmpty = result.isSuccess &&
                        withContext(Dispatchers.IO) { isBackupOutputNonEmpty(context, uri) }
                    if (nonEmpty) {
                        Toast.makeText(context, context.getString(R.string.ui_backup_verified_disabling), Toast.LENGTH_LONG).show()
                        onVerified()
                    } else {
                        val reason = if (result.isSuccess) {
                            context.getString(R.string.ui_backup_file_empty)
                        } else {
                            userFacingBackupError(
                                result.exceptionOrNull(),
                                context.getString(R.string.ui_backup_not_created)
                            )
                        }
                        Toast.makeText(
                            context,
                            context.getString(R.string.ui_backup_failed_pack_not_disabled, reason),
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
                PasswordDialog(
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

        RegionPacksRoute(
            navigateBack = { navController.popBackStack() },
            onRequestBackupAndDisable = { packId, onVerified ->
                pendingBackupRequest.value = packId to onVerified
            },
            onRequestProUpgrade = { trigger -> onProUpsell(trigger) }
        )
    }
}
