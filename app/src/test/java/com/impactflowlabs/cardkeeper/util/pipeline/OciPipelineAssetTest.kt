package com.impactflowlabs.cardkeeper.util.pipeline

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.capture.CAPTURE_ENGINE_ICAO_MRZ
import com.impactflowlabs.cardkeeper.capture.CaptureRequest
import com.impactflowlabs.cardkeeper.capture.IcaoMrzCaptureEngine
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
 * Validates the declarative `in/oci.json` extraction rules against synthetic OCR text and
 * MRZ fixtures.
 */
class OciPipelineAssetTest {

    private val ociSpec: ExtractionSpec by lazy {
        val raw = File("src/main/assets/packs/in/oci.json").readText(Charsets.UTF_8)
        val doc = RegionPackParser.parseDocumentType("in", raw)
        val envelope = buildJsonObject {
            put("schemaVersion", JsonPrimitive(CURRENT_SCHEMA_VERSION))
            put("extractions", doc.extractions!!)
        }
        PipelineJsonParser.parse(envelope.toString())
    }

    private fun runField(fieldKey: String, ocrText: String): String? {
        val steps = ociSpec.extractions.getValue(fieldKey).steps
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
        CERTIFICATE OF REGISTRATION
        OVERSEAS CITIZEN OF INDIA
        Sr. No. A 347903
        Surname
        GUPTA
        Given Name(s)
        MANISHA
        Nationality USA
        Sex F
        Date of Birth 25/12/1975
        Place of Birth
        INDIA
        Occupation
        SOFTWARE ENGINEER
        Place of Issue HOUSTON
        Date of Issue 01/05/2008
        Valid till LIFELONG
        Passport Number Z1234567
        Name of Father RAJESH GUPTA
        Name of Mother SUNITA GUPTA
        Name of Spouse
        Address 12 TEST STREET, HOUSTON, USA
        File No. 123456
    """.trimIndent()

    @Test
    fun `extracts printed OCI fields from synthetic OCR text`() {
        assertThat(runField("document_number", syntheticOcr)).isEqualTo("A347903")
        assertThat(runField("place_of_birth", syntheticOcr)).isEqualTo("INDIA")
        assertThat(runField("occupation", syntheticOcr)).isEqualTo("SOFTWARE ENGINEER")
        assertThat(runField("place_of_issue", syntheticOcr)).isEqualTo("HOUSTON")
        assertThat(runField("date_of_issue", syntheticOcr)).isEqualTo("01/05/2008")
        assertThat(runField("valid_till", syntheticOcr)).isEqualTo("LIFELONG")
        assertThat(runField("foreign_passport_number", syntheticOcr)).isEqualTo("Z1234567")
        assertThat(runField("father_name", syntheticOcr)).isEqualTo("RAJESH GUPTA")
        assertThat(runField("mother_name", syntheticOcr)).isEqualTo("SUNITA GUPTA")
        assertThat(runField("address", syntheticOcr)).isEqualTo("12 TEST STREET, HOUSTON, USA")
        assertThat(runField("file_number", syntheticOcr)).isEqualTo("123456")
    }

    @Test
    fun `OCI MRZ populates declared core fields`() {
        val raw = File("src/main/assets/packs/in/oci.json").readText(Charsets.UTF_8)
        val doc = RegionPackParser.parseDocumentType("in", raw)
        val line1 = "V<INDGUPTA<<MANISHA".padEnd(44, '<')
        val docRaw = "A1234567<".padEnd(9, '<')
        val dobRaw = "751225"
        val line2 = buildString {
            append(docRaw)
            append(com.impactflowlabs.cardkeeper.capture.IcaoMrzParser.computeCheckDigit(docRaw))
            append("USA")
            append(dobRaw)
            append(com.impactflowlabs.cardkeeper.capture.IcaoMrzParser.computeCheckDigit(dobRaw))
            append("F<<<<<<")
        }.padEnd(44, '<')
        val result = IcaoMrzCaptureEngine().extract(
            CaptureRequest(
                qualifiedTypeId = "in:oci",
                preferredEngine = CAPTURE_ENGINE_ICAO_MRZ,
                ocrText = "$line1\n$line2"
            )
        )

        assertThat(result.fields["document_number"]).isEqualTo("A1234567")
        assertThat(result.fields["surname"]).isEqualTo("GUPTA")
        assertThat(result.fields["given_names"]).isEqualTo("MANISHA")
        assertThat(result.fields["nationality"]).isEqualTo("USA")
        assertThat(result.fields["dob"]).isEqualTo("1975-12-25")
        assertThat(result.fields["sex"]).isEqualTo("F")

        val declaredKeys = doc.fields.map { it.key }.toSet()
        val applied = result.fields.filterKeys { it in declaredKeys }
        assertThat(applied.keys).containsExactly(
            "document_number",
            "surname",
            "given_names",
            "nationality",
            "dob",
            "sex"
        )
    }
}
