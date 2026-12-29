package com.impactflowlabs.cardkeeper.util.pipeline

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.pipeline.OcrLineBox
import com.impactflowlabs.cardkeeper.pipeline.UnsupportedPipelineException
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class PositionFilterOpTest {

    @Test
    fun `filterBlockBoxes preserves unmerged column order while slicing by vertical region`() {
        val blockBoxes = listOf(
            // Left column (upper)
            OcrLineBox("LEFT UPPER", left = 20, top = 100, right = 220, bottom = 120),
            // Right column (upper + lower)
            OcrLineBox("RIGHT UPPER", left = 360, top = 100, right = 600, bottom = 120),
            OcrLineBox("RIGHT LOWER", left = 360, top = 760, right = 600, bottom = 780)
        )

        val upper = PositionFilterOp.filterBlockBoxes(blockBoxes, bitmapHeight = 1000, region = "upper_portion")
        assertThat(upper.map { it.text }).containsExactly("LEFT UPPER", "RIGHT UPPER").inOrder()

        val lower = PositionFilterOp.filterBlockBoxes(blockBoxes, bitmapHeight = 1000, region = "lower_portion")
        assertThat(lower.map { it.text }).containsExactly("RIGHT LOWER")

        val anywhere = PositionFilterOp.filterBlockBoxes(blockBoxes, bitmapHeight = 1000, region = "anywhere")
        assertThat(anywhere.map { it.text }).containsExactly("LEFT UPPER", "RIGHT UPPER", "RIGHT LOWER").inOrder()
    }

    @Test
    fun `filterBlockBoxes falls back to all blocks when slice is empty and fails closed on invalid region`() {
        val blockBoxes = listOf(
            OcrLineBox("ONLY TOP", left = 20, top = 40, right = 200, bottom = 60)
        )
        assertThat(PositionFilterOp.filterBlockBoxes(blockBoxes, bitmapHeight = 1000, region = "lower_portion"))
            .containsExactlyElementsIn(blockBoxes)

        assertThrows<UnsupportedPipelineException> {
            PositionFilterOp.filterBlockBoxes(blockBoxes, bitmapHeight = 1000, region = "middle_band")
        }
    }

    @Test
    fun `matchesRegion handles exact boundary ratios consistently`() {
        assertThat(PositionFilterOp.matchesRegion(0.65f, "upper_portion")).isTrue()
        assertThat(PositionFilterOp.matchesRegion(0.651f, "upper_portion")).isFalse()
        assertThat(PositionFilterOp.matchesRegion(0.45f, "lower_portion")).isTrue()
        assertThat(PositionFilterOp.matchesRegion(0.449f, "lower_portion")).isFalse()
    }
}
