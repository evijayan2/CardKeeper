package com.impactflowlabs.cardkeeper.pipeline

/**
 * Platform-agnostic candidate tracked across extraction pipeline steps, preserving optional
 * source line bounds, checksum status, and OCR-repair provenance.
 */
data class PipelineCandidate(
    val value: String,
    val lineBox: OcrLineBox? = null,
    val checksumPassed: Boolean = false,
    val repaired: Boolean = false
)

/**
 * Evaluates declarative `anchor_score` steps by combining regex match, checksum validation,
 * and normalized bounding-box proximity to localized anchor keywords.
 * Gracefully degrades to regex + checksum scoring when line bounding boxes are unavailable,
 * renormalizes weights when no checksum step is present, and always ranks raw-valid candidates
 * ahead of OCR-repaired candidates.
 */
object AnchorScoreOp {

    fun filterAndRank(
        candidates: List<PipelineCandidate>,
        allLineBoxes: List<OcrLineBox>,
        step: PipelineStep.AnchorScore,
        hasChecksumStep: Boolean = false
    ): List<PipelineCandidate> {
        if (candidates.isEmpty()) return emptyList()
        val checksumApplicable = hasChecksumStep || candidates.any { it.checksumPassed }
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
                    weights = step.scoring,
                    checksumApplicable = checksumApplicable
                )
                if (totalScore >= step.scoring.minAutoFillScore) {
                    candidate to totalScore
                } else {
                    null
                }
            }
            .sortedWith(
                compareBy<Pair<PipelineCandidate, Double>> { it.first.repaired }
                    .thenByDescending { it.second }
            )
            .map { it.first }
    }
}
