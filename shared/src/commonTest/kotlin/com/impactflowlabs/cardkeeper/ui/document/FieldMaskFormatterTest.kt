package com.impactflowlabs.cardkeeper.ui.document

import com.impactflowlabs.cardkeeper.pack.DocumentFieldDefinition
import com.impactflowlabs.cardkeeper.pack.DocumentTypeDefinition
import com.impactflowlabs.cardkeeper.pack.RegionPackRegistry
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FieldMaskFormatterTest {

    @Test
    fun `masks Aadhaar, PAN, credit card, and CVV using declarative maskPattern`() {
        assertEquals(
            "XXXX-XXXX-1234",
            FieldMaskFormatter.mask("9999 8888 1234", "XXXX-XXXX-####", sensitive = true)
        )
        assertEquals(
            "XXXXX1234X",
            FieldMaskFormatter.mask("ABCDE1234F", "XXXXX####X", sensitive = true)
        )
        assertEquals(
            "•••• •••• •••• 0366",
            FieldMaskFormatter.mask("4532 0151 1283 0366", "•••• •••• •••• ####", sensitive = true)
        )
        assertEquals(
            "•••",
            FieldMaskFormatter.mask("712", "•••", sensitive = true)
        )
        assertEquals(
            "•••",
            FieldMaskFormatter.mask("1234", "•••", sensitive = true)
        )
    }

    @Test
    fun `masks modern and legacy EPIC formats consistently with EPIC mask pattern`() {
        assertEquals(
            "XXX••••567",
            FieldMaskFormatter.mask("ABC1234567", "XXX••••###", sensitive = true)
        )
        assertEquals(
            "XXX••••456",
            FieldMaskFormatter.mask("MH/14/123456", "XXX••••###", sensitive = true)
        )
        assertEquals(
            "XXX••••001",
            FieldMaskFormatter.mask("DL/01/001/000001", "XXX••••###", sensitive = true)
        )
    }

    @Test
    fun `returns raw value when sensitive is false and applies fallback mask without pattern`() {
        assertEquals("Jane Doe", FieldMaskFormatter.mask("Jane Doe", "XXXX", sensitive = false))
        assertEquals("••••0366", FieldMaskFormatter.mask("12340366", null, sensitive = true))
        assertEquals("•••", FieldMaskFormatter.mask("123", null, sensitive = true))
    }

    @Test
    fun `resolveRevealValue finds full Aadhaar UID stored alongside a partial or masked number`() {
        val aadhaarField = DocumentFieldDefinition(
            key = "masked_aadhaar_number",
            label = "Masked Aadhaar",
            sensitive = true,
            maskPattern = "XXXX-XXXX-####"
        )
        val withUid = mapOf("masked_aadhaar_number" to "9929", "uid" to "123456789929")
        assertEquals("123456789929", resolveRevealValue(aadhaarField, "9929", withUid))
        assertEquals(
            "123456789929",
            resolveRevealValue(aadhaarField, "XXXX-XXXX-9929", withUid)
        )
        assertEquals(
            "1234 5678 9929",
            resolveRevealValue(aadhaarField, "1234 5678 9929", withUid)
        )
        assertEquals(
            null,
            resolveRevealValue(aadhaarField, "9929", mapOf("masked_aadhaar_number" to "9929"))
        )
        assertEquals(
            null,
            resolveRevealValue(
                aadhaarField,
                "XXXX-XXXX-9929",
                mapOf("masked_aadhaar_number" to "XXXX-XXXX-9929")
            )
        )
        assertEquals("1234 5678 9929", formatRevealedValue("123456789929"))
        assertEquals("ABCDE1234F", formatRevealedValue("ABCDE1234F"))
    }

    @Test
    fun `resolveRevealValue keeps full sensitive values revealable without a companion field`() {
        val pan = DocumentFieldDefinition(
            key = "pan_number",
            label = "PAN",
            sensitive = true,
            maskPattern = "XXXXX####X"
        )
        assertEquals("AXCDE1234F", resolveRevealValue(pan, "AXCDE1234F", mapOf("pan_number" to "AXCDE1234F")))

        val cardNumber = DocumentFieldDefinition(
            key = "card_number",
            label = "Card Number",
            sensitive = true,
            maskPattern = "•••• ####"
        )
        assertEquals(
            "4532015112830366",
            resolveRevealValue(cardNumber, "4532015112830366", mapOf("card_number" to "4532015112830366"))
        )
    }

    @Test
    fun `CategorySecurityPolicy enforces biometric reveal only on sensitive identity and finance`() {
        assertTrue(CategorySecurityPolicy.requiresBiometricForReveal("identity", sensitive = true))
        assertTrue(CategorySecurityPolicy.requiresBiometricForReveal("finance", sensitive = true))
        assertFalse(CategorySecurityPolicy.requiresBiometricForReveal("identity", sensitive = false))
        assertFalse(CategorySecurityPolicy.requiresBiometricForReveal("rewards", sensitive = true))
        assertTrue(CategorySecurityPolicy.supportsAutoMaxBrightnessBarcode("rewards"))
        assertFalse(CategorySecurityPolicy.supportsAutoMaxBrightnessBarcode("identity"))
    }

    @Test
    fun `groupedFields honors displayOrder and cardFaceSlot defaults`() {
        val resolved = ResolvedDocumentType(
            packId = "in",
            packVersion = "1.0.0",
            qualifiedTypeId = "in:pan",
            definition = DocumentTypeDefinition(
                typeId = "pan",
                category = "identity",
                displayName = "PAN Card",
                fields = listOf(
                    DocumentFieldDefinition("dob", "DOB", displayOrder = 3, cardFaceSlot = "secondary"),
                    DocumentFieldDefinition("name", "Name", displayOrder = 2, cardFaceSlot = "primary"),
                    DocumentFieldDefinition("pan", "PAN", displayOrder = 1, cardFaceSlot = "primary")
                )
            ),
            effectiveCaptureModes = listOf("photo", "manual"),
            effectiveSupportedScans = listOf("photo"),
            isDegraded = false
        )

        val grouped = resolved.groupedFields()
        assertEquals(listOf("pan", "name"), grouped.primary.map { it.key })
        assertEquals(listOf("dob"), grouped.secondary.map { it.key })
    }

    @Test
    fun `filterAddCardTemplates includes global and enabled packs only`() {
        val globalCard = ResolvedDocumentType(
            "global", "1.0.0", "global:passport",
            DocumentTypeDefinition("passport", "travel", "Passport"),
            listOf("photo"), listOf("photo"), false
        )
        val usGreen = ResolvedDocumentType(
            "us", "1.0.0", "us:green_card",
            DocumentTypeDefinition("green_card", "travel", "Green Card"),
            listOf("photo"), listOf("photo"), false
        )
        val registry = RegionPackRegistry(
            packs = emptyMap(),
            documentTypes = mapOf(
                "global:passport" to globalCard,
                "us:green_card" to usGreen
            )
        )

        val withoutUs = filterAddCardTemplates(registry, "travel", enabledPackIds = setOf("in"))
        assertEquals(listOf("global:passport"), withoutUs.map { it.qualifiedTypeId })

        val withUs = filterAddCardTemplates(registry, "travel", enabledPackIds = setOf("us"))
        assertEquals(listOf("global:passport", "us:green_card"), withUs.map { it.qualifiedTypeId })
    }

    @Test
    fun `isSensitiveExtraFieldKey flags pins, account numbers, and codes`() {
        assertTrue(isSensitiveExtraFieldKey("pin"))
        assertTrue(isSensitiveExtraFieldKey("card_pin"))
        assertTrue(isSensitiveExtraFieldKey("ROUTING_NUMBER"))
        assertTrue(isSensitiveExtraFieldKey("wire_number"))
        assertFalse(isSensitiveExtraFieldKey("notes"))
        assertFalse(isSensitiveExtraFieldKey("branch_address"))
    }

    @Test
    fun `customCardDocumentType preserves valid category and marks card_number sensitive`() {
        val docType = customCardDocumentType("Rewards")
        assertEquals("custom:card", docType.qualifiedTypeId)
        assertEquals("rewards", docType.definition.category)
        assertTrue(docType.definition.fields.first { it.key == "card_number" }.sensitive)
        assertEquals(
            listOf("title", "card_number"),
            docType.groupedFields().primary.map { it.key }
        )
    }

    @Test
    fun `customCardDocumentType rejects unknown category`() {
        val failure = runCatching { customCardDocumentType("other") }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
    }
}
