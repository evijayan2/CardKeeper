package com.impactflowlabs.cardkeeper.capture

import com.impactflowlabs.cardkeeper.data.model.GreenCardMrz

/**
 * Parsed ICAO 9303 TD3 Passport MRZ with check-digit verification flags.
 */
data class Td3PassportMrz(
    val countryCode: String,
    val surname: String,
    val givenNames: String,
    val passportNumber: String,
    val nationality: String,
    val dobIso: String,
    val sex: String,
    val expiryIso: String,
    val documentCheckValid: Boolean,
    val dobCheckValid: Boolean,
    val expiryCheckValid: Boolean
) {
    val allChecksValid: Boolean get() = documentCheckValid && dobCheckValid && expiryCheckValid

    fun toFieldMap(): Map<String, String> = buildMap {
        if (passportNumber.isNotBlank()) {
            put("passport_number", passportNumber)
            put("document_number", passportNumber)
        }
        if (countryCode.isNotBlank()) put("country_code", countryCode)
        if (surname.isNotBlank()) put("surname", surname)
        if (givenNames.isNotBlank()) put("given_names", givenNames)
        if (nationality.isNotBlank()) put("nationality", nationality)
        if (dobIso.isNotBlank()) put("dob", dobIso)
        if (sex.isNotBlank()) put("sex", sex)
        if (expiryIso.isNotBlank()) put("date_of_expiry", expiryIso)
    }
}

/**
 * Parsed ICAO 9303 TD1 card MRZ wrapper including check-digit verification flags.
 * Covers US Green Cards, Global Entry cards, and other TD1-size travel cards.
 */
data class ParsedTd1CardMrz(
    val mrz: GreenCardMrz,
    val dobIso: String,
    val expiryIso: String,
    val documentCheckValid: Boolean,
    val dobCheckValid: Boolean,
    val expiryCheckValid: Boolean
) {
    val allChecksValid: Boolean get() = documentCheckValid && dobCheckValid && expiryCheckValid

    fun toFieldMap(): Map<String, String> = buildMap {
        if (mrz.documentNumber.isNotBlank()) {
            put("document_number", mrz.documentNumber)
            put("card_number", mrz.documentNumber)
            put("uscis_number", mrz.documentNumber)
        }
        if (mrz.documentCode.isNotBlank()) {
            put("document_code", mrz.documentCode)
            put("category", mrz.documentCode)
        }
        if (mrz.issuingCountry.isNotBlank()) {
            put("issuing_country", mrz.issuingCountry)
            put("country_code", mrz.issuingCountry)
        }
        val fullName = listOf(mrz.firstName, mrz.lastName)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        if (mrz.lastName.isNotBlank()) put("surname", mrz.lastName)
        if (mrz.firstName.isNotBlank()) {
            put("given_name", mrz.firstName)
            put("given_names", mrz.firstName)
        }
        if (fullName.isNotBlank()) {
            put("holder_name", fullName)
            put("full_name", fullName)
        }
        if (mrz.nationality.isNotBlank()) {
            put("nationality", mrz.nationality)
            put("country_of_birth", mrz.nationality)
        }
        if (dobIso.isNotBlank()) {
            put("dob", dobIso)
            put("date_of_birth", dobIso)
        }
        if (mrz.sex.isNotBlank()) put("sex", mrz.sex)
        if (expiryIso.isNotBlank()) {
            put("expiry_date", expiryIso)
            put("date_of_expiry", expiryIso)
        }
    }
}

typealias ParsedGreenCardMrz = ParsedTd1CardMrz

/**
 * Pure Kotlin ICAO 9303 MRZ parser supporting TD3 Passports (2x44) and TD1 cards (3x30)
 * with mod-10 check-digit verification.
 */
object IcaoMrzParser {
    private val WEIGHTS = intArrayOf(7, 3, 1)

    /** Computes the ICAO 9303 check digit (`0`..`9`) for [field]. */
    fun computeCheckDigit(field: String): Char {
        var sum = 0
        for (i in field.indices) {
            val c = field[i].uppercaseChar()
            val value = when (c) {
                in '0'..'9' -> c - '0'
                in 'A'..'Z' -> (c - 'A') + 10
                '<' -> 0
                else -> 0
            }
            sum += value * WEIGHTS[i % 3]
        }
        return ('0' + (sum % 10))
    }

    /** Returns `true` when [expected] matches the ICAO check digit for [field]. */
    fun isCheckDigitValid(field: String, expected: Char): Boolean =
        expected.isDigit() && computeCheckDigit(field) == expected

    fun parseTd3Passport(text: String): Td3PassportMrz? {
        val candidates = text.lines()
            .map { it.replace(" ", "").trim().uppercase() }
            .filter { it.length >= 36 && it.contains('<') }
        if (candidates.size < 2) return null

        var line1 = ""
        var line2 = ""
        for (i in 0 until candidates.size - 1) {
            val l1 = candidates[i]
            val l2 = candidates[i + 1]
            // TD3 passports use P; Indian OCI booklets use an MRV-A layout (V<IND)
            // with the same name and line-2 field positions.
            val isTd3OrMrva = (l1.startsWith("P") || l1.startsWith("V")) &&
                l1.contains("<<") && l2.length >= 28
            if (isTd3OrMrva) {
                line1 = l1.padEnd(44, '<')
                line2 = l2.padEnd(44, '<')
                break
            }
        }
        if (line1.isEmpty()) return null

        val countryCode = line1.substring(2, 5).replace("<", "")
        val nameParts = line1.substring(5).split("<<")
        val surname = nameParts.getOrNull(0)?.replace("<", " ")?.trim().orEmpty()
        val givenNames = nameParts.getOrNull(1)?.replace("<", " ")?.trim().orEmpty()

        val docRaw = line2.substring(0, 9)
        val docCheck = line2[9]
        val nationality = line2.substring(10, 13).replace("<", "")
        val dobRaw = line2.substring(13, 19)
        val dobCheck = line2[19]
        val sex = line2.substring(20, 21).replace("<", "")
        val expiryRaw = line2.substring(21, 27)
        val expiryCheck = line2[27]

        return Td3PassportMrz(
            countryCode = countryCode,
            surname = surname,
            givenNames = givenNames,
            passportNumber = docRaw.replace("<", ""),
            nationality = nationality,
            dobIso = expandMrzDateToIso(dobRaw),
            sex = sex,
            expiryIso = expandMrzDateToIso(expiryRaw),
            documentCheckValid = isCheckDigitValid(docRaw, docCheck),
            dobCheckValid = isCheckDigitValid(dobRaw, dobCheck),
            expiryCheckValid = isCheckDigitValid(expiryRaw, expiryCheck)
        )
    }

    fun parseTd1Card(text: String): ParsedTd1CardMrz? {
        val lines = text.lines().map { it.replace(" ", "").trim().uppercase() }
        for (i in 0..lines.size - 3) {
            if (!isTd1Line1(lines[i]) || !isTd1Line2(lines[i + 1]) || !isTd1Line3(lines[i + 2])) {
                continue
            }
            val line1 = lines[i].padEnd(30, '<')
            val line2 = lines[i + 1].padEnd(30, '<')
            val line3 = lines[i + 2].padEnd(30, '<')

            val docCode = line1.substring(0, 2)
            val issuingCountry = line1.substring(2, 5).replace("<", "")
            val docRaw = line1.substring(5, 14)
            val docCheck = line1[14]

            val dobRaw = line2.substring(0, 6)
            val dobCheck = line2[6]
            val sex = line2.substring(7, 8).replace("<", "")
            val expiryRaw = line2.substring(8, 14)
            val expiryCheck = line2[14]
            val nationality = line2.substring(15, 18).replace("<", "")

            val nameParts = line3.split("<<")
            val lastName = nameParts.getOrNull(0)?.replace("<", " ")?.trim().orEmpty()
            val firstName = nameParts.getOrNull(1)?.replace("<", " ")?.trim().orEmpty()

            val mrz = GreenCardMrz(
                documentCode = docCode,
                issuingCountry = issuingCountry,
                documentNumber = docRaw.replace("<", ""),
                documentNumberCheckDigit = docCheck,
                dateOfBirth = dobRaw,
                dobCheckDigit = dobCheck,
                sex = sex,
                expiryDate = expiryRaw,
                expiryCheckDigit = expiryCheck,
                nationality = nationality,
                lastName = lastName,
                firstName = firstName
            )

            return ParsedTd1CardMrz(
                mrz = mrz,
                dobIso = expandMrzDateToIso(dobRaw),
                expiryIso = expandMrzDateToIso(expiryRaw),
                documentCheckValid = isCheckDigitValid(docRaw, docCheck),
                dobCheckValid = isCheckDigitValid(dobRaw, dobCheck),
                expiryCheckValid = isCheckDigitValid(expiryRaw, expiryCheck)
            )
        }
        return null
    }

    fun parseGreenCardTd1(text: String): ParsedGreenCardMrz? {
        val parsed = parseTd1Card(text) ?: return null
        return parsed.takeIf { it.mrz.documentCode == "C1" || it.mrz.documentCode == "C2" }
    }

    private fun isTd1Line1(raw: String): Boolean {
        if (raw.length < 20) return false
        val line = raw.padEnd(30, '<')
        return line[0] in "ACI" &&
            isMrzChar(line[1]) &&
            line.substring(2, 5).all { it in 'A'..'Z' || it == '<' } &&
            line.substring(5, 14).all(::isMrzChar) &&
            (line[14].isDigit() || line[14] == '<') &&
            line.substring(15, 30).all(::isMrzChar)
    }

    private fun isTd1Line2(raw: String): Boolean {
        if (raw.length < 20) return false
        val line = raw.padEnd(30, '<')
        return line.substring(0, 6).count { it.isDigit() } >= 5 &&
            (line[6].isDigit() || line[6] == '<') &&
            line[7] in "MFX<" &&
            line.substring(8, 14).count { it.isDigit() } >= 5 &&
            (line[14].isDigit() || line[14] == '<') &&
            line.substring(15, 18).all { it in 'A'..'Z' || it == '<' } &&
            line.substring(18, 30).all(::isMrzChar)
    }

    private fun isTd1Line3(raw: String): Boolean {
        if (raw.length < 20) return false
        val line = raw.padEnd(30, '<')
        return line.all { it in 'A'..'Z' || it == '<' } && line.any { it in 'A'..'Z' }
    }

    private fun isMrzChar(c: Char): Boolean = c in 'A'..'Z' || c in '0'..'9' || c == '<'

    private fun expandMrzDateToIso(yymmdd: String): String {
        val clean = yymmdd.replace('O', '0').replace('I', '1').replace('S', '5')
        if (clean.length != 6 || !clean.all { it.isDigit() }) return ""
        val yy = clean.substring(0, 2).toInt()
        val yearPrefix = if (yy > 50) "19" else "20"
        return "$yearPrefix${clean.substring(0, 2)}-${clean.substring(2, 4)}-${clean.substring(4, 6)}"
    }
}

/** [CaptureEngine] adapter for ICAO 9303 TD3 Passports and TD1 Green Cards. */
class IcaoMrzCaptureEngine : CaptureEngine {
    override val engineId: String = CAPTURE_ENGINE_ICAO_MRZ

    override fun extract(request: CaptureRequest): CaptureResult {
        val text = request.ocrText ?: request.rawPayload.orEmpty()
        if (text.isBlank()) {
            return CaptureResult(engine = engineId, fields = emptyMap(), warnings = listOf("empty_mrz_input"))
        }

        IcaoMrzParser.parseTd1Card(text)?.let { card ->
            return CaptureResult(
                engine = engineId,
                fields = card.toFieldMap(),
                checkDigitsValid = card.allChecksValid
            )
        }

        IcaoMrzParser.parseTd3Passport(text)?.let { passport ->
            return CaptureResult(
                engine = engineId,
                fields = passport.toFieldMap(),
                checkDigitsValid = passport.allChecksValid
            )
        }

        return CaptureResult(engine = engineId, fields = emptyMap(), warnings = listOf("mrz_not_detected"))
    }
}
