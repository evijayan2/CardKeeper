package com.impactflowlabs.cardkeeper.util.pipeline

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.pipeline.PipelineDependencySorter
import com.impactflowlabs.cardkeeper.pipeline.PipelineJsonParser
import com.impactflowlabs.cardkeeper.pipeline.PipelineStep
import com.impactflowlabs.cardkeeper.pipeline.RegexExtractor
import com.impactflowlabs.cardkeeper.pipeline.RejectIfEvaluator
import com.impactflowlabs.cardkeeper.pipeline.ValidateEvaluator
import org.junit.jupiter.api.Test
import java.io.File

class PanCardPipelineAssetTest {

    private val spec by lazy {
        val asset = File("src/main/assets/pipelines/pan_card.json")
        PipelineJsonParser.parse(asset.readText())
    }

    @Test
    fun `topological sort executes father_name before holder_name`() {
        val order = PipelineDependencySorter.sort(spec.extractions)
        assertThat(order.indexOf("father_name")).isLessThan(order.indexOf("holder_name"))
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

        val fatherRegex = spec.extractions.getValue("father_name")
            .steps.filterIsInstance<PipelineStep.RegexMatch>().single()
        val father = RegexExtractor.extractAll(sampleText, fatherRegex).single()
        assertThat(father).isEqualTo("JOHN DOE")

        val holderPipeline = spec.extractions.getValue("holder_name")
        val holderRegex = holderPipeline.steps.filterIsInstance<PipelineStep.RegexMatch>().single()
        val holderRejects = holderPipeline.steps.filterIsInstance<PipelineStep.RejectIf>()
        val extracted = mapOf("father_name" to father)

        val holder = RegexExtractor.extractAll(sampleText, holderRegex)
            .filterNot { candidate -> holderRejects.any { RejectIfEvaluator.shouldReject(candidate, it, extracted) } }
        assertThat(holder).containsExactly("JANE MARIE DOE")
    }

    @Test
    fun `holder_name fallback rejects header boilerplate and father_name`() {
        val fallback = spec.extractions.getValue("holder_name").fallback!!
        assertThat(fallback.onStepFail).isEqualTo("regex")

        val steps = fallback.fallbackSteps!!
        val regex = steps.filterIsInstance<PipelineStep.RegexMatch>().single()
        val validate = steps.filterIsInstance<PipelineStep.Validate>().single()
        val rejects = steps.filterIsInstance<PipelineStep.RejectIf>()
        val extracted = mapOf("father_name" to "JOHN DOE")

        val lines = listOf("INCOME TAX DEPARTMENT", "GOVT OF INDIA", "JOHN DOE", "JANE MARIE DOE")
        val accepted = lines.flatMap { RegexExtractor.extractAll(it, regex) }
            .filter { ValidateEvaluator.isValid(it, validate) }
            .filterNot { candidate -> rejects.any { RejectIfEvaluator.shouldReject(candidate, it, extracted) } }

        assertThat(accepted).containsExactly("JANE MARIE DOE")
    }
}
