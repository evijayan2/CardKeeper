package com.impactflowlabs.cardkeeper.ui.navigation

import android.content.Context
import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.res.stringResource
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.R
import com.impactflowlabs.cardkeeper.pack.SharedPrefsRegionPackPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Asks whether to enable the region packs referenced by a restored backup. Localized pack names
 * load before the dialog renders so raw pack IDs never flash on screen.
 */
@Composable
internal fun RestorePackPrompt(
    packsToPrompt: List<String>,
    context: Context,
    packPrefs: SharedPrefsRegionPackPreferences,
    onFinished: () -> Unit,
    onBlocked: () -> Unit
) {
    val packNamesById by produceState<Map<String, String>?>(
        initialValue = null,
        context,
        packsToPrompt
    ) {
        value = withContext(Dispatchers.IO) {
            loadPackDisplayNames(context, packsToPrompt)
        }
    }
    val resolvedNames = packNamesById ?: return
    val packNames = packsToPrompt.joinToString(", ") { packId ->
        resolvedNames[packId] ?: packId.uppercase()
    }
    val isSingle = packsToPrompt.size == 1
    AlertDialog(
        onDismissRequest = onFinished,
        title = { Text(stringResource(R.string.ui_enable_region_packs_q)) },
        text = {
            Text(
                stringResource(
                    if (isSingle) R.string.ui_enable_region_packs_message_single
                    else R.string.ui_enable_region_packs_message_plural,
                    packNames
                )
            )
        },
        confirmButton = {
            TextButton(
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
                    onFinished()
                    if (blockedCount > 0) {
                        Toast.makeText(
                            context,
                            context.getString(R.string.ui_upgrade_pro_more_packs),
                            Toast.LENGTH_LONG
                        ).show()
                        onBlocked()
                    } else {
                        Toast.makeText(context, context.getString(R.string.ui_enabled_pack_names, packNames), Toast.LENGTH_SHORT).show()
                    }
                }
            ) {
                Text(stringResource(R.string.ui_enable))
            }
        },
        dismissButton = {
            TextButton(onClick = onFinished) {
                Text(stringResource(R.string.ui_not_now))
            }
        }
    )
}
