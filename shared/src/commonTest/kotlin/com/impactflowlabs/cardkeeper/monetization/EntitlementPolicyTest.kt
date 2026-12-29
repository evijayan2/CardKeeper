package com.impactflowlabs.cardkeeper.monetization

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EntitlementPolicyTest {

    @Test
    fun `card limit allows the 10th card for Free and blocks the 11th unless Pro`() {
        assertTrue(EntitlementPolicy.canAddCard(isPro = false, totalCards = 0))
        assertTrue(EntitlementPolicy.canAddCard(isPro = false, totalCards = 9))
        assertFalse(EntitlementPolicy.canAddCard(isPro = false, totalCards = 10))
        assertFalse(EntitlementPolicy.canAddCard(isPro = false, totalCards = 12))
        assertTrue(EntitlementPolicy.canAddCard(isPro = true, totalCards = 12))
        assertTrue(EntitlementPolicy.canAddCard(isPro = true, totalCards = 10_000))
        assertEquals(10, EntitlementPolicy.FREE_CARD_LIMIT)
    }

    @Test
    fun `region pack gate allows global plus one active regional pack for Free`() {
        assertTrue(EntitlementPolicy.canEnableRegionPack(false, setOf("global"), "in"))
        assertTrue(EntitlementPolicy.canEnableRegionPack(false, emptySet(), "us"))
        // Already enabled packs stay enabled without consuming another slot.
        assertTrue(EntitlementPolicy.canEnableRegionPack(false, setOf("global", "in"), "in"))
        // Second concurrent regional pack is Pro-only.
        assertFalse(EntitlementPolicy.canEnableRegionPack(false, setOf("global", "in"), "us"))
        // Global is always allowed.
        assertTrue(EntitlementPolicy.canEnableRegionPack(false, setOf("global", "in"), "global"))
        // Pro unlocks every pack.
        assertTrue(EntitlementPolicy.canEnableRegionPack(true, setOf("global", "in"), "us"))
        assertEquals(setOf("in", "us"), EntitlementPolicy.activeRegionalPackIds(setOf("global", "in", "us")))
    }

    @Test
    fun `pinned document limit allows four for Free and ten for Pro`() {
        assertEquals(4, EntitlementPolicy.maxPinnedDocuments(isPro = false))
        assertEquals(10, EntitlementPolicy.maxPinnedDocuments(isPro = true))
        assertTrue(EntitlementPolicy.canPinDocument(isPro = false, currentPinnedCount = 3))
        assertFalse(EntitlementPolicy.canPinDocument(isPro = false, currentPinnedCount = 4))
        assertTrue(EntitlementPolicy.canPinDocument(isPro = true, currentPinnedCount = 9))
        assertFalse(EntitlementPolicy.canPinDocument(isPro = true, currentPinnedCount = 10))
    }

    @Test
    fun `selective PDF export is Pro only`() {
        assertFalse(EntitlementPolicy.canUseSelectivePdfExport(isPro = false))
        assertTrue(EntitlementPolicy.canUseSelectivePdfExport(isPro = true))
    }

    @Test
    fun `multi-region export allows one region for Free and any selection for Pro`() {
        assertTrue(EntitlementPolicy.canExportRegions(false, setOf("in")))
        assertTrue(EntitlementPolicy.canExportRegions(false, setOf("global")))
        assertTrue(EntitlementPolicy.canExportRegions(false, emptySet()))
        assertFalse(EntitlementPolicy.canExportRegions(false, setOf("global", "in")))
        assertFalse(EntitlementPolicy.canExportRegions(false, setOf("in", "us")))
        assertTrue(EntitlementPolicy.canExportRegions(true, setOf("global", "in", "us")))
    }

    @Test
    fun `deferred custom template and family profile limits are exposed but not wired`() {
        assertTrue(EntitlementPolicy.canCreateCustomTemplate(false, 2))
        assertFalse(EntitlementPolicy.canCreateCustomTemplate(false, 3))
        assertTrue(EntitlementPolicy.canCreateCustomTemplate(true, 50))
        assertEquals(3, EntitlementPolicy.FREE_CUSTOM_TEMPLATE_LIMIT)

        assertTrue(EntitlementPolicy.canUseFamilyProfiles(false, 0))
        assertFalse(EntitlementPolicy.canUseFamilyProfiles(false, 1))
        assertTrue(EntitlementPolicy.canUseFamilyProfiles(true, 10))
        assertEquals(1, EntitlementPolicy.FREE_FAMILY_PROFILE_LIMIT)
    }
}
