package com.impactflowlabs.cardkeeper.util.pipeline

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.pipeline.AbaRoutingValidator
import com.impactflowlabs.cardkeeper.pipeline.PipelineDependencySorter
import com.impactflowlabs.cardkeeper.pipeline.PipelineJsonParser
import com.impactflowlabs.cardkeeper.pipeline.PipelineStep
import com.impactflowlabs.cardkeeper.pipeline.RegexExtractor
import com.impactflowlabs.cardkeeper.pipeline.RejectIfEvaluator
import com.impactflowlabs.cardkeeper.pipeline.ValidateEvaluator
import org.junit.jupiter.api.Test
import java.io.File

class ChequePipelineAssetTest {

    private val spec by lazy {
        val asset = File("src/main/assets/packs/global/cheque.json")
        parsePipelineSpecFromAssetJson(asset.readText())
    }

    @Test
    fun `topological sort orders routing_number before account_number before cheque_number`() {
        val order = PipelineDependencySorter.sort(spec.extractions)
        assertThat(order.indexOf("routing_number")).isLessThan(order.indexOf("account_number"))
        assertThat(order.indexOf("account_number")).isLessThan(order.indexOf("cheque_number"))
    }

    @Test
    fun `extracts US MICR routing, account, and cheque numbers without collisions`() {
        val micrLine = "⑆021000021⑆ ⑈123456789012⑈ 1042"

        val routingRegex = spec.extractions.getValue("routing_number")
            .steps.filterIsInstance<PipelineStep.RegexMatch>().single()
        val routingCandidates = RegexExtractor.extractAll(micrLine, routingRegex)
            .filter { AbaRoutingValidator.isValid(it) }
        assertThat(routingCandidates).containsExactly("021000021")

        val extracted = mapOf("routing_number" to routingCandidates.first())

        val accountPipeline = spec.extractions.getValue("account_number")
        val accountRegex = accountPipeline.steps.filterIsInstance<PipelineStep.RegexMatch>().single()
        val accountReject = accountPipeline.steps.filterIsInstance<PipelineStep.RejectIf>().single()
        val accountCandidates = RegexExtractor.extractAll(micrLine, accountRegex)
            .filterNot { RejectIfEvaluator.shouldReject(it, accountReject, extracted) }
        assertThat(accountCandidates).containsExactly("123456789012")

        val withAccount = extracted + ("account_number" to accountCandidates.first())

        val chequePipeline = spec.extractions.getValue("cheque_number")
        val chequeRegex = chequePipeline.steps.filterIsInstance<PipelineStep.RegexMatch>().single()
        val chequeRejects = chequePipeline.steps.filterIsInstance<PipelineStep.RejectIf>()
        val chequeCandidates = RegexExtractor.extractAll(micrLine, chequeRegex)
            .filterNot { candidate -> chequeRejects.any { RejectIfEvaluator.shouldReject(candidate, it, withAccount) } }
        assertThat(chequeCandidates).containsExactly("1042")
    }

    @Test
    fun `routing_number fallback accepts 9-digit Indian MICR code when ABA checksum fails`() {
        val indianMicr = "400002015"
        assertThat(AbaRoutingValidator.isValid(indianMicr)).isFalse()

        val fallback = spec.extractions.getValue("routing_number").fallback!!
        assertThat(fallback.onStepFail).isEqualTo("validate")

        val fallbackRegex = fallback.fallbackSteps!!.filterIsInstance<PipelineStep.RegexMatch>().single()
        assertThat(RegexExtractor.extractAll(indianMicr, fallbackRegex)).containsExactly("400002015")
    }

    @Test
    fun `extracts Indian IFSC code with or without label`() {
        val ifscRegex = spec.extractions.getValue("ifsc_code")
            .steps.filterIsInstance<PipelineStep.RegexMatch>().single()

        assertThat(RegexExtractor.extractAll("IFSC Code: SBIN0001234", ifscRegex))
            .containsExactly("SBIN0001234")
        assertThat(RegexExtractor.extractAll("HDFC0000542", ifscRegex))
            .containsExactly("HDFC0000542")
    }

    @Test
    fun `normalizes known banks and falls back to generic credit union header`() {
        val bankPipeline = spec.extractions.getValue("bank_name")
        val primaryRegex = bankPipeline.steps.filterIsInstance<PipelineStep.RegexMatch>().single()
        assertThat(RegexExtractor.extractAll("SBI Main Branch", primaryRegex))
            .containsExactly("State Bank of India")

        val fallback = bankPipeline.fallback!!
        assertThat(fallback.onStepFail).isEqualTo("regex")
        val fallbackRegex = fallback.fallbackSteps!!.filterIsInstance<PipelineStep.RegexMatch>().single()
        assertThat(RegexExtractor.extractAll("Pacific Federal Credit Union", fallbackRegex))
            .containsExactly("Pacific Federal Credit Union")
    }

    @Test
    fun `holder_name rejects cheque boilerplate and accepts valid personal names`() {
        val namePipeline = spec.extractions.getValue("holder_name")
        val regex = namePipeline.steps.filterIsInstance<PipelineStep.RegexMatch>().single()
        val validate = namePipeline.steps.filterIsInstance<PipelineStep.Validate>().single()
        val reject = namePipeline.steps.filterIsInstance<PipelineStep.RejectIf>().single()

        val accepted = listOf("Jane Marie Doe", "Pay to the order of", "First National Bank")
            .flatMap { RegexExtractor.extractAll(it, regex) }
            .filter { ValidateEvaluator.isValid(it, validate) }
            .filterNot { RejectIfEvaluator.shouldReject(it, reject, emptyMap()) }

        assertThat(accepted).containsExactly("Jane Marie Doe")
    }
}
