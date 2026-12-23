package com.impactflowlabs.cardkeeper.util.pipeline

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class OcrBenchmarkEvaluatorTest {

    @Test
    fun `evaluates all 7 fields, optional corporate_name, scheme gate, phone-equals-PAN gate, and zero-PII report`() {
        val personalCase = GoldenCardCase(
            caseId = "P1",
            style = CardStyle.MIXED_LINE_SECURITY_CODE,
            expectedPan = "4532015112830366",
            expectedScheme = "Visa",
            expectedCvv = "712",
            expectedCardholderName = "JANE MARIE DOE",
            printedIssuer = "usbank.com",
            expectedIssuer = "U.S. Bank",
            expectedCorporateName = null,
            expectedCustomerServiceNumber = "800-285-8585"
        )

        val corpCase = GoldenCardCase(
            caseId = "C1",
            style = CardStyle.CORPORATE,
            expectedPan = "378282246310005",
            expectedScheme = "Amex",
            expectedCvv = "7391",
            expectedCardholderName = "MICHAEL TORRES",
            printedIssuer = "AMEX",
            expectedIssuer = "American Express",
            expectedCorporateName = "IMPACTFLOW LABS LLC",
            expectedCustomerServiceNumber = "800-492-3344",
            singleSideLayout = true
        )

        val eval1 = OcrBenchmarkEvaluator.evaluateCase(
            testCase = personalCase,
            actualFields = mapOf(
                "card_number" to "4532015112830366",
                "card_scheme" to "Visa",
                "cvv" to "712",
                "cardholder_name" to "JANE MARIE DOE",
                "issuer" to "U.S. Bank",
                "customer_service_number" to "1-800-285-8585"
            ),
            fallbackTriggered = false,
            latencyMs = 115
        )

        val eval2 = OcrBenchmarkEvaluator.evaluateCase(
            testCase = corpCase,
            actualFields = mapOf(
                "card_number" to "378282246310005",
                "card_scheme" to "Amex",
                "cvv" to "0005", // Last-4 trap failure
                "cardholder_name" to "MICHAEL TORRES",
                "issuer" to "American Express",
                "corporate_name" to "IMPACTFLOW LABS LLC",
                "customer_service_number" to "378282246310005" // Phone equals PAN failure
            ),
            fallbackTriggered = true,
            latencyMs = 230,
            failedSteps = listOf("cvv:reject_if", "customer_service_number:reject_if")
        )

        val summary = OcrBenchmarkEvaluator.summarize(listOf(eval1, eval2))

        assertThat(summary.totalCases).isEqualTo(2)
        assertThat(summary.schemeAccuracyOnValidPans).isEqualTo(1.0)
        assertThat(summary.panAndCvvCombinedAccuracy).isWithin(0.001).of(0.75)
        assertThat(summary.last4FalsePositiveCount).isEqualTo(1)
        assertThat(summary.phoneEqualsPanCount).isEqualTo(1)
        assertThat(summary.fieldMetrics["corporate_name"]?.expectedCount).isEqualTo(1)
        assertThat(summary.fieldMetrics["corporate_name"]?.truePositives).isEqualTo(1)
        assertThat(summary.fieldMetrics["issuer"]?.recall).isEqualTo(1.0)

        // Strict Zero-PII verification on Markdown report
        val report = summary.toMarkdownReport()
        assertThat(report).doesNotContain("4532015112830366")
        assertThat(report).doesNotContain("378282246310005")
        assertThat(report).doesNotContain("JANE MARIE DOE")
        assertThat(report).doesNotContain("IMPACTFLOW LABS LLC")
        assertThat(report).doesNotContain("712")
        assertThat(report).contains("C1")
        assertThat(report).contains("`card_scheme`")
    }
}
