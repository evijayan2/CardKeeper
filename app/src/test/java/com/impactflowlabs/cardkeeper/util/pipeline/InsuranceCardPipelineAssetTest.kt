package com.impactflowlabs.cardkeeper.util.pipeline

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.pipeline.PipelineStep
import com.impactflowlabs.cardkeeper.pipeline.RegexExtractor
import com.impactflowlabs.cardkeeper.pipeline.RejectIfEvaluator
import com.impactflowlabs.cardkeeper.pipeline.ValidateEvaluator
import org.junit.jupiter.api.Test
import java.io.File

class InsuranceCardPipelineAssetTest {

    private val spec by lazy {
        val asset = File("src/main/assets/packs/us/health_insurance.json")
        parsePipelineSpecFromAssetJson(asset.readText())
    }

    @Test
    fun `normalizes known provider and falls back for unknown insurer`() {
        val providerPipeline = spec.extractions.getValue("provider_name")
        val primaryRegex = providerPipeline.steps.filterIsInstance<PipelineStep.RegexMatch>().single()
        assertThat(RegexExtractor.extractAll("BlueCross BlueShield", primaryRegex))
            .contains("BlueCross BlueShield")
        assertThat(RegexExtractor.extractAll("UNITEDHEALTHCARE", primaryRegex))
            .containsExactly("UnitedHealthcare")

        val fallback = providerPipeline.fallback!!
        assertThat(fallback.onStepFail).isEqualTo("regex")
        val fbRegex = fallback.fallbackSteps!!.filterIsInstance<PipelineStep.RegexMatch>().single()
        val fbReject = fallback.fallbackSteps!!.filterIsInstance<PipelineStep.RejectIf>().single()
        val accepted = listOf("Member ID: 123", "Cascade Health Partners")
            .flatMap { RegexExtractor.extractAll(it, fbRegex) }
            .filterNot { RejectIfEvaluator.shouldReject(it, fbReject, emptyMap()) }
        assertThat(accepted).containsExactly("Cascade Health Partners")
    }

    @Test
    fun `extracts member_id, group_number, and policy_number on same line and next line`() {
        val memberRegex = spec.extractions.getValue("member_id")
            .steps.filterIsInstance<PipelineStep.RegexMatch>().single()
        assertThat(RegexExtractor.extractAll("Member ID: XYZ987654", memberRegex))
            .containsExactly("XYZ987654")
        assertThat(RegexExtractor.extractAll("Member ID\nXYZ987654", memberRegex))
            .containsExactly("XYZ987654")

        val groupRegex = spec.extractions.getValue("group_number")
            .steps.filterIsInstance<PipelineStep.RegexMatch>().single()
        assertThat(RegexExtractor.extractAll("Group No: GRP-4421", groupRegex))
            .containsExactly("GRP-4421")
        assertThat(RegexExtractor.extractAll("Group\nGRP-4421", groupRegex))
            .containsExactly("GRP-4421")

        val policyRegex = spec.extractions.getValue("policy_number")
            .steps.filterIsInstance<PipelineStep.RegexMatch>().single()
        assertThat(RegexExtractor.extractAll("Policy #: POL-88102", policyRegex))
            .containsExactly("POL-88102")
    }

    @Test
    fun `extracts plan_name and policy_holder_name cleanly`() {
        val planPipeline = spec.extractions.getValue("plan_name")
        val planRegex = planPipeline.steps.filterIsInstance<PipelineStep.RegexMatch>().single()
        assertThat(RegexExtractor.extractAll("Gold Choice Plus PPO", planRegex))
            .containsExactly("Gold Choice Plus PPO")

        val holderPipeline = spec.extractions.getValue("policy_holder_name")
        val holderRegex = holderPipeline.steps.filterIsInstance<PipelineStep.RegexMatch>().single()
        val holderValidate = holderPipeline.steps.filterIsInstance<PipelineStep.Validate>().single()
        val holderReject = holderPipeline.steps.filterIsInstance<PipelineStep.RejectIf>().single()
        val accepted = RegexExtractor.extractAll("Subscriber Name: Jane Doe", holderRegex)
            .filter { ValidateEvaluator.isValid(it, holderValidate) }
            .filterNot { RejectIfEvaluator.shouldReject(it, holderReject, emptyMap()) }
        assertThat(accepted).containsExactly("Jane Doe")
    }

    @Test
    fun `plan_name fallback covers validate failures`() {
        assertThat(spec.extractions.getValue("plan_name").fallback?.onStepFail).isEqualTo("validate")
    }
}
