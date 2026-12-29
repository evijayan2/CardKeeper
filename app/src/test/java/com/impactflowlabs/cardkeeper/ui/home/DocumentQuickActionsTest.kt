package com.impactflowlabs.cardkeeper.ui.home

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.pack.DocumentFieldDefinition
import com.impactflowlabs.cardkeeper.pack.DocumentTypeDefinition
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType
import org.junit.jupiter.api.Test

/** KARDS-307 quick-action resolution and availability rules. */
class DocumentQuickActionsTest {

    private fun documentType(fields: List<DocumentFieldDefinition>) = ResolvedDocumentType(
        packId = "global",
        packVersion = "1.0.0",
        qualifiedTypeId = "global:credit_card",
        definition = DocumentTypeDefinition(
            typeId = "credit_card",
            category = "finance",
            displayName = "Credit Card",
            fields = fields
        ),
        effectiveCaptureModes = listOf("photo", "manual"),
        effectiveSupportedScans = listOf("photo"),
        isDegraded = false
    )

    private fun record(
        fieldsJson: String = "{}",
        barcodePayload: String? = null,
        frontImageRef: String? = null,
        extraImageRefsJson: String? = null
    ) = DocumentRecord(
        id = "doc:1",
        qualifiedTypeId = "global:credit_card",
        packId = "global",
        category = "finance",
        displayTitle = "Travel Card",
        fieldsJson = fieldsJson,
        barcodePayload = barcodePayload,
        frontImageRef = frontImageRef,
        extraImageRefsJson = extraImageRefsJson,
        createdAt = 1L,
        updatedAt = 1L
    )

    @Test
    fun `resolvePrimaryNumber prefers the declared card number and keeps sensitivity`() {
        val docType = documentType(
            listOf(
                DocumentFieldDefinition(
                    key = "card_number",
                    label = "Card Number",
                    sensitive = true,
                    cardFaceSlot = "primary",
                    displayOrder = 0
                ),
                DocumentFieldDefinition(
                    key = "cardholder_name",
                    label = "Cardholder Name",
                    cardFaceSlot = "primary",
                    displayOrder = 1
                )
            )
        )
        val fields = mapOf("card_number" to "4111 1111 1111 1111", "cardholder_name" to "Ada Lovelace")

        val number = resolvePrimaryNumber(docType, fields)

        assertThat(number).isEqualTo(
            PrimaryNumber(
                value = "4111 1111 1111 1111",
                label = "Card Number",
                sensitive = true
            )
        )
    }

    @Test
    fun `resolvePrimaryNumber falls back to the first primary field`() {
        val docType = documentType(
            listOf(
                DocumentFieldDefinition(
                    key = "member_name",
                    label = "Member Name",
                    cardFaceSlot = "primary",
                    displayOrder = 0
                )
            )
        )

        val number = resolvePrimaryNumber(docType, mapOf("member_name" to "Ada"))

        assertThat(number).isEqualTo(PrimaryNumber(value = "Ada", label = "Member Name", sensitive = false))
    }

    @Test
    fun `resolvePrimaryNumber uses well-known keys without a schema`() {
        val number = resolvePrimaryNumber(null, mapOf("pan_number" to "ABCDE1234F"))

        assertThat(number).isEqualTo(
            PrimaryNumber(value = "ABCDE1234F", label = "Pan Number", sensitive = true)
        )
    }

    @Test
    fun `resolvePrimaryNumber copies the full companion value instead of the masked one`() {
        val docType = documentType(
            listOf(
                DocumentFieldDefinition(
                    key = "card_number",
                    label = "Card Number",
                    sensitive = true,
                    maskPattern = "•••• •••• •••• ####",
                    cardFaceSlot = "primary",
                    displayOrder = 0
                )
            )
        )
        val fields = mapOf(
            "card_number" to "•••• •••• •••• 1111",
            "full_card_number" to "4111111111111111"
        )

        val number = resolvePrimaryNumber(docType, fields)

        assertThat(number?.value).isEqualTo("4111111111111111")
    }

    @Test
    fun `resolvePrimaryNumber returns null when no field has a value`() {
        assertThat(resolvePrimaryNumber(null, emptyMap())).isNull()
        assertThat(resolvePrimaryNumber(null, mapOf("card_number" to "   "))).isNull()
    }

    @Test
    fun `resolvePrimaryNumber prefers declared quickCopy fields over legacy keys`() {
        val docType = documentType(
            listOf(
                DocumentFieldDefinition(
                    key = "pan_number",
                    label = "PAN",
                    sensitive = true,
                    displayOrder = 0
                ),
                DocumentFieldDefinition(
                    key = "custom_copy",
                    label = "Custom Copy",
                    sensitive = true,
                    displayOrder = 1,
                    quickCopy = true
                )
            )
        )
        val fields = mapOf("pan_number" to "ABCDE1234F", "custom_copy" to "XYZ987")

        val number = resolvePrimaryNumber(docType, fields)

        assertThat(number).isEqualTo(
            PrimaryNumber(value = "XYZ987", label = "Custom Copy", sensitive = true)
        )
    }

    @Test
    fun `resolvePrimaryNumber does not fall back to secondary or unknown fields`() {
        val docType = documentType(
            listOf(
                DocumentFieldDefinition(
                    key = "secret_code",
                    label = "Secret Code",
                    sensitive = true,
                    cardFaceSlot = "secondary",
                    displayOrder = 1
                )
            )
        )

        assertThat(resolvePrimaryNumber(docType, mapOf("unknown_key" to "first", "secret_code" to "1234"))).isNull()
        assertThat(resolvePrimaryNumber(null, mapOf("cvv" to "123", "notes" to "private"))).isNull()
    }

    @Test
    fun `quick actions are available only when their data exists`() {
        val plain = record()
        val rich = record(
            barcodePayload = "PAYLOAD",
            frontImageRef = "/vault/front.enc",
            extraImageRefsJson = "[\"/vault/page2.enc\"]"
        )

        assertThat(documentHasBarcode(plain)).isFalse()
        assertThat(documentHasExportableImages(plain)).isFalse()
        assertThat(documentHasBarcode(rich)).isTrue()
        assertThat(documentHasExportableImages(rich)).isTrue()
    }
}
