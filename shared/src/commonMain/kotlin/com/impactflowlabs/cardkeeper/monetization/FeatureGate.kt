package com.impactflowlabs.cardkeeper.monetization

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Result of a gate-checked save operation. */
enum class SaveOutcome {
    SAVED,
    PRO_REQUIRED
}

/**
 * Shared seam for Option A Free vs Pro gates (KARDS-304). :shared view models depend on this
 * interface; the Android [com.impactflowlabs.cardkeeper.monetization.EntitlementManager]
 * supplies the real Play Billing state and vault counts.
 */
interface FeatureGate {
    /** Current verified Pro entitlement. Updates immediately when Play confirms a purchase. */
    val isPro: StateFlow<Boolean>

    /** False only when adding a new card would exceed the Free limit. Edits are never gated. */
    suspend fun canAddCard(): Boolean

    /** True when [packId] may be enabled, given the packs already enabled. */
    fun canEnableRegionPack(currentEnabledPackIds: Set<String>, packId: String): Boolean

    /** Selective PDF page/image export gate. */
    fun canUseSelectivePdfExport(): Boolean

    /** Multi-region `.kards` v2 export gate; a single region is always free. */
    fun canExportRegions(selectedPackIds: Set<String>): Boolean

    /** Reserved for Wave 3.1 custom templates. Not wired in KARDS-304. */
    fun canCreateCustomTemplate(currentTemplateCount: Int): Boolean

    /** Reserved for Wave 3.1 family profiles. Not wired in KARDS-304. */
    fun canUseFamilyProfiles(existingProfileCount: Int): Boolean

    companion object {
        /** Permissive gate for Compose previews and legacy unit tests. */
        val AllowAll: FeatureGate = object : FeatureGate {
            override val isPro: StateFlow<Boolean> = MutableStateFlow(true).asStateFlow()
            override suspend fun canAddCard(): Boolean = true
            override fun canEnableRegionPack(currentEnabledPackIds: Set<String>, packId: String): Boolean = true
            override fun canUseSelectivePdfExport(): Boolean = true
            override fun canExportRegions(selectedPackIds: Set<String>): Boolean = true
            override fun canCreateCustomTemplate(currentTemplateCount: Int): Boolean = true
            override fun canUseFamilyProfiles(existingProfileCount: Int): Boolean = true
        }
    }
}
