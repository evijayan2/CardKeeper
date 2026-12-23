package com.impactflowlabs.cardkeeper.util.pipeline

import com.google.mlkit.vision.text.Text

/**
 * Filters ML Kit lines by normalized vertical position relative to the source bitmap height.
 * Falls back gracefully to all lines when frame height or bounding boxes are unavailable.
 */
object PositionFilterOp {

    fun filterLines(
        fullText: Text,
        bitmapHeight: Int?,
        region: String
    ): List<String> {
        val allLines = fullText.textBlocks.flatMap { it.lines }
        if (allLines.isEmpty()) return emptyList()

        val normalizedRegion = region.lowercase()
        if (normalizedRegion == "anywhere" || bitmapHeight == null || bitmapHeight <= 0) {
            return OcrTextLayoutOp.orderedLines(allLines)
        }

        val filtered = allLines.filter { line ->
            val box = line.boundingBox ?: return@filter true
            val centerYRatio = ((box.top + box.bottom) / 2.0f) / bitmapHeight.toFloat()
            when (normalizedRegion) {
                "upper_portion" -> centerYRatio <= 0.65f
                "lower_portion" -> centerYRatio >= 0.45f
                else -> true
            }
        }

        // If strict spatial slice yields nothing (e.g., tightly cropped back/front scan), fall back to all lines
        val selected = filtered.ifEmpty { allLines }
        return OcrTextLayoutOp.orderedLines(selected)
    }
}
