package com.impactflowlabs.cardkeeper.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.pack.DisablePackDecision
import com.impactflowlabs.cardkeeper.pack.PackIndexEntry

/**
 * Region Packs settings list with immutable `global` pack and regional toggles.
 */
@Composable
fun RegionSettingsSection(
    packs: List<PackIndexEntry>,
    enabledPackIds: Set<String>,
    localeTag: String = "en",
    suggestedPackId: String? = null,
    onTogglePack: (packId: String, enable: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Region Packs",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        packs.forEach { pack ->
            val isGlobal = pack.packId == "global"
            val isEnabled = isGlobal || pack.packId in enabledPackIds
            val subtitle = when {
                isGlobal -> "Always enabled"
                pack.packId == suggestedPackId && !isEnabled -> "Suggested for your device"
                else -> "Version ${pack.version}"
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = pack.localizedDisplayName(localeTag),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = isEnabled,
                    enabled = !isGlobal,
                    onCheckedChange = { checked -> onTogglePack(pack.packId, checked) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                        checkedBorderColor = MaterialTheme.colorScheme.primary,
                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                        uncheckedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        disabledCheckedThumbColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                        disabledCheckedTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                        disabledCheckedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    )
                )
            }
        }
    }
}

/**
 * Confirmation dialog for disabling a Region Pack that currently holds saved documents.
 */
@Composable
fun DisablePackConfirmationDialog(
    regionDisplayName: String,
    decision: DisablePackDecision.RequiresConfirmation,
    onBackupAndDisable: () -> Unit,
    onDeleteWithoutBackup: () -> Unit,
    onCancel: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Disable $regionDisplayName Pack?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "This region contains ${decision.documentCount} saved document(s). " +
                        "Disabling will permanently remove them from this device."
                )
                decision.typeBreakdown.forEach { (qualifiedId, count) ->
                    val label = qualifiedId.substringAfter(':').replace('_', ' ')
                    Text("• $label: $count", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = onBackupAndDisable) {
                Text("Backup $regionDisplayName & Disable")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = onDeleteWithoutBackup,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete Without Backup")
                }
                TextButton(onClick = onCancel) {
                    Text("Cancel")
                }
            }
        }
    )
}
