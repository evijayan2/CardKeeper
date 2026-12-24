package com.impactflowlabs.cardkeeper.data.mapper

import com.impactflowlabs.cardkeeper.data.model.DocumentRecord

/**
 * Pure Kotlin helpers mapping legacy item route types to namespaced Region Pack
 * `qualifiedTypeId` values and building PDF export image descriptors from [DocumentRecord].
 */
object LegacyDocumentTypeMapper {

    private val legacyToQualifiedTypeId: Map<String, String> = mapOf(
        "CREDIT_CARD" to "global:credit_card",
        "BANK_ACCOUNT" to "global:cheque",
        "DRIVER_LICENSE" to "us:drivers_license",
        "PASSPORT" to "global:passport",
        "GREEN_CARD" to "us:green_card",
        "AADHAR" to "in:aadhaar",
        "PAN" to "in:pan",
        "INSURANCE" to "us:health_insurance",
        "REWARDS_CARD" to "global:rewards_card",
        "GIFT_CARD" to "global:gift_card"
    )

    /** Resolves a legacy item type key to its Region Pack `packId:typeId`, or `null` for custom cards. */
    fun toQualifiedTypeId(legacyType: String): String? =
        legacyToQualifiedTypeId[legacyType.trim().uppercase()]

    /** Returns ordered `(label, encryptedPath)` pairs for PDF export, omitting blank refs. */
    fun exportImagePairs(record: DocumentRecord): List<Pair<String, String>> = buildList {
        record.frontImageRef?.trim()?.takeIf { it.isNotEmpty() }?.let { add("Front" to it) }
        record.backImageRef?.trim()?.takeIf { it.isNotEmpty() }?.let { add("Back" to it) }
    }
}
