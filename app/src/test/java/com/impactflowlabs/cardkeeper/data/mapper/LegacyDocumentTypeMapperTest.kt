package com.impactflowlabs.cardkeeper.data.mapper

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import org.junit.jupiter.api.Test

class LegacyDocumentTypeMapperTest {

    @Test
    fun `toQualifiedTypeId maps all legacy document types case-insensitively`() {
        assertThat(LegacyDocumentTypeMapper.toQualifiedTypeId("credit_card")).isEqualTo("global:credit_card")
        assertThat(LegacyDocumentTypeMapper.toQualifiedTypeId("BANK_ACCOUNT")).isEqualTo("global:cheque")
        assertThat(LegacyDocumentTypeMapper.toQualifiedTypeId("DRIVER_LICENSE")).isEqualTo("us:drivers_license")
        assertThat(LegacyDocumentTypeMapper.toQualifiedTypeId("PASSPORT")).isEqualTo("global:passport")
        assertThat(LegacyDocumentTypeMapper.toQualifiedTypeId("GREEN_CARD")).isEqualTo("us:green_card")
        assertThat(LegacyDocumentTypeMapper.toQualifiedTypeId("AADHAR")).isEqualTo("in:aadhaar")
        assertThat(LegacyDocumentTypeMapper.toQualifiedTypeId("PAN")).isEqualTo("in:pan")
        assertThat(LegacyDocumentTypeMapper.toQualifiedTypeId("INSURANCE")).isEqualTo("us:health_insurance")
        assertThat(LegacyDocumentTypeMapper.toQualifiedTypeId("REWARDS_CARD")).isEqualTo("global:rewards_card")
        assertThat(LegacyDocumentTypeMapper.toQualifiedTypeId("GIFT_CARD")).isEqualTo("global:gift_card")
        assertThat(LegacyDocumentTypeMapper.toQualifiedTypeId("CUSTOM_CARD")).isNull()
    }

    @Test
    fun `exportImagePairs returns non-blank front and back refs in order`() {
        val record = DocumentRecord(
            id = "rec-1",
            qualifiedTypeId = "global:passport",
            packId = "global",
            category = "travel",
            displayTitle = "Passport",
            fieldsJson = "{}",
            frontImageRef = "/tmp/front.enc",
            backImageRef = "   ",
            createdAt = 100L,
            updatedAt = 200L
        )
        assertThat(LegacyDocumentTypeMapper.exportImagePairs(record))
            .containsExactly("Front" to "/tmp/front.enc")

        val both = record.copy(backImageRef = "/tmp/back.enc")
        assertThat(LegacyDocumentTypeMapper.exportImagePairs(both))
            .containsExactly("Front" to "/tmp/front.enc", "Back" to "/tmp/back.enc")
            .inOrder()
    }
}
