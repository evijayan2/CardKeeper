package com.impactflowlabs.cardkeeper.ui.home

import com.impactflowlabs.cardkeeper.data.entity.AadharCard
import com.impactflowlabs.cardkeeper.data.entity.DocumentType
import com.impactflowlabs.cardkeeper.data.entity.GreenCard
import com.impactflowlabs.cardkeeper.data.entity.IdentityDocument
import com.impactflowlabs.cardkeeper.data.entity.InsuranceCard
import com.impactflowlabs.cardkeeper.data.entity.InsuranceCardType
import com.impactflowlabs.cardkeeper.data.entity.PanCard
import com.impactflowlabs.cardkeeper.data.entity.Passport
import com.impactflowlabs.cardkeeper.ui.common.RegionTag
import com.impactflowlabs.cardkeeper.ui.common.resolveRegionForLegacyType
import com.impactflowlabs.cardkeeper.ui.common.resolveRegionTagForLegacyType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HomeRegionFilterTest {

    @Test
    fun `collectAvailableRegionTags returns distinct sorted regions from all supported items`() {
        val identityDocs = listOf(
            IdentityDocument(
                id = 1,
                type = DocumentType.DRIVER_LICENSE,
                country = "United States",
                docNumber = "D1",
                holderName = "Alex"
            ),
            IdentityDocument(
                id = 2,
                type = DocumentType.DRIVER_LICENSE,
                country = "global",
                docNumber = "D2",
                holderName = "Sam"
            ),
            IdentityDocument(
                id = 3,
                type = DocumentType.DRIVER_LICENSE,
                country = "CA",
                docNumber = "D3",
                holderName = "Pat"
            ),
        )
        val greenCards = listOf(
            GreenCard(
                id = 1,
                surname = "Doe",
                givenName = "Alex",
                uscisNumber = "A1",
                category = "IR1",
                countryOfBirth = "IND",
                dob = "1990-01-01",
                sex = "M",
                expiryDate = "2030-01-01",
                residentSince = "2020-01-01"
            )
        )
        val aadharCards = listOf(
            AadharCard(
                id = 1,
                referenceId = "ref-1",
                maskedAadhaarNumber = "XXXX-XXXX-1234",
                uid = "1234",
                holderName = "Priya",
                dob = "1992-01-01",
                gender = "F",
                address = ""
            )
        )
        val panCards = listOf(
            PanCard(id = 1, panNumber = "ABCDE1234F", holderName = "Priya")
        )
        val insuranceCards = listOf(
            InsuranceCard(
                id = 1,
                providerName = "Aetna",
                type = InsuranceCardType.MEDICAL,
                policyNumber = "P1",
                policyHolderName = "Alex"
            )
        )
        val passports = listOf(
            Passport(id = 1, passportNumber = "Z1", countryCode = "IND"),
            Passport(id = 2, passportNumber = "G1", countryCode = "GBR"),
            Passport(id = 3, passportNumber = "X1", countryCode = "")
        )

        val result = collectAvailableRegionTags(
            identityDocuments = identityDocs,
            greenCards = greenCards,
            aadharCards = aadharCards,
            panCards = panCards,
            insuranceCards = insuranceCards,
            passports = passports
        )

        assertEquals(
            listOf(
                RegionTag("CA", "🇨🇦"),
                RegionTag("GB", "🇬🇧"),
                RegionTag("IN", "🇮🇳"),
                RegionTag("US", "🇺🇸")
            ),
            result
        )
    }

    @Test
    fun `collectAvailableRegionTags uses packCountriesByPackId metadata when provided`() {
        val result = collectAvailableRegionTags(
            panCards = listOf(PanCard(id = 1, panNumber = "ABCDE1234F", holderName = "Priya")),
            insuranceCards = listOf(
                InsuranceCard(
                    id = 1,
                    providerName = "Cigna",
                    type = InsuranceCardType.DENTAL,
                    policyNumber = "P2",
                    policyHolderName = "Sam"
                )
            ),
            packCountriesByPackId = mapOf("in" to "IN", "us" to "US")
        )

        assertEquals(
            listOf(
                RegionTag("IN", "🇮🇳"),
                RegionTag("US", "🇺🇸")
            ),
            result
        )
    }

    @Test
    fun `resolveRegionForLegacyType reads country code from packCountriesByPackId and handles unknown types`() {
        assertEquals("DE", resolveRegionForLegacyType("PAN", mapOf("in" to "DE")))
        assertEquals("in", resolveRegionForLegacyType("PAN", emptyMap()))
        assertNull(resolveRegionForLegacyType("CUSTOM_CARD", mapOf("in" to "IN")))
        assertEquals(RegionTag("DE", "🇩🇪"), resolveRegionTagForLegacyType("PAN", mapOf("in" to "DE")))
        assertNull(resolveRegionTagForLegacyType("CREDIT_CARD", mapOf("global" to "XX")))
    }

    @Test
    fun `collectAvailableRegionTags returns empty list when no region items exist`() {
        assertTrue(collectAvailableRegionTags().isEmpty())
    }

    @Test
    fun `matchesRegionFilter handles null selection matching aliases and non-regional items`() {
        assertTrue(matchesRegionFilter(null, null))
        assertTrue(matchesRegionFilter(null, "us"))
        assertTrue(matchesRegionFilter("IN", "ind"))
        assertTrue(matchesRegionFilter("IN", "India"))
        assertTrue(matchesRegionFilter("US", "United States"))
        assertFalse(matchesRegionFilter("IN", "us"))
        assertFalse(matchesRegionFilter("US", null))
        assertFalse(matchesRegionFilter("US", "global"))
    }
}
