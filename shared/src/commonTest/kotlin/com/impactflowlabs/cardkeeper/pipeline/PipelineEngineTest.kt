package com.impactflowlabs.cardkeeper.pipeline

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class PipelineEngineTest {

    private val referenceCreditCardJson = """
        {
          "schemaVersion": 1,
          "extractions": {
            "cvv": {
              "steps": [
                { "op": "crop", "anchor": "CVV", "paddingPx": 8 },
                { "op": "threshold", "value": 180 },
                { "op": "ocr", "engine": "mlkit_text", "scope": "working" },
                { "op": "validate", "rule": "regex", "pattern": "^[0-9]{3,4}$" },
                { "op": "reject_if", "rule": "equals_suffix", "refField": "card_number", "length": 4 }
              ],
              "fallback": {
                "onStepFail": "validate",
                "override": { "stepIndex": 0, "paddingPx": 12 }
              }
            },
            "card_number": {
              "steps": [
                { "op": "ocr", "engine": "mlkit_text", "scope": "full" },
                { "op": "regex", "pattern": "\\b(?:\\d[ -]*?){13,19}\\b", "strip": "[ -]" },
                { "op": "validate", "rule": "luhn" }
              ]
            }
          }
        }
    """.trimIndent()

    @Test
    fun `parses credit card spec and sorts card_number before cvv`() {
        val spec = PipelineJsonParser.parse(referenceCreditCardJson)
        assertThat(spec.schemaVersion).isEqualTo(1)
        assertThat(spec.extractions.keys).containsExactly("cvv", "card_number")

        val order = PipelineDependencySorter.sort(spec.extractions)
        assertThat(order).containsExactly("card_number", "cvv").inOrder()
    }

    @Test
    fun `rejects unknown op with UnsupportedPipelineException`() {
        val badJson = """
            {
              "schemaVersion": 1,
              "extractions": {
                "cvv": { "steps": [ { "op": "magic_ai_guess" } ] }
              }
            }
        """.trimIndent()

        assertThrows<UnsupportedPipelineException> {
            PipelineJsonParser.parse(badJson)
        }
    }

    @Test
    fun `rejects unsupported schemaVersion with UnsupportedPipelineException`() {
        val futureJson = """
            { "schemaVersion": 99, "extractions": {} }
        """.trimIndent()

        assertThrows<UnsupportedPipelineException> {
            PipelineJsonParser.parse(futureJson)
        }
    }

    @Test
    fun `detects circular refField dependency`() {
        val cyclic = mapOf(
            "a" to FieldPipeline(listOf(PipelineStep.RejectIf("equals_suffix", "b", 4))),
            "b" to FieldPipeline(listOf(PipelineStep.RejectIf("equals_suffix", "a", 4)))
        )

        assertThrows<CircularPipelineDependencyException> {
            PipelineDependencySorter.sort(cyclic)
        }
    }

    @Test
    fun `luhn validator accepts valid PANs and rejects invalid check digits`() {
        assertThat(LuhnValidator.isValid("4532015112830366")).isTrue()  // Valid 16-digit Visa test PAN
        assertThat(LuhnValidator.isValid("378282246310005")).isTrue()   // Valid 15-digit Amex test PAN
        assertThat(LuhnValidator.isValid("4532015112830367")).isFalse() // Bad check digit
        assertThat(LuhnValidator.isValid("1234")).isFalse()             // Too short
    }

    @Test
    fun `reject_if rejects last 4 digits of card_number as CVV`() {
        val extracted = mapOf("card_number" to "4532015112830366")
        val rule = PipelineStep.RejectIf(rule = "equals_suffix", refField = "card_number", length = 4)

        assertThat(RejectIfEvaluator.shouldReject("0366", rule, extracted)).isTrue()
        assertThat(RejectIfEvaluator.shouldReject("842", rule, extracted)).isFalse()
        assertThat(RejectIfEvaluator.shouldReject("7391", rule, extracted)).isFalse()
    }
}
