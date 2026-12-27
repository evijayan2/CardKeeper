package com.impactflowlabs.cardkeeper.ui.settings

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.monetization.EntitlementPolicy
import com.impactflowlabs.cardkeeper.monetization.FeatureGate
import com.impactflowlabs.cardkeeper.monetization.ProTrigger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.jupiter.api.Test

class RegionExportGateTest {

    private class ToggleExportGate(initialPro: Boolean) : FeatureGate {
        private val pro = MutableStateFlow(initialPro)
        override val isPro: StateFlow<Boolean> = pro
        override suspend fun canAddCard(): Boolean = true
        override fun canEnableRegionPack(currentEnabledPackIds: Set<String>, packId: String): Boolean =
            EntitlementPolicy.canEnableRegionPack(pro.value, currentEnabledPackIds, packId)
        override fun canUseSelectivePdfExport(): Boolean = pro.value
        override fun canExportRegions(selectedPackIds: Set<String>): Boolean =
            EntitlementPolicy.canExportRegions(pro.value, selectedPackIds)
        override fun canCreateCustomTemplate(currentTemplateCount: Int): Boolean = pro.value
        override fun canUseFamilyProfiles(existingProfileCount: Int): Boolean = pro.value
    }

    @Test
    fun `free user can export a single region freely`() {
        assertThat(regionExportPaywallTrigger(setOf("in"), ToggleExportGate(false))).isNull()
        assertThat(regionExportPaywallTrigger(setOf("global"), ToggleExportGate(false))).isNull()
    }

    @Test
    fun `free user multi-region export opens the paywall instead of exporting`() {
        assertThat(regionExportPaywallTrigger(setOf("global", "in"), ToggleExportGate(false)))
            .isEqualTo(ProTrigger.MULTI_REGION_EXPORT)
        assertThat(regionExportPaywallTrigger(setOf("in", "us"), ToggleExportGate(false)))
            .isEqualTo(ProTrigger.MULTI_REGION_EXPORT)
    }

    @Test
    fun `pro user can export multiple regions without a paywall`() {
        assertThat(regionExportPaywallTrigger(setOf("global", "in", "us"), ToggleExportGate(true)))
            .isNull()
    }
}
