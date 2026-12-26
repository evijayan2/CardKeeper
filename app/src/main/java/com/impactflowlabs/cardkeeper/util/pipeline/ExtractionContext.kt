package com.impactflowlabs.cardkeeper.util.pipeline

import android.graphics.Bitmap
import com.google.mlkit.vision.text.Text
import com.impactflowlabs.cardkeeper.pipeline.OcrLineBox

/**
 * Metadata-only trace record for debug builds.
 * NEVER store raw OCR text or extracted PII values in this class.
 */
data class StepTrace(
    val fieldId: String,
    val stepOp: String,
    val passed: Boolean,
    val durationMs: Long,
    val isFallback: Boolean
)

/**
 * Session-scoped context shared across pipeline executions and front/back card capture frames.
 * Retaining [extractedFields] across frames allows back-side CVV pipelines to validate against
 * front-side card_number via reject_if.
 */
class ExtractionContext {
    var sourceBitmap: Bitmap? = null
        private set

    var cachedFullFrameText: Text? = null
        private set

    var cachedLineBoxes: List<OcrLineBox> = emptyList()
        private set

    var cachedOrderedLines: List<String> = emptyList()
        private set

    var cachedBlockLineBoxes: List<OcrLineBox> = emptyList()
        private set

    var cachedBlockLines: List<String> = emptyList()
        private set

    private val _extractedFields = mutableMapOf<String, String>()
    val extractedFields: Map<String, String> get() = _extractedFields

    fun updateFrame(bitmap: Bitmap?, fullFrameText: Text?) {
        sourceBitmap = bitmap
        cachedFullFrameText = fullFrameText
        cachedLineBoxes = fullFrameText?.let { OcrTextLayoutOp.orderedLineBoxes(it) } ?: emptyList()
        cachedOrderedLines = cachedLineBoxes.map { it.text }
        cachedBlockLineBoxes = fullFrameText?.let { OcrTextLayoutOp.orderedBlockLineBoxes(it) } ?: emptyList()
        cachedBlockLines = cachedBlockLineBoxes.map { it.text }
    }

    fun putField(fieldId: String, value: String) {
        _extractedFields[fieldId] = value
    }

    fun clearFrame() {
        sourceBitmap = null
        cachedFullFrameText = null
        cachedLineBoxes = emptyList()
        cachedOrderedLines = emptyList()
        cachedBlockLineBoxes = emptyList()
        cachedBlockLines = emptyList()
    }

    fun resetSession() {
        clearFrame()
        _extractedFields.clear()
    }
}
