package com.impactflowlabs.cardkeeper.scanning

import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.util.Log
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.impactflowlabs.cardkeeper.pack.PackHealthStore
import com.impactflowlabs.cardkeeper.pipeline.ExtractionSpec
import com.impactflowlabs.cardkeeper.util.pipeline.AndroidPipelineInterpreter
import com.impactflowlabs.cardkeeper.util.pipeline.ExtractionContext
import com.impactflowlabs.cardkeeper.util.pipeline.loadAssetPipelineSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Shared dynamic OCR scanner backed by a single ML Kit [TextRecognition] client and
 * declarative Region Pack extraction specs (`assets/packs/<packId>/<typeId>.json`).
 *
 * Replaces individual single-document wrapper scanners (`ChequeScanner`, `PanCardScanner`,
 * `InsuranceCardScanner`, `AadharScanner`) with one reusable runner keyed by `qualifiedTypeId`.
 * Logs zero PII — only `qualifiedTypeId` and exception class names on failure.
 */
class DynamicDocumentScanner(
    private val context: Context,
    private val healthRecorder: (qualifiedTypeId: String, success: Boolean, failedStepNames: List<String>) -> Unit = { id, ok, steps ->
        runCatching { PackHealthStore(context).recordOutcome(id, ok, steps) }
    }
) {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val interpreter by lazy { AndroidPipelineInterpreter(recognizer) }
    private val sessionContext = ExtractionContext()
    private val specCache = ConcurrentHashMap<String, ExtractionSpec>()

    private val isDebuggable: Boolean by lazy {
        (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    }

    /**
     * Resolves `packs/<packId>/<typeId>.json` for [qualifiedTypeId] (e.g. `"in:pan"`),
     * runs ML Kit OCR + its declarative pipeline, records zero-PII Pack Health, and
     * returns extracted key/value pairs.
     */
    suspend fun scan(
        qualifiedTypeId: String,
        bitmap: Bitmap
    ): Map<String, String> = withContext(Dispatchers.Default) {
        val image = createInputImage(bitmap, 0)
        sessionContext.resetSession()
        try {
            val spec = resolveSpec(qualifiedTypeId)
            val visionText = recognizer.process(image).await()
            sessionContext.updateFrame(image.bitmapInternal ?: bitmap, visionText)
            val result = interpreter.execute(
                spec = spec,
                context = sessionContext,
                recordTraces = isDebuggable
            )
            val failedSteps = if (isDebuggable) {
                result.traces.filterNot { it.passed }.map { it.stepOp }.distinct()
            } else {
                emptyList()
            }
            healthRecorder(qualifiedTypeId, result.fields.isNotEmpty(), failedSteps)
            result.fields
        } catch (e: Exception) {
            Log.e(TAG, "Dynamic scan failed for $qualifiedTypeId: ${e.javaClass.simpleName}")
            healthRecorder(qualifiedTypeId, false, listOf("pipeline_error"))
            emptyMap()
        } finally {
            sessionContext.resetSession()
        }
    }

    /** Releases the shared ML Kit recognizer. */
    fun close() {
        runCatching { recognizer.close() }
    }

    private fun resolveSpec(qualifiedTypeId: String): ExtractionSpec =
        specCache.getOrPut(qualifiedTypeId) {
            loadAssetPipelineSpec(context, assetPathForQualifiedTypeId(qualifiedTypeId))
        }

    companion object {
        private const val TAG = "DynamicDocumentScanner"

        const val TYPE_CHEQUE = "global:cheque"
        const val TYPE_AADHAAR = "in:aadhaar"
        const val TYPE_PAN = "in:pan"
        const val TYPE_HEALTH_INSURANCE = "us:health_insurance"

        /** Maps a `packId:typeId` key to its bundled split pack asset path. */
        fun assetPathForQualifiedTypeId(qualifiedTypeId: String): String {
            val parts = qualifiedTypeId.split(':')
            require(parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                "Invalid qualifiedTypeId: '$qualifiedTypeId'"
            }
            return "packs/${parts[0].trim()}/${parts[1].trim()}.json"
        }
    }
}
