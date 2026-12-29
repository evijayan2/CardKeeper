package com.impactflowlabs.cardkeeper.util.pipeline

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.pipeline.PipelineJsonParser
import com.impactflowlabs.cardkeeper.pipeline.PipelineStep
import com.impactflowlabs.cardkeeper.pipeline.RegexExtractor
import org.junit.jupiter.api.Test
import java.io.File

class CreditCardPipelineAssetTest {

    private val spec by lazy {
        val asset = File("src/main/assets/packs/global/credit_card.json")
        parsePipelineSpecFromAssetJson(asset.readText())
    }

    @Test
    fun `labeled expiry takes priority over unrelated date lines`() {
        val pipeline = spec.extractions.getValue("expiry_date")
        val primaryRegex = pipeline.steps.filterIsInstance<PipelineStep.RegexMatch>().single()
        val lines = listOf(
            "18458 06/25 933",
            "Valid Thru 09/30 Security Code 712"
        )

        val matches = lines.flatMap { RegexExtractor.extractAll(it, primaryRegex) }
        assertThat(matches).containsExactly("09/30")
    }

    @Test
    fun `unlabeled expiry falls back to generic date pattern`() {
        val pipeline = spec.extractions.getValue("expiry_date")
        val fallbackRegex = pipeline.fallback!!.fallbackSteps!!
            .filterIsInstance<PipelineStep.RegexMatch>().single()

        assertThat(RegexExtractor.extractAll("18458 06/25 933", fallbackRegex))
            .containsExactly("06/25")
    }

    @Test
    fun `customer service number works at any position and prefers toll-free over international`() {
        val pipeline = spec.extractions.getValue("customer_service_number")
        val positionFilter = pipeline.steps.filterIsInstance<PipelineStep.PositionFilter>().single()
        val phoneRegex = pipeline.steps.filterIsInstance<PipelineStep.RegexMatch>().single()

        assertThat(positionFilter.region).isEqualTo("anywhere")
        assertThat(
            RegexExtractor.extractAll(
                "usbank.com | US 800-555-0199 | Intl 701-555-0123",
                phoneRegex
            ).first()
        ).isEqualTo("800-555-0199")
    }

    @Test
    fun `cardholder name works anywhere and survives merge with corporate line`() {
        val pipeline = spec.extractions.getValue("cardholder_name")
        val positionFilter = pipeline.steps.filterIsInstance<PipelineStep.PositionFilter>().single()
        val nameRegex = pipeline.steps.filterIsInstance<PipelineStep.RegexMatch>().single()

        assertThat(positionFilter.region).isEqualTo("anywhere")
        assertThat(RegexExtractor.extractAll("JANE MARIE DOE", nameRegex).first())
            .isEqualTo("JANE MARIE DOE")
        assertThat(RegexExtractor.extractAll("JANE DOE IMPACTFLOW LABS LLC", nameRegex).first())
            .isEqualTo("JANE DOE")
    }

    @Test
    fun `jpmorgan is recognized as corporate name and issuer`() {
        val corpRegex = spec.extractions.getValue("corporate_name")
            .steps.filterIsInstance<PipelineStep.RegexMatch>().single()
        val issuerRegex = spec.extractions.getValue("issuer")
            .steps.filterIsInstance<PipelineStep.RegexMatch>().single()

        assertThat(RegexExtractor.extractAll("JPMorgan", corpRegex).first())
            .isEqualTo("JPMorgan")
        assertThat(RegexExtractor.extractAll("JPMorgan", issuerRegex))
            .contains("JPMorgan")
    }

    @Test
    fun `expiry fallback explicitly triggers on regex failure and card_number avoids duplicate pattern`() {
        val expiryFallback = spec.extractions.getValue("expiry_date").fallback!!
        assertThat(expiryFallback.onStepFail).isEqualTo("regex")

        val panRegex = spec.extractions.getValue("card_number")
            .steps.filterIsInstance<PipelineStep.RegexMatch>().single()
        assertThat(panRegex.resolvedPatterns()).hasSize(1)
        assertThat(RegexExtractor.extractAll("4532 0151 1283 0366", panRegex))
            .containsExactly("4532015112830366")
    }
}
