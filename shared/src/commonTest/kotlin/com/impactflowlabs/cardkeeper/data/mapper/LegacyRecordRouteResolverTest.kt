package com.impactflowlabs.cardkeeper.data.mapper

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LegacyRecordRouteResolverTest {

    @Test
    fun `viewRoute and parse round-trip all cut-over legacy types`() {
        val kinds = listOf(
            LegacyRecordRouteResolver.KIND_FINANCIAL to "add_item?category=0&itemId=42",
            LegacyRecordRouteResolver.KIND_IDENTITY to "add_item?category=1&itemId=42",
            LegacyRecordRouteResolver.KIND_PASSPORT to "add_item?category=2&itemId=42",
            LegacyRecordRouteResolver.KIND_REWARDS to "add_item?category=3&itemId=42",
            LegacyRecordRouteResolver.KIND_GREEN_CARD to "add_item?category=4&itemId=42",
            LegacyRecordRouteResolver.KIND_AADHAAR to "add_item?category=5&itemId=42",
            LegacyRecordRouteResolver.KIND_GIFT_CARD to "add_item?category=6&itemId=42",
            LegacyRecordRouteResolver.KIND_PAN to "add_item?category=7&itemId=42",
            LegacyRecordRouteResolver.KIND_INSURANCE to "add_item?category=8&itemId=42",
            LegacyRecordRouteResolver.KIND_CUSTOM_CARD to "add_item?category=9&itemId=42&initialType=customcard"
        )

        kinds.forEach { (kind, expectedEditRoute) ->
            val id = 42
            val recordId = LegacyRecordRouteResolver.recordId(kind, id)
            assertEquals("view_document/$recordId", LegacyRecordRouteResolver.viewRoute(kind, id))
            assertEquals(LegacyRecordKey(kind, id), LegacyRecordRouteResolver.parse(recordId))
            assertEquals(expectedEditRoute, LegacyRecordRouteResolver.editRouteFor(recordId))
        }
    }

    @Test
    fun `parse and editRouteFor reject invalid or unsupported record IDs`() {
        assertNull(LegacyRecordRouteResolver.parse("custom:123"))
        assertNull(LegacyRecordRouteResolver.parse("legacy:pan:0"))
        assertNull(LegacyRecordRouteResolver.parse("legacy:pan:abc"))
        assertNull(LegacyRecordRouteResolver.parse("legacy:pan"))
        assertNull(LegacyRecordRouteResolver.editRouteFor("legacy:unknown:7"))
        assertNull(LegacyRecordRouteResolver.editRouteFor("record-uuid"))
    }
}
