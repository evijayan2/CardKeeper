package com.impactflowlabs.cardkeeper.ui.common

import com.impactflowlabs.cardkeeper.data.mapper.LegacyDocumentTypeMapper

/**
 * Resolves the issuing/pack country code for a legacy item type using
 * [LegacyDocumentTypeMapper] and the loaded Region Pack metadata map
 * ([packCountriesByPackId], keyed by `packId` -> ISO country code).
 */
fun resolveRegionForLegacyType(
    legacyType: String,
    packCountriesByPackId: Map<String, String> = emptyMap()
): String? {
    val packId = LegacyDocumentTypeMapper.toQualifiedTypeId(legacyType)
        ?.substringBefore(':')
        ?.takeIf { it.isNotBlank() }
        ?: return null
    return packCountriesByPackId[packId] ?: packId
}

/**
 * Resolves the [RegionTag] badge for a legacy item type from Region Pack metadata.
 */
fun resolveRegionTagForLegacyType(
    legacyType: String,
    packCountriesByPackId: Map<String, String> = emptyMap()
): RegionTag? = resolveRegionTag(resolveRegionForLegacyType(legacyType, packCountriesByPackId))
