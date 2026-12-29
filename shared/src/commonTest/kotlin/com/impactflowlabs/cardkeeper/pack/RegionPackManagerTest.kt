package com.impactflowlabs.cardkeeper.pack

import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.monetization.EntitlementPolicy
import com.impactflowlabs.cardkeeper.monetization.FeatureGate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RegionPackManagerTest {

    private class FakePreferences(initial: Set<String>) : RegionPackPreferences {
        val enabled = initial.toMutableSet()
        override fun getEnabledPackIds(): Set<String> = enabled.toSet()
        override fun setPackEnabled(packId: String, enabled: Boolean) {
            if (enabled) this.enabled.add(packId) else this.enabled.remove(packId)
        }
    }

    private class FakeFeatureGate(initialPro: Boolean) : FeatureGate {
        private val proFlow = MutableStateFlow(initialPro)
        override val isPro: StateFlow<Boolean> = proFlow
        override suspend fun canAddCard(): Boolean = true
        override fun canEnableRegionPack(currentEnabledPackIds: Set<String>, packId: String): Boolean =
            EntitlementPolicy.canEnableRegionPack(proFlow.value, currentEnabledPackIds, packId)
        override fun canUseSelectivePdfExport(): Boolean = proFlow.value
        override fun canExportRegions(selectedPackIds: Set<String>): Boolean =
            proFlow.value || selectedPackIds.size <= 1
        override fun canCreateCustomTemplate(currentTemplateCount: Int): Boolean = proFlow.value
        override fun canUseFamilyProfiles(existingProfileCount: Int): Boolean = proFlow.value
        fun setPro(value: Boolean) { proFlow.value = value }
    }

    private class FakePurger : PackDisablePurger {
        val purgedRecords = mutableListOf<String>()
        val canceledReminders = mutableListOf<String>()
        val resetHealth = mutableListOf<String>()
        override suspend fun purgeRecordsAndImages(packId: String) { purgedRecords.add(packId) }
        override suspend fun cancelExpiryReminders(packId: String) { canceledReminders.add(packId) }
        override suspend fun resetPackHealth(packId: String) { resetHealth.add(packId) }
    }

    private fun sampleRecord(id: String, packId: String, typeId: String) = DocumentRecord(
        id = id,
        qualifiedTypeId = "$packId:$typeId",
        packId = packId,
        category = "identity",
        displayTitle = typeId,
        fieldsJson = "{}",
        createdAt = 1L,
        updatedAt = 1L
    )

    @Test
    fun `RegionSuggestionResolver prefers SIM over locale and ignores global`() {
        val available = setOf("global", "in", "us")
        assertEquals("in", RegionSuggestionResolver.suggestPackId("IN", "US", available))
        assertEquals("us", RegionSuggestionResolver.suggestPackId("", "US", available))
        assertNull(RegionSuggestionResolver.suggestPackId("FR", "DE", available))
        assertNull(RegionSuggestionResolver.suggestPackId("XX", "XX", available))
    }

    @Test
    fun `global pack cannot be disabled and empty pack disables immediately`() = runTest {
        val prefs = FakePreferences(setOf("global", "in", "us"))
        val purger = FakePurger()
        val manager = RegionPackManager(prefs, purger) { emptyList() }

        assertIs<DisablePackDecision.BlockedGlobalPack>(manager.requestDisable("global"))
        assertIs<DisablePackDecision.DisabledImmediately>(manager.requestDisable("us"))
        assertFalse("us" in manager.enabledPackIds())
        assertEquals(listOf("us"), purger.canceledReminders)
        assertEquals(listOf("us"), purger.resetHealth)
        assertTrue(purger.purgedRecords.isEmpty())
    }

    @Test
    fun `non-empty pack requires confirmation and respects backup and biometric guards`() = runTest {
        val prefs = FakePreferences(setOf("global", "in"))
        val purger = FakePurger()
        val indiaDocs = listOf(
            sampleRecord("1", "in", "aadhaar"),
            sampleRecord("2", "in", "pan"),
            sampleRecord("3", "in", "aadhaar")
        )
        val manager = RegionPackManager(prefs, purger) { packId ->
            if (packId == "in") indiaDocs else emptyList()
        }

        val decision = manager.requestDisable("in")
        assertIs<DisablePackDecision.RequiresConfirmation>(decision)
        assertEquals(3, decision.documentCount)
        assertEquals(mapOf("in:aadhaar" to 2, "in:pan" to 1), decision.typeBreakdown)

        // Canceled backup picker keeps pack enabled with zero purge
        assertFalse(manager.disableAfterBackup("in", backupVerifiedNonEmpty = false))
        assertTrue("in" in manager.enabledPackIds())
        assertTrue(purger.purgedRecords.isEmpty())

        // Missing biometric confirmation keeps pack enabled with zero purge
        assertFalse(manager.disableWithoutBackup("in", biometricConfirmed = false))
        assertTrue("in" in manager.enabledPackIds())

        // Verified backup completes full atomic purge and disables pack
        assertTrue(manager.disableAfterBackup("in", backupVerifiedNonEmpty = true))
        assertFalse("in" in manager.enabledPackIds())
        assertEquals(listOf("in"), purger.purgedRecords)
        assertEquals(listOf("in"), purger.canceledReminders)
        assertEquals(listOf("in"), purger.resetHealth)
    }

    @Test
    fun `free user can enable global plus one regional pack and second enable requires Pro`() {
        val prefs = FakePreferences(setOf("global"))
        val gate = FakeFeatureGate(initialPro = false)
        val manager = RegionPackManager(
            preferences = prefs,
            purger = FakePurger(),
            featureGate = gate,
            recordsByPackProvider = { emptyList() }
        )

        assertEquals(EnablePackResult.ENABLED, manager.enablePack("in"))
        assertTrue("in" in manager.enabledPackIds())

        assertEquals(EnablePackResult.PRO_REQUIRED, manager.enablePack("us"))
        assertFalse("us" in manager.enabledPackIds())

        gate.setPro(true)
        assertEquals(EnablePackResult.ENABLED, manager.enablePack("us"))
        assertTrue("us" in manager.enabledPackIds())
    }

    @Test
    fun `grandfathered multi-pack user keeps enabled packs and cannot add a third while free`() {
        val prefs = FakePreferences(setOf("global", "in", "us"))
        val gate = FakeFeatureGate(initialPro = false)
        val manager = RegionPackManager(
            preferences = prefs,
            purger = FakePurger(),
            featureGate = gate,
            recordsByPackProvider = { emptyList() }
        )

        // Already enabled packs stay enabled and re-enabling is a no-op success.
        assertEquals(EnablePackResult.ENABLED, manager.enablePack("us"))
        assertEquals(setOf("global", "in", "us"), manager.enabledPackIds())

        // Adding another region pack is blocked while Free; existing documents are untouched.
        assertEquals(EnablePackResult.PRO_REQUIRED, manager.enablePack("de"))
        assertEquals(setOf("global", "in", "us"), manager.enabledPackIds())

        gate.setPro(true)
        assertEquals(EnablePackResult.ENABLED, manager.enablePack("de"))
        assertEquals(setOf("global", "in", "us", "de"), manager.enabledPackIds())
    }
}
