package com.impactflowlabs.cardkeeper.data.mapper

/**
 * Parsed identity for a migrated legacy record (`legacy:<kind>:<numericId>`).
 */
data class LegacyRecordKey(
    val kind: String,
    val id: Int
)

/**
 * Deterministic `view_document/{recordId}` helpers for legacy table rows cut over
 * to the unified schema-driven viewer.
 */
object LegacyRecordRouteResolver {
    const val KIND_IDENTITY = "identity"
    const val KIND_PASSPORT = "passport"
    const val KIND_GREEN_CARD = "greencard"
    const val KIND_AADHAAR = "aadhaar"
    const val KIND_PAN = "pan"
    const val KIND_INSURANCE = "insurance"

    fun recordId(kind: String, id: Int): String = "legacy:$kind:$id"

    fun viewRoute(kind: String, id: Int): String = "view_document/${recordId(kind, id)}"

    fun parse(recordId: String): LegacyRecordKey? {
        val parts = recordId.split(":")
        if (parts.size != 3 || parts[0] != "legacy") return null
        val numericId = parts[2].toIntOrNull()?.takeIf { it > 0 } ?: return null
        return LegacyRecordKey(kind = parts[1], id = numericId)
    }

    /** Returns the legacy `add_item` edit route for [recordId], or `null` if unsupported. */
    fun editRouteFor(recordId: String): String? {
        val key = parse(recordId) ?: return null
        val category = when (key.kind) {
            KIND_IDENTITY -> 1
            KIND_PASSPORT -> 2
            KIND_GREEN_CARD -> 4
            KIND_AADHAAR -> 5
            KIND_PAN -> 7
            KIND_INSURANCE -> 8
            else -> return null
        }
        return "add_item?category=$category&itemId=${key.id}"
    }
}
