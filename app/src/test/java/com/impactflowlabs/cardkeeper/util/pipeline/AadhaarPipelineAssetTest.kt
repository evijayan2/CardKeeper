package com.impactflowlabs.cardkeeper.util.pipeline

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.pipeline.AnchorScoreOp
import com.impactflowlabs.cardkeeper.pipeline.OcrLineBox
import com.impactflowlabs.cardkeeper.pipeline.PipelineCandidate
import com.impactflowlabs.cardkeeper.pipeline.PipelineStep
import com.impactflowlabs.cardkeeper.pipeline.RegexExtractor
import com.impactflowlabs.cardkeeper.pipeline.RejectIfEvaluator
import com.impactflowlabs.cardkeeper.pipeline.ValidateEvaluator
import com.impactflowlabs.cardkeeper.pipeline.VerhoeffValidator
import org.junit.jupiter.api.Test
import java.io.File

class AadhaarPipelineAssetTest {

    private val spec by lazy {
        val asset = File("src/main/assets/packs/in/aadhaar.json")
        parsePipelineSpecFromAssetJson(asset.readText())
    }

    private fun syntheticUid(payload11: String): String =
        payload11 + VerhoeffValidator.computeCheckDigit(payload11)

    @Test
    fun `extracts Verhoeff-valid spaced UID and repairs minor OCR confusion while rejecting invalid IDs`() {
        val uidPipeline = spec.extractions.getValue("uid")
        val regex = uidPipeline.steps.filterIsInstance<PipelineStep.RegexMatch>().single()
        val validate = uidPipeline.steps.filterIsInstance<PipelineStep.Validate>().single()
        val reject = uidPipeline.steps.filterIsInstance<PipelineStep.RejectIf>().single()

        val valid = syntheticUid("23456789012")
        val spaced = valid.chunked(4).joinToString(" ")
        val invalidChecksum = valid.dropLast(1) + if (valid.last() == '0') '1' else '0'
        val noisy = spaced.replaceFirst('0', 'O')

        fun runUid(input: String): List<String> = RegexExtractor.extractAll(input, regex)
            .mapNotNull { ValidateEvaluator.evaluateWithRepair(it, validate) }
            .filterNot { RejectIfEvaluator.shouldReject(it, reject, emptyMap()) }

        assertThat(runUid(spaced)).containsExactly(valid)
        assertThat(runUid(noisy)).containsExactly(valid)
        assertThat(runUid(invalidChecksum)).isEmpty()
        assertThat(runUid("0000 0000 0000")).isEmpty()
    }

    @Test
    fun `reject_if blocks all-zero, toll-free 1800, and 1947 helpline in isolation`() {
        val reject = spec.extractions.getValue("uid")
            .steps.filterIsInstance<PipelineStep.RejectIf>().single()

        val valid = syntheticUid("23456789012")
        val verhoeffValidTollFree = syntheticUid("18001234567")
        assertThat(VerhoeffValidator.isValid(verhoeffValidTollFree)).isTrue()

        assertThat(RejectIfEvaluator.shouldReject("000000000000", reject, emptyMap())).isTrue()
        assertThat(RejectIfEvaluator.shouldReject(verhoeffValidTollFree, reject, emptyMap())).isTrue()
        assertThat(RejectIfEvaluator.shouldReject("1947", reject, emptyMap())).isTrue()
        assertThat(RejectIfEvaluator.shouldReject(valid, reject, emptyMap())).isFalse()
    }

    @Test
    fun `anchor_score filters zero-anchor candidates and ranks closer anchor higher`() {
        val uidPipeline = spec.extractions.getValue("uid")
        val anchorStep = uidPipeline.steps.filterIsInstance<PipelineStep.AnchorScore>().single()
        val fallbackOverride = uidPipeline.fallback!!.override!!

        assertThat(anchorStep.scoring.minAutoFillScore).isEqualTo(0.85)
        assertThat(fallbackOverride.minAutoFillScore).isEqualTo(0.75)

        val unanchored = syntheticUid("34567890123")
        val fartherAnchored = syntheticUid("45678901234")
        val closerAnchored = syntheticUid("23456789012")

        val allLines = listOf(
            OcrLineBox(unanchored, left = 20, top = 20, right = 220, bottom = 40),
            OcrLineBox("Government of India", left = 20, top = 120, right = 260, bottom = 140),
            OcrLineBox(closerAnchored, left = 20, top = 148, right = 220, bottom = 168),
            OcrLineBox("Aadhaar", left = 20, top = 240, right = 120, bottom = 260),
            OcrLineBox(fartherAnchored, left = 20, top = 280, right = 220, bottom = 300)
        )
        val candidates = listOf(
            PipelineCandidate(unanchored, allLines[0], checksumPassed = true),
            PipelineCandidate(fartherAnchored, allLines[4], checksumPassed = true),
            PipelineCandidate(closerAnchored, allLines[2], checksumPassed = true)
        )

        val primaryRanked = AnchorScoreOp.filterAndRank(candidates, allLines, anchorStep)
        assertThat(primaryRanked.map { it.value })
            .containsExactly(closerAnchored, fartherAnchored)
            .inOrder()

        val fallbackStep = anchorStep.copy(
            maxDistanceRatio = fallbackOverride.maxDistanceRatio ?: anchorStep.maxDistanceRatio,
            scoring = anchorStep.scoring.copy(
                minAutoFillScore = fallbackOverride.minAutoFillScore ?: anchorStep.scoring.minAutoFillScore
            )
        )
        val fallbackRanked = AnchorScoreOp.filterAndRank(candidates, allLines, fallbackStep)
        assertThat(fallbackRanked.map { it.value })
            .containsExactly(closerAnchored, fartherAnchored, unanchored)
            .inOrder()
    }

    @Test
    fun `extracts DOB, year of birth, and normalized sex`() {
        val dobRegex = spec.extractions.getValue("dob")
            .steps.filterIsInstance<PipelineStep.RegexMatch>().single()
        assertThat(RegexExtractor.extractAll("DOB: 04/07/1990", dobRegex))
            .containsExactly("04/07/1990")
        assertThat(RegexExtractor.extractAll("Year of Birth: 1990", dobRegex))
            .containsExactly("1990")

        val sexRegex = spec.extractions.getValue("sex")
            .steps.filterIsInstance<PipelineStep.RegexMatch>().single()
        assertThat(RegexExtractor.extractAll("Female", sexRegex))
            .containsExactly("FEMALE")
    }

    @Test
    fun `holder_name rejects Aadhaar headers and accepts personal name`() {
        val namePipeline = spec.extractions.getValue("holder_name")
        val regex = namePipeline.steps.filterIsInstance<PipelineStep.RegexMatch>().single()
        val validate = namePipeline.steps.filterIsInstance<PipelineStep.Validate>().single()
        val reject = namePipeline.steps.filterIsInstance<PipelineStep.RejectIf>().single()

        val accepted = listOf(
            "Government of India",
            "Unique Identification Authority",
            "Aarav Kumar Sharma",
            "MALE"
        ).flatMap { RegexExtractor.extractAll(it, regex) }
            .filter { ValidateEvaluator.isValid(it, validate) }
            .filterNot { RejectIfEvaluator.shouldReject(it, reject, emptyMap()) }

        assertThat(accepted).containsExactly("Aarav Kumar Sharma")
    }

    private fun matchLikeInterpreter(text: String, step: PipelineStep.RegexMatch): List<String> {
        val lineMatches = text.lines().flatMap { RegexExtractor.extractAll(it, step) }
        return if (lineMatches.isNotEmpty()) lineMatches.distinct() else RegexExtractor.extractAll(text, step)
    }

    private fun runFieldPipeline(fieldId: String, text: String): String? {
        val pipeline = spec.extractions.getValue(fieldId)

        fun runSteps(steps: List<PipelineStep>): String? {
            val regex = steps.filterIsInstance<PipelineStep.RegexMatch>().single()
            val validate = steps.filterIsInstance<PipelineStep.Validate>().single()
            val reject = steps.filterIsInstance<PipelineStep.RejectIf>().firstOrNull()
            return matchLikeInterpreter(text, regex)
                .filter { ValidateEvaluator.isValid(it, validate) }
                .filterNot { reject != null && RejectIfEvaluator.shouldReject(it, reject, emptyMap()) }
                .firstOrNull()
        }

        val primary = runSteps(pipeline.steps)
        if (primary != null) return primary
        val fallbackSteps = pipeline.fallback?.fallbackSteps ?: return null
        return runSteps(fallbackSteps)
    }

    private fun runAddressPipeline(text: String): String? = runFieldPipeline("address", text)

    @Test
    fun `address and pincode handle structured labeled format with PinCode on next line`() {
        val ocrText = """
            Address: W/O: Sample Guardian,
            House/Bldg./Apt.: A/12,
            Street/Road/Lane: SAMPLE
            GARDEN AVENUE,
            Area/Locality/Sector:
            SAMPLE BLOCK,
            Village/Town/City: SampleCity,
            P.O.: Sample Office, State:
            Sample State, PinCode:
            560099
        """.trimIndent()

        assertThat(runAddressPipeline(ocrText)).isEqualTo(
            """
                W/O: Sample Guardian,
                House/Bldg./Apt.: A/12,
                Street/Road/Lane: SAMPLE
                GARDEN AVENUE,
                Area/Locality/Sector:
                SAMPLE BLOCK,
                Village/Town/City: SampleCity,
                P.O.: Sample Office, State:
                Sample State, PinCode:
                560099
            """.trimIndent()
        )
        assertThat(runFieldPipeline("pincode", ocrText)).isEqualTo("560099")
    }

    @Test
    fun `address and pincode do not truncate early at interleaved left-column PIN`() {
        // Simulates OcrTextLayoutOp merging a shorter regional-script left column's PIN
        // onto the middle row of the right-hand structured English address block.
        val ocrText = """
            Address: W/O: Sample Guardian,
            A/12 House/Bldg./Apt.: A/12,
            Street/Road/Lane: SAMPLE
            GARDEN AVENUE,
            560099 Area/Locality/Sector:
            SAMPLE BLOCK,
            Village/Town/City: SampleCity,
            P.O.: Sample Office, State:
            Sample State, PinCode:
            560099
        """.trimIndent()

        val address = runAddressPipeline(ocrText)
        assertThat(address).isNotNull()
        assertThat(address).endsWith("PinCode:\n560099")
        assertThat(address).contains("Village/Town/City: SampleCity")
        assertThat(runFieldPipeline("pincode", ocrText)).isEqualTo("560099")
    }

    @Test
    fun `address extracts multiline block after Address header and stops at PIN code`() {
        val ocrText = """
            Unique Identification Authority of India
            Address:
            S/O: Ramesh Kumar,
            12-34, MG Road, Indiranagar,
            Bengaluru,
            Karnataka - 560038
            1947
            help@uidai.gov.in
            www.uidai.gov.in
        """.trimIndent()

        assertThat(runAddressPipeline(ocrText)).isEqualTo(
            """
                S/O: Ramesh Kumar,
                12-34, MG Road, Indiranagar,
                Bengaluru,
                Karnataka - 560038
            """.trimIndent()
        )
        assertThat(runFieldPipeline("pincode", ocrText)).isEqualTo("560038")
    }

    @Test
    fun `address extracts multiline block starting on same line with spaced PIN code`() {
        val ocrText = """
            Address: S/O Rajesh Sharma, H.No 42,
            Sector 15, Near Metro Station,
            Noida, Uttar Pradesh, 201 301
            2345 6789 0123
        """.trimIndent()

        assertThat(runAddressPipeline(ocrText)).isEqualTo(
            """
                S/O Rajesh Sharma, H.No 42,
                Sector 15, Near Metro Station,
                Noida, Uttar Pradesh, 201 301
            """.trimIndent()
        )
        assertThat(runFieldPipeline("pincode", ocrText)).isEqualTo("201301")
    }

    @Test
    fun `address extracts single-line block and C-O fallback without English Address label`() {
        val singleLine = "Address: 12 MG Road, Bengaluru, Karnataka - 560001"
        assertThat(runAddressPipeline(singleLine))
            .isEqualTo("12 MG Road, Bengaluru, Karnataka - 560001")
        assertThat(runFieldPipeline("pincode", singleLine)).isEqualTo("560001")

        val noLabel = """
            Unique Identification Authority of India
            C/O: Anita Devi
            Plot 7, Gandhi Nagar
            Jaipur, Rajasthan - 302015
            1947 help@uidai.gov.in
        """.trimIndent()
        assertThat(runAddressPipeline(noLabel)).isEqualTo(
            """
                C/O: Anita Devi
                Plot 7, Gandhi Nagar
                Jaipur, Rajasthan - 302015
            """.trimIndent()
        )
    }

    @Test
    fun `address fallback captures multiline block without PIN and stops before footer`() {
        val missingPin = """
            Address:
            S/O: Mohan Lal,
            14/2 Park Street, Salt Lake,
            Kolkata, West Bengal
            1947
            help@uidai.gov.in
        """.trimIndent()

        assertThat(runAddressPipeline(missingPin)).isEqualTo(
            """
                S/O: Mohan Lal,
                14/2 Park Street, Salt Lake,
                Kolkata, West Bengal
            """.trimIndent()
        )
        assertThat(runFieldPipeline("pincode", missingPin)).isNull()
    }

    @Test
    fun `address rejects front-side text without PIN and spans containing DOB`() {
        val frontOnly = """
            Government of India
            Aarav Kumar Sharma
            S/O: Ramesh Kumar
            DOB: 04/07/1990
            MALE
            2345 6789 0123
        """.trimIndent()
        assertThat(runAddressPipeline(frontOnly)).isNull()

        val withDobSpan = """
            Address: S/O: Ramesh Kumar
            DOB: 04/07/1990
            Bengaluru - 560038
        """.trimIndent()
        assertThat(runAddressPipeline(withDobSpan)).isNull()
    }

    @Test
    fun `anchor_score prefers raw-valid candidate over closer repaired-valid candidate`() {
        val anchorStep = PipelineStep.AnchorScore(
            keywords = listOf("aadhaar"),
            preferredDirections = listOf("ABOVE", "LEFT"),
            maxDistanceRatio = 3.0
        )
        val rawValid = syntheticUid("23456789012")
        val repairedValid = syntheticUid("34567890123")
        val lines = listOf(
            OcrLineBox("Aadhaar", left = 20, top = 100, right = 120, bottom = 120),
            OcrLineBox(repairedValid, left = 20, top = 124, right = 220, bottom = 144),
            OcrLineBox(rawValid, left = 20, top = 156, right = 220, bottom = 176)
        )
        val candidates = listOf(
            PipelineCandidate(repairedValid, lines[1], checksumPassed = true, repaired = true),
            PipelineCandidate(rawValid, lines[2], checksumPassed = true, repaired = false)
        )

        val ranked = AnchorScoreOp.filterAndRank(candidates, lines, anchorStep, hasChecksumStep = true)
        assertThat(ranked.map { it.value }).containsExactly(rawValid, repairedValid).inOrder()
    }

    @Test
    fun `anchor_score works on non-checksum fields using default weights and cropped workingLineBoxes`() {
        val anchorStep = PipelineStep.AnchorScore(
            keywords = listOf("Name:"),
            preferredDirections = listOf("LEFT"),
            maxDistanceRatio = 2.5
        )
        // Cropped-frame coordinates (small local box, distinct from full-frame positions)
        val croppedLines = listOf(
            OcrLineBox("Name: Sample Person", left = 4, top = 2, right = 180, bottom = 22),
            OcrLineBox("Unanchored Text", left = 4, top = 80, right = 150, bottom = 100)
        )
        val candidates = listOf(
            PipelineCandidate("Unanchored Text", croppedLines[1], checksumPassed = false),
            PipelineCandidate("Sample Person", croppedLines[0], checksumPassed = false)
        )

        val ranked = AnchorScoreOp.filterAndRank(candidates, croppedLines, anchorStep, hasChecksumStep = false)
        assertThat(ranked.map { it.value }).containsExactly("Sample Person")
    }
}
