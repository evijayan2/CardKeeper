package com.impactflowlabs.cardkeeper.monetization

/**
 * Option A Free vs Pro limits (KARDS-304). Pure functions so every gate can be unit tested
 * without Android, Billing or a database. Callers supply the current vault counts/state.
 */
object EntitlementPolicy {
    const val FREE_CARD_LIMIT: Int = 10
    const val FREE_ACTIVE_REGION_PACK_LIMIT: Int = 1
    const val FREE_PINNED_DOCUMENT_LIMIT: Int = 4
    const val PRO_PINNED_DOCUMENT_LIMIT: Int = 10
    const val FREE_CUSTOM_TEMPLATE_LIMIT: Int = 3
    const val FREE_FAMILY_PROFILE_LIMIT: Int = 1
    const val GLOBAL_PACK_ID: String = "global"

    /** Maximum pinned cards in the Home Active Trip strip (Free = 4, Pro = 10). */
    fun maxPinnedDocuments(isPro: Boolean): Int =
        if (isPro) PRO_PINNED_DOCUMENT_LIMIT else FREE_PINNED_DOCUMENT_LIMIT

    /** True when pinning another card stays within the Free (4) or Pro (10) Active Trip limit. */
    fun canPinDocument(isPro: Boolean, currentPinnedCount: Int): Boolean =
        currentPinnedCount < maxPinnedDocuments(isPro)

    /** Free can save up to 10 total cards; Pro has no limit. Existing cards stay editable. */
    fun canAddCard(isPro: Boolean, totalCards: Int): Boolean =
        isPro || totalCards < FREE_CARD_LIMIT

    /**
     * Free includes global + at most 1 active regional pack. Re-enabling an already enabled
     * pack (or global) is always allowed, so grandfathered multi-pack users keep their packs.
     */
    fun canEnableRegionPack(
        isPro: Boolean,
        currentEnabledPackIds: Set<String>,
        packId: String
    ): Boolean {
        val normalizedPackId = packId.trim().lowercase()
        if (normalizedPackId == GLOBAL_PACK_ID) return true
        val enabled = currentEnabledPackIds.mapTo(mutableSetOf()) { it.trim().lowercase() }
        if (normalizedPackId in enabled) return true
        if (isPro) return true
        return activeRegionalPackIds(enabled).size < FREE_ACTIVE_REGION_PACK_LIMIT
    }

    /** Selective page/image PDF export (full-item PDF export stays free). */
    fun canUseSelectivePdfExport(isPro: Boolean): Boolean = isPro

    /** Free exports one region per backup; Pro exports multiple selected regions together. */
    fun canExportRegions(isPro: Boolean, selectedPackIds: Set<String>): Boolean =
        isPro || selectedPackIds.size <= 1

    /** Deferred Wave 3.1 feature: Free keeps up to 3 custom templates. */
    fun canCreateCustomTemplate(isPro: Boolean, currentTemplateCount: Int): Boolean =
        isPro || currentTemplateCount < FREE_CUSTOM_TEMPLATE_LIMIT

    /**
     * Deferred Wave 3.1 feature: Free keeps 1 family profile. [existingProfileCount] is the
     * number of profiles before adding; adding a second profile (>1 total) requires Pro.
     */
    fun canUseFamilyProfiles(isPro: Boolean, existingProfileCount: Int): Boolean =
        isPro || existingProfileCount < FREE_FAMILY_PROFILE_LIMIT

    /** Enabled regional packs, excluding the always-on `global` pack. */
    fun activeRegionalPackIds(enabledPackIds: Set<String>): Set<String> =
        enabledPackIds.filterNot { it.trim().equals(GLOBAL_PACK_ID, ignoreCase = true) }.toSet()
}
