package com.impactflowlabs.cardkeeper.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private const val GLOBE = "\uD83C\uDF10"

private data class RegionChip(
    val packId: String?,
    val label: String
)

private fun regionChips(choices: List<AddSheetPackChoice>): List<RegionChip> =
    listOf(RegionChip(null, "$GLOBE All"), RegionChip("global", "$GLOBE Global")) +
        choices.map { choice ->
            val flag = countryFlagEmoji(choice.countryCode)
            RegionChip(choice.packId, if (flag.isEmpty()) choice.code else "$flag ${choice.code}")
        }

/**
 * Region chips for [AddItemSheet]: All, Global and the enabled country packs (flag + code).
 * Chips wrap onto more lines, so every pack is visible without scrolling and the sheet
 * stays short when one country is selected.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AddSheetRegionChips(
    choices: List<AddSheetPackChoice>,
    selectedPackId: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val chips = remember(choices) { regionChips(choices) }
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        chips.forEach { chip ->
            FilterChip(
                selected = chip.packId == selectedPackId,
                onClick = { onSelect(chip.packId) },
                label = { Text(chip.label) }
            )
        }
    }
}
