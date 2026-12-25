package com.impactflowlabs.cardkeeper.ui.document

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.pack.DocumentFieldDefinition
import com.impactflowlabs.cardkeeper.pack.DocumentTypeDefinition
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType
import org.junit.jupiter.api.Test

class DynamicDocumentFormTest {

    private val ssnType = ResolvedDocumentType(
        packId = "us",
        packVersion = "1.0.0",
        qualifiedTypeId = "us:ssn",
        definition = DocumentTypeDefinition(
            typeId = "ssn",
            category = "identity",
            displayName = "Social Security Number",
            fields = listOf(
                DocumentFieldDefinition(
                    key = "ssn_number",
                    label = "Social Security Number",
                    sensitive = true,
                    required = true,
                    displayOrder = 1,
                    cardFaceSlot = "primary",
                    inputType = "masked_id"
                ),
                DocumentFieldDefinition(
                    key = "firstname",
                    label = "First Name",
                    displayOrder = 2,
                    cardFaceSlot = "primary",
                    inputType = "text"
                )
            )
        ),
        effectiveCaptureModes = listOf("mlkit_text", "photo", "manual"),
        effectiveSupportedScans = listOf("photo"),
        isDegraded = false,
        countryCode = "US"
    )

    @Test
    fun `validateDynamicDocumentFields flags blank required fields only`() {
        val missingErrors = validateDynamicDocumentFields(ssnType, mapOf("firstname" to "Alex"))
        assertThat(missingErrors).containsKey("ssn_number")
        assertThat(missingErrors).doesNotContainKey("firstname")

        val validErrors = validateDynamicDocumentFields(
            ssnType,
            mapOf("ssn_number" to "123456789")
        )
        assertThat(validErrors).isEmpty()
    }

    @Test
    fun `homeTabIndexForCategory maps all 4 fixed categories`() {
        assertThat(homeTabIndexForCategory("finance")).isEqualTo(0)
        assertThat(homeTabIndexForCategory("identity")).isEqualTo(1)
        assertThat(homeTabIndexForCategory("travel")).isEqualTo(2)
        assertThat(homeTabIndexForCategory("rewards")).isEqualTo(3)
    }

    @Test
    fun `parseOrganizationTagsInput trims deduplicates and skips blanks`() {
        assertThat(
            com.impactflowlabs.cardkeeper.ui.common.parseOrganizationTagsInput(" family, , taxes ,family,  ")
        ).containsExactly("family", "taxes").inOrder()
        assertThat(
            com.impactflowlabs.cardkeeper.ui.common.parseOrganizationTagsInput("  ,  ")
        ).isEmpty()
    }

    @Test
    fun `hasBackSide defaults to true and parses false from JSON`() {
        val defaultDoc = com.impactflowlabs.cardkeeper.pack.RegionPackParser.parseDocumentType(
            "us",
            """{"typeId":"sample","category":"identity","displayName":"Sample"}"""
        )
        assertThat(defaultDoc.hasBackSide).isTrue()

        val frontOnlyDoc = com.impactflowlabs.cardkeeper.pack.RegionPackParser.parseDocumentType(
            "us",
            """{"typeId":"sample","category":"identity","displayName":"Sample","hasBackSide":false}"""
        )
        assertThat(frontOnlyDoc.hasBackSide).isFalse()
    }

    @Test
    fun `resolveBarcodeScanMode maps scanAction to expected scanner mode`() {
        assertThat(resolveBarcodeScanMode("qr"))
            .isEqualTo(com.impactflowlabs.cardkeeper.ui.scanner.BarcodeScanMode.QR_CODE)
        assertThat(resolveBarcodeScanMode("pdf417"))
            .isEqualTo(com.impactflowlabs.cardkeeper.ui.scanner.BarcodeScanMode.PDF417)
        assertThat(resolveBarcodeScanMode("barcode"))
            .isEqualTo(com.impactflowlabs.cardkeeper.ui.scanner.BarcodeScanMode.ALL_FORMATS)
        assertThat(resolveBarcodeScanMode(null))
            .isEqualTo(com.impactflowlabs.cardkeeper.ui.scanner.BarcodeScanMode.ALL_FORMATS)
    }

    @Test
    fun `bundled rewards types declare field-level barcode scanAction`() {
        val packsDir = java.io.File("src/main/assets/packs")
        val rewards = com.impactflowlabs.cardkeeper.pack.RegionPackParser.parseDocumentType(
            "global",
            java.io.File(packsDir, "global/rewards_card.json").readText(Charsets.UTF_8)
        )
        val wholesale = com.impactflowlabs.cardkeeper.pack.RegionPackParser.parseDocumentType(
            "us",
            java.io.File(packsDir, "us/wholesale_club.json").readText(Charsets.UTF_8)
        )
        val gift = com.impactflowlabs.cardkeeper.pack.RegionPackParser.parseDocumentType(
            "global",
            java.io.File(packsDir, "global/gift_card.json").readText(Charsets.UTF_8)
        )

        assertThat(rewards.fields.first { it.key == "barcode_value" }.scanAction).isEqualTo("barcode")
        assertThat(wholesale.fields.first { it.key == "barcode_value" }.scanAction).isEqualTo("barcode")
        assertThat(gift.fields.first { it.key == "card_number" }.scanAction).isEqualTo("barcode")
        assertThat(gift.fields.first { it.key == "card_number" }.sensitive).isTrue()
    }
}
