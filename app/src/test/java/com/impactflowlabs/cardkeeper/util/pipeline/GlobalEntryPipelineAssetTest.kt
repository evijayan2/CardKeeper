package com.impactflowlabs.cardkeeper.util.pipeline

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.capture.CAPTURE_ENGINE_ICAO_MRZ
import com.impactflowlabs.cardkeeper.capture.CaptureRequest
import com.impactflowlabs.cardkeeper.capture.IcaoMrzCaptureEngine
import com.impactflowlabs.cardkeeper.capture.IcaoMrzParser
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
 * Validates the declarative `us/global_entry.json` extraction rules against synthetic OCR
 * text and TD1 MRZ fixtures.
 */
class GlobalEntryPipelineAssetTest {

    private val globalEntrySpec: ExtractionSpec by lazy {
        val raw = File("src/main/assets/packs/us/global_entry.json").readText(Charsets.UTF_8)
        val doc = RegionPackParser.parseDocumentType("us", raw)
        val envelope = buildJsonObject {
            put("schemaVersion", JsonPrimitive(CURRENT_SCHEMA_VERSION))
            put("extractions", doc.extractions!!)
        }
        PipelineJsonParser.parse(envelope.toString())
    }

    private fun runField(fieldKey: String, ocrText: String): String? {
        val steps = globalEntrySpec.extractions.getValue(fieldKey).steps
        val regexStep = steps.filterIsInstance<PipelineStep.RegexMatch>().single()
        var candidates = RegexExtractor.extractAll(ocrText, regexStep)
        steps.filterIsInstance<PipelineStep.Validate>().forEach { step ->
            candidates = candidates.filter { ValidateEvaluator.isValid(it, step, emptyMap()) }
        }
        steps.filterIsInstance<PipelineStep.RejectIf>().forEach { step ->
            candidates = candidates.filterNot { RejectIfEvaluator.shouldReject(it, step, emptyMap()) }
        }
        return candidates.firstOrNull()
    }

    private val syntheticOcr = """
        GLOBAL ENTRY
        GRANT THOMAS
        Date of Issue/Date de delivrance
        01/05/2020
        PASSID/Numero d'identification
        987654321
        FASTID/Numero d'identification
        123456789
        Expiration Date
        01/05/2025
    """.trimIndent()

    @Test
    fun `extracts printed Global Entry fields from synthetic OCR text`() {
        assertThat(runField("pass_id", syntheticOcr)).isEqualTo("987654321")
        assertThat(runField("date_of_issue", syntheticOcr)).isEqualTo("01/05/2020")
        assertThat(runField("expiry_date", syntheticOcr)).isEqualTo("01/05/2025")
    }

    @Test
    fun `Global Entry TD1 MRZ populates declared core fields`() {
        val raw = File("src/main/assets/packs/us/global_entry.json").readText(Charsets.UTF_8)
        val doc = RegionPackParser.parseDocumentType("us", raw)
        val docRaw = "123456789"
        val line1 = "IGUSA${docRaw}${IcaoMrzParser.computeCheckDigit(docRaw)}".padEnd(30, '<')
        val dobRaw = "850614"
        val expRaw = "300515"
        val line2 = buildString {
            append(dobRaw)
            append(IcaoMrzParser.computeCheckDigit(dobRaw))
            append("M")
            append(expRaw)
            append(IcaoMrzParser.computeCheckDigit(expRaw))
            append("USA")
            append("<<<<<<<<<<<")
            append("0")
        }
        val line3 = "THOMAS<<GRANT".padEnd(30, '<')
        val result = IcaoMrzCaptureEngine().extract(
            CaptureRequest(
                qualifiedTypeId = "us:global_entry",
                preferredEngine = CAPTURE_ENGINE_ICAO_MRZ,
                ocrText = "$line1\n$line2\n$line3"
            )
        )

        assertThat(result.fields["card_number"]).isEqualTo("123456789")
        assertThat(result.fields["holder_name"]).isEqualTo("GRANT THOMAS")
        assertThat(result.fields["dob"]).isEqualTo("1985-06-14")
        assertThat(result.fields["sex"]).isEqualTo("M")
        assertThat(result.fields["expiry_date"]).isEqualTo("2030-05-15")
        assertThat(result.fields["nationality"]).isEqualTo("USA")

        val declaredKeys = doc.fields.map { it.key }.toSet()
        val applied = result.fields.filterKeys { it in declaredKeys }
        assertThat(applied.keys).containsExactly(
            "card_number",
            "holder_name",
            "dob",
            "sex",
            "expiry_date",
            "nationality"
        )
    }
}
