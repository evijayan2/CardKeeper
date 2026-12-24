package com.impactflowlabs.cardkeeper.pack

/**
 * Verifies raw Region Pack payloads byte-for-byte against detached SHA-256 checksums
 * from `pack-index.json` or `.sha256` sidecar files.
 */
object PackIntegrityVerifier {
    private val HEX_64_REGEX = Regex("^[0-9a-f]{64}$")

    /**
     * Normalizes a checksum string by stripping optional `sha256-` / `sha256:` prefixes
     * and ignoring trailing filenames in standard `.sha256` sidecar format.
     */
    fun normalizeChecksum(raw: String): String {
        val firstToken = raw.trim().substringBefore(' ').substringBefore('\t')
        val stripped = firstToken
            .removePrefix("sha256-")
            .removePrefix("sha256:")
            .removePrefix("SHA256-")
            .removePrefix("SHA256:")
        return stripped.trim().lowercase()
    }

    /** Returns `true` if [rawBytes] matches [expectedChecksum] using constant-time comparison. */
    fun verify(rawBytes: ByteArray, expectedChecksum: String): Boolean {
        val normalizedExpected = normalizeChecksum(expectedChecksum)
        if (!HEX_64_REGEX.matches(normalizedExpected)) return false
        val actual = sha256Hex(rawBytes)
        return constantTimeEquals(actual, normalizedExpected)
    }

    /** Throws [PackIntegrityException] when [rawBytes] fails verification against [expectedChecksum]. */
    fun requireValid(rawBytes: ByteArray, expectedChecksum: String, packId: String) {
        if (!verify(rawBytes, expectedChecksum)) {
            throw PackIntegrityException("SHA-256 verification failed for region pack '$packId'.")
        }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }
}
