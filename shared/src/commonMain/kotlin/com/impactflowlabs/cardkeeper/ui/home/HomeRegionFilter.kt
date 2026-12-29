package com.impactflowlabs.cardkeeper.ui.home

import com.impactflowlabs.cardkeeper.data.entity.AadharCard
import com.impactflowlabs.cardkeeper.data.entity.GreenCard
import com.impactflowlabs.cardkeeper.data.entity.IdentityDocument
import com.impactflowlabs.cardkeeper.data.entity.InsuranceCard
import com.impactflowlabs.cardkeeper.data.entity.PanCard
import com.impactflowlabs.cardkeeper.data.entity.Passport
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.ui.common.RegionTag
import com.impactflowlabs.cardkeeper.ui.common.resolveRegionForLegacyType
import com.impactflowlabs.cardkeeper.ui.common.resolveRegionTag

/**
 * Collects distinct [RegionTag] badges present across the user's vault items,
 * sorted alphabetically by ISO code so region chips appear in a deterministic order.
 */
fun collectAvailableRegionTags(
    identityDocuments: List<IdentityDocument> = emptyList(),
    greenCards: List<GreenCard> = emptyList(),
    aadharCards: List<AadharCard> = emptyList(),
    panCards: List<PanCard> = emptyList(),
    insuranceCards: List<InsuranceCard> = emptyList(),
    passports: List<Passport> = emptyList(),
    dynamicDocuments: List<DocumentRecord> = emptyList(),
    packCountriesByPackId: Map<String, String> = emptyMap()
): List<RegionTag> {
    val tags = linkedMapOf<String, RegionTag>()
    fun add(packIdOrCountry: String?) {
        val tag = resolveRegionTag(packIdOrCountry) ?: return
        tags[tag.code] = tag
    }

    identityDocuments.forEach { add(it.country) }
    if (greenCards.isNotEmpty()) add(resolveRegionForLegacyType("GREEN_CARD", packCountriesByPackId))
    if (aadharCards.isNotEmpty()) add(resolveRegionForLegacyType("AADHAR", packCountriesByPackId))
    if (panCards.isNotEmpty()) add(resolveRegionForLegacyType("PAN", packCountriesByPackId))
    if (insuranceCards.isNotEmpty()) add(resolveRegionForLegacyType("INSURANCE", packCountriesByPackId))
    passports.forEach { add(it.countryCode) }
    dynamicDocuments.forEach { add(packCountriesByPackId[it.packId] ?: it.packId) }

    return tags.values.sortedBy { it.code }
}

/**
 * Returns `true` when an item whose region resolves to [packIdOrCountry] satisfies
 * [selectedRegionCode] (always `true` when no region filter is selected).
 */
fun matchesRegionFilter(selectedRegionCode: String?, packIdOrCountry: String?): Boolean {
    if (selectedRegionCode == null) return true
    return resolveRegionTag(packIdOrCountry)?.code == selectedRegionCode
}
