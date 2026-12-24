package com.impactflowlabs.cardkeeper.scanning

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.impactflowlabs.cardkeeper.pipeline.ExtractionSpec
import com.impactflowlabs.cardkeeper.util.pipeline.DocumentPipelineRunner

/** Data class to hold extracted cheque information. */
data class ChequeDetails(
    val bankName: String = "",
    val accountNumber: String = "",
    val routingNumber: String = "",
    val chequeNumber: String = "",
    val ifscCode: String = "",
    val holderName: String = "",
    val holderAddress: String = "",
    val rawText: String = "",
    val extractionSummary: String = ""
)

/**
 * Thin ML Kit coordinator for bank cheques backed exclusively by declarative Schema v2 JSON
 * pipelines (`assets/packs/global/cheque.json`). Zero hardcoded parsing branches or PII logs.
 */
class ChequeScanner(
    context: Context,
    extractionSpec: ExtractionSpec? = null
) {

    private val runner = DocumentPipelineRunner(
        context = context,
        assetPath = "packs/global/cheque.json",
        extractionSpec = extractionSpec
    )

    suspend fun scan(bitmap: Bitmap): ChequeDetails {
        val image = createInputImage(bitmap, 0)
        return try {
            val output = runner.execute(image, fallbackBitmap = image.bitmapInternal ?: bitmap)
            val fields = output.fields
            val routingNumber = fields["routing_number"].orEmpty()
            val accountNumber = fields["account_number"].orEmpty()
            val chequeNumber = fields["cheque_number"].orEmpty()
            val ifscCode = fields["ifsc_code"].orEmpty()
            val bankName = fields["bank_name"].orEmpty()
            val holderName = fields["holder_name"].orEmpty()
            val holderAddress = fields["holder_address"].orEmpty()

            ChequeDetails(
                bankName = bankName,
                accountNumber = accountNumber,
                routingNumber = routingNumber,
                chequeNumber = chequeNumber,
                ifscCode = ifscCode,
                holderName = holderName,
                holderAddress = holderAddress,
                rawText = output.rawText,
                extractionSummary = buildSummary(
                    routingNumber = routingNumber,
                    accountNumber = accountNumber,
                    ifscCode = ifscCode,
                    bankName = bankName
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Cheque scan failed: ${e.javaClass.simpleName}")
            ChequeDetails(extractionSummary = "Scan failed: ${e.javaClass.simpleName}")
        }
    }

    /** Releases the underlying ML Kit text recognizer. */
    fun close() {
        runner.close()
    }

    private fun buildSummary(
        routingNumber: String,
        accountNumber: String,
        ifscCode: String,
        bankName: String
    ): String {
        val parts = buildList {
            if (routingNumber.isNotEmpty()) add("Routing: $routingNumber")
            if (accountNumber.isNotEmpty()) add("Account: $accountNumber")
            if (ifscCode.isNotEmpty()) add("IFSC: $ifscCode")
            if (bankName.isNotEmpty()) add("Bank: $bankName")
        }
        return if (parts.isEmpty()) {
            "No banking info detected"
        } else {
            val format = if (ifscCode.isNotEmpty()) "Indian" else "US"
            "[$format] ${parts.joinToString(", ")}"
        }
    }

    private companion object {
        const val TAG = "ChequeScanner"
    }
}
