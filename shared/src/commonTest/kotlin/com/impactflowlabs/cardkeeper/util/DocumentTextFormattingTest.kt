package com.impactflowlabs.cardkeeper.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DocumentTextFormattingTest {

    @Test
    fun formatDocumentTypeLabel_usesSlugAfterPackPrefix() {
        assertEquals("Aadhaar", formatDocumentTypeLabel("in:aadhaar"))
        assertEquals("Drivers License", formatDocumentTypeLabel("us:drivers_license"))
        assertEquals("Credit Card", formatDocumentTypeLabel("global:credit_card"))
    }

    @Test
    fun formatDocumentTypeLabel_usesFallbackForBlankSlug() {
        assertEquals("", formatDocumentTypeLabel("global:"))
        assertEquals("Document", formatDocumentTypeLabel("global:", fallback = "Document"))
        assertEquals("Other", formatDocumentTypeLabel("", fallback = "Other"))
    }

    @Test
    fun expiryFieldKeys_matchLegacyPriorityOrder() {
        assertEquals(
            listOf(
                "expiry_date",
                "date_of_expiry",
                "valid_until",
                "valid_till",
                "valid_to",
                "valid_through"
            ),
            EXPIRY_FIELD_KEYS
        )
    }

    @Test
    fun isExpiryDateFieldKey_matchesHintsCaseInsensitively() {
        assertTrue(isExpiryDateFieldKey("expiry_date"))
        assertTrue(isExpiryDateFieldKey("DateOfExpiry"))
        assertTrue(isExpiryDateFieldKey("valid_until"))
        assertTrue(isExpiryDateFieldKey("VALID_THROUGH"))
        assertFalse(isExpiryDateFieldKey("issue_date"))
        assertFalse(isExpiryDateFieldKey("valid_from"))
    }
}
