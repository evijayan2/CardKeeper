package com.impactflowlabs.cardkeeper.util.pipeline

import android.graphics.Rect
import com.google.mlkit.vision.text.Text
import com.impactflowlabs.cardkeeper.pipeline.OcrLineBox
import kotlin.math.abs

/**
 * Normalizes ML Kit [Text] into visual reading order (top-to-bottom, left-to-right),
 * coalescing lines that share a horizontal band. ML Kit may split a single printed row
 * into multiple blocks and emit them out of visual order; this operation is purely
 * layout-level and contains no card-type-specific logic.
 */
object OcrTextLayoutOp {

    private data class PositionedLine(val text: String, val box: Rect?)

    fun orderedLines(fullText: Text): List<String> =
        orderedLineBoxes(fullText).map { it.text }

    fun orderedLines(lines: List<Text.Line>): List<String> =
        orderedLineBoxes(lines).map { it.text }

    fun orderedLineBoxes(fullText: Text): List<OcrLineBox> =
        mergeRows(fullText.textBlocks.flatMap { it.lines })

    fun orderedLineBoxes(lines: List<Text.Line>): List<OcrLineBox> =
        mergeRows(lines)

    internal data class RawLine(
        val text: String,
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int,
        val centerY: Float = (top + bottom) * 0.5f
    )

    internal data class RawBlock(
        val top: Int,
        val left: Int,
        val lines: List<RawLine>
    )

    fun orderedBlockLines(fullText: Text): List<String> =
        orderedBlockLineBoxes(fullText).map { it.text }

    /**
     * Preserves ML Kit [Text.TextBlock] boundaries without merging lines across separate blocks,
     * ordering blocks top-to-bottom (tie-broken left-to-right) and lines inside each block in
     * vertical reading order. Prevents cross-column interleaving on multi-column layouts.
     */
    fun orderedBlockLineBoxes(fullText: Text): List<OcrLineBox> =
        flattenBlocks(
            fullText.textBlocks.map { block ->
                val blockBox = block.boundingBox
                RawBlock(
                    top = blockBox?.top ?: 0,
                    left = blockBox?.left ?: 0,
                    lines = block.lines.map { line ->
                        val box = line.boundingBox
                        RawLine(
                            text = line.text,
                            left = box?.left ?: 0,
                            top = box?.top ?: 0,
                            right = box?.right ?: 0,
                            bottom = box?.bottom ?: 0,
                            centerY = box?.exactCenterY() ?: 0f
                        )
                    }
                )
            }
        )

    internal fun flattenBlocks(blocks: List<RawBlock>): List<OcrLineBox> =
        blocks
            .sortedWith(compareBy<RawBlock> { it.top }.thenBy { it.left })
            .flatMap { block ->
                block.lines
                    .filter { it.text.isNotBlank() }
                    .sortedWith(compareBy<RawLine> { it.centerY }.thenBy { it.left })
                    .map { line ->
                        OcrLineBox(
                            text = line.text.trim(),
                            left = line.left,
                            top = line.top,
                            right = line.right,
                            bottom = line.bottom
                        )
                    }
            }

    private fun mergeRows(lines: List<Text.Line>): List<OcrLineBox> {
        val positioned = lines.map { PositionedLine(it.text.trim(), it.boundingBox) }
            .filter { it.text.isNotEmpty() }
        if (positioned.isEmpty()) return emptyList()

        val sorted = positioned.sortedWith(
            compareBy<PositionedLine> { it.box?.exactCenterY() ?: 0f }
                .thenBy { it.box?.left ?: 0 }
        )

        val rows = mutableListOf<MutableList<PositionedLine>>()
        for (line in sorted) {
            val row = rows.lastOrNull()
            if (row != null && sameRow(row, line)) {
                row.add(line)
            } else {
                rows.add(mutableListOf(line))
            }
        }

        return rows.map { row ->
            val ordered = row.sortedBy { it.box?.left ?: 0 }
            val boxes = ordered.mapNotNull { it.box }
            OcrLineBox(
                text = ordered.joinToString(" ") { it.text },
                left = boxes.minOfOrNull { it.left } ?: 0,
                top = boxes.minOfOrNull { it.top } ?: 0,
                right = boxes.maxOfOrNull { it.right } ?: 0,
                bottom = boxes.maxOfOrNull { it.bottom } ?: 0
            )
        }
    }

    private fun sameRow(row: List<PositionedLine>, candidate: PositionedLine): Boolean {
        val anchorBox = row.firstOrNull()?.box ?: return false
        val candidateBox = candidate.box ?: return false
        val height = maxOf(anchorBox.height(), candidateBox.height()).toFloat()
        return abs(anchorBox.exactCenterY() - candidateBox.exactCenterY()) <= height * 0.45f
    }
}
