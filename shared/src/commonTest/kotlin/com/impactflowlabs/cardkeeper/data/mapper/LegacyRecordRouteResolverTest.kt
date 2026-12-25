package com.impactflowlabs.cardkeeper.data.mapper

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LegacyRecordRouteResolverTest {

    @Test
    fun `viewRoute and parse round-trip all cut-over legacy types`() {
        val kinds = listOf(
            LegacyRecordRouteResolver.KIND_IDENTITY to 1,
            LegacyRecordRouteResolver.KIND_PASSPORT to 2,
            LegacyRecordRouteResolver.KIND_GREEN_CARD to 4,
            LegacyRecordRouteResolver.KIND_AADHAAR to 5,
            LegacyRecordRouteResolver.KIND_PAN to 7,
            LegacyRecordRouteResolver.KIND_INSURANCE to 8
        )

        kinds.forEach { (kind, category) ->
            val id = 42
            val recordId = LegacyRecordRouteResolver.recordId(kind, id)
            assertEquals("view_document/$recordId", LegacyRecordRouteResolver.viewRoute(kind, id))
            assertEquals(LegacyRecordKey(kind, id), LegacyRecordRouteResolver.parse(recordId))
            assertEquals("add_item?category=$category&itemId=$id", LegacyRecordRouteResolver.editRouteFor(recordId))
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
