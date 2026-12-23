package com.impactflowlabs.cardkeeper.scanning

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.impactflowlabs.cardkeeper.pipeline.ExtractionSpec
import com.impactflowlabs.cardkeeper.util.pipeline.DocumentPipelineRunner

/**
 * Thin ML Kit coordinator for Indian PAN cards backed exclusively by declarative Schema v2 JSON
 * pipelines (`assets/pipelines/pan_card.json`). Zero hardcoded parsing branches or PII logs.
 */
class PanCardScanner(
    context: Context,
    extractionSpec: ExtractionSpec? = null
) {

    private val runner = DocumentPipelineRunner(
        context = context,
        assetPath = "pipelines/pan_card.json",
        extractionSpec = extractionSpec
    )

    suspend fun scan(bitmap: Bitmap, isBackSide: Boolean = false): PanCardScanResult {
        if (isBackSide) return PanCardScanResult()
        val image = createInputImage(bitmap, 0)
        return try {
            val output = runner.execute(image, fallbackBitmap = image.bitmapInternal ?: bitmap)
            val fields = output.fields
            PanCardScanResult(
                panNumber = fields["pan_number"].orEmpty(),
                holderName = fields["holder_name"].orEmpty(),
                fatherName = fields["father_name"].orEmpty(),
                dob = fields["dob"].orEmpty(),
                rawText = output.rawText
            )
        } catch (e: Exception) {
            Log.e(TAG, "PAN scan failed: ${e.javaClass.simpleName}")
            PanCardScanResult()
        }
    }

    /** Releases the underlying ML Kit text recognizer. */
    fun close() {
        runner.close()
    }

    private companion object {
        const val TAG = "PanCardScanner"
    }
}

data class PanCardScanResult(
    val panNumber: String = "",
    val holderName: String = "",
    val fatherName: String = "",
    val dob: String = "",
    val rawText: String = ""
)
