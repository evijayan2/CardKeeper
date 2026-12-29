package com.impactflowlabs.cardkeeper.capture

/**
 * Decoded BER-TLV node returned by an EMV contactless chip response.
 * Never log [value] contents for sensitive tags (`5A`, `57`, `5F20`, `5F24`).
 */
data class EmvTlvNode(
    val tag: String,
    val value: ByteArray,
    val isConstructed: Boolean,
    val children: List<EmvTlvNode> = emptyList()
) {
    /** Recursively returns the first node matching uppercase hex [targetTag], or `null`. */
    fun findFirst(targetTag: String): EmvTlvNode? {
        val normalized = targetTag.uppercase()
        if (tag == normalized) return this
        for (child in children) {
            child.findFirst(normalized)?.let { return it }
        }
        return null
    }

    /** Recursively returns all nodes matching uppercase hex [targetTag]. */
    fun findAll(targetTag: String): List<EmvTlvNode> {
        val normalized = targetTag.uppercase()
        val matches = mutableListOf<EmvTlvNode>()
        if (tag == normalized) matches.add(this)
        for (child in children) {
            matches.addAll(child.findAll(normalized))
        }
        return matches
    }
}

/** Single requested tag and byte length from a card's PDOL (`9F38`). */
data class EmvDolEntry(val tag: String, val length: Int)

/** Single record range from a card's AFL (`94`). */
data class EmvAflEntry(
    val sfi: Int,
    val firstRecord: Int,
    val lastRecord: Int,
    val offlineAuthRecords: Int
)

/**
 * Pure Kotlin, zero-dependency BER-TLV, PDOL, and AFL utilities for EMV contactless chips.
 * All parsers guard strictly against malformed or truncated byte arrays and never throw on
 * unexpected card data.
 */
object EmvTlvParser {
    /** Max PDOL data bytes that fit in one short GPO APDU (Lc max 255 minus tag 83 length). */
    const val MAX_PDOL_DATA_LENGTH = 252
    private const val MAX_PDOL_ENTRIES = 64
    private const val MAX_RECURSION_DEPTH = 8
    private const val MAX_AFL_RECORDS_PER_RANGE = 16
    private const val MAX_TAG_BYTES = 4
    private const val MAX_LENGTH_BYTES = 3
    private const val MAX_DOL_ENTRY_LENGTH = 64

    /** Parses [data] into top-level [EmvTlvNode] entries with bounded recursion. */
    fun parse(data: ByteArray): List<EmvTlvNode> =
        parseRange(data, start = 0, end = data.size, depth = 0)

    /** Finds the first occurrence of uppercase hex [tag] across [nodes]. */
    fun findFirst(nodes: List<EmvTlvNode>, tag: String): EmvTlvNode? {
        val normalized = tag.uppercase()
        for (node in nodes) {
            node.findFirst(normalized)?.let { return it }
        }
        return null
    }

    /** Finds all occurrences of uppercase hex [tag] across [nodes]. */
    fun findAll(nodes: List<EmvTlvNode>, tag: String): List<EmvTlvNode> {
        val normalized = tag.uppercase()
        return nodes.flatMap { it.findAll(normalized) }
    }

    /** Parses an EMV PDOL (`9F38`) byte array into ordered tag/length entries. */
    fun parsePdol(pdol: ByteArray): List<EmvDolEntry> {
        val entries = mutableListOf<EmvDolEntry>()
        var totalLength = 0
        var idx = 0
        while (idx < pdol.size && entries.size < MAX_PDOL_ENTRIES) {
            val tagResult = readTag(pdol, idx, pdol.size) ?: break
            idx = tagResult.nextIndex
            val lenResult = readLength(pdol, idx, pdol.size) ?: break
            idx = lenResult.nextIndex
            if (lenResult.length == 0) continue
            if (lenResult.length !in 1..MAX_DOL_ENTRY_LENGTH ||
                totalLength + lenResult.length > MAX_PDOL_DATA_LENGTH
            ) {
                // Stop on the first overflow or invalid length so later entries cannot shift tag order.
                break
            }
            entries.add(EmvDolEntry(tagResult.tag, lenResult.length))
            totalLength += lenResult.length
        }
        return entries
    }

    /**
     * Builds the read-only GPO PDOL data payload for [entries], using zero transaction amount
     * and safe default terminal qualifiers.
     */
    fun buildPdolData(
        entries: List<EmvDolEntry>,
        unpredictableNumber: ByteArray
    ): ByteArray {
        val out = ArrayList<Byte>(minOf(entries.size * 4, MAX_PDOL_DATA_LENGTH))
        for (entry in entries) {
            val length = minOf(entry.length, MAX_PDOL_DATA_LENGTH - out.size)
            if (length <= 0) break
            val value = pdolValueFor(entry.tag, length, unpredictableNumber)
            for (b in value) {
                if (out.size >= MAX_PDOL_DATA_LENGTH) break
                out.add(b)
            }
        }
        return out.toByteArray()
    }

    /** Parses an EMV Application File Locator (`94`) into validated [EmvAflEntry] ranges. */
    fun parseAfl(afl: ByteArray): List<EmvAflEntry> {
        val entries = mutableListOf<EmvAflEntry>()
        var idx = 0
        while (idx + 3 < afl.size) {
            val sfi = (afl[idx].toInt() and 0xFF) ushr 3
            val first = afl[idx + 1].toInt() and 0xFF
            val last = afl[idx + 2].toInt() and 0xFF
            val offlineCount = afl[idx + 3].toInt() and 0xFF
            idx += 4
            if (sfi in 1..30 && first >= 1 && last >= first) {
                val cappedLast = minOf(last, first + MAX_AFL_RECORDS_PER_RANGE - 1)
                entries.add(EmvAflEntry(sfi, first, cappedLast, offlineCount))
            }
        }
        return entries
    }

    /** Encodes [bytes] as an uppercase hexadecimal string. */
    fun bytesToHex(bytes: ByteArray): String = buildString(bytes.size * 2) {
        val digits = "0123456789ABCDEF"
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            append(digits[v ushr 4])
            append(digits[v and 0x0F])
        }
    }

    /** Decodes an even-length hexadecimal string into bytes, or `null` if invalid. */
    fun hexToBytes(hex: String): ByteArray? {
        val clean = hex.replace(" ", "").trim()
        if (clean.length % 2 != 0) return null
        val out = ByteArray(clean.length / 2)
        for (i in out.indices) {
            val hi = clean[i * 2].digitToIntOrNull(16) ?: return null
            val lo = clean[i * 2 + 1].digitToIntOrNull(16) ?: return null
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }

    private fun parseRange(
        data: ByteArray,
        start: Int,
        end: Int,
        depth: Int
    ): List<EmvTlvNode> {
        if (depth > MAX_RECURSION_DEPTH || start >= end) return emptyList()
        val nodes = mutableListOf<EmvTlvNode>()
        var idx = start
        while (idx < end) {
            val b = data[idx].toInt() and 0xFF
            if (b == 0x00 || b == 0xFF) {
                idx++
                continue
            }
            val tagResult = readTag(data, idx, end) ?: break
            idx = tagResult.nextIndex
            val lenResult = readLength(data, idx, end) ?: break
            idx = lenResult.nextIndex
            if (lenResult.length < 0 || idx + lenResult.length > end) break
            val value = data.copyOfRange(idx, idx + lenResult.length)
            idx += lenResult.length
            val children = if (tagResult.isConstructed && value.isNotEmpty()) {
                parseRange(value, start = 0, end = value.size, depth = depth + 1)
            } else {
                emptyList()
            }
            nodes.add(EmvTlvNode(tagResult.tag, value, tagResult.isConstructed, children))
        }
        return nodes
    }

    private data class TagReadResult(
        val tag: String,
        val isConstructed: Boolean,
        val nextIndex: Int
    )

    private data class LengthReadResult(
        val length: Int,
        val nextIndex: Int
    )

    private fun readTag(data: ByteArray, start: Int, end: Int): TagReadResult? {
        if (start >= end) return null
        val first = data[start].toInt() and 0xFF
        val isConstructed = (first and 0x20) != 0
        var idx = start + 1
        if ((first and 0x1F) == 0x1F) {
            var count = 1
            while (idx < end && count < MAX_TAG_BYTES) {
                val next = data[idx].toInt() and 0xFF
                idx++
                count++
                if ((next and 0x80) == 0) break
            }
            if (idx > end) return null
        }
        val tagHex = bytesToHex(data.copyOfRange(start, idx))
        return TagReadResult(tagHex, isConstructed, idx)
    }

    private fun readLength(data: ByteArray, start: Int, end: Int): LengthReadResult? {
        if (start >= end) return null
        val first = data[start].toInt() and 0xFF
        if ((first and 0x80) == 0) {
            return LengthReadResult(first, start + 1)
        }
        val byteCount = first and 0x7F
        if (byteCount == 0 || byteCount > MAX_LENGTH_BYTES || start + 1 + byteCount > end) {
            return null
        }
        var length = 0
        for (i in 0 until byteCount) {
            length = (length shl 8) or (data[start + 1 + i].toInt() and 0xFF)
        }
        return LengthReadResult(length, start + 1 + byteCount)
    }

    private fun pdolValueFor(tag: String, length: Int, unpredictableNumber: ByteArray): ByteArray {
        val defaultBytes = when (tag) {
            "9F66" -> byteArrayOf(0x36, 0x00, 0x40, 0x00) // qVSDC read-only contactless TTQ
            "9F1A" -> byteArrayOf(0x08, 0x40)             // Country code: US
            "5F2A" -> byteArrayOf(0x08, 0x40)             // Currency code: USD
            "9A" -> byteArrayOf(0x26, 0x01, 0x01)         // Transaction date (YYMMDD)
            "9F35" -> byteArrayOf(0x22)                   // Terminal type
            "9F33" -> byteArrayOf(0xE0.toByte(), 0xF8.toByte(), 0xC8.toByte())
            "9F40" -> byteArrayOf(0x60, 0x00, 0xF0.toByte(), 0xA0.toByte(), 0x01)
            "9F37" -> unpredictableNumber
            else -> ByteArray(length)
        }
        return fitToLength(defaultBytes, length)
    }

    private fun fitToLength(source: ByteArray, length: Int): ByteArray {
        if (source.size == length) return source
        val result = ByteArray(length)
        val copyLen = minOf(source.size, length)
        source.copyInto(result, destinationOffset = length - copyLen, startIndex = source.size - copyLen)
        return result
    }
}
