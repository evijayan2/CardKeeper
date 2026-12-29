package com.impactflowlabs.cardkeeper.scanning.router

import android.content.Context
import com.impactflowlabs.cardkeeper.capture.AamvaPdf417CaptureEngine
import com.impactflowlabs.cardkeeper.capture.BarcodePassthroughEngine
import com.impactflowlabs.cardkeeper.capture.CAPTURE_ENGINE_AADHAAR_SECURE_QR
import com.impactflowlabs.cardkeeper.capture.CaptureEngine
import com.impactflowlabs.cardkeeper.capture.CaptureRequest
import com.impactflowlabs.cardkeeper.capture.CaptureResult
import com.impactflowlabs.cardkeeper.capture.DocumentCaptureRouter
import com.impactflowlabs.cardkeeper.capture.IcaoMrzCaptureEngine
import com.impactflowlabs.cardkeeper.capture.NfcEmvCaptureEngine
import com.impactflowlabs.cardkeeper.scanning.AadharQrScanner

/**
 * [CaptureEngine] adapter wrapping [AadharQrScanner] behind `aadhaar_secure_qr`.
 * Never logs raw QR payloads or extracted PII fields.
 */
class AadhaarSecureQrCaptureEngine(
    private val scanner: AadharQrScanner
) : CaptureEngine {
    override val engineId: String = CAPTURE_ENGINE_AADHAAR_SECURE_QR

    override fun extract(request: CaptureRequest): CaptureResult {
        val rawQr = request.rawPayload?.trim().orEmpty()
        if (rawQr.isEmpty()) {
            return CaptureResult(
                engine = engineId,
                fields = emptyMap(),
                signatureVerified = false,
                warnings = listOf("empty_qr_payload")
            )
        }

        val parsed = scanner.parse(rawQr)
        val uidLast4 = parsed.maskedAadhaar.filter { it.isDigit() }.takeLast(4)
            .ifBlank { parsed.referenceId.filter { it.isDigit() }.take(4) }

        val fields = buildMap {
            if (uidLast4.isNotBlank()) put("uid_last4", uidLast4)
            if (parsed.name.isNotBlank()) {
                put("holder_name", parsed.name)
                put("name", parsed.name)
            }
            if (parsed.dob.isNotBlank()) put("dob", parsed.dob)
            if (parsed.gender.isNotBlank()) {
                put("sex", parsed.gender)
                put("gender", parsed.gender)
            }
            if (parsed.fullAddress.isNotBlank()) put("address", parsed.fullAddress)
            if (parsed.pincode.isNotBlank()) put("pincode", parsed.pincode)
            if (parsed.referenceId.isNotBlank()) put("reference_id", parsed.referenceId)
            put("signature_verified", parsed.signatureValid.toString())
        }

        val warnings = buildList {
            if (!scanner.isCertificateAvailable()) add("uidai_cert_unavailable")
            else if (parsed.signatureVerificationAttempted && !parsed.signatureValid) {
                add("signature_verification_failed")
            }
        }

        return CaptureResult(
            engine = engineId,
            fields = fields,
            signatureVerified = parsed.signatureValid,
            barcodePayload = rawQr,
            barcodeFormat = request.barcodeFormat ?: "QR_CODE",
            warnings = warnings
        )
    }
}

/**
 * Builds the default Android [DocumentCaptureRouter] wired with all built-in structured engines.
 */
fun createDefaultDocumentCaptureRouter(context: Context): DocumentCaptureRouter {
    return DocumentCaptureRouter(
        engines = listOf(
            AadhaarSecureQrCaptureEngine(AadharQrScanner(context.applicationContext)),
            AamvaPdf417CaptureEngine(),
            IcaoMrzCaptureEngine(),
            BarcodePassthroughEngine(),
            NfcEmvCaptureEngine()
        )
    )
}
