package com.impactflowlabs.cardkeeper.pipeline

/**
 * Pure Kotlin Verhoeff checksum validator (used by India Aadhaar/VID).
 * Contains zero Android imports and never logs candidate values.
 */
object VerhoeffValidator {
    private val dTable = arrayOf(
        intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9),
        intArrayOf(1, 2, 3, 4, 0, 6, 7, 8, 9, 5),
        intArrayOf(2, 3, 4, 0, 1, 7, 8, 9, 5, 6),
        intArrayOf(3, 4, 0, 1, 2, 8, 9, 5, 6, 7),
        intArrayOf(4, 0, 1, 2, 3, 9, 5, 6, 7, 8),
        intArrayOf(5, 9, 8, 7, 6, 0, 4, 3, 2, 1),
        intArrayOf(6, 5, 9, 8, 7, 1, 0, 4, 3, 2),
        intArrayOf(7, 6, 5, 9, 8, 2, 1, 0, 4, 3),
        intArrayOf(8, 7, 6, 5, 9, 3, 2, 1, 0, 4),
        intArrayOf(9, 8, 7, 6, 5, 4, 3, 2, 1, 0)
    )

    private val pTable = arrayOf(
        intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9),
        intArrayOf(1, 5, 7, 6, 2, 8, 3, 0, 9, 4),
        intArrayOf(5, 8, 0, 3, 7, 9, 6, 1, 4, 2),
        intArrayOf(8, 9, 1, 6, 0, 4, 3, 5, 2, 7),
        intArrayOf(9, 4, 5, 3, 1, 2, 6, 8, 7, 0),
        intArrayOf(4, 2, 8, 6, 5, 7, 3, 9, 0, 1),
        intArrayOf(2, 7, 9, 3, 8, 0, 6, 4, 1, 5),
        intArrayOf(7, 0, 4, 6, 9, 1, 3, 2, 5, 8)
    )

    private val invTable = intArrayOf(0, 4, 3, 2, 1, 5, 6, 7, 8, 9)

    const val DEFAULT_MIN_LENGTH = 11

    /** Returns `true` when [digits] has at least 2 ASCII digits and passes Verhoeff mod check. */
    fun isValid(digits: String): Boolean = isValid(digits, minLength = 2, maxLength = null)

    /** Returns `true` when [digits] satisfies length bounds and passes Verhoeff mod check. */
    fun isValid(digits: String, minLength: Int, maxLength: Int? = null): Boolean {
        if (digits.length < minLength || (maxLength != null && digits.length > maxLength)) return false
        if (!digits.all { it in '0'..'9' }) return false
        var c = 0
        for (i in digits.indices) {
            val digit = digits[digits.length - 1 - i] - '0'
            c = dTable[c][pTable[i % 8][digit]]
        }
        return c == 0
    }

    /** Computes the Verhoeff check digit for a non-empty ASCII digit [payload]. */
    fun computeCheckDigit(payload: String): Char {
        require(payload.isNotEmpty() && payload.all { it in '0'..'9' }) {
            "Verhoeff payload must contain only ASCII digits."
        }
        var c = 0
        for (i in payload.indices) {
            val digit = payload[payload.length - 1 - i] - '0'
            c = dTable[c][pTable[(i + 1) % 8][digit]]
        }
        return ('0' + invTable[c])
    }
}

/**
 * Checksum-gated OCR self-healing engine.
 * Applies bounded combinatorial character substitutions and accepts a repaired value
 * only if the target checksum validator passes. Never logs candidate strings.
 */
object OcrRepairEngine {
    const val MAX_ALLOWED_EDITS = 2
    const val MAX_CONFUSABLE_POSITIONS = 8

    /**
     * Parses a JSON string-to-string char map into a strict single-character lookup map.
     * Throws [UnsupportedPipelineException] when any key or value is not exactly one character.
     */
    fun parseCharMap(rawMap: Map<String, String>): Map<Char, Char> {
        val parsed = LinkedHashMap<Char, Char>(rawMap.size)
        for ((from, to) in rawMap) {
            if (from.length != 1 || to.length != 1) {
                throw UnsupportedPipelineException(
                    "ocrRepair.charMap entries must map single characters to single characters."
                )
            }
            parsed[from[0]] = to[0]
        }
        return parsed
    }

    /**
     * Returns [rawCandidate] if already valid, the first minimum-edit repaired candidate (in
     * left-to-right position order) that passes [validator] within [OcrRepairConfig.maxEdits],
     * or `null` when no valid repair exists.
     *
     * Note: When multiple distinct confusable combinations satisfy the checksum at the same
     * edit count, the first position-order match wins. Acceptable for Wave 2 (<= 2 edits, <= 8
     * positions); revisit with per-character confusion priors if false repairs surface in golden tests.
     */
    fun repairAndValidate(
        rawCandidate: String,
        config: OcrRepairConfig,
        validator: (String) -> Boolean
    ): String? {
        if (validator(rawCandidate)) return rawCandidate
        if (!config.enabled || config.charMap.isEmpty()) return null

        val maxEdits = config.maxEdits.coerceIn(0, MAX_ALLOWED_EDITS)
        if (maxEdits == 0) return null

        val charMap = parseCharMap(config.charMap)
        val confusableIndices = rawCandidate.indices.filter { idx ->
            val mapped = charMap[rawCandidate[idx]]
            mapped != null && mapped != rawCandidate[idx]
        }
        if (confusableIndices.isEmpty() || confusableIndices.size > MAX_CONFUSABLE_POSITIONS) {
            return null
        }

        val buffer = rawCandidate.toCharArray()
        val limit = minOf(maxEdits, confusableIndices.size)
        for (editCount in 1..limit) {
            val found = searchCombinations(
                buffer = buffer,
                positions = confusableIndices,
                charMap = charMap,
                startIdx = 0,
                remaining = editCount,
                validator = validator
            )
            if (found != null) return found
        }
        return null
    }

    private fun searchCombinations(
        buffer: CharArray,
        positions: List<Int>,
        charMap: Map<Char, Char>,
        startIdx: Int,
        remaining: Int,
        validator: (String) -> Boolean
    ): String? {
        if (remaining == 0) {
            val candidate = buffer.concatToString()
            return if (validator(candidate)) candidate else null
        }
        val lastStart = positions.size - remaining
        for (i in startIdx..lastStart) {
            val pos = positions[i]
            val original = buffer[pos]
            buffer[pos] = charMap.getValue(original)
            val match = searchCombinations(buffer, positions, charMap, i + 1, remaining - 1, validator)
            if (match != null) return match
            buffer[pos] = original
        }
        return null
    }
}
