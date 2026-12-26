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
        cachedLineBoxes: List<OcrLineBox>? = null,
        preserveBlocks: Boolean = false
    ): List<OcrLineBox> {
        val normalizedRegion = region.lowercase()
        if (normalizedRegion !in SUPPORTED_REGIONS) {
            throw UnsupportedPipelineException("Unsupported position_filter region: '$region'.")
        }

        if (preserveBlocks) {
            val blockBoxes = cachedLineBoxes ?: OcrTextLayoutOp.orderedBlockLineBoxes(fullText)
            return filterBlockBoxes(blockBoxes, bitmapHeight, normalizedRegion)
        }

        if (normalizedRegion == "anywhere" || bitmapHeight == null || bitmapHeight <= 0) {
            return cachedLineBoxes ?: OcrTextLayoutOp.orderedLineBoxes(fullText)
        }

        val allLines = fullText.textBlocks.flatMap { it.lines }
        if (allLines.isEmpty()) return emptyList()

        val filtered = allLines.filter { line ->
            val box = line.boundingBox ?: return@filter true
            matchesRegion(box.exactCenterY() / bitmapHeight.toFloat(), normalizedRegion)
        }

        // If strict spatial slice yields nothing (e.g., tightly cropped back/front scan), fall back to all lines
        return if (filtered.isEmpty()) {
            cachedLineBoxes ?: OcrTextLayoutOp.orderedLineBoxes(allLines)
        } else {
            OcrTextLayoutOp.orderedLineBoxes(filtered)
        }
    }

    /** Filters pre-ordered block line boxes without re-merging rows across separate columns. */
    internal fun filterBlockBoxes(
        blockBoxes: List<OcrLineBox>,
        bitmapHeight: Int?,
        region: String
    ): List<OcrLineBox> {
        val normalizedRegion = region.lowercase()
        if (normalizedRegion !in SUPPORTED_REGIONS) {
            throw UnsupportedPipelineException("Unsupported position_filter region: '$region'.")
        }
        if (normalizedRegion == "anywhere" || bitmapHeight == null || bitmapHeight <= 0 || blockBoxes.isEmpty()) {
            return blockBoxes
        }
        val filtered = blockBoxes.filter { box ->
            matchesRegion(box.centerY.toFloat() / bitmapHeight.toFloat(), normalizedRegion)
        }
        return filtered.ifEmpty { blockBoxes }
    }

    internal fun matchesRegion(centerYRatio: Float, normalizedRegion: String): Boolean = when (normalizedRegion) {
        "upper_portion" -> centerYRatio <= 0.65f
        "lower_portion" -> centerYRatio >= 0.45f
        else -> true
    }
}
