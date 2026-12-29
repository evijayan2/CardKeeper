package com.impactflowlabs.cardkeeper.pipeline

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

const val CURRENT_SCHEMA_VERSION = 2

class UnsupportedPipelineException(
    message: String,
    cause: Throwable? = null
) : Exception(message, cause)

@Serializable
data class ExtractionSpec(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val extractions: Map<String, FieldPipeline>
)

@Serializable
data class FieldPipeline(
    val steps: List<PipelineStep>,
    val fallback: FallbackPolicy? = null,
    val maxRetries: Int = 1
)

@Serializable
sealed class PipelineStep {
    abstract val opName: String

    @Serializable
    @SerialName("crop")
    data class Crop(
        val anchor: String,
        val paddingPx: Int = 8,
        val aliases: List<String> = emptyList(),
        val expandRightFactor: Float = 3.0f
    ) : PipelineStep() {
        override val opName: String get() = "crop"
    }

    @Serializable
    @SerialName("threshold")
    data class Threshold(
        val value: Int = 180
    ) : PipelineStep() {
        override val opName: String get() = "threshold"
    }

    @Serializable
    @SerialName("ocr")
    data class Ocr(
        val engine: String = "mlkit_text",
        val scope: String = "working"
    ) : PipelineStep() {
        override val opName: String get() = "ocr"
    }

    @Serializable
    @SerialName("position_filter")
    data class PositionFilter(
        val region: String = "anywhere"
    ) : PipelineStep() {
        override val opName: String get() = "position_filter"
    }

    @Serializable
    @SerialName("regex")
    data class RegexMatch(
        val pattern: String? = null,
        val patterns: List<String> = emptyList(),
        val strip: String? = null,
        val caseInsensitive: Boolean = false,
        val minDigits: Int? = null,
        val maxDigits: Int? = null,
        val normalizeMap: Map<String, String> = emptyMap(),
        val captureGroup: Int = 0
    ) : PipelineStep() {
        override val opName: String get() = "regex"

        fun resolvedPatterns(): List<String> {
            return buildList {
                if (!pattern.isNullOrBlank()) add(pattern)
                addAll(patterns.filter { it.isNotBlank() })
            }
        }
    }

    @Serializable
    @SerialName("bin_lookup")
    data class BinLookup(
        val refField: String,
        val ranges: Map<String, List<String>>
    ) : PipelineStep() {
        override val opName: String get() = "bin_lookup"
    }

    @Serializable
    @SerialName("validate")
    data class Validate(
        val rule: String,
        val pattern: String? = null,
        val refField: String? = null,
        val lengths: Map<String, Int> = emptyMap(),
        val defaultLength: Int? = null,
        val minWords: Int? = null,
        val maxWords: Int? = null,
        // Also enforced by verhoeff (defaults to VerhoeffValidator.DEFAULT_MIN_LENGTH when omitted).
        val minLength: Int? = null,
        val maxLength: Int? = null,
        val noDigits: Boolean = false,
        val ocrRepair: OcrRepairConfig? = null
    ) : PipelineStep() {
        override val opName: String get() = "validate"
    }

    @Serializable
    @SerialName("anchor_score")
    data class AnchorScore(
        val keywords: List<String>,
        val preferredDirections: List<String> = listOf("ABOVE", "LEFT"),
        val maxDistanceRatio: Double = 2.5,
        val scoring: AnchorScoringWeights = AnchorScoringWeights()
    ) : PipelineStep() {
        override val opName: String get() = "anchor_score"
    }

    @Serializable
    @SerialName("reject_if")
    data class RejectIf(
        val rule: String,
        val refField: String? = null,
        val length: Int = 4,
        val patterns: List<String> = emptyList(),
        val caseInsensitive: Boolean = true
    ) : PipelineStep() {
        override val opName: String get() = "reject_if"
    }
}

@Serializable
data class FallbackPolicy(
    val onStepFail: String,
    val override: StepOverride? = null,
    val fallbackSteps: List<PipelineStep>? = null
)

@Serializable
data class OcrRepairConfig(
    val enabled: Boolean = true,
    val maxEdits: Int = 2,
    val charMap: Map<String, String> = emptyMap()
)

@Serializable
data class AnchorScoringWeights(
    val regexWeight: Double = 0.30,
    val checksumWeight: Double = 0.45,
    val anchorWeight: Double = 0.25,
    val minAutoFillScore: Double = 0.75
)

@Serializable
data class StepOverride(
    val stepIndex: Int,
    val paddingPx: Int? = null,
    val value: Int? = null,
    val maxDistanceRatio: Double? = null,
    val minAutoFillScore: Double? = null
)

object PipelineJsonParser {
    private val json = Json {
        classDiscriminator = "op"
        ignoreUnknownKeys = false
        isLenient = false
    }

    fun parse(rawJson: String): ExtractionSpec {
        val spec = try {
            json.decodeFromString<ExtractionSpec>(rawJson)
        } catch (e: SerializationException) {
            throw UnsupportedPipelineException(
                "Failed to parse extraction pipeline JSON (unknown op or invalid schema).",
                e
            )
        } catch (e: IllegalArgumentException) {
            throw UnsupportedPipelineException(
                "Invalid extraction pipeline structure.",
                e
            )
        }

        if (spec.schemaVersion > CURRENT_SCHEMA_VERSION || spec.schemaVersion < 1) {
            throw UnsupportedPipelineException(
                "Unsupported pipeline schemaVersion=${spec.schemaVersion}; max supported is $CURRENT_SCHEMA_VERSION."
            )
        }
        validateSpec(spec)
        return spec
    }

    private val ALLOWED_OCR_SCOPES = setOf("full", "working", "block")
    private val ALLOWED_ANCHOR_DIRECTIONS = setOf("ABOVE", "LEFT")
    private val ALLOWED_CHECKSUM_RULES = setOf("luhn", "aba_routing", "verhoeff")

    private fun validateSpec(spec: ExtractionSpec) {
        spec.extractions.forEach { (fieldId, pipeline) ->
            validateSteps("extractions.$fieldId.steps", pipeline.steps)
            pipeline.fallback?.let { fallback ->
                fallback.fallbackSteps?.let { validateSteps("extractions.$fieldId.fallback.fallbackSteps", it) }
                fallback.override?.let { validateOverride("extractions.$fieldId.fallback.override", pipeline.steps, it) }
            }
        }
    }

    private fun validateSteps(ctx: String, steps: List<PipelineStep>) {
        steps.forEachIndexed { index, step ->
            val stepCtx = "$ctx[$index]"
            when (step) {
                is PipelineStep.Ocr -> validateOcr(stepCtx, step)
                is PipelineStep.AnchorScore -> validateAnchorScore(stepCtx, step)
                is PipelineStep.RegexMatch -> validateRegexStep(stepCtx, step)
                is PipelineStep.Validate -> {
                    if (step.rule.equals("regex", ignoreCase = true)) {
                        val pattern = step.pattern
                        if (pattern.isNullOrBlank()) {
                            throw UnsupportedPipelineException("$stepCtx (validate.regex): requires a non-empty pattern.")
                        }
                        requireValidRegex("$stepCtx (validate.pattern)", pattern)
                    }
                    step.ocrRepair?.let { validateOcrRepair(stepCtx, step.rule, it) }
                }
                is PipelineStep.RejectIf -> {
                    if (step.rule.equals("matches_any", ignoreCase = true)) {
                        if (step.patterns.isEmpty()) {
                            throw UnsupportedPipelineException("$stepCtx (reject_if.matches_any): requires non-empty patterns.")
                        }
                        step.patterns.forEachIndexed { pIdx, pattern ->
                            requireValidRegex("$stepCtx (reject_if.patterns[$pIdx])", pattern)
                        }
                    }
                }
                else -> Unit
            }
        }
    }

    private fun validateRegexStep(ctx: String, step: PipelineStep.RegexMatch) {
        val patterns = step.resolvedPatterns()
        if (patterns.isEmpty()) {
            throw UnsupportedPipelineException("$ctx (regex): requires a non-empty pattern or patterns.")
        }
        patterns.forEachIndexed { pIdx, pattern ->
            requireValidRegex("$ctx (regex.patterns[$pIdx])", pattern)
        }
        step.strip?.takeIf { it.isNotEmpty() }?.let { strip ->
            requireValidRegex("$ctx (regex.strip)", strip)
        }
    }

    private fun requireValidRegex(ctx: String, pattern: String) {
        try {
            Regex(pattern)
        } catch (e: IllegalArgumentException) {
            throw UnsupportedPipelineException("$ctx: invalid regular expression.", e)
        }
    }

    private fun validateOcr(ctx: String, step: PipelineStep.Ocr) {
        if (step.engine != "mlkit_text") {
            throw UnsupportedPipelineException("$ctx (ocr): unsupported engine '${step.engine}'.")
        }
        if (step.scope.lowercase() !in ALLOWED_OCR_SCOPES) {
            throw UnsupportedPipelineException("$ctx (ocr): invalid scope '${step.scope}'. Allowed: $ALLOWED_OCR_SCOPES.")
        }
    }

    private fun validateAnchorScore(ctx: String, step: PipelineStep.AnchorScore) {
        if (step.keywords.isEmpty() || step.keywords.any { it.isBlank() }) {
            throw UnsupportedPipelineException("$ctx (anchor_score): requires non-empty 'keywords' without blank entries.")
        }
        if (step.preferredDirections.any { it !in ALLOWED_ANCHOR_DIRECTIONS }) {
            throw UnsupportedPipelineException("$ctx (anchor_score): 'preferredDirections' must contain only $ALLOWED_ANCHOR_DIRECTIONS.")
        }
        if (!step.maxDistanceRatio.isFinite() || step.maxDistanceRatio <= 0.0) {
            throw UnsupportedPipelineException("$ctx (anchor_score): 'maxDistanceRatio' must be finite and > 0.")
        }
        validateWeight("$ctx.scoring.regexWeight", step.scoring.regexWeight)
        validateWeight("$ctx.scoring.checksumWeight", step.scoring.checksumWeight)
        validateWeight("$ctx.scoring.anchorWeight", step.scoring.anchorWeight)
        validateWeight("$ctx.scoring.minAutoFillScore", step.scoring.minAutoFillScore)
    }

    private fun validateWeight(label: String, value: Double) {
        if (!value.isFinite() || value !in 0.0..1.0) {
            throw UnsupportedPipelineException("$label must be finite and in 0.0..1.0.")
        }
    }

    private fun validateOcrRepair(ctx: String, rule: String, repair: OcrRepairConfig) {
        if (repair.enabled && rule.lowercase() !in ALLOWED_CHECKSUM_RULES) {
            throw UnsupportedPipelineException("$ctx (validate.ocrRepair): requires a checksum rule in $ALLOWED_CHECKSUM_RULES.")
        }
        if (repair.maxEdits !in 0..2) {
            throw UnsupportedPipelineException("$ctx (validate.ocrRepair): 'maxEdits' must be in 0..2.")
        }
        repair.charMap.forEach { (k, v) ->
            if (k.length != 1 || v.length != 1) {
                throw UnsupportedPipelineException("$ctx (validate.ocrRepair.charMap): entries must map single characters.")
            }
        }
    }

    private fun validateOverride(ctx: String, steps: List<PipelineStep>, override: StepOverride) {
        if (override.stepIndex !in steps.indices) {
            throw UnsupportedPipelineException("$ctx: stepIndex=${override.stepIndex} out of bounds (steps size=${steps.size}).")
        }
        val target = steps[override.stepIndex]
        when (target) {
            is PipelineStep.Crop -> {
                if (override.value != null || override.maxDistanceRatio != null || override.minAutoFillScore != null) {
                    throw UnsupportedPipelineException("$ctx: target 'crop' only supports 'paddingPx'.")
                }
                if (override.paddingPx != null && override.paddingPx < 0) {
                    throw UnsupportedPipelineException("$ctx: 'paddingPx' must be >= 0.")
                }
            }
            is PipelineStep.Threshold -> {
                if (override.paddingPx != null || override.maxDistanceRatio != null || override.minAutoFillScore != null) {
                    throw UnsupportedPipelineException("$ctx: target 'threshold' only supports 'value'.")
                }
                if (override.value != null && override.value !in 0..255) {
                    throw UnsupportedPipelineException("$ctx: 'value' must be in 0..255.")
                }
            }
            is PipelineStep.AnchorScore -> {
                if (override.paddingPx != null || override.value != null) {
                    throw UnsupportedPipelineException("$ctx: target 'anchor_score' only supports 'maxDistanceRatio'/'minAutoFillScore'.")
                }
                if (override.maxDistanceRatio != null && (!override.maxDistanceRatio.isFinite() || override.maxDistanceRatio <= 0.0)) {
                    throw UnsupportedPipelineException("$ctx: 'maxDistanceRatio' must be finite and > 0.")
                }
                override.minAutoFillScore?.let { validateWeight("$ctx.minAutoFillScore", it) }
            }
            else -> throw UnsupportedPipelineException("$ctx: target op '${target.opName}' does not support override.")
        }
    }
}
