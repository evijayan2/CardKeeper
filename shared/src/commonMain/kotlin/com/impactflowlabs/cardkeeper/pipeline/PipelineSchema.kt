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
        return spec
    }
}
