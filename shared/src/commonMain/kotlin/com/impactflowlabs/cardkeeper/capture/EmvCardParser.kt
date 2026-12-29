package com.impactflowlabs.cardkeeper.capture

import com.impactflowlabs.cardkeeper.pipeline.LuhnValidator

/**
 * Normalized EMV contactless card fields mapped to `global:credit_card` keys.
 * Never log field values from this object in production or debug builds.
 */
data class EmvCardData(
    val cardNumber: String? = null,
    val expiryDate: String? = null,
    val cardholderName: String? = null,
    val cardScheme: String? = null,
    val applicationLabel: String? = null
) {
    /** Returns only valid, non-blank fields keyed for `global:credit_card`. */
    fun toFieldMap(): Map<String, String> = buildMap {
        cardNumber?.takeIf { it.isNotBlank() }?.let { put("card_number", it) }
        expiryDate?.takeIf { it.isNotBlank() }?.let { put("expiry_date", it) }
        cardholderName?.takeIf { it.isNotBlank() }?.let { put("cardholder_name", it) }
        cardScheme?.takeIf { it.isNotBlank() }?.let { put("card_scheme", it) }
        EmvCardParser.resolveFundingType(applicationLabel)?.let { put("card_funding_type", it) }
    }
}

/**
 * Result of merging NFC-read fields into existing form state.
 * [replacedCount] counts keys whose previous non-blank value was overwritten by a different value.
 * [addedCount] counts previously blank keys newly filled by NFC.
 */
data class NfcMergeResult(
    val merged: Map<String, String>,
    val updatedKeys: Set<String>,
    val replacedCount: Int,
    val addedCount: Int
) {
    val totalUpdated: Int get() = updatedKeys.size
}

/**
 * Pure Kotlin parser and merge helper for EMV contactless payment cards.
 * - Extracts PAN (`5A` / Track 2 `57`), expiry (`5F24` / Track 2 `57`), cardholder (`5F20` /
 *   Track 1 `56`), and scheme (from AID or BIN range).
 * - Filters out blank or placeholder EMV cardholder names.
 * - Enforces overwrite-on-read for valid non-blank NFC fields while never overwriting with blank.
 */
object EmvCardParser {
    private val PLACEHOLDER_NAMES = setOf(
        "CARDHOLDER",
        "CARD HOLDER",
        "VISA CARDHOLDER",
        "CARDHOLDER VISA",
        "VISA CARD HOLDER",
        "CARD HOLDER VISA",
        "VALUED MEMBER",
        "VALUED CUSTOMER",
        "PREFERRED CUSTOMER",
        "BANK CARD",
        "CREDIT CARD",
        "DEBIT CARD",
        "CUSTOMER",
        "CLIENT",
        "NAME",
        "HOLDER",
        "TEST CARD",
        "SAMPLE"
    )

    private val AID_SCHEME_PREFIXES = listOf(
        "A000000003" to "Visa",
        "A000000004" to "Mastercard",
        "A000000005" to "Maestro",
        "A000000025" to "Amex",
        "A000000152" to "Discover",
        "A000000324" to "Discover",
        "A000000524" to "RuPay",
        "A000000065" to "JCB",
        "A000000333" to "UnionPay"
    )

    /** Extracts normalized [EmvCardData] from one or more raw EMV response byte arrays. */
    fun parseResponses(
        responses: List<ByteArray>,
        selectedAidHex: String? = null
    ): EmvCardData {
        val allNodes = responses.flatMap { EmvTlvParser.parse(it) }
        val track2 = EmvTlvParser.findFirst(allNodes, "57")?.value?.let(::parseTrack2)
        val rawPan = EmvTlvParser.findFirst(allNodes, "5A")?.value
            ?.let(::decodePanTag5A)
            ?: track2?.pan
        val validPan = rawPan?.takeIf { it.length in 13..19 && LuhnValidator.isValid(it) }

        val expiry = EmvTlvParser.findFirst(allNodes, "5F24")?.value
            ?.let(::parseExpiryTag5F24)
            ?: track2?.expiryMmYy

        val holder = EmvTlvParser.findFirst(allNodes, "5F20")?.value
            ?.let(::parseCardholderName)
            ?: EmvTlvParser.findFirst(allNodes, "56")?.value
                ?.let(::parseTrack1CardholderName)

        val appLabel = EmvTlvParser.findFirst(allNodes, "50")?.value
            ?.let(::decodeAsciiClean)

        val scheme = selectedAidHex?.let(::resolveSchemeFromAid)
            ?: validPan?.let(::resolveSchemeFromPan)

        return EmvCardData(
            cardNumber = validPan,
            expiryDate = expiry,
            cardholderName = holder,
            cardScheme = scheme,
            applicationLabel = appLabel
        )
    }

    /**
     * Merges [nfcFields] into [existing].
     * - Any valid, non-blank (and non-placeholder for `cardholder_name`) NFC value **overwrites**
     *   the existing field value.
     * - Any null, empty, whitespace-only, or placeholder NFC value **never** overwrites an
     *   existing field value.
     * - Keys absent from [nfcFields] (such as `cvv`, `issuer`, `customer_service_number`) are
     *   preserved untouched.
     */
    fun mergeNfcFields(
        existing: Map<String, String>,
        nfcFields: Map<String, String?>
    ): NfcMergeResult {
        val merged = existing.toMutableMap()
        val updatedKeys = mutableSetOf<String>()
        var replacedCount = 0
        var addedCount = 0

        for ((key, rawValue) in nfcFields) {
            val cleaned = cleanNfcValue(key, rawValue) ?: continue
            val previous = existing[key]?.trim().orEmpty()
            if (previous == cleaned) continue
            merged[key] = cleaned
            updatedKeys.add(key)
            if (previous.isEmpty()) addedCount++ else replacedCount++
        }

        return NfcMergeResult(
            merged = merged,
            updatedKeys = updatedKeys,
            replacedCount = replacedCount,
            addedCount = addedCount
        )
    }

    /**
     * Reads the printed card type (Debit or Credit) from the EMV application label
     * (Tag 50), for example `VISA DEBIT` or `VISA CREDIT`. Returns `null` when the label
     * does not name a funding type.
     */
    internal fun resolveFundingType(applicationLabel: String?): String? {
        val label = applicationLabel?.uppercase() ?: return null
        return when {
            Regex("\\bDEBIT\\b").containsMatchIn(label) -> "Debit"
            Regex("\\bCREDIT\\b").containsMatchIn(label) -> "Credit"
            else -> null
        }
    }

    /** Resolves payment network display name from an EMV AID hex prefix, or `null` if unknown. */
    fun resolveSchemeFromAid(aidHex: String): String? {
        val upper = aidHex.replace(" ", "").uppercase()
        return AID_SCHEME_PREFIXES.firstOrNull { (prefix, _) -> upper.startsWith(prefix) }?.second
    }

    /** Resolves payment network from a validated PAN's leading digits (fallback when AID unknown). */
    fun resolveSchemeFromPan(pan: String): String? {
        val digits = pan.filter { it.isDigit() }
        if (digits.length < 2) return null
        val p2 = digits.take(2).toIntOrNull() ?: return null
        val p4 = digits.take(4).toIntOrNull()
        return when {
            digits.startsWith("4") -> "Visa"
            p2 in 51..55 || (p4 != null && p4 in 2221..2720) -> "Mastercard"
            p2 == 34 || p2 == 37 -> "Amex"
            digits.startsWith("6011") || (p4 != null && p4 in 644..649) || digits.startsWith("65") -> "Discover"
            p4 != null && p4 in 3528..3589 -> "JCB"
            p2 == 36 || p2 in 38..39 || digits.take(3).toIntOrNull() in 300..305 -> "Diners"
            p2 == 62 -> "UnionPay"
            p2 == 60 || p2 == 81 || p2 == 82 || digits.startsWith("508") -> "RuPay"
            else -> null
        }
    }

    /** Decodes EMV Tag `5A` BCD PAN stripping trailing `F` padding nibbles. */
    internal fun decodePanTag5A(bytes: ByteArray): String? {
        val hex = EmvTlvParser.bytesToHex(bytes).trimEnd('F')
        return hex.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
    }

    /** Parsed PAN and `MM/YY` expiry extracted from Track 2 Equivalent (`57`). */
    internal data class Track2Data(val pan: String?, val expiryMmYy: String?)

    /** Parses EMV Tag `57` (Track 2 Equivalent Data). */
    internal fun parseTrack2(bytes: ByteArray): Track2Data {
        val hex = EmvTlvParser.bytesToHex(bytes)
        val sepIndex = hex.indexOf('D')
        if (sepIndex <= 0) return Track2Data(null, null)
        val pan = hex.substring(0, sepIndex).takeIf { it.all(Char::isDigit) }
        val expiryRaw = if (sepIndex + 5 <= hex.length) hex.substring(sepIndex + 1, sepIndex + 5) else null
        return Track2Data(pan = pan, expiryMmYy = expiryRaw?.let(::formatYyMmToMmYy))
    }

    /** Parses EMV Tag `5F24` (Application Expiration Date: BCD `YYMMDD` or `YYMM`) to `MM/YY`. */
    internal fun parseExpiryTag5F24(bytes: ByteArray): String? {
        if (bytes.size < 2) return null
        val hex = EmvTlvParser.bytesToHex(bytes)
        return formatYyMmToMmYy(hex.take(4))
    }

    /**
     * Decodes EMV Tag `5F20` (Cardholder Name), converts `LAST/FIRST` to `FIRST LAST`,
     * and returns `null` for blank, `"/"`, or known placeholder strings.
     */
    internal fun parseCardholderName(bytes: ByteArray): String? {
        val raw = decodeAsciiClean(bytes) ?: return null
        return normalizeCardholderName(raw)
    }

    /**
     * Extracts the cardholder name from EMV Tag `56` (Track 1 Data:
     * `B<PAN>^<NAME>^<EXP><SVC>...`), reusing [normalizeCardholderName].
     */
    internal fun parseTrack1CardholderName(bytes: ByteArray): String? {
        val raw = decodeAsciiClean(bytes) ?: return null
        val firstCaret = raw.indexOf('^')
        if (firstCaret < 0) return null
        val secondCaret = raw.indexOf('^', startIndex = firstCaret + 1)
        if (secondCaret <= firstCaret + 1) return null
        return normalizeCardholderName(raw.substring(firstCaret + 1, secondCaret))
    }

    private fun normalizeCardholderName(raw: String): String? {
        val slashTrimmed = raw.trim('/', ' ')
        if (slashTrimmed.isEmpty()) return null
        val normalized = if (slashTrimmed.contains('/')) {
            val parts = slashTrimmed.split('/').map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.size >= 2) {
                (parts.drop(1) + parts.first()).joinToString(" ")
            } else {
                parts.firstOrNull().orEmpty()
            }
        } else {
            slashTrimmed
        }
        val collapsed = normalized.replace(Regex("\\s+"), " ").trim()
        return collapsed.takeIf { isValidCardholderName(it) }
    }

    private fun formatYyMmToMmYy(yyMm: String): String? {
        if (yyMm.length != 4 || !yyMm.all(Char::isDigit)) return null
        val yy = yyMm.substring(0, 2)
        val mm = yyMm.substring(2, 4)
        val month = mm.toIntOrNull() ?: return null
        if (month !in 1..12) return null
        return "$mm/$yy"
    }

    private fun cleanNfcValue(key: String, rawValue: String?): String? {
        val trimmed = rawValue?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (key == "cardholder_name" && !isValidCardholderName(trimmed)) return null
        if (key == "card_number") {
            val digits = trimmed.filter { it.isDigit() }
            return digits.takeIf { it.length in 13..19 && LuhnValidator.isValid(it) }
        }
        return trimmed
    }

    private fun isValidCardholderName(value: String): Boolean {
        val normalized = value.replace(Regex("[/\\s]+"), " ").trim()
        if (normalized.length < 2) return false
        if (normalized.uppercase() in PLACEHOLDER_NAMES) return false
        return normalized.any { it.isLetter() }
    }

    private fun decodeAsciiClean(bytes: ByteArray): String? {
        val text = buildString(bytes.size) {
            for (b in bytes) {
                val c = b.toInt() and 0xFF
                if (c in 0x20..0x7E) append(c.toChar())
            }
        }.replace(Regex("\\s+"), " ").trim()
        return text.takeIf { it.isNotEmpty() }
    }
}

/**
 * Pure Kotlin [CaptureEngine] adapter for `nfc_emv`.
 * Expects [CaptureRequest.rawPayload] to contain comma-separated hex EMV TLV responses
 * (with optional `barcodeFormat` repurposed for selected AID hex when invoked directly).
 */
class NfcEmvCaptureEngine : CaptureEngine {
    override val engineId: String = CAPTURE_ENGINE_NFC_EMV

    override fun extract(request: CaptureRequest): CaptureResult {
        val raw = request.rawPayload?.trim().orEmpty()
        if (raw.isEmpty()) {
            return CaptureResult(
                engine = engineId,
                fields = emptyMap(),
                warnings = listOf("empty_emv_payload")
            )
        }
        val responseBytes = raw.split(',').mapNotNull { EmvTlvParser.hexToBytes(it) }
        if (responseBytes.isEmpty()) {
            return CaptureResult(
                engine = engineId,
                fields = emptyMap(),
                warnings = listOf("invalid_emv_hex")
            )
        }
        val data = EmvCardParser.parseResponses(responseBytes, selectedAidHex = request.barcodeFormat)
        val fields = data.toFieldMap()
        val warnings = if (fields.isEmpty()) listOf("no_emv_fields_found") else emptyList()
        return CaptureResult(
            engine = engineId,
            fields = fields,
            checkDigitsValid = data.cardNumber != null,
            warnings = warnings
        )
    }
}
