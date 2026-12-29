package com.impactflowlabs.cardkeeper.util.pipeline

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.pack.RegionPackParser
import com.impactflowlabs.cardkeeper.pipeline.CURRENT_SCHEMA_VERSION
import com.impactflowlabs.cardkeeper.pipeline.ExtractionSpec
import com.impactflowlabs.cardkeeper.pipeline.PipelineJsonParser
import com.impactflowlabs.cardkeeper.pipeline.PipelineStep
import com.impactflowlabs.cardkeeper.pipeline.RegexExtractor
import com.impactflowlabs.cardkeeper.pipeline.RejectIfEvaluator
import com.impactflowlabs.cardkeeper.pipeline.ValidateEvaluator
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Validates the declarative `us/ssn.json` extraction rules against synthetic OCR text fixtures.
 */
class SsnPipelineAssetTest {

    private val ssnSpec: ExtractionSpec by lazy {
        val raw = File("src/main/assets/packs/us/ssn.json").readText(Charsets.UTF_8)
        val doc = RegionPackParser.parseDocumentType("us", raw)
        val envelope = buildJsonObject {
            put("schemaVersion", JsonPrimitive(CURRENT_SCHEMA_VERSION))
            put("extractions", doc.extractions!!)
        }
        PipelineJsonParser.parse(envelope.toString())
    }

    private fun runField(
        fieldKey: String,
        ocrText: String,
        extractedFields: Map<String, String> = emptyMap()
    ): String? {
        val steps = ssnSpec.extractions.getValue(fieldKey).steps
        val regexStep = steps.filterIsInstance<PipelineStep.RegexMatch>().single()
        var candidates = RegexExtractor.extractAll(ocrText, regexStep)
        steps.filterIsInstance<PipelineStep.Validate>().forEach { step ->
            candidates = candidates.filter { ValidateEvaluator.isValid(it, step, extractedFields) }
        }
        steps.filterIsInstance<PipelineStep.RejectIf>().forEach { step ->
            candidates = candidates.filterNot { RejectIfEvaluator.shouldReject(it, step, extractedFields) }
        }
        return candidates.firstOrNull()
    }

    @Test
    fun `extracts all fields from standard synthetic SSN card text`() {
        val ocr = """
            SOCIAL SECURITY
            123-45-6789
            THIS NUMBER HAS BEEN ESTABLISHED FOR
            ALEXANDER J
            SMITH
            SIGNATURE
            04/15/2019
        """.trimIndent()

        // Synthetic 123-45-6789 is rejected as an invalid/test SSN sequence
        assertThat(runField("ssn_number", ocr)).isNull()

        val validOcr = ocr.replace("123-45-6789", "456-78-9012")
        assertThat(runField("ssn_number", validOcr)).isEqualTo("456789012")
        val first = runField("firstname", validOcr)
        assertThat(first).isEqualTo("ALEXANDER J")
        assertThat(runField("lastname", validOcr, mapOf("firstname" to first!!))).isEqualTo("SMITH")
        assertThat(runField("date_of_issue", validOcr)).isEqualTo("04/15/2019")
    }

    @Test
    fun `handles wrapped ESTABLISHED FOR line and 2-digit issue date`() {
        val ocr = """
            SOCIAL SECURITY
            456-78-9012
            THIS NUMBER HAS BEEN
            ESTABLISHED FOR
            JANE
            DOE
            SIGNATURE
            09/05/18
        """.trimIndent()

        val first = runField("firstname", ocr)
        assertThat(first).isEqualTo("JANE")
        assertThat(runField("lastname", ocr, mapOf("firstname" to first!!))).isEqualTo("DOE")
        assertThat(runField("date_of_issue", ocr)).isEqualTo("09/05/18")
    }

    @Test
    fun `lastname never steals firstname when boilerplate line follows SSN`() {
        val ocr = """
            456-78-9012
            THIS NUMBER HAS BEEN ESTABLISHED FOR
            JANE
            DOE
        """.trimIndent()

        assertThat(runField("firstname", ocr)).isEqualTo("JANE")
        assertThat(runField("lastname", ocr, emptyMap())).isEqualTo("DOE")
    }

    @Test
    fun `date_of_issue handles OCR separator noise and declares SIGNATURE crop fallback`() {
        assertThat(runField("date_of_issue", "SIGNATURE\n04 | 15 | 2019")).isEqualTo("04 | 15 | 2019")
        assertThat(runField("date_of_issue", "SIGNATURE\n\n04/15/2019")).isEqualTo("04/15/2019")
        val fallback = ssnSpec.extractions.getValue("date_of_issue").fallback
        assertThat(fallback).isNotNull()
        assertThat(fallback!!.onStepFail).isEqualTo("validate")
        assertThat(fallback.fallbackSteps!!.map { it.opName })
            .containsExactly("crop", "threshold", "ocr", "regex", "validate")
            .inOrder()
    }

    @Test
    fun `rejects invalid SSN prefixes`() {
        assertThat(runField("ssn_number", "000-12-3456")).isNull()
        assertThat(runField("ssn_number", "666-12-3456")).isNull()
        assertThat(runField("ssn_number", "900-12-3456")).isNull()
        assertThat(runField("ssn_number", "444-44-4444")).isNull()
    }
}
