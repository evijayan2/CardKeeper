package com.impactflowlabs.cardkeeper.util.pipeline

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.pipeline.PipelineStep
import com.impactflowlabs.cardkeeper.pipeline.StepOverride
import com.impactflowlabs.cardkeeper.pipeline.UnsupportedPipelineException
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class StepOverrideApplierTest {

    @Test
    fun `applies matching overrides to crop, threshold, and anchor_score steps`() {
        val steps = listOf(
            PipelineStep.Crop(anchor = "cvv", paddingPx = 8),
            PipelineStep.Threshold(value = 180),
            PipelineStep.AnchorScore(keywords = listOf("aadhaar"))
        )

        val updatedCrop = StepOverrideApplier.apply(steps, StepOverride(stepIndex = 0, paddingPx = 16))
        assertThat((updatedCrop[0] as PipelineStep.Crop).paddingPx).isEqualTo(16)

        val updatedThreshold = StepOverrideApplier.apply(steps, StepOverride(stepIndex = 1, value = 140))
        assertThat((updatedThreshold[1] as PipelineStep.Threshold).value).isEqualTo(140)

        val updatedAnchor = StepOverrideApplier.apply(
            steps,
            StepOverride(stepIndex = 2, maxDistanceRatio = 4.0, minAutoFillScore = 0.70)
        )
        val anchor = updatedAnchor[2] as PipelineStep.AnchorScore
        assertThat(anchor.maxDistanceRatio).isEqualTo(4.0)
        assertThat(anchor.scoring.minAutoFillScore).isEqualTo(0.70)
    }

    @Test
    fun `throws UnsupportedPipelineException for out-of-bounds index, unsupported op, or mismatched fields`() {
        val steps = listOf(
            PipelineStep.Ocr(scope = "full"),
            PipelineStep.Crop(anchor = "cvv"),
            PipelineStep.Threshold(value = 180),
            PipelineStep.AnchorScore(keywords = listOf("id"))
        )

        assertThrows<UnsupportedPipelineException> {
            StepOverrideApplier.apply(steps, StepOverride(stepIndex = 9, paddingPx = 8))
        }
        assertThrows<UnsupportedPipelineException> {
            StepOverrideApplier.apply(steps, StepOverride(stepIndex = 0, paddingPx = 8))
        }
        assertThrows<UnsupportedPipelineException> {
            StepOverrideApplier.apply(steps, StepOverride(stepIndex = 1, maxDistanceRatio = 3.0))
        }
        assertThrows<UnsupportedPipelineException> {
            StepOverrideApplier.apply(steps, StepOverride(stepIndex = 2, paddingPx = 8))
        }
        assertThrows<UnsupportedPipelineException> {
            StepOverrideApplier.apply(steps, StepOverride(stepIndex = 3, value = 120))
        }
    }
}
