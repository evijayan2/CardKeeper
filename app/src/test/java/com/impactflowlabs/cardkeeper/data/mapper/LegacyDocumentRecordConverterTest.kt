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
}
