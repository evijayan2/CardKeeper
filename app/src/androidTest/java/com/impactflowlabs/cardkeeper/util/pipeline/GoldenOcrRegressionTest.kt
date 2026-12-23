package com.impactflowlabs.cardkeeper.util.pipeline

import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.impactflowlabs.cardkeeper.pipeline.PipelineJsonParser
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * KARDS-114 Expanded Golden-Image OCR Regression Suite (Schema v2 — 7 Fields).
 *
 * Executes bundled `assets/pipelines/credit_card.json` through [AndroidPipelineInterpreter]
 * across 36 synthetic card fixtures and asserts all Wave 1.5 exit gates:
 * - card_number + cvv combined accuracy >= 95.0%
 * - card_scheme accuracy == 100.0% on valid PANs
 * - last4FalsePositiveCount == 0
 * - phoneEqualsPanCount == 0
 * - Zero PII logged or written in diagnostic reports
 */
@RunWith(AndroidJUnit4::class)
class GoldenOcrRegressionTest {

    @Test
    fun goldenCardDatasetMeetsWave15SevenFieldExitGates() = runBlocking {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        val rawJson = appContext.assets
            .open("pipelines/credit_card.json")
            .bufferedReader()
            .use { it.readText() }

        val spec = PipelineJsonParser.parse(rawJson)
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val interpreter = AndroidPipelineInterpreter(recognizer)

        val evaluations = mutableListOf<CaseEvaluation>()

        try {
            for (testCase in GoldenCardDataset.cases) {
                val rendered = SyntheticCardBitmapFactory.render(testCase)
                val sessionContext = ExtractionContext()
                val startMs = SystemClock.elapsedRealtime()

                try {
                    // Frame 1: Front of card
                    val frontText = recognizer.process(InputImage.fromBitmap(rendered.front, 0)).await()
                    sessionContext.updateFrame(rendered.front, frontText)
                    val frontResult = interpreter.execute(spec, sessionContext, recordTraces = true)

                    val allTraces = frontResult.traces.toMutableList()
                    var finalFields = frontResult.fields

                    // Frame 2: Back of card (for two-sided cards)
                    if (rendered.back != null) {
                        val backText = recognizer.process(InputImage.fromBitmap(rendered.back, 0)).await()
                        sessionContext.updateFrame(rendered.back, backText)
                        val backResult = interpreter.execute(spec, sessionContext, recordTraces = true)
                        allTraces.addAll(backResult.traces)
                        finalFields = frontResult.fields + backResult.fields.filterValues { !it.isNullOrBlank() }
                    }

                    val elapsedMs = SystemClock.elapsedRealtime() - startMs
                    val fallbackTriggered = allTraces.any { it.isFallback }
                    val failedOps = allTraces.filter { !it.passed }.map { "${it.fieldId}:${it.stepOp}" }.distinct()

                    if (finalFields["card_number"] != testCase.expectedPan || finalFields["cvv"] != testCase.expectedCvv) {
                        Log.w(
                            "KARDS-DEBUG",
                            "FAIL Case ${testCase.caseId} (${testCase.style}): " +
                                "panMatched=${finalFields["card_number"] == testCase.expectedPan}, " +
                                "cvvMatched=${finalFields["cvv"] == testCase.expectedCvv}"
                        )
                    }

                    evaluations.add(
                        OcrBenchmarkEvaluator.evaluateCase(
                            testCase = testCase,
                            actualFields = finalFields,
                            fallbackTriggered = fallbackTriggered,
                            latencyMs = elapsedMs,
                            failedSteps = failedOps
                        )
                    )
                } finally {
                    sessionContext.resetSession()
                    rendered.recycle()
                }
            }
        } finally {
            recognizer.close()
        }

        val summary = OcrBenchmarkEvaluator.summarize(evaluations)
        val report = summary.toMarkdownReport()

        // Metadata-only diagnostic output (zero PII)
        Log.i("KARDS-114", report)
        appContext.getExternalFilesDir(null)?.let { dir ->
            File(dir, "kards_114_benchmark_report.md").writeText(report)
        }

        // Wave 1.5 Exit Gate Assertions
        assertThat(summary.totalCases).isAtLeast(30)
        assertThat(summary.last4FalsePositiveCount).isEqualTo(0)
        assertThat(summary.phoneEqualsPanCount).isEqualTo(0)
        assertThat(summary.schemeAccuracyOnValidPans).isEqualTo(1.0)
        assertThat(summary.panAndCvvCombinedAccuracy).isAtLeast(0.95)
    }
}
