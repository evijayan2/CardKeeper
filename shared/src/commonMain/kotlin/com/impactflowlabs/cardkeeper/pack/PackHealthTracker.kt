package com.impactflowlabs.cardkeeper.pack

import kotlinx.serialization.Serializable

/** Zero-PII scan health status surfaced per document type in Region Settings. */
enum class PackHealthStatus(val displayLabel: String) {
    VERIFIED("Verified"),
    UNTESTED("Untested"),
    NEEDS_UPDATE("Needs Update")
}

/**
 * Local zero-PII scan telemetry for a single `qualifiedTypeId`.
 * Never stores OCR text, extracted values, or user identifiers.
 */
@Serializable
data class PackHealthEntry(
    val qualifiedTypeId: String,
    val scanAttempts: Int = 0,
    val scanSuccesses: Int = 0,
    val consecutiveFailures: Int = 0,
    val lastMatchedAt: Long? = null,
    val lastFailedSteps: List<String> = emptyList()
) {
    val status: PackHealthStatus
        get() = when {
            scanAttempts == 0 -> PackHealthStatus.UNTESTED
            consecutiveFailures >= NEEDS_UPDATE_THRESHOLD -> PackHealthStatus.NEEDS_UPDATE
            else -> PackHealthStatus.VERIFIED
        }

    companion object {
        const val NEEDS_UPDATE_THRESHOLD: Int = 3
    }
}

/**
 * Tracks local scan health per `qualifiedTypeId` and resets cleanly on pack disable.
 */
class PackHealthTracker(
    initialEntries: Map<String, PackHealthEntry> = emptyMap()
) {
    private val entries = initialEntries.toMutableMap()

    fun getEntry(qualifiedTypeId: String): PackHealthEntry =
        entries[qualifiedTypeId] ?: PackHealthEntry(qualifiedTypeId = qualifiedTypeId)

    fun entriesForPack(packId: String): List<PackHealthEntry> =
        entries.values.filter { it.qualifiedTypeId.startsWith("$packId:") }

    fun snapshot(): Map<String, PackHealthEntry> = entries.toMap()

    fun recordSuccess(qualifiedTypeId: String, matchedAtEpochMs: Long): PackHealthEntry {
        val prev = getEntry(qualifiedTypeId)
        val updated = prev.copy(
            scanAttempts = prev.scanAttempts + 1,
            scanSuccesses = prev.scanSuccesses + 1,
            consecutiveFailures = 0,
            lastMatchedAt = matchedAtEpochMs,
            lastFailedSteps = emptyList()
        )
        entries[qualifiedTypeId] = updated
        return updated
    }

    fun recordFailure(
        qualifiedTypeId: String,
        failedStepNames: List<String> = emptyList()
    ): PackHealthEntry {
        val prev = getEntry(qualifiedTypeId)
        val safeSteps = sanitizeStepNames(failedStepNames)
        val updated = prev.copy(
            scanAttempts = prev.scanAttempts + 1,
            consecutiveFailures = prev.consecutiveFailures + 1,
            lastFailedSteps = safeSteps
        )
        entries[qualifiedTypeId] = updated
        return updated
    }

    /** Clears all health entries belonging to [packId]. */
    fun resetPack(packId: String) {
        val prefix = "$packId:"
        entries.keys.removeAll { it.startsWith(prefix) }
    }
}

private val SAFE_IDENTIFIER_REGEX = Regex("^[a-z0-9_:-]{1,40}$")

/** Strips anything that is not a safe lowercase pipeline step identifier to prevent PII leakage. */
fun sanitizeStepNames(rawSteps: List<String>): List<String> =
    rawSteps.map { it.trim().lowercase() }
        .filter { SAFE_IDENTIFIER_REGEX.matches(it) }
        .distinct()

/**
 * Builds a pre-filled zero-PII GitHub issue URL for **Report Layout Change**.
 * Includes ONLY `packId`, `qualifiedTypeId`, `packVersion`, and sanitized step names.
 */
fun buildLayoutChangeIssueUrl(
    repoIssuesUrl: String = "https://github.com/evijayan2/CardKeeper/issues/new",
    packId: String,
    qualifiedTypeId: String,
    packVersion: String,
    failedStepNames: List<String>
): String {
    val safePackId = packId.trim().lowercase().filter { it.isLetterOrDigit() || it == '_' || it == '-' }
    val safeTypeId = qualifiedTypeId.trim().lowercase().filter { it.isLetterOrDigit() || it == '_' || it == '-' || it == ':' }
    val safeVersion = packVersion.trim().filter { it.isLetterOrDigit() || it == '.' || it == '-' }
    val safeSteps = sanitizeStepNames(failedStepNames).joinToString(", ").ifBlank { "none" }

    val title = encodeQueryComponent("[Pack Layout] $safeTypeId (v$safeVersion)")
    val body = encodeQueryComponent(
        buildString {
            appendLine("### Pack Metadata (Zero PII)")
            appendLine("- packId: `$safePackId`")
            appendLine("- qualifiedTypeId: `$safeTypeId`")
            appendLine("- packVersion: `$safeVersion`")
            appendLine("- failedSteps: `$safeSteps`")
        }
    )
    return "$repoIssuesUrl?title=$title&body=$body"
}

private fun encodeQueryComponent(value: String): String = buildString {
    for (byte in value.encodeToByteArray()) {
        val c = byte.toInt() and 0xFF
        val ch = c.toChar()
        if (ch.isLetterOrDigit() || ch == '-' || ch == '_' || ch == '.' || ch == '~') {
            append(ch)
        } else if (ch == ' ') {
            append("%20")
        } else {
            append('%')
            append(c.toString(16).uppercase().padStart(2, '0'))
        }
    }
}
