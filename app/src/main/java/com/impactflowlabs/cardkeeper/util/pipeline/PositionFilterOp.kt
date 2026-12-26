package com.impactflowlabs.cardkeeper.util.pipeline

import com.google.mlkit.vision.text.Text
import com.impactflowlabs.cardkeeper.pipeline.OcrLineBox
import com.impactflowlabs.cardkeeper.pipeline.UnsupportedPipelineException

/**
 * Filters ML Kit lines by normalized vertical position relative to the source bitmap height.
 * Falls back gracefully to all lines when frame height or bounding boxes are unavailable.
 */
object PositionFilterOp {

    private val SUPPORTED_REGIONS = setOf("anywhere", "upper_portion", "lower_portion")

    fun filterLineBoxes(
        fullText: Text,
        bitmapHeight: Int?,
        region: String,
        cachedLineBoxes: List<OcrLineBox>? = null
    ): List<OcrLineBox> {
        val normalizedRegion = region.lowercase()
        if (normalizedRegion !in SUPPORTED_REGIONS) {
            throw UnsupportedPipelineException("Unsupported position_filter region: '$region'.")
        }

        if (normalizedRegion == "anywhere" || bitmapHeight == null || bitmapHeight <= 0) {
            return cachedLineBoxes ?: OcrTextLayoutOp.orderedLineBoxes(fullText)
        }

        val allLines = fullText.textBlocks.flatMap { it.lines }
        if (allLines.isEmpty()) return emptyList()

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
        return if (filtered.isEmpty()) {
            cachedLineBoxes ?: OcrTextLayoutOp.orderedLineBoxes(allLines)
        } else {
            OcrTextLayoutOp.orderedLineBoxes(filtered)
        }
    }
}
