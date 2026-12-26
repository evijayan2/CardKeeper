package com.impactflowlabs.cardkeeper.pipeline

import kotlin.math.abs

/**
 * Platform-agnostic OCR line bounding box (mapped from ML Kit `Text.Line.boundingBox` on Android
 * or Vision `VNRecognizedTextObservation` on iOS).
 */
data class OcrLineBox(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val height: Int get() = (bottom - top).coerceAtLeast(1)
    /** Exact vertical center matching Android `Rect.exactCenterY()` semantics without integer truncation. */
    val centerY: Double get() = (top + bottom) / 2.0
}

/**
 * Scores candidate OCR lines by normalized line-height distance to localized anchor keywords.
 * Pure Kotlin with zero Android imports and zero PII logging.
 */
object SpatialAnchorScorer {
    private const val SAME_ROW_Y_RATIO = 0.8
    private const val LEFT_OVERLAP_RATIO = 0.5
    private const val ABOVE_X_ALIGN_RATIO = 3.0
    private const val ABOVE_OVERLAP_RATIO = 0.5
    private const val MIN_PROXIMITY_SCORE = 0.2

    /**
     * Returns an anchor proximity score in `0.0..1.0` for [candidateLine] against [allLines].
     * Checks same-line keyword hits (`1.0`), keywords immediately to the `LEFT` on the same row,
     * and keywords immediately `ABOVE` and X-aligned.
     */
    fun scoreAnchor(
        candidateLine: OcrLineBox,
        allLines: List<OcrLineBox>,
        keywords: List<String>,
        preferredDirections: List<String> = listOf("ABOVE", "LEFT"),
        maxDistanceRatio: Double = 2.5
    ): Double {
        if (keywords.isEmpty() || allLines.isEmpty() || maxDistanceRatio <= 0.0) return 0.0

        val normalizedKeywords = keywords.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        if (normalizedKeywords.isEmpty()) return 0.0

        val allowedDirs = preferredDirections.map { it.trim().uppercase() }.toSet()
        val allowLeft = allowedDirs.isEmpty() || "LEFT" in allowedDirs
        val allowAbove = allowedDirs.isEmpty() || "ABOVE" in allowedDirs

        val lineHeight = candidateLine.height.toDouble()
        var bestScore = 0.0

        for (line in allLines) {
            val textLower = line.text.lowercase()
            if (normalizedKeywords.none { textLower.contains(it) }) continue

            if (isSameLineBox(line, candidateLine)) {
                return 1.0
            }

            val gap = normalizedGap(
                anchorLine = line,
                candidateLine = candidateLine,
                lineHeight = lineHeight,
                allowLeft = allowLeft,
                allowAbove = allowAbove
            )
            if (gap <= maxDistanceRatio) {
                val score = (1.0 - (gap / maxDistanceRatio)).coerceIn(MIN_PROXIMITY_SCORE, 1.0)
                if (score > bestScore) bestScore = score
            }
        }
        return bestScore
    }

    /**
     * Combines regex match, checksum pass, and spatial anchor proximity into a weighted score.
     * When [checksumApplicable] is `false` (no checksum step in the pipeline), the remaining
     * regex and anchor weights are renormalized over `1.0` so default thresholds remain usable
     * for non-checksum fields (e.g., names, dates, labels).
     */
    fun computeTotalScore(
        regexPassed: Boolean,
        checksumPassed: Boolean,
        anchorScore: Double,
        weights: AnchorScoringWeights,
        checksumApplicable: Boolean = true
    ): Double {
        val clampedAnchor = anchorScore.coerceIn(0.0, 1.0)
        if (!checksumApplicable) {
            val activeWeight = weights.regexWeight + weights.anchorWeight
            if (activeWeight <= 0.0) return 0.0
            val r = if (regexPassed) weights.regexWeight else 0.0
            val a = clampedAnchor * weights.anchorWeight
            return (r + a) / activeWeight
        }
        val r = if (regexPassed) weights.regexWeight else 0.0
        val c = if (checksumPassed) weights.checksumWeight else 0.0
        val a = clampedAnchor * weights.anchorWeight
        return r + c + a
    }

    private fun isSameLineBox(a: OcrLineBox, b: OcrLineBox): Boolean =
        a === b || (a.left == b.left && a.top == b.top && a.right == b.right && a.bottom == b.bottom && a.text == b.text)

    private fun normalizedGap(
        anchorLine: OcrLineBox,
        candidateLine: OcrLineBox,
        lineHeight: Double,
        allowLeft: Boolean,
        allowAbove: Boolean
    ): Double {
        val leftGap = if (allowLeft) {
            val sameRow = abs(anchorLine.centerY - candidateLine.centerY) <= lineHeight * SAME_ROW_Y_RATIO
            val isLeft = anchorLine.right <= candidateLine.left + (lineHeight * LEFT_OVERLAP_RATIO)
            if (sameRow && isLeft) (candidateLine.left - anchorLine.right).coerceAtLeast(0) / lineHeight else Double.MAX_VALUE
        } else {
            Double.MAX_VALUE
        }

        val aboveGap = if (allowAbove) {
            val alignedX = abs(anchorLine.left - candidateLine.left) <= lineHeight * ABOVE_X_ALIGN_RATIO
            val isAbove = anchorLine.bottom <= candidateLine.top + (lineHeight * ABOVE_OVERLAP_RATIO)
            if (alignedX && isAbove) (candidateLine.top - anchorLine.bottom).coerceAtLeast(0) / lineHeight else Double.MAX_VALUE
        } else {
            Double.MAX_VALUE
        }

        return minOf(leftGap, aboveGap)
    }
}
