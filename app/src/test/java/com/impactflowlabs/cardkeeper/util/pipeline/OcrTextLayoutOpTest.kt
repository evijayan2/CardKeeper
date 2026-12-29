package com.impactflowlabs.cardkeeper.util.pipeline

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.util.pipeline.OcrTextLayoutOp.RawBlock
import com.impactflowlabs.cardkeeper.util.pipeline.OcrTextLayoutOp.RawLine
import org.junit.jupiter.api.Test

class OcrTextLayoutOpTest {

    @Test
    fun `flattenBlocks keeps multi-column blocks unmerged even when Y coordinates overlap`() {
        val leftBlock = RawBlock(
            top = 100,
            left = 20,
            lines = listOf(
                RawLine("560099", left = 20, top = 130, right = 120, bottom = 150),
                RawLine("REGIONAL LINE 1", left = 20, top = 100, right = 260, bottom = 120)
            )
        )
        val rightBlock = RawBlock(
            top = 100,
            left = 360,
            lines = listOf(
                RawLine("Address: W/O: Sample Guardian,", left = 360, top = 100, right = 720, bottom = 120),
                RawLine("   ", left = 360, top = 125, right = 380, bottom = 128),
                RawLine("Area/Locality/Sector:", left = 360, top = 130, right = 660, bottom = 150),
                RawLine("560099", left = 360, top = 190, right = 460, bottom = 210),
                RawLine("Sample State, PinCode:", left = 360, top = 160, right = 660, bottom = 180)
            )
        )

        val result = OcrTextLayoutOp.flattenBlocks(listOf(rightBlock, leftBlock))

        assertThat(result.map { it.text }).containsExactly(
            "REGIONAL LINE 1",
            "560099",
            "Address: W/O: Sample Guardian,",
            "Area/Locality/Sector:",
            "Sample State, PinCode:",
            "560099"
        ).inOrder()
    }

    @Test
    fun `flattenBlocks orders blocks top to bottom before left to right`() {
        val footerBlock = RawBlock(
            top = 300,
            left = 20,
            lines = listOf(RawLine(" 1947 ", left = 20, top = 300, right = 120, bottom = 320))
        )
        val headerBlock = RawBlock(
            top = 20,
            left = 200,
            lines = listOf(RawLine("Header", left = 200, top = 20, right = 400, bottom = 40))
        )

        val result = OcrTextLayoutOp.flattenBlocks(listOf(footerBlock, headerBlock))

        assertThat(result.map { it.text })
            .containsExactly("Header", "1947")
            .inOrder()
    }
}
