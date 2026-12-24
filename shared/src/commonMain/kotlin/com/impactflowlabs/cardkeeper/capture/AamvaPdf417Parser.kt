package com.impactflowlabs.cardkeeper.capture

/**
 * Structured representation of parsed AAMVA PDF417 driver license fields.
 */
data class AamvaLicenseData(
    val docNumber: String = "",
    val firstName: String = "",
    val middleName: String = "",
    val lastName: String = "",
    val dob: String = "",
    val expiryDate: String = "",
    val issueDate: String = "",
    val street: String = "",
    val city: String = "",
    val state: String = "",
    val postalCode: String = "",
    val country: String = "USA",
    val sex: String = "",
    val eyeColor: String = "",
    val height: String = "",
    val licenseClass: String = "",
    val restrictions: String = "",
    val endorsements: String = "",
    val rawTags: Map<String, String> = emptyMap()
) {
    val fullName: String
        get() = listOf(firstName, middleName, lastName).filter { it.isNotBlank() }.joinToString(" ")

    val formattedAddress: String
        get() = buildString {
            if (street.isNotBlank()) append(street)
            if (city.isNotBlank()) append(if (isNotEmpty()) ", $city" else city)
            if (state.isNotBlank()) append(if (isNotEmpty()) ", $state" else state)
            if (postalCode.isNotBlank()) append(if (isNotEmpty()) " $postalCode" else postalCode)
        }

    /** Returns normalized snake_case fields for the declarative `DocumentRecord` / form layer. */
    fun toFieldMap(): Map<String, String> = buildMap {
        if (docNumber.isNotBlank()) put("doc_number", docNumber)
        if (fullName.isNotBlank()) put("holder_name", fullName)
        if (firstName.isNotBlank()) put("first_name", firstName)
        if (lastName.isNotBlank()) put("last_name", lastName)
        if (dob.isNotBlank()) put("dob", dob)
        if (expiryDate.isNotBlank()) put("expiry_date", expiryDate)
        if (issueDate.isNotBlank()) put("issue_date", issueDate)
        if (formattedAddress.isNotBlank()) put("address", formattedAddress)
        if (state.isNotBlank()) put("state", state)
        if (country.isNotBlank()) put("country", country)
        if (sex.isNotBlank()) put("sex", sex)
        if (eyeColor.isNotBlank()) put("eye_color", eyeColor)
        if (height.isNotBlank()) put("height", height)
        if (licenseClass.isNotBlank()) put("license_class", licenseClass)
        if (restrictions.isNotBlank()) put("restrictions", restrictions)
        if (endorsements.isNotBlank()) put("endorsements", endorsements)
    }
}

/**
 * Pure Kotlin AAMVA PDF417 parser supporting standard 3-letter tags
 * (`DAQ`, `DCS`, `DAC`, `DAD`, `DBB`, `DBA`, `DAG`, `DAI`, `DAJ`, `DAK`, `DCA`, etc.).
 */
object AamvaPdf417Parser {
    private val TAG_FALLBACK_REGEX = Regex("([A-Z]{3})(.+?)(?=$|[A-Z]{3})")

    fun parse(rawData: String): AamvaLicenseData {
        val fields = linkedMapOf<String, String>()
        val lines = rawData.split("\r\n", "\n", "\r", "\\n")

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.length >= 3) {
                val code = trimmed.take(3)
                if (code.all { it in 'A'..'Z' }) {
                    val value = trimmed.drop(3).trim()
                    if (value.isNotEmpty()) {
                        fields[code] = value
                    }
                }
            }
        }

        TAG_FALLBACK_REGEX.findAll(rawData).forEach { match ->
            val code = match.groupValues[1]
            val value = match.groupValues[2].trim()
            if (value.isNotEmpty() && !fields.containsKey(code)) {
                fields[code] = value
            }
        }

        val docNumber = resolveDocNumber(fields)
        val sex = when (fields["DBC"]) {
            "1" -> "M"
            "2" -> "F"
            else -> fields["DBC"].orEmpty()
        }

        return AamvaLicenseData(
            docNumber = docNumber,
            firstName = fields["DAC"] ?: fields["DCT"].orEmpty(),
            middleName = fields["DAD"].orEmpty(),
            lastName = fields["DCS"] ?: fields["DAB"].orEmpty(),
            dob = formatAamvaDate(fields["DBB"].orEmpty()),
            expiryDate = formatAamvaDate(fields["DBA"].orEmpty()),
            issueDate = formatAamvaDate(fields["DBD"].orEmpty()),
            street = fields["DAG"].orEmpty(),
            city = fields["DAI"].orEmpty(),
            state = fields["DAJ"].orEmpty(),
            postalCode = fields["DAK"].orEmpty(),
            country = fields["DCG"]?.ifBlank { "USA" } ?: "USA",
            sex = sex,
            eyeColor = fields["DAY"].orEmpty(),
            height = fields["DAU"].orEmpty(),
            licenseClass = fields["DCA"].orEmpty(),
            restrictions = fields["DCB"].orEmpty(),
            endorsements = fields["DCD"].orEmpty(),
            rawTags = fields.toMap()
        )
    }

    private fun resolveDocNumber(fields: Map<String, String>): String {
        val direct = fields["DAQ"].orEmpty()
        if (direct.isNotBlank()) return direct
        val ans = fields["ANS"].orEmpty()
        if (!ans.contains("DAQ")) return ""
        return ans.substringAfter("DAQ")
            .split(Regex("[\\s\\n\\r]"))
            .first()
            .split(Regex("(?=[A-Z]{3})"))
            .first()
            .trim()
    }

    private fun formatAamvaDate(raw: String): String {
        val clean = raw.trim()
        if (clean.length != 8 || !clean.all { it.isDigit() }) return clean
        val month = clean.substring(0, 2)
        val day = clean.substring(2, 4)
        val year = clean.substring(4, 8)
        return "$month/$day/$year"
    }
}

/** [CaptureEngine] adapter for AAMVA PDF417 barcodes. */
class AamvaPdf417CaptureEngine : CaptureEngine {
    override val engineId: String = CAPTURE_ENGINE_AAMVA_PDF417

    override fun extract(request: CaptureRequest): CaptureResult {
        val raw = request.rawPayload.orEmpty()
        if (raw.isBlank()) {
            return CaptureResult(engine = engineId, fields = emptyMap(), warnings = listOf("empty_pdf417_payload"))
        }
        val parsed = AamvaPdf417Parser.parse(raw)
        return CaptureResult(
            engine = engineId,
            fields = parsed.toFieldMap(),
            barcodePayload = raw,
            barcodeFormat = request.barcodeFormat ?: "PDF417"
        )
    }
}
