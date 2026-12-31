package com.impactflowlabs.cardkeeper.ui.export

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.monetization.EntitlementPolicy
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.choose_regions
import kards.shared.generated.resources.counts_every_card
import kards.shared.generated.resources.misc_cancel
import kards.shared.generated.resources.misc_card_count_many
import kards.shared.generated.resources.misc_card_count_one
import kards.shared.generated.resources.misc_continue
import kards.shared.generated.resources.misc_export_selected_regions
import kards.shared.generated.resources.misc_free_one_region
import kards.shared.generated.resources.misc_multi_region_pro
import kards.shared.generated.resources.misc_unlock_kards_pro
import org.jetbrains.compose.resources.stringResource

/** One selectable region row in the encrypted `.kards` v2 export picker. */
data class ExportRegionOption(
    val packId: String,
    val label: String,
    val documentCount: Int
)

/**
 * Minimal selective multi-region export picker (KARDS-304). Defaults to regions with data.
 * Free users need Pro to confirm 2+ regions; the picker offers an "Unlock Pro" action.
 */
@Composable
fun RegionExportPickerDialog(
    regions: List<ExportRegionOption>,
    isProUser: Boolean,
    onDismiss: () -> Unit,
    onRequestProUpgrade: () -> Unit,
    onConfirm: (Set<String>) -> Unit
) {
    // Only regions with saved cards are selectable; regions with documentCount == 0 are
    // not displayed at all, so a user can never pick a region with nothing to export.
    val regionsWithData = regions.filter { it.documentCount > 0 }
    val defaultSelection = remember(regionsWithData) {
        val withData = regionsWithData.map { it.packId }.toSet()
        if (withData.isNotEmpty()) {
            withData
        } else {
            emptySet<String>()
        }
    }
    var selected by remember(regionsWithData) { mutableStateOf(defaultSelection) }
    val requiresPro = !EntitlementPolicy.canExportRegions(isProUser, selected)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.misc_export_selected_regions)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(Res.string.choose_regions),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(Res.string.counts_every_card),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                regionsWithData.forEach { region ->
                    val checked = region.packId in selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selected = if (checked) selected - region.packId else selected + region.packId
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { nowChecked ->
                                selected = if (nowChecked) {
                                    selected + region.packId
                                } else {
                                    selected - region.packId
                                }
                            }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(region.label, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = if (region.documentCount == 1) {
                                    stringResource(Res.string.misc_card_count_one, region.documentCount)
                                } else {
                                    stringResource(Res.string.misc_card_count_many, region.documentCount)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (!isProUser) {
                    Text(
                        text = if (requiresPro) {
                            stringResource(Res.string.misc_multi_region_pro)
                        } else {
                            stringResource(Res.string.misc_free_one_region)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (requiresPro) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        },
        confirmButton = {
            if (requiresPro) {
                Button(
                    onClick = {
                        onDismiss()
                        onRequestProUpgrade()
                    }
                ) {
                    Text(stringResource(Res.string.misc_unlock_kards_pro))
                }
            } else {
                Button(
                    onClick = { onConfirm(selected) },
                    enabled = selected.isNotEmpty()
                ) {
                    Text(stringResource(Res.string.misc_continue))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.misc_cancel)) }
        }
    )
}
