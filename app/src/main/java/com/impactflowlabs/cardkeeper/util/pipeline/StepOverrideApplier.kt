package com.impactflowlabs.cardkeeper.util.pipeline

import com.impactflowlabs.cardkeeper.pipeline.PipelineStep
import com.impactflowlabs.cardkeeper.pipeline.StepOverride
import com.impactflowlabs.cardkeeper.pipeline.UnsupportedPipelineException

/**
 * Applies a validated [StepOverride] to a pipeline step list, failing closed with
 * [UnsupportedPipelineException] when `stepIndex` is out of bounds or targets an
 * incompatible operation.
 */
internal object StepOverrideApplier {

    fun apply(steps: List<PipelineStep>, override: StepOverride): List<PipelineStep> {
        if (override.stepIndex !in steps.indices) {
            throw UnsupportedPipelineException(
                "fallback.override.stepIndex=${override.stepIndex} is out of bounds (steps size=${steps.size})."
            )
        }
        return steps.mapIndexed { idx, step ->
            if (idx != override.stepIndex) step else applyToStep(override.stepIndex, step, override)
        }
    }

    private fun applyToStep(
        stepIndex: Int,
        step: PipelineStep,
        override: StepOverride
    ): PipelineStep = when (step) {
        is PipelineStep.Crop -> {
            if (override.value != null || override.maxDistanceRatio != null || override.minAutoFillScore != null) {
                throw UnsupportedPipelineException(
                    "fallback.override at index $stepIndex targets 'crop' and only supports 'paddingPx'."
                )
            }
            step.copy(paddingPx = override.paddingPx ?: step.paddingPx)
        }

        is PipelineStep.Threshold -> {
            if (override.paddingPx != null || override.maxDistanceRatio != null || override.minAutoFillScore != null) {
                throw UnsupportedPipelineException(
                    "fallback.override at index $stepIndex targets 'threshold' and only supports 'value'."
                )
            }
            step.copy(value = override.value ?: step.value)
        }

        is PipelineStep.AnchorScore -> {
            if (override.paddingPx != null || override.value != null) {
                throw UnsupportedPipelineException(
                    "fallback.override at index $stepIndex targets 'anchor_score' and only supports 'maxDistanceRatio'/'minAutoFillScore'."
                )
            }
            step.copy(
                maxDistanceRatio = override.maxDistanceRatio ?: step.maxDistanceRatio,
                scoring = override.minAutoFillScore?.let {
                    step.scoring.copy(minAutoFillScore = it)
                } ?: step.scoring
            )
        }

        else -> throw UnsupportedPipelineException(
            "fallback.override at index $stepIndex targets unsupported op '${step.opName}'."
        )
    }
}
