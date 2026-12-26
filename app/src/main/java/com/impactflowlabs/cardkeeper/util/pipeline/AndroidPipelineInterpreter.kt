package com.impactflowlabs.cardkeeper.util.pipeline

import android.graphics.Bitmap
import android.os.SystemClock
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognizer
import com.impactflowlabs.cardkeeper.pipeline.AnchorScoreOp
import com.impactflowlabs.cardkeeper.pipeline.BinLookupEvaluator
import com.impactflowlabs.cardkeeper.pipeline.ExtractionSpec
import com.impactflowlabs.cardkeeper.pipeline.FieldPipeline
import com.impactflowlabs.cardkeeper.pipeline.OcrLineBox
import com.impactflowlabs.cardkeeper.pipeline.PipelineCandidate
import com.impactflowlabs.cardkeeper.pipeline.PipelineDependencySorter
import com.impactflowlabs.cardkeeper.pipeline.PipelineStep
import com.impactflowlabs.cardkeeper.pipeline.RegexExtractor
import com.impactflowlabs.cardkeeper.pipeline.RejectIfEvaluator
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
            override != null -> StepOverrideApplier.apply(pipeline.steps, override)
            else -> return null
        }

        return runSteps(fieldId, retrySteps, context, traces, recordTraces, isFallback = true).value
    }

    private data class RunOutcome(val value: String?, val failedOp: String?)

    private suspend fun runSteps(
        fieldId: String,
        steps: List<PipelineStep>,
        context: ExtractionContext,
        traces: MutableList<StepTrace>,
        recordTraces: Boolean,
        isFallback: Boolean
    ): RunOutcome {
        var workingBitmap: Bitmap? = null
        var workingLineBoxes: List<OcrLineBox> = emptyList()
        var workingLines: List<String> = emptyList()
        var candidates: List<PipelineCandidate> = emptyList()
        var hasChecksumStep = false
        var preserveBlocks = false

        try {
            for (step in steps) {
                val startMs = SystemClock.elapsedRealtime()
                var passed = true

                when (step) {
                    is PipelineStep.Crop -> {
                        val source = context.sourceBitmap
                        val fullText = context.cachedFullFrameText
                        val cropped = if (source != null && fullText != null) {
                            AnchorCropOp.cropAroundAnchor(
                                source = source,
                                fullText = fullText,
                                anchor = step.anchor,
                                aliases = step.aliases,
                                paddingPx = step.paddingPx,
                                expandRightFactor = step.expandRightFactor
                            )
                        } else {
                            null
                        }
                        if (cropped == null) {
                            passed = false
                        } else {
                            workingBitmap?.recycle()
                            workingBitmap = cropped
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
                        val isBlockScope = step.scope.equals("block", ignoreCase = true)
                        preserveBlocks = isBlockScope
                        val useCachedFullFrame = step.scope.equals("full", ignoreCase = true) ||
                            (workingBitmap == null && context.cachedFullFrameText != null)
                        if (useCachedFullFrame) {
                            workingLineBoxes = if (isBlockScope) {
                                context.cachedBlockLineBoxes
                            } else {
                                context.cachedLineBoxes
                            }
                            workingLines = if (isBlockScope) {
                                context.cachedBlockLines
                            } else {
                                context.cachedOrderedLines
                            }
                        } else {
                            val targetBitmap = workingBitmap ?: context.sourceBitmap
                            val fullText = targetBitmap?.let {
                                textRecognizer.process(InputImage.fromBitmap(it, 0)).await()
                            }
                            if (fullText == null || fullText.text.isNullOrBlank()) {
                                workingLineBoxes = emptyList()
                                workingLines = emptyList()
                            } else {
                                workingLineBoxes = if (isBlockScope) {
                                    OcrTextLayoutOp.orderedBlockLineBoxes(fullText)
                                } else {
                                    OcrTextLayoutOp.orderedLineBoxes(fullText)
                                }
                                workingLines = workingLineBoxes.map { it.text }
                            }
                        }
                        passed = workingLines.isNotEmpty()
                        if (passed) {
                            candidates = listOf(PipelineCandidate(workingLines.joinToString("\n")))
                        }
                    }

                    is PipelineStep.PositionFilter -> {
                        val fullText = context.cachedFullFrameText
                        if (fullText == null) {
                            passed = false
                        } else {
                            workingLineBoxes = PositionFilterOp.filterLineBoxes(
                                fullText = fullText,
                                bitmapHeight = context.sourceBitmap?.height,
                                region = step.region,
                                cachedLineBoxes = if (preserveBlocks) context.cachedBlockLineBoxes else context.cachedLineBoxes,
                                preserveBlocks = preserveBlocks
                            )
                            workingLines = workingLineBoxes.map { it.text }
                            candidates = workingLineBoxes.map { PipelineCandidate(it.text, it) }
                            passed = workingLines.isNotEmpty()
                        }
                    }

                    is PipelineStep.RegexMatch -> {
                        candidates = matchRegexWithProvenance(workingLines, workingLineBoxes, step)
                        passed = candidates.isNotEmpty()
                    }

                    is PipelineStep.BinLookup -> {
                        val refValue = context.extractedFields[step.refField]
                        val scheme = refValue?.let { BinLookupEvaluator.resolve(it, step.ranges) }
                        if (scheme == null) {
                            passed = false
                        } else {
                            candidates = listOf(PipelineCandidate(scheme))
                        }
                    }

                    is PipelineStep.Validate -> {
                        val isChecksum = ValidateEvaluator.isChecksumRule(step.rule)
                        if (isChecksum) hasChecksumStep = true
                        candidates = candidates.mapNotNull { candidate ->
                            val accepted = ValidateEvaluator.evaluateWithRepair(
                                candidate = candidate.value,
                                step = step,
                                extractedFields = context.extractedFields
                            )
                            accepted?.let {
                                // Clear checksumPassed if a non-checksum validator ever transforms the value.
                                candidate.copy(
                                    value = it,
                                    checksumPassed = if (isChecksum) true else candidate.checksumPassed && (it == candidate.value),
                                    repaired = candidate.repaired || (it != candidate.value)
                                )
                            }
                        }
                        passed = candidates.isNotEmpty()
                    }

                    is PipelineStep.AnchorScore -> {
                        candidates = AnchorScoreOp.filterAndRank(
                            candidates = candidates,
                            allLineBoxes = workingLineBoxes,
                            step = step,
                            hasChecksumStep = hasChecksumStep
                        )
                        passed = candidates.isNotEmpty()
                    }

                    is PipelineStep.RejectIf -> {
                        candidates = candidates.filterNot {
                            RejectIfEvaluator.shouldReject(it.value, step, context.extractedFields)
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

                if (!passed) return RunOutcome(value = null, failedOp = step.opName)
            }

            return RunOutcome(value = candidates.firstOrNull()?.value, failedOp = null)
        } finally {
            if (workingBitmap != null && workingBitmap !== context.sourceBitmap) {
                workingBitmap.recycle()
            }
        }
    }

    private fun matchRegexWithProvenance(
        workingLines: List<String>,
        workingLineBoxes: List<OcrLineBox>,
        step: PipelineStep.RegexMatch
    ): List<PipelineCandidate> {
        if (workingLines.isEmpty()) return emptyList()
        val boxAligned = workingLineBoxes.size == workingLines.size
        // Evaluate per-line first (preserves line-anchored patterns and source bounding box), then full join
        val lineMatches = workingLines.flatMapIndexed { index, line ->
            val box = if (boxAligned) workingLineBoxes[index] else null
            RegexExtractor.extractAll(line, step).map { PipelineCandidate(it, box) }
        }
        return if (lineMatches.isNotEmpty()) {
            lineMatches.distinctBy { it.value to it.lineBox }
        } else {
            RegexExtractor.extractAll(workingLines.joinToString("\n"), step)
                .map { PipelineCandidate(it, null) }
        }
    }

    private companion object {
        val VALIDATE_FALLBACK_TRIGGERS = setOf("validate", "reject_if", "regex")
        val CROP_FALLBACK_TRIGGERS = setOf("crop", "ocr", "regex", "validate", "anchor_score", "reject_if")
    }
}
