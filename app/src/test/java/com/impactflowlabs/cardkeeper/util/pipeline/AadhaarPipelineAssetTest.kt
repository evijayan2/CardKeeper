package com.impactflowlabs.cardkeeper.util.pipeline

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.pipeline.PipelineJsonParser
import com.impactflowlabs.cardkeeper.pipeline.PipelineStep
import com.impactflowlabs.cardkeeper.pipeline.RegexExtractor
import com.impactflowlabs.cardkeeper.pipeline.RejectIfEvaluator
import com.impactflowlabs.cardkeeper.pipeline.ValidateEvaluator
import org.junit.jupiter.api.Test
import java.io.File

class AadhaarPipelineAssetTest {

    private val spec by lazy {
        val asset = File("src/main/assets/packs/in/aadhaar.json")
        parsePipelineSpecFromAssetJson(asset.readText())
    }

    @Test
    fun `extracts spaced and compact 12-digit UID while rejecting all zeros`() {
        val uidPipeline = spec.extractions.getValue("uid")
        val regex = uidPipeline.steps.filterIsInstance<PipelineStep.RegexMatch>().single()
        val reject = uidPipeline.steps.filterIsInstance<PipelineStep.RejectIf>().single()

        assertThat(
            RegexExtractor.extractAll("2345 6789 0123", regex)
                .filterNot { RejectIfEvaluator.shouldReject(it, reject, emptyMap()) }
        ).containsExactly("234567890123")

        assertThat(
            RegexExtractor.extractAll("0000 0000 0000", regex)
                .filterNot { RejectIfEvaluator.shouldReject(it, reject, emptyMap()) }
        ).isEmpty()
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
