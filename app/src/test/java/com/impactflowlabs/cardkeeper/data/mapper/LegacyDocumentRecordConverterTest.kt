package com.impactflowlabs.cardkeeper.data.mapper

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.data.entity.AadharCard
import com.impactflowlabs.cardkeeper.data.entity.AccountType
import com.impactflowlabs.cardkeeper.data.entity.CustomCard
import com.impactflowlabs.cardkeeper.data.entity.DocumentType
import com.impactflowlabs.cardkeeper.data.entity.FinancialAccount
import com.impactflowlabs.cardkeeper.data.entity.GiftCard
import com.impactflowlabs.cardkeeper.data.entity.GreenCard
import com.impactflowlabs.cardkeeper.data.entity.IdentityDocument
import com.impactflowlabs.cardkeeper.data.entity.InsuranceCard
import com.impactflowlabs.cardkeeper.data.entity.InsuranceCardType
import com.impactflowlabs.cardkeeper.data.entity.PanCard
import com.impactflowlabs.cardkeeper.data.entity.Passport
import com.impactflowlabs.cardkeeper.data.entity.RewardCard
import com.impactflowlabs.cardkeeper.pack.ALLOWED_DOCUMENT_CATEGORIES
import org.junit.jupiter.api.Test

class LegacyDocumentRecordConverterTest {

    private val ts = 1_700_000_000_000L

    @Test
    fun `converts credit card and bank account with distinct qualifiedTypeIds`() {
        val cc = LegacyDocumentRecordConverter.fromFinancialAccount(
            FinancialAccount(
                id = 7,
                type = AccountType.CREDIT_CARD,
                institutionName = "Chase",
                accountName = "Sapphire",
                holderName = "Alex",
                number = "4111111111111111",
                cvv = "712",
                cardPin = "4321",
                bankWebUrl = "https://chase.com",
                linkedPhoneNumber = "555-0100"
            ),
            ts
        )
        assertThat(cc.id).isEqualTo("legacy:financial:7")
        assertThat(cc.qualifiedTypeId).isEqualTo("global:credit_card")
        assertThat(cc.category).isEqualTo("finance")
        assertThat(cc.fieldsMap()["issuer"]).isEqualTo("Chase")
        assertThat(cc.fieldsMap()["cardholder_name"]).isEqualTo("Alex")
        assertThat(cc.fieldsMap()["card_number"]).isEqualTo("4111111111111111")
        assertThat(cc.fieldsMap()["cvv"]).isEqualTo("712")
        assertThat(cc.fieldsMap()["pin"]).isEqualTo("4321")
        assertThat(cc.fieldsMap()["bank_web_url"]).isEqualTo("https://chase.com")
        assertThat(cc.fieldsMap()["linked_phone_number"]).isEqualTo("555-0100")

        val bank = LegacyDocumentRecordConverter.fromFinancialAccount(
            FinancialAccount(
                id = 8,
                type = AccountType.BANK_ACCOUNT,
                institutionName = "HDFC",
                accountName = "Savings",
                holderName = "Alex",
                number = "1234567890",
                ifscCode = "HDFC0001234"
            ),
            ts
        )
        assertThat(bank.qualifiedTypeId).isEqualTo("global:cheque")
        assertThat(bank.fieldsMap()["bank_name"]).isEqualTo("HDFC")
        assertThat(bank.fieldsMap()["holder_name"]).isEqualTo("Alex")
        assertThat(bank.fieldsMap()["account_number"]).isEqualTo("1234567890")
        assertThat(bank.fieldsMap()["ifsc_code"]).isEqualTo("HDFC0001234")
    }

    @Test
    fun `all 10 legacy converters produce deterministic ids and valid top-level categories`() {
        val records = listOf(
            LegacyDocumentRecordConverter.fromFinancialAccount(
                FinancialAccount(1, AccountType.CREDIT_CARD, "Bank", "Card", "A", "1234"), ts
            ),
            LegacyDocumentRecordConverter.fromAadharCard(
                AadharCard(2, "ref", "A", "1990", "M", "Addr", maskedAadhaarNumber = "XXXX-XXXX-1234"), ts
            ),
            LegacyDocumentRecordConverter.fromPanCard(
                PanCard(3, "ABCDE1234F", "A"), ts
            ),
            LegacyDocumentRecordConverter.fromPassport(
                Passport(4, "P123", "IND", surname = "Doe", givenNames = "Alex"), ts
            ),
            LegacyDocumentRecordConverter.fromGreenCard(
                GreenCard(5, "Doe", "Alex", "123", "IR1", "IND", "1990", "M", "2030", "2020"), ts
            ),
            LegacyDocumentRecordConverter.fromIdentityDocument(
                IdentityDocument(6, DocumentType.DRIVER_LICENSE, "USA", "D123", "Alex"), ts
            ),
            LegacyDocumentRecordConverter.fromInsuranceCard(
                InsuranceCard(7, "Aetna", type = InsuranceCardType.MEDICAL, policyNumber = "P1", policyHolderName = "Alex"), ts
            ),
            LegacyDocumentRecordConverter.fromGiftCard(
                GiftCard(8, "Amazon", "G123", qrCode = "QRDATA"), ts
            ),
            LegacyDocumentRecordConverter.fromRewardCard(
                RewardCard(9, "Costco", AccountType.REWARDS_CARD, barcode = "B123"), ts
            ),
            LegacyDocumentRecordConverter.fromCustomCard(
                CustomCard(10, "Library", "Rewards", "L123"), ts
            )
        )

        assertThat(records.map { it.id }).containsNoDuplicates()
        records.forEach { rec ->
            assertThat(rec.category).isIn(ALLOWED_DOCUMENT_CATEGORIES)
            assertThat(rec.qualifiedTypeId).contains(":")
        }
        assertThat(records[7].barcodePayload).isEqualTo("QRDATA")
        assertThat(records[7].barcodeFormat).isEqualTo(LegacyDocumentRecordConverter.QR_CODE_FORMAT)
        assertThat(records[8].barcodePayload).isEqualTo("B123")
        assertThat(records[8].fieldsMap()["barcode_value"]).isEqualTo("B123")
        assertThat(records[9].category).isEqualTo("rewards")
        assertThat(records[9].fieldsMap()["category"]).isEqualTo("Rewards")
    }

    @Test
    fun `aadhaar qr data is persisted with QR format only when present`() {
        val withQr = LegacyDocumentRecordConverter.fromAadharCard(
            AadharCard(
                2, "ref", "A", "1990", "M", "Addr",
                maskedAadhaarNumber = "XXXX-XXXX-1234",
                qrData = "synthetic-qr-payload"
            ),
            ts
        )
        assertThat(withQr.barcodePayload).isEqualTo("synthetic-qr-payload")
        assertThat(withQr.barcodeFormat).isEqualTo(LegacyDocumentRecordConverter.QR_CODE_FORMAT)

        val withoutQr = LegacyDocumentRecordConverter.fromAadharCard(
            AadharCard(3, "ref", "A", "1990", "M", "Addr", maskedAadhaarNumber = "XXXX-XXXX-1234"),
            ts
        )
        assertThat(withoutQr.barcodePayload).isNull()
        assertThat(withoutQr.barcodeFormat).isNull()
    }

    @Test
    fun `extra image refs round-trip cleanly and ignore blank or malformed JSON`() {
        val passportRecord = LegacyDocumentRecordConverter.fromPassport(
            Passport(4, "P123", "IND", extraImagePaths = listOf("/p/visa-1.enc", " ", "/p/visa-2.enc")),
            1_700_000_000_000L
        )
        assertThat(passportRecord.extraImageRefs())
            .containsExactly("/p/visa-1.enc", "/p/visa-2.enc")
            .inOrder()

        val customRecord = LegacyDocumentRecordConverter.fromCustomCard(
            CustomCard(10, "Library", "Rewards", "L123", extraImagePaths = listOf("/c/page-1.enc")),
            1_700_000_000_000L
        )
        assertThat(customRecord.extraImageRefs()).containsExactly("/c/page-1.enc")

        val emptyEncoded = com.impactflowlabs.cardkeeper.data.model.DocumentRecord.encodeExtraImageRefs(listOf("", "  "))
        assertThat(emptyEncoded).isNull()

        val malformed = passportRecord.copy(extraImageRefsJson = "not-json")
        assertThat(malformed.extraImageRefs()).isEmpty()
    }

    @Test
    fun `preserves optional legacy fields, logo images, and maps identity document types`() {
        val financial = LegacyDocumentRecordConverter.fromFinancialAccount(
            FinancialAccount(
                id = 11,
                type = AccountType.DEBIT_CARD,
                institutionName = "QA Bank",
                accountName = "QA Card",
                holderName = "Test User",
                number = "4111",
                pinHint = "hint",
                statementDate = 12,
                colorTheme = 12345L,
                bankBrandColor = 67890L,
                logoImagePath = "/img/logo.enc"
            ),
            ts
        )
        assertThat(financial.fieldsMap()["pin_hint"]).isEqualTo("hint")
        assertThat(financial.fieldsMap()["statement_date"]).isEqualTo("12")
        assertThat(financial.fieldsMap()["color_theme"]).isEqualTo("12345")
        assertThat(financial.fieldsMap()["bank_brand_color"]).isEqualTo("67890")
        assertThat(financial.fieldsMap()["legacy_account_type"]).isEqualTo("DEBIT_CARD")
        assertThat(financial.extraImageRefs()).containsExactly("/img/logo.enc")

        val aadhaar = LegacyDocumentRecordConverter.fromAadharCard(
            AadharCard(
                2, "ref", "Test User", "1990", "M", "Addr",
                maskedAadhaarNumber = "XXXX-XXXX-1234",
                photoBase64 = "cGhvdG8=",
                timestamp = "2026-01-01",
                digitalSignature = "sig",
                certificateId = "cert"
            ),
            ts
        )
        assertThat(aadhaar.fieldsMap()["photo_base64"]).isEqualTo("cGhvdG8=")
        assertThat(aadhaar.fieldsMap()["qr_timestamp"]).isEqualTo("2026-01-01")
        assertThat(aadhaar.fieldsMap()["digital_signature"]).isEqualTo("sig")
        assertThat(aadhaar.fieldsMap()["certificate_id"]).isEqualTo("cert")

        val insurance = LegacyDocumentRecordConverter.fromInsuranceCard(
            InsuranceCard(
                id = 7,
                providerName = "QA Health",
                type = InsuranceCardType.DENTAL,
                policyNumber = "P1",
                policyHolderName = "Test User",
                colorTheme = 777L
            ),
            ts
        )
        assertThat(insurance.fieldsMap()["insurance_type"]).isEqualTo("DENTAL")
        assertThat(insurance.fieldsMap()["color_theme"]).isEqualTo("777")

        val gift = LegacyDocumentRecordConverter.fromGiftCard(
            GiftCard(
                id = 8,
                providerName = "QA Gift",
                cardNumber = "G1",
                barcode = "BAR",
                qrCode = "QR",
                logoImagePath = "/img/gift-logo.enc"
            ),
            ts
        )
        assertThat(gift.fieldsMap()["barcode_value"]).isEqualTo("BAR")
        assertThat(gift.fieldsMap()["qr_code"]).isEqualTo("QR")
        assertThat(gift.extraImageRefs()).containsExactly("/img/gift-logo.enc")

        val reward = LegacyDocumentRecordConverter.fromRewardCard(
            RewardCard(
                id = 9,
                name = "QA Library",
                type = AccountType.LIBRARY_CARD,
                logoImagePath = "/img/reward-logo.enc"
            ),
            ts
        )
        assertThat(reward.fieldsMap()["legacy_account_type"]).isEqualTo("LIBRARY_CARD")
        assertThat(reward.extraImageRefs()).containsExactly("/img/reward-logo.enc")

        val custom = LegacyDocumentRecordConverter.fromCustomCard(
            CustomCard(
                id = 10,
                title = "QA Custom",
                category = "Finance",
                cardNumber = "C1",
                barcode = "CBAR",
                qrCode = "CQR",
                logoImagePath = "/img/custom-logo.enc",
                extraImagePaths = listOf("/img/page.enc")
            ),
            ts
        )
        assertThat(custom.fieldsMap()["barcode_value"]).isEqualTo("CBAR")
        assertThat(custom.fieldsMap()["qr_code"]).isEqualTo("CQR")
        assertThat(custom.extraImageRefs())
            .containsExactly("/img/custom-logo.enc", "/img/page.enc")
            .inOrder()

        val indiaLicense = LegacyDocumentRecordConverter.fromIdentityDocument(
            IdentityDocument(
                id = 12,
                type = DocumentType.DRIVER_LICENSE,
                country = "IND",
                docNumber = "DL-1",
                holderName = "Test User",
                issuingAuthority = "RTO",
                metadata = "meta"
            ),
            ts
        )
        assertThat(indiaLicense.qualifiedTypeId).isEqualTo("in:driving_license")
        assertThat(indiaLicense.packId).isEqualTo("in")
        assertThat(indiaLicense.fieldsMap()["dl_number"]).isEqualTo("DL-1")
        assertThat(indiaLicense.fieldsMap()["metadata"]).isEqualTo("meta")
        assertThat(indiaLicense.fieldsMap()["legacy_document_type"]).isEqualTo("DRIVER_LICENSE")

        val ssn = LegacyDocumentRecordConverter.fromIdentityDocument(
            IdentityDocument(
                id = 13,
                type = DocumentType.SSN,
                country = "USA",
                docNumber = "123-45-6789",
                holderName = "Test User"
            ),
            ts
        )
        assertThat(ssn.qualifiedTypeId).isEqualTo("us:ssn")
        assertThat(ssn.fieldsMap()["ssn_number"]).isEqualTo("123-45-6789")
        assertThat(ssn.fieldsMap()["firstname"]).isEqualTo("Test")
        assertThat(ssn.fieldsMap()["lastname"]).isEqualTo("User")

        val passport = LegacyDocumentRecordConverter.fromIdentityDocument(
            IdentityDocument(
                id = 14,
                type = DocumentType.PASSPORT,
                country = "USA",
                docNumber = "P123",
                holderName = "Test User"
            ),
            ts
        )
        assertThat(passport.qualifiedTypeId).isEqualTo("global:passport")
        assertThat(passport.category).isEqualTo("travel")
        assertThat(passport.fieldsMap()["passport_number"]).isEqualTo("P123")

        val voter = LegacyDocumentRecordConverter.fromIdentityDocument(
            IdentityDocument(
                id = 15,
                type = DocumentType.VOTER_ID,
                country = "IND",
                docNumber = "EPIC1",
                holderName = "Test User",
                sex = "M"
            ),
            ts
        )
        assertThat(voter.qualifiedTypeId).isEqualTo("in:voter_id")
        assertThat(voter.fieldsMap()["epic_number"]).isEqualTo("EPIC1")
        assertThat(voter.fieldsMap()["gender"]).isEqualTo("M")

        val greenCard = LegacyDocumentRecordConverter.fromIdentityDocument(
            IdentityDocument(
                id = 16,
                type = DocumentType.GREEN_CARD,
                country = "USA",
                docNumber = "USCIS9",
                holderName = "Test User"
            ),
            ts
        )
        assertThat(greenCard.qualifiedTypeId).isEqualTo("us:green_card")
        assertThat(greenCard.category).isEqualTo("travel")
        assertThat(greenCard.fieldsMap()["uscis_number"]).isEqualTo("USCIS9")
    }
}
