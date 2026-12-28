package com.impactflowlabs.cardkeeper.capture

import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType
import com.impactflowlabs.cardkeeper.pipeline.LuhnValidator

/**
 * Classification result emitted by [SmartScanClassifier] for single-tap universal scanning.
 */
data class SmartScanMatch(
    val qualifiedTypeId: String?,
    val engineId: String
)

/**
 * Lightweight on-device pre-classifier that routes raw barcode payloads or OCR text
 * to the matching document type and capture engine across active packs only.
 */
object SmartScanClassifier {
    private val PAN_REGEX = Regex("\\b[A-Z]{5}[0-9]{4}[A-Z]\\b")
    private val CARD_NUMBER_CANDIDATE_REGEX = Regex("\\b(?:\\d[ -]*?){13,19}\\b")

    fun classify(
        rawPayload: String? = null,
        ocrText: String? = null,
        barcodeFormat: String? = null,
        activePackIds: Set<String> = setOf("global", "in", "us")
    ): SmartScanMatch? {
        val payload = rawPayload?.trim().orEmpty()
        val text = ocrText?.trim().orEmpty()

        // 1. Structured barcode/QR payloads take highest precedence
        if (payload.isNotEmpty()) {
            if ("in" in activePackIds && payload.length > 500 && payload.all { it.isDigit() }) {
                return SmartScanMatch("in:aadhaar", CAPTURE_ENGINE_AADHAAR_SECURE_QR)
            }
            if ("us" in activePackIds && isAamvaPayload(payload, barcodeFormat)) {
                return SmartScanMatch("us:drivers_license", CAPTURE_ENGINE_AAMVA_PDF417)
            }
        }

        // 2. Structured MRZ blocks from OCR text
        if (text.isNotEmpty()) {
            if ("us" in activePackIds) {
                val td1 = IcaoMrzParser.parseTd1Card(text)
                if (td1 != null) {
                    if (td1.mrz.documentCode == "C1" || td1.mrz.documentCode == "C2") {
                        return SmartScanMatch("us:green_card", CAPTURE_ENGINE_ICAO_MRZ)
                    }
                    if (td1.mrz.issuingCountry == "USA") {
                        return SmartScanMatch("us:global_entry", CAPTURE_ENGINE_ICAO_MRZ)
                    }
                }
            }
            if ("global" in activePackIds && IcaoMrzParser.parseTd3Passport(text) != null) {
                return SmartScanMatch("global:passport", CAPTURE_ENGINE_ICAO_MRZ)
            }
            if ("in" in activePackIds && PAN_REGEX.containsMatchIn(text.uppercase())) {
                return SmartScanMatch("in:pan_card", CAPTURE_ENGINE_MLKIT_TEXT)
            }
            if ("global" in activePackIds && containsLuhnCardNumber(text)) {
                return SmartScanMatch("global:credit_card", CAPTURE_ENGINE_MLKIT_TEXT)
            }
        }

        // 3. Generic barcode passthrough fallback
        if (payload.isNotEmpty() && !barcodeFormat.isNullOrBlank()) {
            return SmartScanMatch(null, CAPTURE_ENGINE_BARCODE_PASSTHROUGH)
        }

        return null
    }

    private fun isAamvaPayload(payload: String, barcodeFormat: String?): Boolean {
        val upper = payload.uppercase()
        val hasAamvaMarkers = upper.contains("ANSI ") ||
            (upper.contains("DAQ") && (upper.contains("DCS") || upper.contains("DAC") || upper.contains("DBB")))
        return hasAamvaMarkers || (barcodeFormat.equals("PDF417", ignoreCase = true) && upper.contains("DAQ"))
    }

    private fun containsLuhnCardNumber(text: String): Boolean {
        return CARD_NUMBER_CANDIDATE_REGEX.findAll(text).any { match ->
            val digits = match.value.filter { it.isDigit() }
            digits.length in 13..19 && LuhnValidator.isValid(digits)
        }
    }
}

/**
 * Unified declarative router dispatching [CaptureRequest]s to registered [CaptureEngine]s.
 */
class DocumentCaptureRouter(
    engines: List<CaptureEngine>
) {
    private val engineMap: Map<String, CaptureEngine> = engines.associateBy { it.engineId }

    /**
     * Routes a capture request using the first registered engine permitted by [docType.effectiveCaptureModes].
     */
    fun route(docType: ResolvedDocumentType, request: CaptureRequest): CaptureResult {
        val permitted = docType.effectiveCaptureModes
        val selectedId = request.preferredEngine
            ?.takeIf { it in permitted && engineMap.containsKey(it) }
            ?: permitted.firstOrNull { engineMap.containsKey(it) }

        val engine = selectedId?.let(engineMap::get)
            ?: return CaptureResult(
                engine = "none",
                fields = emptyMap(),
                warnings = listOf("no_compatible_capture_engine")
            )
        return engine.extract(request.copy(qualifiedTypeId = docType.qualifiedTypeId))
    }

    /**
     * Single-tap Smart Scan classification and immediate engine dispatch.
     */
    fun smartScan(
        rawPayload: String? = null,
        ocrText: String? = null,
        barcodeFormat: String? = null,
        activePackIds: Set<String> = setOf("global", "in", "us")
    ): Pair<SmartScanMatch, CaptureResult>? {
        val match = SmartScanClassifier.classify(rawPayload, ocrText, barcodeFormat, activePackIds)
            ?: return null
        val engine = engineMap[match.engineId] ?: return null
        val result = engine.extract(
            CaptureRequest(
                qualifiedTypeId = match.qualifiedTypeId,
                preferredEngine = match.engineId,
                rawPayload = rawPayload,
                ocrText = ocrText,
                barcodeFormat = barcodeFormat
            )
        )
        return match to result
    }
}
