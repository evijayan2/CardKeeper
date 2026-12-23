package com.impactflowlabs.cardkeeper.pipeline

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

const val CURRENT_SCHEMA_VERSION = 1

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
    @SerialName("regex")
    data class RegexMatch(
        val pattern: String,
        val strip: String? = null
    ) : PipelineStep() {
        override val opName: String get() = "regex"
    }

    @Serializable
    @SerialName("validate")
    data class Validate(
        val rule: String,
        val pattern: String? = null
    ) : PipelineStep() {
        override val opName: String get() = "validate"
    }

    @Serializable
    @SerialName("reject_if")
    data class RejectIf(
        val rule: String,
        val refField: String,
        val length: Int = 4
    ) : PipelineStep() {
        override val opName: String get() = "reject_if"
    }
}

@Serializable
data class FallbackPolicy(
    val onStepFail: String,
    val override: StepOverride
)

@Serializable
data class StepOverride(
    val stepIndex: Int,
    val paddingPx: Int? = null,
    val value: Int? = null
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
