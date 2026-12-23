package com.impactflowlabs.cardkeeper.util.pipeline

import android.graphics.Bitmap
import android.os.SystemClock
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognizer
import com.impactflowlabs.cardkeeper.pipeline.ExtractionSpec
import com.impactflowlabs.cardkeeper.pipeline.FieldPipeline
import com.impactflowlabs.cardkeeper.pipeline.PipelineDependencySorter
import com.impactflowlabs.cardkeeper.pipeline.PipelineStep
import com.impactflowlabs.cardkeeper.pipeline.RegexExtractor
import com.impactflowlabs.cardkeeper.pipeline.RejectIfEvaluator
import com.impactflowlabs.cardkeeper.pipeline.StepOverride
import com.impactflowlabs.cardkeeper.pipeline.ValidateEvaluator
import kotlinx.coroutines.tasks.await

data class PipelineExecutionResult(
    val fields: Map<String, String>,
    val traces: List<StepTrace>
)

/**
 * Generic interpreter executing declarative JSON extraction pipelines in topological order.
 * Contains zero card-type-specific branches and recycles all intermediate bitmaps cleanly.
 */
class AndroidPipelineInterpreter(
    private val textRecognizer: TextRecognizer
) {

    suspend fun execute(
        spec: ExtractionSpec,
        context: ExtractionContext,
        recordTraces: Boolean = false
    ): PipelineExecutionResult {
        val orderedFieldIds = PipelineDependencySorter.sort(spec.extractions)
        val traces = mutableListOf<StepTrace>()

        for (fieldId in orderedFieldIds) {
            val pipeline = spec.extractions.getValue(fieldId)
            val value = executeFieldPipeline(fieldId, pipeline, context, traces, recordTraces)
            if (value != null) {
                context.putField(fieldId, value)
            }
        }

        return PipelineExecutionResult(
            fields = context.extractedFields.toMap(),
            traces = traces
        )
    }

    private suspend fun executeFieldPipeline(
        fieldId: String,
        pipeline: FieldPipeline,
        context: ExtractionContext,
        traces: MutableList<StepTrace>,
        recordTraces: Boolean
    ): String? {
        val primaryOutcome = runSteps(fieldId, pipeline.steps, context, traces, recordTraces, isFallback = false)
        if (primaryOutcome.value != null) return primaryOutcome.value

        val fallback = pipeline.fallback ?: return null
        val maxRetries = pipeline.maxRetries.coerceIn(0, 3)
        if (maxRetries == 0) return null

        val failedOp = primaryOutcome.failedOp
        val shouldRetry = failedOp == fallback.onStepFail ||
            (fallback.onStepFail == "validate" && (failedOp == "validate" || failedOp == "reject_if" || failedOp == "regex"))

        if (!shouldRetry) return null

        val overriddenSteps = applyOverride(pipeline.steps, fallback.override)
        return runSteps(fieldId, overriddenSteps, context, traces, recordTraces, isFallback = true).value
    }

    private data class RunOutcome(
        val value: String?,
        val failedOp: String?
    )

    private suspend fun runSteps(
        fieldId: String,
        steps: List<PipelineStep>,
        context: ExtractionContext,
        traces: MutableList<StepTrace>,
        recordTraces: Boolean,
        isFallback: Boolean
    ): RunOutcome {
        var workingBitmap: Bitmap? = null
        var workingText: String? = null
        var candidates: List<String> = emptyList()

        try {
            for (step in steps) {
                val startMs = SystemClock.elapsedRealtime()
                var passed = true

                when (step) {
                    is PipelineStep.Crop -> {
                        val source = context.sourceBitmap
                        val fullText = context.cachedFullFrameText
                        if (source == null || fullText == null) {
                            passed = false
                        } else {
                            val cropped = AnchorCropOp.cropAroundAnchor(
                                source = source,
                                fullText = fullText,
                                anchor = step.anchor,
                                aliases = step.aliases,
                                paddingPx = step.paddingPx,
                                expandRightFactor = step.expandRightFactor
                            )
                            if (cropped == null) {
                                passed = false
                            } else {
                                workingBitmap?.recycle()
                                workingBitmap = cropped
                            }
                        }
                    }

                    is PipelineStep.Threshold -> {
                        val inputBitmap = workingBitmap ?: context.sourceBitmap
                        if (inputBitmap == null) {
                            passed = false
                        } else {
                            val binarized = BinaryThresholdOp.apply(inputBitmap, step.value)
                            workingBitmap?.recycle()
                            workingBitmap = binarized
                        }
                    }

                    is PipelineStep.Ocr -> {
                        workingText = if (step.scope.equals("full", ignoreCase = true)) {
                            context.cachedFullFrameText?.text
                        } else {
                            val targetBitmap = workingBitmap ?: context.sourceBitmap
                            if (targetBitmap != null) {
                                textRecognizer.process(InputImage.fromBitmap(targetBitmap, 0)).await().text
                            } else {
                                null
                            }
                        }
                        if (workingText.isNullOrBlank()) {
                            passed = false
                        } else {
                            candidates = listOf(workingText.trim())
                        }
                    }

                    is PipelineStep.RegexMatch -> {
                        val text = workingText
                        if (text.isNullOrBlank()) {
                            passed = false
                        } else {
                            candidates = RegexExtractor.extractAll(text, step)
                            passed = candidates.isNotEmpty()
                        }
                    }

                    is PipelineStep.Validate -> {
                        candidates = candidates.filter { ValidateEvaluator.isValid(it, step) }
                        passed = candidates.isNotEmpty()
                    }

                    is PipelineStep.RejectIf -> {
                        candidates = candidates.filterNot {
                            RejectIfEvaluator.shouldReject(it, step, context.extractedFields)
                        }
                        passed = candidates.isNotEmpty()
                    }
                }

                if (recordTraces) {
                    traces.add(
                        StepTrace(
                            fieldId = fieldId,
                            stepOp = step.opName,
                            passed = passed,
                            durationMs = SystemClock.elapsedRealtime() - startMs,
                            isFallback = isFallback
                        )
                    )
                }

                if (!passed) {
                    return RunOutcome(value = null, failedOp = step.opName)
                }
            }

            return RunOutcome(value = candidates.firstOrNull(), failedOp = null)
        } finally {
            // Recycle any intermediate bitmap; never recycle context.sourceBitmap
            if (workingBitmap != null && workingBitmap !== context.sourceBitmap) {
                workingBitmap.recycle()
            }
        }
    }

    private fun applyOverride(
        steps: List<PipelineStep>,
        override: StepOverride
    ): List<PipelineStep> {
        if (override.stepIndex !in steps.indices) return steps
        return steps.mapIndexed { idx, step ->
            if (idx != override.stepIndex) {
                step
            } else {
                when (step) {
                    is PipelineStep.Crop -> step.copy(paddingPx = override.paddingPx ?: step.paddingPx)
                    is PipelineStep.Threshold -> step.copy(value = override.value ?: step.value)
                    else -> step
                }
            }
        }
    }
}
