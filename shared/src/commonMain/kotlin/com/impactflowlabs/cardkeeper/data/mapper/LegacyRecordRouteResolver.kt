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
}
