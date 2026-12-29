package com.impactflowlabs.cardkeeper.data.mapper

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LegacyRecordRouteResolverTest {

    @Test
    fun `viewRoute and parse round-trip all cut-over legacy types`() {
        val kinds = listOf(
            LegacyRecordRouteResolver.KIND_FINANCIAL,
            LegacyRecordRouteResolver.KIND_IDENTITY,
            LegacyRecordRouteResolver.KIND_PASSPORT,
            LegacyRecordRouteResolver.KIND_REWARDS,
            LegacyRecordRouteResolver.KIND_GREEN_CARD,
            LegacyRecordRouteResolver.KIND_AADHAAR,
            LegacyRecordRouteResolver.KIND_GIFT_CARD,
            LegacyRecordRouteResolver.KIND_PAN,
            LegacyRecordRouteResolver.KIND_INSURANCE,
            LegacyRecordRouteResolver.KIND_CUSTOM_CARD
        )

        kinds.forEach { kind ->
            val id = 42
            val recordId = LegacyRecordRouteResolver.recordId(kind, id)
            assertEquals("view_document/$recordId", LegacyRecordRouteResolver.viewRoute(kind, id))
            assertEquals(LegacyRecordKey(kind, id), LegacyRecordRouteResolver.parse(recordId))
        }
    }

    @Test
    fun `parse rejects invalid or unsupported record IDs`() {
        assertNull(LegacyRecordRouteResolver.parse("custom:123"))
        assertNull(LegacyRecordRouteResolver.parse("legacy:pan:0"))
        assertNull(LegacyRecordRouteResolver.parse("legacy:pan:abc"))
        assertNull(LegacyRecordRouteResolver.parse("legacy:pan"))
        assertNull(LegacyRecordRouteResolver.parse("record-uuid"))
    }
}
