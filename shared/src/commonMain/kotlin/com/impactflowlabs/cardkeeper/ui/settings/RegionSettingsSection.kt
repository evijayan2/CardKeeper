package com.impactflowlabs.cardkeeper.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.impactflowlabs.cardkeeper.pack.DisablePackDecision
import com.impactflowlabs.cardkeeper.pack.PackIndexEntry
import com.impactflowlabs.cardkeeper.util.formatDocumentTypeLabel

/**
 * Region Packs settings list with immutable `global` pack and regional toggles.
 * When [onPreviewPack] is supplied, tapping an inactive regional pack's label opens its preview.
 */
@Composable
fun RegionSettingsSection(
    packs: List<PackIndexEntry>,
    enabledPackIds: Set<String>,
    localeTag: String = "en",
    suggestedPackId: String? = null,
    onTogglePack: (packId: String, enable: Boolean) -> Unit,
    onPreviewPack: ((packId: String) -> Unit)? = null,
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
            val canPreview = !isGlobal && !isEnabled && onPreviewPack != null
            val subtitle = when {
                isGlobal -> "Always enabled"
                pack.packId == suggestedPackId && !isEnabled && canPreview ->
                    "Suggested for your device · Tap to preview"
                pack.packId == suggestedPackId && !isEnabled -> "Suggested for your device"
                canPreview -> "Version ${pack.version} · Tap to preview"
                else -> "Version ${pack.version}"
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .then(
                            if (canPreview) {
                                Modifier.clickable(
                                    role = Role.Button,
                                    onClickLabel = "Preview ${pack.localizedDisplayName(localeTag)}"
                                ) { onPreviewPack?.invoke(pack.packId) }
                            } else {
                                Modifier
                            }
                        )
                        .padding(end = 12.dp, top = 4.dp, bottom = 4.dp)
                ) {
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
 * Actions are stacked full-width so long region names never squeeze or wrap the buttons.
 */
@Composable
fun DisablePackConfirmationDialog(
    regionDisplayName: String,
    decision: DisablePackDecision.RequiresConfirmation,
    onBackupAndDisable: () -> Unit,
    onDeleteWithoutBackup: () -> Unit,
    onCancel: () -> Unit
) {
    val baseName = regionDisplayName.removeSuffix(" Pack").trim().ifBlank { regionDisplayName }
    Dialog(onDismissRequest = onCancel) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Disable $baseName Pack?",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    val count = decision.documentCount
                    Text(
                        text = "This region has $count saved ${if (count == 1) "card" else "cards"}. " +
                            "Disabling removes ${if (count == 1) "it" else "them"} from this device permanently.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (decision.typeBreakdown.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                decision.typeBreakdown.forEach { (qualifiedId, typeCount) ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = formatDocumentTypeLabel(qualifiedId),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = typeCount.toString(),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Button(
                    onClick = onBackupAndDisable,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Backup $baseName & Disable", textAlign = TextAlign.Center)
                }
                OutlinedButton(
                    onClick = onDeleteWithoutBackup,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Delete Without Backup", textAlign = TextAlign.Center)
                }
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        }
    }
}

