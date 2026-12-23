package com.impactflowlabs.cardkeeper.util.pipeline

import android.graphics.Bitmap
import android.os.SystemClock
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognizer
import com.impactflowlabs.cardkeeper.pipeline.BinLookupEvaluator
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
 * Generic interpreter executing declarative Schema v1 & v2 JSON extraction pipelines
 * in topological dependency order. Zero card-type-specific branches; strict bitmap recycling.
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
        // Hard guard: at most 1 declarative fallback pass to prevent infinite retry loops.
        val maxRetries = pipeline.maxRetries.coerceIn(0, 1)
        if (maxRetries == 0) return null

        val failedOp = primaryOutcome.failedOp
        val shouldRetry = when (fallback.onStepFail) {
            failedOp -> true
            "validate" -> failedOp in VALIDATE_FALLBACK_TRIGGERS
            "crop" -> failedOp in CROP_FALLBACK_TRIGGERS
            else -> false
        }

        if (!shouldRetry) return null

        val fallbackSteps = fallback.fallbackSteps
        val override = fallback.override
        val retrySteps = when {
            !fallbackSteps.isNullOrEmpty() -> fallbackSteps
            override != null -> applyOverride(pipeline.steps, override)
            else -> return null
        }

        return runSteps(fieldId, retrySteps, context, traces, recordTraces, isFallback = true).value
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
        var workingLines: List<String> = emptyList()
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
                        val useCachedFullFrame = step.scope.equals("full", ignoreCase = true) ||
                            (workingBitmap == null && context.cachedFullFrameText != null)
                        if (useCachedFullFrame) {
                            val lines = context.cachedOrderedLines
                            if (lines.isEmpty()) {
                                passed = false
                            } else {
                                workingLines = lines
                                candidates = listOf(lines.joinToString("\n"))
                            }
                        } else {
                            val targetBitmap = workingBitmap ?: context.sourceBitmap
                            val fullText = if (targetBitmap != null) {
                                textRecognizer.process(InputImage.fromBitmap(targetBitmap, 0)).await()
                            } else {
                                null
                            }
                            if (fullText == null || fullText.text.isNullOrBlank()) {
                                passed = false
                            } else {
                                workingLines = OcrTextLayoutOp.orderedLines(fullText)
                                candidates = listOf(workingLines.joinToString("\n"))
                            }
                        }
                    }

                    is PipelineStep.PositionFilter -> {
                        val fullText = context.cachedFullFrameText
                        if (fullText == null) {
                            passed = false
                        } else {
                            workingLines = PositionFilterOp.filterLines(
                                fullText = fullText,
                                bitmapHeight = context.sourceBitmap?.height,
                                region = step.region,
                                cachedLines = context.cachedOrderedLines
                            )
                            candidates = workingLines
                            passed = workingLines.isNotEmpty()
                        }
                    }

                    is PipelineStep.RegexMatch -> {
                        if (workingLines.isEmpty()) {
                            passed = false
                        } else {
                            // Evaluate per-line first (preserves line-anchored patterns like ^...$), then full join
                            val lineMatches = workingLines.flatMap { line ->
                                RegexExtractor.extractAll(line, step)
                            }
                            val allMatches = if (lineMatches.isNotEmpty()) {
                                lineMatches.distinct()
                            } else {
                                RegexExtractor.extractAll(workingLines.joinToString("\n"), step)
                            }
                            candidates = allMatches
                            passed = candidates.isNotEmpty()
                        }
                    }

                    is PipelineStep.BinLookup -> {
                        val refValue = context.extractedFields[step.refField]
                        val scheme = if (refValue != null) {
                            BinLookupEvaluator.resolve(refValue, step.ranges)
                        } else {
                            null
                        }
                        if (scheme == null) {
                            passed = false
                        } else {
                            candidates = listOf(scheme)
                        }
                    }

                    is PipelineStep.Validate -> {
                        candidates = candidates.filter {
                            ValidateEvaluator.isValid(it, step, context.extractedFields)
                        }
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

    private companion object {
        val VALIDATE_FALLBACK_TRIGGERS = setOf("validate", "reject_if", "regex")
        val CROP_FALLBACK_TRIGGERS = setOf("crop", "ocr", "regex", "validate", "reject_if")
    }
}
