package com.impactflowlabs.cardkeeper.util.pipeline

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.pack.RegionPackParser
import com.impactflowlabs.cardkeeper.pipeline.CURRENT_SCHEMA_VERSION
import com.impactflowlabs.cardkeeper.pipeline.ExtractionSpec
import com.impactflowlabs.cardkeeper.pipeline.PipelineDependencySorter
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
 * Validates the declarative `in/voter_id.json` schema and extraction rules
 * against synthetic OCR text fixtures covering legacy, modern, and bilingual layouts.
 */
class VoterIdPipelineAssetTest {

    private val voterIdDoc by lazy {
        val raw = File("src/main/assets/packs/in/voter_id.json").readText(Charsets.UTF_8)
        RegionPackParser.parseDocumentType("in", raw)
    }

    private val spec: ExtractionSpec by lazy {
        val envelope = buildJsonObject {
            put("schemaVersion", JsonPrimitive(CURRENT_SCHEMA_VERSION))
            put("extractions", voterIdDoc.extractions!!)
        }
        PipelineJsonParser.parse(envelope.toString())
    }

    private fun runField(
        fieldKey: String,
        ocrText: String,
        extractedFields: Map<String, String> = emptyMap()
    ): String? {
        val steps = spec.extractions.getValue(fieldKey).steps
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
    fun `declares all core fields with Hindi labels and strictly barcode scanning`() {
        assertThat(voterIdDoc.supportedScans).containsExactly("photo", "barcode").inOrder()
        assertThat(voterIdDoc.fields.map { it.key }).containsExactly(
            "epic_number",
            "holder_name",
            "relation_name",
            "dob",
            "gender",
            "constituency",
            "address",
            "notes"
        ).inOrder()

        val epicField = voterIdDoc.fields.first { it.key == "epic_number" }
        assertThat(epicField.scanAction).isEqualTo("barcode")
        assertThat(epicField.sensitive).isTrue()
        assertThat(epicField.required).isTrue()
        assertThat(voterIdDoc.fields.first { it.key == "notes" }.inputType).isEqualTo("multiline")
        assertThat(voterIdDoc.fields.all { !it.labels["hi"].isNullOrBlank() }).isTrue()
    }

    @Test
    fun `topological sort executes holder_name before relation_name`() {
        val order = PipelineDependencySorter.sort(spec.extractions)
        assertThat(order.indexOf("holder_name")).isLessThan(order.indexOf("relation_name"))
    }

    @Test
    fun `accepts modern and legacy slash-separated EPIC formats`() {
        assertThat(runField("epic_number", "EPIC No: ABC1234567")).isEqualTo("ABC1234567")
        assertThat(runField("epic_number", "DL/01/001/000001")).isEqualTo("DL/01/001/000001")
        assertThat(runField("epic_number", "TN/01/002/0123456")).isEqualTo("TN/01/002/0123456")
        assertThat(runField("epic_number", "MH/14/123456")).isEqualTo("MH/14/123456")
    }

    @Test
    fun `rejects base64 QR payloads and embedded EPIC substrings`() {
        assertThat(runField("epic_number", "eyJlcGljX25vIjoiQUJDMTIzNDU2NyJ9")).isNull()
        assertThat(runField("epic_number", "U2FsdGVkX1+ABC1234567xyz==")).isNull()
        assertThat(runField("epic_number", "ABC1234567==")).isNull()
        assertThat(runField("epic_number", "AB/12/AbCdEf")).isNull()
        assertThat(runField("epic_number", "aGVsbG8vd29ybGQ=")).isNull()
    }

    @Test
    fun `extracts core fields from modern PVC card layout with Relation Name label`() {
        val ocr = """
            ELECTION COMMISSION OF INDIA
            XYZ9876543
            Elector's Name: PRIYA SHARMA
            Relation's Name: RAMESH SHARMA
            Gender: FEMALE
            Date of Birth / Age: 15/08/1992
            Address: 42 MG Road, Sector 5, Bengaluru 560001
            Assembly Constituency No. and Name: 162 - Shivajinagar
        """.trimIndent()

        assertThat(runField("epic_number", ocr)).isEqualTo("XYZ9876543")
        val holder = runField("holder_name", ocr)
        assertThat(holder).isEqualTo("PRIYA SHARMA")
        assertThat(runField("relation_name", ocr, mapOf("holder_name" to holder!!)))
            .isEqualTo("RAMESH SHARMA")
        assertThat(runField("gender", ocr)).isEqualTo("Female")
        assertThat(runField("dob", ocr)).isEqualTo("15/08/1992")
        assertThat(runField("address", ocr)).isEqualTo("42 MG Road, Sector 5, Bengaluru 560001")
        assertThat(runField("constituency", ocr)).isEqualTo("162 - Shivajinagar")
    }

    @Test
    fun `extracts relation_name across Father, Husband, Mother, Relative, and multiline layouts`() {
        val cases = listOf(
            "Elector's Name\nJANE DOE\nFather's Name\nJOHN DOE" to "JOHN DOE",
            "Elector's Name: ANITA VERMA\nHusband's Name: RAJESH VERMA" to "RAJESH VERMA",
            "Name: ARUN KUMAR\nMother's Name: SUNITA DEVI" to "SUNITA DEVI",
            "Name: MEERA NAIR\nRelative's Name: MOHAN NAIR" to "MOHAN NAIR",
            "Name: KAVYA RAO\nFather's/Husband's Name: SURESH RAO" to "SURESH RAO",
            "Name: VIKRAM DAS\nOther's Name: HARISH DAS" to "HARISH DAS"
        )

        for ((sample, expectedRelation) in cases) {
            val lines = sample.lines()
            val holder = runFieldWithFallback("holder_name", lines)
            assertThat(holder).isNotNull()
            assertThat(runFieldWithFallback("relation_name", lines, mapOf("holder_name" to holder!!)))
                .isEqualTo(expectedRelation)
        }
    }

    private fun runFieldWithFallback(
        fieldKey: String,
        lines: List<String>,
        extractedFields: Map<String, String> = emptyMap()
    ): String? {
        val pipeline = spec.extractions.getValue(fieldKey)
        fun evalSteps(steps: List<PipelineStep>): Pair<String?, String?> {
            val regexStep = steps.filterIsInstance<PipelineStep.RegexMatch>().single()
            val lineMatches = lines.flatMap { RegexExtractor.extractAll(it, regexStep) }
            var candidates = if (lineMatches.isNotEmpty()) {
                lineMatches.distinct()
            } else {
                RegexExtractor.extractAll(lines.joinToString("\n"), regexStep)
            }
            if (candidates.isEmpty()) return null to "regex"

            for (step in steps) {
                when (step) {
                    is PipelineStep.Validate -> {
                        candidates = candidates.filter { ValidateEvaluator.isValid(it, step, extractedFields) }
                        if (candidates.isEmpty()) return null to "validate"
                    }
                    is PipelineStep.RejectIf -> {
                        candidates = candidates.filterNot { RejectIfEvaluator.shouldReject(it, step, extractedFields) }
                        if (candidates.isEmpty()) return null to "reject_if"
                    }
                    else -> Unit
                }
            }
            return candidates.firstOrNull() to null
        }

        val (primaryValue, failedOp) = evalSteps(pipeline.steps)
        if (primaryValue != null) return primaryValue

        val fallback = pipeline.fallback ?: return null
        val shouldRetry = when (fallback.onStepFail) {
            failedOp -> true
            "validate" -> failedOp in setOf("validate", "reject_if", "regex")
            "crop" -> failedOp in setOf("crop", "ocr", "regex", "validate", "reject_if")
            else -> false
        }
        if (!shouldRetry) return null

        return fallback.fallbackSteps?.let { evalSteps(it).first }
    }

    @Test
    fun `holder_name fallback triggers when primary regex match fails reject_if`() {
        val lines = listOf(
            "Elector's Name: Male",
            "Name: PRIYA SHARMA",
            "Father's Name: RAMESH SHARMA"
        )
        assertThat(spec.extractions.getValue("holder_name").fallback?.onStepFail).isEqualTo("validate")
        assertThat(runFieldWithFallback("holder_name", lines)).isEqualTo("PRIYA SHARMA")
    }

    @Test
    fun `extracts Elector's Name variants and never steals Father or Relation name`() {
        val multilineLines = listOf(
            "Elector's Name:",
            "PRIYA SHARMA",
            "Father Name: RAMESH SHARMA"
        )
        val holder = runFieldWithFallback("holder_name", multilineLines)
        assertThat(holder).isEqualTo("PRIYA SHARMA")
        assertThat(runFieldWithFallback("relation_name", multilineLines, mapOf("holder_name" to holder!!)))
            .isEqualTo("RAMESH SHARMA")

        val variantCases = listOf(
            listOf("Elector’s Name: ANITA VERMA", "Relation’s Name: RAJESH VERMA") to ("ANITA VERMA" to "RAJESH VERMA"),
            listOf("Elector s Name - ARUN KUMAR", "Father's  Name: SURESH KUMAR") to ("ARUN KUMAR" to "SURESH KUMAR"),
            listOf("Electors Name: MEERA NAIR", "Mother's Name: SUNITA NAIR") to ("MEERA NAIR" to "SUNITA NAIR"),
            listOf("Name: VIKRAM DAS", "Husband Name: HARISH DAS") to ("VIKRAM DAS" to "HARISH DAS")
        )

        for ((lines, expected) in variantCases) {
            val extractedHolder = runFieldWithFallback("holder_name", lines)
            assertThat(extractedHolder).isEqualTo(expected.first)
            assertThat(runFieldWithFallback("relation_name", lines, mapOf("holder_name" to extractedHolder!!)))
                .isEqualTo(expected.second)
        }
    }

    @Test
    fun `normalizes gender values including Third Gender`() {
        assertThat(runField("gender", "Sex: MALE")).isEqualTo("Male")
        assertThat(runField("gender", "Gender: female")).isEqualTo("Female")
        assertThat(runField("gender", "Gender: THIRD GENDER")).isEqualTo("Third Gender")
    }
}
