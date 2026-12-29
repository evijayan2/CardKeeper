package com.impactflowlabs.cardkeeper.util.pipeline

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.pipeline.PipelineDependencySorter
import com.impactflowlabs.cardkeeper.pipeline.PipelineStep
import com.impactflowlabs.cardkeeper.pipeline.RegexExtractor
import com.impactflowlabs.cardkeeper.pipeline.RejectIfEvaluator
import com.impactflowlabs.cardkeeper.pipeline.ValidateEvaluator
import org.junit.jupiter.api.Test
import java.io.File

class PanCardPipelineAssetTest {

    private val spec by lazy {
        val asset = File("src/main/assets/packs/in/pan.json")
        parsePipelineSpecFromAssetJson(asset.readText())
    }

    @Test
    fun `topological sort executes holder_name before father_name`() {
        val order = PipelineDependencySorter.sort(spec.extractions)
        assertThat(order.indexOf("holder_name")).isLessThan(order.indexOf("father_name"))
    }

    @Test
    fun `extracts valid PAN number and DOB`() {
        val panPipeline = spec.extractions.getValue("pan_number")
        val panRegex = panPipeline.steps.filterIsInstance<PipelineStep.RegexMatch>().single()
        val panValidate = panPipeline.steps.filterIsInstance<PipelineStep.Validate>().single()

        val matches = RegexExtractor.extractAll("Permanent Account Number ABCDE1234F", panRegex)
            .filter { ValidateEvaluator.isValid(it, panValidate) }
        assertThat(matches).containsExactly("ABCDE1234F")

        val dobRegex = spec.extractions.getValue("dob")
            .steps.filterIsInstance<PipelineStep.RegexMatch>().single()
        assertThat(RegexExtractor.extractAll("DOB: 15/08/1992", dobRegex))
            .containsExactly("15/08/1992")
    }

    @Test
    fun `extracts labeled holder_name and father_name across newlines without collision`() {
        val sampleText = """
            INCOME TAX DEPARTMENT
            GOVT OF INDIA
            Name
            JANE MARIE DOE
            Father's Name
            JOHN DOE
        """.trimIndent()

        val holderPipeline = spec.extractions.getValue("holder_name")
        val holderRegex = holderPipeline.steps.filterIsInstance<PipelineStep.RegexMatch>().single()
        val holder = RegexExtractor.extractAll(sampleText, holderRegex).single()
        assertThat(holder).isEqualTo("JANE MARIE DOE")

        val fatherPipeline = spec.extractions.getValue("father_name")
        val fatherRegex = fatherPipeline.steps.filterIsInstance<PipelineStep.RegexMatch>().single()
        val father = RegexExtractor.extractAll(sampleText, fatherRegex).single()
        assertThat(father).isEqualTo("JOHN DOE")
    }

    @Test
    fun `extracts classic unlabeled physical PAN card layout with father name right after holder name`() {
        // Classic Indian physical PAN card design (unlabeled lines right below header)
        val lines = listOf(
            "INCOME TAX DEPARTMENT",
            "GOVT. OF INDIA",
            "JANE MARIE DOE",
            "JOHN DOE",
            "15/08/1992",
            "Permanent Account Number",
            "ABCDE1234F",
        )

        // 1. Holder name fallback extracts first valid name line after headers
        val holderFallback = spec.extractions.getValue("holder_name").fallback!!
        val holderSteps = holderFallback.fallbackSteps!!
        val holderRegex = holderSteps.filterIsInstance<PipelineStep.RegexMatch>().single()
        val holderValidate = holderSteps.filterIsInstance<PipelineStep.Validate>().single()
        val holderRejects = holderSteps.filterIsInstance<PipelineStep.RejectIf>()

        val holderName = lines.flatMap { RegexExtractor.extractAll(it, holderRegex) }
            .filter { ValidateEvaluator.isValid(it, holderValidate) }
            .filterNot { candidate -> holderRejects.any { RejectIfEvaluator.shouldReject(candidate, it, emptyMap()) } }
            .first()

        assertThat(holderName).isEqualTo("JANE MARIE DOE")

        // 2. Father name fallback extracts second valid name line, skipping holder_name via equals_field
        val fatherFallback = spec.extractions.getValue("father_name").fallback!!
        val fatherSteps = fatherFallback.fallbackSteps!!
        val fatherRegex = fatherSteps.filterIsInstance<PipelineStep.RegexMatch>().single()
        val fatherValidate = fatherSteps.filterIsInstance<PipelineStep.Validate>().single()
        val fatherRejects = fatherSteps.filterIsInstance<PipelineStep.RejectIf>()
        val extracted = mapOf("holder_name" to holderName)

        val fatherName = lines.flatMap { RegexExtractor.extractAll(it, fatherRegex) }
            .filter { ValidateEvaluator.isValid(it, fatherValidate) }
            .filterNot { candidate -> fatherRejects.any { RejectIfEvaluator.shouldReject(candidate, it, extracted) } }
            .first()

        assertThat(fatherName).isEqualTo("JOHN DOE")
    }

    @Test
    fun `extracts single word father name and initial holder name format correctly`() {
        val lines = listOf(
            "INCOME TAX DEPARTMENT",
            "GOVT. OF INDIA",
            "D MANIKANDAN",
            "DURAISAMY",
            "16/07/1986",
            "Permanent Account Number",
            "BNZPM2501F",
            "D. manikandan",
            "Signature",
        )

        // 1. Holder name
        val holderFallback = spec.extractions.getValue("holder_name").fallback!!
        val holderSteps = holderFallback.fallbackSteps!!
        val holderRegex = holderSteps.filterIsInstance<PipelineStep.RegexMatch>().single()
        val holderValidate = holderSteps.filterIsInstance<PipelineStep.Validate>().single()
        val holderRejects = holderSteps.filterIsInstance<PipelineStep.RejectIf>()

        val holderName = lines.flatMap { RegexExtractor.extractAll(it, holderRegex) }
            .filter { ValidateEvaluator.isValid(it, holderValidate) }
            .filterNot { candidate -> holderRejects.any { RejectIfEvaluator.shouldReject(candidate, it, emptyMap()) } }
            .first()

        assertThat(holderName).isEqualTo("D MANIKANDAN")

        // 2. Father name (single word DURAISAMY)
        val fatherFallback = spec.extractions.getValue("father_name").fallback!!
        val fatherSteps = fatherFallback.fallbackSteps!!
        val fatherRegex = fatherSteps.filterIsInstance<PipelineStep.RegexMatch>().single()
        val fatherValidate = fatherSteps.filterIsInstance<PipelineStep.Validate>().single()
        val fatherRejects = fatherSteps.filterIsInstance<PipelineStep.RejectIf>()
        val extracted = mapOf("holder_name" to holderName)

        val fatherName = lines.flatMap { RegexExtractor.extractAll(it, fatherRegex) }
            .filter { ValidateEvaluator.isValid(it, fatherValidate) }
            .filterNot { candidate -> fatherRejects.any { RejectIfEvaluator.shouldReject(candidate, it, extracted) } }
            .first()

        assertThat(fatherName).isEqualTo("DURAISAMY")

        // 3. PAN number
        val panPipeline = spec.extractions.getValue("pan_number")
        val panRegex = panPipeline.steps.filterIsInstance<PipelineStep.RegexMatch>().single()
        val panValidate = panPipeline.steps.filterIsInstance<PipelineStep.Validate>().single()
        val pan = lines.flatMap { RegexExtractor.extractAll(it, panRegex) }
            .filter { ValidateEvaluator.isValid(it, panValidate) }
            .first()

        assertThat(pan).isEqualTo("BNZPM2501F")

        // 4. DOB
        val dobRegex = spec.extractions.getValue("dob")
            .steps.filterIsInstance<PipelineStep.RegexMatch>().single()
        val dob = lines.flatMap { RegexExtractor.extractAll(it, dobRegex) }.first()

        assertThat(dob).isEqualTo("16/07/1986")
    }

    @Test
    fun `extracts DOB and Date of Incorporation across various formats`() {
        val dobRegex = spec.extractions.getValue("dob")
            .steps.filterIsInstance<PipelineStep.RegexMatch>().single()

        assertThat(RegexExtractor.extractAll("DOB: 15/08/1992", dobRegex))
            .containsExactly("15/08/1992")
        assertThat(RegexExtractor.extractAll("Date of Birth: 01-01-1985", dobRegex))
            .containsExactly("01-01-1985")
        assertThat(RegexExtractor.extractAll("Date of Incorporation: 25/11/2010", dobRegex))
            .containsExactly("25/11/2010")
    }

    @Test
    fun `holder_name and father_name fallbacks cover validate and reject_if failures`() {
        assertThat(spec.extractions.getValue("holder_name").fallback?.onStepFail).isEqualTo("validate")
        assertThat(spec.extractions.getValue("father_name").fallback?.onStepFail).isEqualTo("validate")
    }
}
