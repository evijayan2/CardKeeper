package com.impactflowlabs.cardkeeper.util.pipeline

import kotlin.math.ceil

enum class CardStyle {
    FLAT_PRINTED,
    EMBOSSED,
    DARK_BACKGROUND,
    LOW_LIGHT,
    MIXED_LINE_SECURITY_CODE,
    CORPORATE,
    AMEX_4_DIGIT,
    UNLABELED_AMEX_CID,
    LAST4_TRAP
}

data class GoldenCardCase(
    val caseId: String,
    val style: CardStyle,
    val expectedPan: String,
    val expectedScheme: String,
    val expectedCvv: String,
    val expectedCardholderName: String,
    val printedIssuer: String,
    val expectedIssuer: String,
    val expectedCorporateName: String? = null,
    val expectedCustomerServiceNumber: String,
    val expectedExpiry: String = "12/29",
    val cvvAnchorLabel: String = "CVV",
    val singleSideLayout: Boolean = false,
    val mixedLineLayout: Boolean = false,
    val unlabeledCvv: Boolean = false,
    val includeLast4Trap: Boolean = false
)

data class FieldEvaluation(
    val expectedPresent: Boolean,
    val extracted: Boolean,
    val matched: Boolean
)

data class CaseEvaluation(
    val caseId: String,
    val style: CardStyle,
    val fieldResults: Map<String, FieldEvaluation>,
    val last4AcceptedAsCvv: Boolean,
    val phoneEqualsPan: Boolean,
    val fallbackTriggered: Boolean,
    val latencyMs: Long,
    val failedSteps: List<String> = emptyList()
) {
    val panMatched: Boolean get() = fieldResults["card_number"]?.matched == true
    val schemeMatched: Boolean get() = fieldResults["card_scheme"]?.matched == true
    val cvvMatched: Boolean get() = fieldResults["cvv"]?.matched == true
}

data class FieldMetrics(
    val fieldId: String,
    val truePositives: Int,
    val falsePositives: Int,
    val falseNegatives: Int,
    val expectedCount: Int
) {
    val precision: Double
        get() = if (truePositives + falsePositives == 0) 1.0 else truePositives.toDouble() / (truePositives + falsePositives)

    val recall: Double
        get() = if (expectedCount == 0) 1.0 else truePositives.toDouble() / expectedCount

    val accuracy: Double get() = recall
}

data class BenchmarkSummary(
    val totalCases: Int,
    val fieldMetrics: Map<String, FieldMetrics>,
    val panAndCvvCombinedAccuracy: Double,
    val schemeAccuracyOnValidPans: Double,
    val last4FalsePositiveCount: Int,
    val phoneEqualsPanCount: Int,
    val fallbackTriggerRate: Double,
    val p50LatencyMs: Long,
    val p95LatencyMs: Long,
    val maxLatencyMs: Long,
    val failures: List<CaseEvaluation>
) {
    fun toMarkdownReport(): String = buildString {
        appendLine("# KARDS-114 Expanded 7-Field OCR Regression Report (Schema v2)")
        appendLine()
        appendLine("- **Total Golden Cases:** $totalCases")
        appendLine("- **PAN + CVV Combined Accuracy:** ${"%.2f".format(panAndCvvCombinedAccuracy * 100)}% (Gate: >= 95.00%)")
        appendLine("- **Card Scheme Accuracy (on valid PANs):** ${"%.2f".format(schemeAccuracyOnValidPans * 100)}% (Gate: 100.00%)")
        appendLine("- **Last-4-as-CVV False Positives:** $last4FalsePositiveCount (Gate: 0)")
        appendLine("- **Phone-Equals-PAN False Positives:** $phoneEqualsPanCount (Gate: 0)")
        appendLine("- **Fallback Trigger Rate:** ${"%.2f".format(fallbackTriggerRate * 100)}%")
        appendLine("- **Latency (p50 / p95 / max):** ${p50LatencyMs}ms / ${p95LatencyMs}ms / ${maxLatencyMs}ms (Budget: < 400ms)")
        appendLine()
        appendLine("## Per-Field Precision & Recall (Zero PII)")
        appendLine("| Field ID | Expected | TP | FP | FN | Precision | Recall |")
        appendLine("| :--- | :---: | :---: | :---: | :---: | :---: | :---: |")
        for (fieldId in TRACKED_FIELDS) {
            val m = fieldMetrics[fieldId] ?: continue
            appendLine(
                "| `$fieldId` | ${m.expectedCount} | ${m.truePositives} | ${m.falsePositives} | ${m.falseNegatives} | " +
                    "${"%.2f".format(m.precision * 100)}% | ${"%.2f".format(m.recall * 100)}% |"
            )
        }
        appendLine()
        if (failures.isEmpty()) {
            appendLine("## Failures")
            appendLine("None. All $totalCases cases passed all 7 fields.")
        } else {
            appendLine("## Failing Cases (Metadata Only — Zero PII)")
            appendLine("| Case ID | Style | Failed Fields | Fallback | Failed Ops | Recommendation |")
            appendLine("| :--- | :--- | :--- | :---: | :--- | :--- |")
            for (f in failures) {
                val failedFieldNames = f.fieldResults
                    .filter { (_, ev) -> (ev.expectedPresent && !ev.matched) || (!ev.expectedPresent && ev.extracted) }
                    .keys
                    .joinToString(", ")
                val rec = when (f.style) {
                    CardStyle.LOW_LIGHT -> "Tune threshold (150-165) or add adaptive threshold fallback"
                    CardStyle.DARK_BACKGROUND -> "Check signature-strip contrast or invert-luminance fallback"
                    CardStyle.EMBOSSED -> "Increase fallback paddingPx (12 -> 16) for shadow offset"
                    CardStyle.UNLABELED_AMEX_CID -> "Verify anchor-free 4-digit Amex fallback regex"
                    CardStyle.MIXED_LINE_SECURITY_CODE -> "Verify candidate-level reject_if does not reject mixed line"
                    else -> "Inspect regex / position_filter boundaries in credit_card.json"
                }
                appendLine(
                    "| ${f.caseId} | ${f.style} | $failedFieldNames | ${f.fallbackTriggered} | " +
                        "${f.failedSteps.joinToString(",")} | $rec |"
                )
            }
        }
    }

    companion object {
        val TRACKED_FIELDS = listOf(
            "card_number",
            "card_scheme",
            "cvv",
            "cardholder_name",
            "issuer",
            "corporate_name",
            "customer_service_number"
        )
    }
}

object OcrBenchmarkEvaluator {

    fun evaluateCase(
        testCase: GoldenCardCase,
        actualFields: Map<String, String>,
        fallbackTriggered: Boolean,
        latencyMs: Long,
        failedSteps: List<String> = emptyList()
    ): CaseEvaluation {
        val actualPan = actualFields["card_number"]
        val actualScheme = actualFields["card_scheme"]
        val actualCvv = actualFields["cvv"]
        val actualName = actualFields["cardholder_name"]
        val actualIssuer = actualFields["issuer"]
        val actualCorp = actualFields["corporate_name"]
        val actualPhone = actualFields["customer_service_number"]

        val results = linkedMapOf(
            "card_number" to evalExact(testCase.expectedPan, actualPan),
            "card_scheme" to evalIgnoreCase(testCase.expectedScheme, actualScheme),
            "cvv" to evalExact(testCase.expectedCvv, actualCvv),
            "cardholder_name" to evalIgnoreCase(testCase.expectedCardholderName, actualName),
            "issuer" to evalIgnoreCase(testCase.expectedIssuer, actualIssuer),
            "corporate_name" to evalOptionalIgnoreCase(testCase.expectedCorporateName, actualCorp),
            "customer_service_number" to evalDigits(testCase.expectedCustomerServiceNumber, actualPhone)
        )

        val last4AcceptedAsCvv = !actualCvv.isNullOrBlank() && actualCvv == testCase.expectedPan.takeLast(4)
        val actualPhoneDigits = actualPhone.orEmpty().filter { it.isDigit() }
        val phoneEqualsPan = actualPhoneDigits.isNotEmpty() && (
            actualPhoneDigits == testCase.expectedPan ||
                testCase.expectedPan.contains(actualPhoneDigits) && actualPhoneDigits.length >= 12
            )

        return CaseEvaluation(
            caseId = testCase.caseId,
            style = testCase.style,
            fieldResults = results,
            last4AcceptedAsCvv = last4AcceptedAsCvv,
            phoneEqualsPan = phoneEqualsPan,
            fallbackTriggered = fallbackTriggered,
            latencyMs = latencyMs,
            failedSteps = failedSteps
        )
    }

    fun summarize(results: List<CaseEvaluation>): BenchmarkSummary {
        val total = results.size
        val metricsMap = linkedMapOf<String, FieldMetrics>()

        for (fieldId in BenchmarkSummary.TRACKED_FIELDS) {
            var tp = 0
            var fp = 0
            var fn = 0
            var expectedCount = 0

            for (r in results) {
                val ev = r.fieldResults[fieldId] ?: continue
                if (ev.expectedPresent) {
                    expectedCount++
                    when {
                        ev.matched -> tp++
                        ev.extracted -> fp++
                        else -> fn++
                    }
                } else if (ev.extracted) {
                    // Extracted a value when none should exist (e.g., corporate_name on personal card)
                    fp++
                }
            }
            metricsMap[fieldId] = FieldMetrics(fieldId, tp, fp, fn, expectedCount)
        }

        val panTp = metricsMap["card_number"]?.truePositives ?: 0
        val cvvTp = metricsMap["cvv"]?.truePositives ?: 0
        val panAndCvvAcc = if (total == 0) 0.0 else (panTp + cvvTp).toDouble() / (total * 2)

        val validPanCases = results.filter { it.panMatched }
        val schemeAccOnValidPans = if (validPanCases.isEmpty()) {
            0.0
        } else {
            validPanCases.count { it.schemeMatched }.toDouble() / validPanCases.size
        }

        val last4FpCount = results.count { it.last4AcceptedAsCvv }
        val phoneEqualsPanCount = results.count { it.phoneEqualsPan }
        val fallbackRate = if (total == 0) 0.0 else results.count { it.fallbackTriggered }.toDouble() / total

        val sortedLatencies = results.map { it.latencyMs }.sorted()
        val p50 = percentile(sortedLatencies, 0.50)
        val p95 = percentile(sortedLatencies, 0.95)
        val maxLat = sortedLatencies.lastOrNull() ?: 0L

        val failures = results.filter { eval ->
            eval.last4AcceptedAsCvv || eval.phoneEqualsPan || eval.fieldResults.values.any {
                (it.expectedPresent && !it.matched) || (!it.expectedPresent && it.extracted)
            }
        }

        return BenchmarkSummary(
            totalCases = total,
            fieldMetrics = metricsMap,
            panAndCvvCombinedAccuracy = panAndCvvAcc,
            schemeAccuracyOnValidPans = schemeAccOnValidPans,
            last4FalsePositiveCount = last4FpCount,
            phoneEqualsPanCount = phoneEqualsPanCount,
            fallbackTriggerRate = fallbackRate,
            p50LatencyMs = p50,
            p95LatencyMs = p95,
            maxLatencyMs = maxLat,
            failures = failures
        )
    }

    private fun evalExact(expected: String, actual: String?): FieldEvaluation {
        val extracted = !actual.isNullOrBlank()
        return FieldEvaluation(
            expectedPresent = true,
            extracted = extracted,
            matched = extracted && actual == expected
        )
    }

    private fun evalIgnoreCase(expected: String, actual: String?): FieldEvaluation {
        val extracted = !actual.isNullOrBlank()
        return FieldEvaluation(
            expectedPresent = true,
            extracted = extracted,
            matched = extracted && actual.trim().equals(expected.trim(), ignoreCase = true)
        )
    }

    private fun evalOptionalIgnoreCase(expected: String?, actual: String?): FieldEvaluation {
        val expectedPresent = !expected.isNullOrBlank()
        val extracted = !actual.isNullOrBlank()
        val matched = if (expectedPresent) {
            extracted && actual!!.trim().equals(expected!!.trim(), ignoreCase = true)
        } else {
            !extracted
        }
        return FieldEvaluation(expectedPresent, extracted, matched)
    }

    private fun evalDigits(expected: String, actual: String?): FieldEvaluation {
        val extracted = !actual.isNullOrBlank()
        val expDigits = expected.filter { it.isDigit() }.removePrefix("1")
        val actDigits = actual.orEmpty().filter { it.isDigit() }.removePrefix("1")
        return FieldEvaluation(
            expectedPresent = true,
            extracted = extracted,
            matched = extracted && actDigits == expDigits
        )
    }

    private fun percentile(sorted: List<Long>, p: Double): Long {
        if (sorted.isEmpty()) return 0L
        val idx = (ceil(p * sorted.size).toInt() - 1).coerceIn(0, sorted.lastIndex)
        return sorted[idx]
    }
}
