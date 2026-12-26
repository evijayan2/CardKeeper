package com.impactflowlabs.cardkeeper.util.pipeline

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.pipeline.OcrLineBox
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
}
