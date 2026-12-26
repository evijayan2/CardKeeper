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

    private fun mergeRows(lines: List<Text.Line>): List<OcrLineBox> {
        val positioned = lines.map { PositionedLine(it.text.trim(), it.boundingBox) }
            .filter { it.text.isNotEmpty() }
        if (positioned.isEmpty()) return emptyList()

        val sorted = positioned.sortedWith(
            compareBy<PositionedLine> { it.box?.centerY() ?: 0f }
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
        return abs(anchorBox.centerY() - candidateBox.centerY()) <= height * 0.45f
    }

    private fun Rect.centerY(): Float = (top + bottom) / 2f
}
