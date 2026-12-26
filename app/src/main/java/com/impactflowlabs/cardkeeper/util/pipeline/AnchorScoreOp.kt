package com.impactflowlabs.cardkeeper.util.pipeline

import com.impactflowlabs.cardkeeper.pipeline.OcrLineBox
import com.impactflowlabs.cardkeeper.pipeline.PipelineStep
import com.impactflowlabs.cardkeeper.pipeline.SpatialAnchorScorer

internal data class PipelineCandidate(
    val value: String,
    val lineBox: OcrLineBox? = null,
    val checksumPassed: Boolean = false
)

/**
 * Evaluates declarative `anchor_score` steps by combining regex match, checksum validation,
 * and normalized bounding-box proximity to localized anchor keywords.
 * Gracefully degrades to regex + checksum scoring when line bounding boxes are unavailable.
 */
internal object AnchorScoreOp {

    fun filterAndRank(
        candidates: List<PipelineCandidate>,
        allLineBoxes: List<OcrLineBox>,
        step: PipelineStep.AnchorScore
    ): List<PipelineCandidate> {
        if (candidates.isEmpty()) return emptyList()
        return candidates
            .mapNotNull { candidate ->
                val anchorScore = if (candidate.lineBox != null && allLineBoxes.isNotEmpty()) {
                    SpatialAnchorScorer.scoreAnchor(
                        candidateLine = candidate.lineBox,
                        allLines = allLineBoxes,
                        keywords = step.keywords,
                        preferredDirections = step.preferredDirections,
                        maxDistanceRatio = step.maxDistanceRatio
                    )
                } else {
                    0.0
                }
                val totalScore = SpatialAnchorScorer.computeTotalScore(
                    regexPassed = true,
                    checksumPassed = candidate.checksumPassed,
                    anchorScore = anchorScore,
                    weights = step.scoring
                )
                if (totalScore >= step.scoring.minAutoFillScore) {
                    candidate to totalScore
                } else {
                    null
                }
            }
            .sortedByDescending { it.second }
            .map { it.first }
    }
}
