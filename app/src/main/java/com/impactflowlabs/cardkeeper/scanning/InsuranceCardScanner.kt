package com.impactflowlabs.cardkeeper.scanning

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.impactflowlabs.cardkeeper.pipeline.ExtractionSpec
import com.impactflowlabs.cardkeeper.util.pipeline.DocumentPipelineRunner

/** Data class to hold extracted insurance card information. */
data class InsuranceCardDetails(
    val providerName: String = "",
    val memberId: String = "",
    val groupNumber: String = "",
    val policyNumber: String = "",
    val planName: String = "",
    val policyHolderName: String = "",
    val rawText: String = ""
)

/**
 * Thin ML Kit coordinator for insurance cards backed exclusively by declarative Schema v2 JSON
 * pipelines (`assets/packs/us/health_insurance.json`). Zero hardcoded parsing branches or PII logs.
 */
class InsuranceCardScanner(
    context: Context,
    extractionSpec: ExtractionSpec? = null
) {

    private val runner = DocumentPipelineRunner(
        context = context,
        assetPath = "packs/us/health_insurance.json",
        extractionSpec = extractionSpec
    )

    suspend fun scan(bitmap: Bitmap): InsuranceCardDetails {
        val image = createInputImage(bitmap, 0)
        return try {
            val output = runner.execute(image, fallbackBitmap = image.bitmapInternal ?: bitmap)
            val fields = output.fields
            InsuranceCardDetails(
                providerName = fields["provider_name"].orEmpty(),
                memberId = fields["member_id"].orEmpty(),
                groupNumber = fields["group_number"].orEmpty(),
                policyNumber = fields["policy_number"].orEmpty(),
                planName = fields["plan_name"].orEmpty(),
                policyHolderName = fields["policy_holder_name"].orEmpty(),
                rawText = output.rawText
            )
        } catch (e: Exception) {
            Log.e(TAG, "Insurance scan failed: ${e.javaClass.simpleName}")
            InsuranceCardDetails()
        }
    }

    /** Releases the underlying ML Kit text recognizer. */
    fun close() {
        runner.close()
    }

    private companion object {
        const val TAG = "InsuranceCardScanner"
    }
}
