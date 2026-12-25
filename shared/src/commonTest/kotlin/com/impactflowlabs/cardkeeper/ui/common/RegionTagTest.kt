package com.impactflowlabs.cardkeeper.ui.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RegionTagTest {

    @Test
    fun `resolveRegionTag maps pack slugs ISO codes and country names`() {
        assertEquals(RegionTag("IN", "🇮🇳"), resolveRegionTag("in"))
        assertEquals(RegionTag("IN", "🇮🇳"), resolveRegionTag("IND"))
        assertEquals(RegionTag("IN", "🇮🇳"), resolveRegionTag("India"))
        assertEquals(RegionTag("US", "🇺🇸"), resolveRegionTag("us"))
        assertEquals(RegionTag("US", "🇺🇸"), resolveRegionTag("USA"))
        assertEquals(RegionTag("US", "🇺🇸"), resolveRegionTag("United States"))
        assertEquals(RegionTag("DE", "🇩🇪"), resolveRegionTag("de"))
        assertEquals(RegionTag("GB", "🇬🇧"), resolveRegionTag("UK"))
    }

    @Test
    fun `resolveRegionTag returns null for global unknown or blank values`() {
        assertNull(resolveRegionTag(null))
        assertNull(resolveRegionTag(""))
        assertNull(resolveRegionTag("   "))
        assertNull(resolveRegionTag("global"))
        assertNull(resolveRegionTag("XX"))
        assertNull(resolveRegionTag("invalid_country"))
    }
}
