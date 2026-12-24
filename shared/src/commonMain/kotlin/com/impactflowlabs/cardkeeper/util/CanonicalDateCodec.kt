package com.impactflowlabs.cardkeeper.util

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn

/**
 * Declares the authoritative source format for OCR/scanner date parsing,
 * strictly separating document-origin parsing from UI display locale.
 */
sealed class DateParseSource {
    data object IndiaDocument : DateParseSource()
    data object UsDocument : DateParseSource()
    data object IcaoMrz : DateParseSource()
    data object AamvaPdf417 : DateParseSource()
    data class SystemLocale(val localeTag: String = PlatformDateLocaleProvider.currentLocaleTag()) : DateParseSource()
}

/**
 * Enforces the 3-layer date separation contract:
 * 1. OCR/scanner parsing by issuing region or standard
 * 2. Canonical ISO-8601 (`yyyy-MM-dd`) + epoch ms storage
 * 3. Device-locale UI display formatting
 *
 * Payment card expiry (`MM/YY` or `MM/YYYY`) is explicitly exempted from day/month reordering.
 */
object CanonicalDateCodec {
    private val PAYMENT_EXPIRY_REGEX = Regex("^(0[1-9]|1[0-2])/(\\d{2}|\\d{4})$")
    private val ISO_REGEX = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$")
    private val SLASH_DASH_DOT_REGEX = Regex("^(\\d{1,4})[/.\\-](\\d{1,2})[/.\\-](\\d{1,4})$")

    /** Returns `true` for credit/debit card expiries (`MM/YY` or `MM/YYYY`) exempt from reordering. */
    fun isPaymentCardExpiry(raw: String): Boolean =
        PAYMENT_EXPIRY_REGEX.matches(raw.trim())

    /**
     * Parses an OCR/scanner date into canonical ISO-8601 (`yyyy-MM-dd`).
     * Payment card expiries (`MM/YY`) are returned trimmed and untouched.
     */
    fun parseToIso(rawInput: String, source: DateParseSource): String? {
        val clean = rawInput.trim()
        if (clean.isEmpty()) return null
        if (isPaymentCardExpiry(clean)) return clean

        val parsed = when (source) {
            DateParseSource.IcaoMrz -> parseYyMmDd(clean)
            DateParseSource.AamvaPdf417 -> parseMmDdYyyyCompact(clean)
            DateParseSource.IndiaDocument -> parseDelimited(clean, DateOrder.DMY)
            DateParseSource.UsDocument -> parseDelimited(clean, DateOrder.MDY)
            is DateParseSource.SystemLocale -> parseDelimited(clean, dateOrderForLocale(source.localeTag))
        }
        return parsed?.let(::formatIso)
    }

    /** Formats canonical ISO-8601 (`yyyy-MM-dd`) into the given [localeTag] display format. */
    fun formatIsoForLocale(
        isoOrRaw: String,
        localeTag: String = PlatformDateLocaleProvider.currentLocaleTag()
    ): String {
        val clean = isoOrRaw.trim()
        if (clean.isEmpty() || isPaymentCardExpiry(clean)) return clean
        val date = parseIso(clean) ?: return clean
        val d = date.dayOfMonth.toString().padStart(2, '0')
        val m = date.monthNumber.toString().padStart(2, '0')
        val y = date.year.toString().padStart(4, '0')
        return displayPatternForLocale(localeTag)
            .replace("dd", d)
            .replace("MM", m)
            .replace("yyyy", y)
    }

    /** Converts canonical ISO-8601 (`yyyy-MM-dd`) to UTC start-of-day epoch milliseconds. */
    fun isoToEpochMs(isoDate: String): Long? =
        parseIso(isoDate)?.atStartOfDayIn(TimeZone.UTC)?.toEpochMilliseconds()

    private fun parseIso(input: String): LocalDate? {
        val match = ISO_REGEX.matchEntire(input) ?: return null
        val (y, m, d) = match.destructured
        return safeLocalDate(y.toInt(), m.toInt(), d.toInt())
    }

    private fun parseYyMmDd(raw: String): LocalDate? {
        val digits = raw.replace('O', '0').replace('I', '1').replace('S', '5')
        if (digits.length != 6 || !digits.all { it.isDigit() }) return null
        val yy = digits.substring(0, 2).toInt()
        val year = if (yy > 50) 1900 + yy else 2000 + yy
        val month = digits.substring(2, 4).toInt()
        val day = digits.substring(4, 6).toInt()
        return safeLocalDate(year, month, day)
    }

    private fun parseMmDdYyyyCompact(raw: String): LocalDate? {
        if (raw.length != 8 || !raw.all { it.isDigit() }) return null
        val month = raw.substring(0, 2).toInt()
        val day = raw.substring(2, 4).toInt()
        val year = raw.substring(4, 8).toInt()
        return safeLocalDate(year, month, day)
    }

    private fun parseDelimited(raw: String, preferredOrder: DateOrder): LocalDate? {
        parseIso(raw)?.let { return it }
        val match = SLASH_DASH_DOT_REGEX.matchEntire(raw) ?: return null
        val (p1Str, p2Str, p3Str) = match.destructured
        val p1 = p1Str.toIntOrNull() ?: return null
        val p2 = p2Str.toIntOrNull() ?: return null
        val p3 = p3Str.toIntOrNull() ?: return null

        return when {
            p1Str.length == 4 -> safeLocalDate(p1, p2, p3)
            preferredOrder == DateOrder.MDY -> safeLocalDate(p3, p1, p2)
            else -> safeLocalDate(p3, p2, p1)
        }
    }

    private fun safeLocalDate(year: Int, month: Int, day: Int): LocalDate? = try {
        LocalDate(year, month, day)
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun formatIso(date: LocalDate): String =
        "${date.year.toString().padStart(4, '0')}-${date.monthNumber.toString().padStart(2, '0')}-${date.dayOfMonth.toString().padStart(2, '0')}"
}
