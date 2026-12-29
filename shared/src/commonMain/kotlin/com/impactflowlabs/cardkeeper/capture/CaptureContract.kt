package com.impactflowlabs.cardkeeper.capture

const val CAPTURE_ENGINE_MLKIT_TEXT = "mlkit_text"
const val CAPTURE_ENGINE_AADHAAR_SECURE_QR = "aadhaar_secure_qr"
const val CAPTURE_ENGINE_AAMVA_PDF417 = "aamva_pdf417"
const val CAPTURE_ENGINE_ICAO_MRZ = "icao_mrz"
const val CAPTURE_ENGINE_BARCODE_PASSTHROUGH = "barcode_passthrough"
const val CAPTURE_ENGINE_NFC_EMV = "nfc_emv"

/**
 * Input payload passed to a [CaptureEngine] or [DocumentCaptureRouter].
 */
data class CaptureRequest(
    val qualifiedTypeId: String? = null,
    val preferredEngine: String? = null,
    val rawPayload: String? = null,
    val ocrText: String? = null,
    val barcodeFormat: String? = null
)

/**
 * Normalized extraction result emitted by every declarative capture engine.
 * Never log field values from this object in production paths.
 */
data class CaptureResult(
    val engine: String,
    val fields: Map<String, String>,
    val signatureVerified: Boolean? = null,
    val checkDigitsValid: Boolean? = null,
    val barcodePayload: String? = null,
    val barcodeFormat: String? = null,
    val warnings: List<String> = emptyList()
) {
    val isSuccess: Boolean get() = fields.isNotEmpty() || !barcodePayload.isNullOrBlank()
}

/**
 * Strategy interface for declarative document capture engines.
 */
interface CaptureEngine {
    val engineId: String
    fun extract(request: CaptureRequest): CaptureResult
}

/**
 * Pure Kotlin passthrough engine for retail, wholesale, library, and gift card barcodes.
 */
class BarcodePassthroughEngine : CaptureEngine {
    override val engineId: String = CAPTURE_ENGINE_BARCODE_PASSTHROUGH

    override fun extract(request: CaptureRequest): CaptureResult {
        val payload = request.rawPayload?.trim().orEmpty()
        if (payload.isEmpty()) {
            return CaptureResult(engine = engineId, fields = emptyMap(), warnings = listOf("empty_barcode_payload"))
        }
        return CaptureResult(
            engine = engineId,
            fields = mapOf("barcode_value" to payload),
            barcodePayload = payload,
            barcodeFormat = request.barcodeFormat
        )
    }
}
