package com.impactflowlabs.cardkeeper.data.migration

import com.impactflowlabs.cardkeeper.Aadhar_cards
import com.impactflowlabs.cardkeeper.Custom_cards
import com.impactflowlabs.cardkeeper.Financial_accounts
import com.impactflowlabs.cardkeeper.Gift_cards
import com.impactflowlabs.cardkeeper.Green_cards
import com.impactflowlabs.cardkeeper.Identity_documents
import com.impactflowlabs.cardkeeper.Insurance_cards
import com.impactflowlabs.cardkeeper.Organization_metadata
import com.impactflowlabs.cardkeeper.Pan_cards
import com.impactflowlabs.cardkeeper.Passports
import com.impactflowlabs.cardkeeper.Reward_cards
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class LegacyRecordMapperTest {

    @Test
    fun `maps FinancialAccount with preserved OrganizationMetadata and self profileId`() {
        val row = Financial_accounts(
            id = 7L,
            type = "CREDIT_CARD",
            institutionName = "Chase",
            accountName = "Sapphire",
            holderName = "Jane Doe",
            number = "4111111111111111",
            cvv = "123",
            pinHint = null,
            routingNumber = null,
            ifscCode = null,
            swiftCode = null,
            branchCode = null,
            wireNumber = null,
            accountSubType = null,
            branchAddress = null,
            branchContactNumber = null,
            bankWebUrl = null,
            bankBrandColor = null,
            holderAddress = null,
            expiryDate = "09/30",
            statementDate = null,
            colorTheme = null,
            cardNetwork = "Visa",
            notes = "Travel card",
            cardPin = null,
            lostCardContactNumber = null,
            frontImagePath = "/front.jpg",
            backImagePath = "/back.jpg",
            barcode = null,
            barcodeFormat = null,
            linkedPhoneNumber = null,
            logoImagePath = null
        )
        val org = Organization_metadata("FINANCIAL", 7L, "Primary Wallet", "travel,metal")

        val mapped = LegacyRecordMapper.fromFinancialAccount(row, org, nowEpochMs = 1000L)

        assertEquals("legacy:financial_accounts:7", mapped.id)
        assertEquals("self", mapped.profileId)
        assertEquals("global:credit_card", mapped.qualifiedTypeId)
        assertEquals("finance", mapped.category)
        assertEquals("Primary Wallet", mapped.folderName)
        assertEquals("travel,metal", mapped.tagsJson)
        assertEquals("Visa", mapped.fieldsMap()["card_network"])
        assertEquals("/front.jpg", mapped.frontImageRef)
    }

    @Test
    fun `maps India and US legacy documents into namespaced packIds`() {
        val aadhaar = Aadhar_cards(
            1L, "ref", "Asha Rao", "1990-01-01", "F", "Bengaluru", "560001",
            "XXXX XXXX 1234", null, null, null, null, null, null, null, null, null, null, null, "qr-bytes"
        )
        val pan = Pan_cards(2L, "ABCDE1234F", "Asha Rao", "Ravi Rao", "1990-01-01", null, null, null, null)
        val usDl = Identity_documents(
            3L, "DRIVERS_LICENSE", "USA", "D1234567", "Jane Doe", null, "2030-01-01",
            "CA DMV", null, null, null, "CA", null, null, null, null, null, null, null, null
        )
        val greenCard = Green_cards(
            4L, "Doe", "Jane", "000-000-000", "IR1", "IND", "1990-01-01", "F", "2032-01-01", "2022-01-01", null, null
        )

        val aadhaarRecord = LegacyRecordMapper.fromAadharCard(aadhaar)
        assertEquals("in:aadhaar", aadhaarRecord.qualifiedTypeId)
        assertEquals("256", aadhaarRecord.barcodeFormat)
        assertEquals("in:pan_card", LegacyRecordMapper.fromPanCard(pan).qualifiedTypeId)
        assertEquals("us:drivers_license", LegacyRecordMapper.fromIdentityDocument(usDl).qualifiedTypeId)
        assertEquals("us:green_card", LegacyRecordMapper.fromGreenCard(greenCard).qualifiedTypeId)
        assertEquals("travel", LegacyRecordMapper.fromGreenCard(greenCard).category)
    }

    @Test
    fun `maps passport, insurance, reward, gift, and custom cards into valid fixed categories`() {
        val passport = Passports(
            1L, "P1234567", "IND", "Rao", "Asha", "Indian", "1990-01-01", "Mumbai", "F",
            "2020-01-01", "2030-01-01", "Mumbai", null, null, null, null, null, null, null, null, null, null
        )
        val insurance = Insurance_cards(
            2L, "Aetna", "Gold", "HEALTH", "POL123", "GRP9", "MEM1", "Jane Doe", null, null, null, null, null, null, null
        )
        val reward = Reward_cards(3L, "Costco", "REWARDS_CARD", "12345", 1, null, null, null, null, null)
        val gift = Gift_cards(4L, "Apple", "GIFT-1", "9999", null, null, null, null, "QR-1", null, null)
        val custom = Custom_cards(5L, "Gym Pass", "unknown_cat", "GYM-42", null, null, null, null, null, null, null, null, null, null, "Jane")

        assertEquals("travel", LegacyRecordMapper.fromPassport(passport).category)
        assertEquals("finance", LegacyRecordMapper.fromInsuranceCard(insurance).category)
        assertEquals("rewards", LegacyRecordMapper.fromRewardCard(reward).category)
        assertEquals("QR-1", LegacyRecordMapper.fromGiftCard(gift).barcodePayload)
        assertEquals("rewards", LegacyRecordMapper.fromCustomCard(custom).category)
        assertTrue(LegacyRecordMapper.fromCustomCard(custom).fieldsMap().containsKey("card_number"))
    }

    @Test
    fun `DocumentRecord rejects categories outside the 4 fixed top-level categories`() {
        assertFailsWith<IllegalArgumentException> {
            DocumentRecord(
                id = "bad-1",
                qualifiedTypeId = "global:other",
                packId = "global",
                category = "medical",
                displayTitle = "Bad",
                fieldsJson = "{}",
                createdAt = 0L,
                updatedAt = 0L
            )
        }
    }
}
