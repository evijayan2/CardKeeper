package com.impactflowlabs.cardkeeper.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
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

/** Small country pill under the tile label, e.g. "🇺🇸 US". */
@Composable
internal fun AddSheetRegionTag(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(9999.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
        )
    }
}

/**
 * Region chips for [AddItemSheet]: All, Global and the enabled country packs (flag + code).
 * Chips wrap onto more lines, so every pack is visible without scrolling and the sheet
 * stays short when one country is selected.
 *
 * Uses a small custom [Layout] instead of FlowRow: the shared module and the app compile
 * against different Compose Foundation versions, and FlowRow's signature differs between
 * them (NoSuchMethodError at runtime).
 */
@Composable
internal fun AddSheetRegionChips(
    choices: List<AddSheetPackChoice>,
    selectedPackId: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val chips = remember(choices) { regionChips(choices) }
    Layout(
        modifier = modifier,
        content = {
            chips.forEach { chip ->
                FilterChip(
                    selected = chip.packId == selectedPackId,
                    onClick = { onSelect(chip.packId) },
                    label = {
                        Text(
                            text = chip.label,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }
    ) { measurables, constraints ->
        val spacing = 8.dp.roundToPx()
        val maxWidth = constraints.maxWidth
        val placeables = measurables.map { it.measure(Constraints(maxWidth = maxWidth)) }
        val xs = IntArray(placeables.size)
        val ys = IntArray(placeables.size)
        var x = 0
        var y = 0
        var rowHeight = 0
        placeables.forEachIndexed { index, placeable ->
            if (x > 0 && x + placeable.width > maxWidth) {
                x = 0
                y += rowHeight + spacing
                rowHeight = 0
            }
            xs[index] = x
            ys[index] = y
            x += placeable.width + spacing
            rowHeight = maxOf(rowHeight, placeable.height)
        }
        val totalHeight = if (placeables.isEmpty()) 0 else y + rowHeight
        layout(maxWidth, totalHeight.coerceAtMost(constraints.maxHeight)) {
            placeables.forEachIndexed { index, placeable ->
                placeable.place(xs[index], ys[index])
            }
        }
    }
}
