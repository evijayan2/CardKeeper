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
    const val KIND_FINANCIAL = "financial"
    const val KIND_GIFT_CARD = "giftcard"
    const val KIND_REWARDS = "rewards"
    const val KIND_CUSTOM_CARD = "customcard"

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
        return when (key.kind) {
            KIND_FINANCIAL -> "add_item?category=0&itemId=${key.id}"
            KIND_IDENTITY -> "add_item?category=1&itemId=${key.id}"
            KIND_PASSPORT -> "add_item?category=2&itemId=${key.id}"
            KIND_REWARDS -> "add_item?category=3&itemId=${key.id}"
            KIND_GREEN_CARD -> "add_item?category=4&itemId=${key.id}"
            KIND_AADHAAR -> "add_item?category=5&itemId=${key.id}"
            KIND_GIFT_CARD -> "add_item?category=6&itemId=${key.id}"
            KIND_PAN -> "add_item?category=7&itemId=${key.id}"
            KIND_INSURANCE -> "add_item?category=8&itemId=${key.id}"
            KIND_CUSTOM_CARD -> "add_item?category=9&itemId=${key.id}&initialType=customcard"
            else -> null
        }
    }
}
