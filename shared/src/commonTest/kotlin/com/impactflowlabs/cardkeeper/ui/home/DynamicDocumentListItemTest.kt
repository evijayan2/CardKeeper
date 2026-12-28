package com.impactflowlabs.cardkeeper.ui.home

import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.pack.DocumentFieldDefinition
import com.impactflowlabs.cardkeeper.pack.DocumentTypeDefinition
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DynamicDocumentListItemTest {

    private fun record(
        qualifiedTypeId: String,
        displayTitle: String,
        fieldsJson: String,
        category: String = "finance"
    ) = DocumentRecord(
        id = "doc1",
        qualifiedTypeId = qualifiedTypeId,
        packId = qualifiedTypeId.substringBefore(':'),
        category = category,
        displayTitle = displayTitle,
        fieldsJson = fieldsJson,
        createdAt = 1L,
        updatedAt = 1L
    )

    private fun docType(vararg fields: DocumentFieldDefinition): ResolvedDocumentType {
        val definition = DocumentTypeDefinition(
            typeId = "credit_card",
            category = "finance",
            displayName = "Credit Card",
            fields = fields.toList()
        )
        return ResolvedDocumentType(
            packId = "global",
            packVersion = "1.0.0",
            qualifiedTypeId = "global:credit_card",
            definition = definition,
            effectiveCaptureModes = definition.captureModes,
            effectiveSupportedScans = definition.supportedScans,
            isDegraded = false
        )
    }

    private fun field(
        key: String,
        sensitive: Boolean = false,
        maskPattern: String? = null,
        inputType: String = "text",
        displayOrder: Int = 1
    ) = DocumentFieldDefinition(
        key = key,
        label = key,
        sensitive = sensitive,
        maskPattern = maskPattern,
        displayOrder = displayOrder,
        inputType = inputType
    )

    private val creditCardType = docType(
        field("card_number", sensitive = true, maskPattern = "•••• •••• •••• ####", inputType = "masked_id", displayOrder = 1),
        field("cardholder_name", displayOrder = 2),
        field("issuer", displayOrder = 5),
        field("account_name", displayOrder = 8)
    )

    @Test
    fun creditCardTitleIsIssuerNotTypeLabelAndHolderMovesToSubtitle() {
        val text = buildDynamicListText(
            record(
                qualifiedTypeId = "global:credit_card",
                displayTitle = "Credit Card (John Doe)",
                fieldsJson = """{"card_number":"4111111111111111","cardholder_name":"John Doe","issuer":"Chase"}"""
            ),
            creditCardType
        )

        assertEquals("Chase", text.title)
        assertEquals("John Doe • 1111", text.subtitle)
    }

    @Test
    fun creditCardTitleIsIssuerAndAccountNameFillsSecondLineAsInScreenshots() {
        // Screenshot 01-finance-vault: "Chase" / "Sapphire Reserve • •••• 4821" / "EXP 08/29".
        val text = buildDynamicListText(
            record(
                qualifiedTypeId = "global:credit_card",
                displayTitle = "Credit Card (John Doe)",
                fieldsJson = """{"card_number":"4111111111111111","cardholder_name":"John Doe","issuer":"Chase","account_name":"Sapphire Reserve","expiry_date":"08/29"}"""
            ),
            creditCardType
        )

        assertEquals("Chase", text.title)
        assertEquals("Sapphire Reserve", text.titleAccessory)
        assertEquals("John Doe • 1111", text.subtitle)
        assertEquals("EXP 08/29", text.secondaryText)
    }

    @Test
    fun creditCardTitleIsAccountNameWhenNoIssuer() {
        val text = buildDynamicListText(
            record(
                qualifiedTypeId = "global:credit_card",
                displayTitle = "Credit Card (John Doe)",
                fieldsJson = """{"card_number":"4111111111111111","cardholder_name":"John Doe","account_name":"Sapphire Reserve"}"""
            ),
            creditCardType
        )

        assertEquals("Sapphire Reserve", text.title)
        assertNull(text.titleAccessory)
        assertEquals("John Doe • 1111", text.subtitle)
    }

    @Test
    fun creditCardWithoutIssuerOrAccountNameTitlesByHolderWithoutRepeatingHimInSubtitle() {
        val text = buildDynamicListText(
            record(
                qualifiedTypeId = "global:credit_card",
                displayTitle = "Credit Card (John Doe)",
                fieldsJson = """{"card_number":"4111111111111111","cardholder_name":"John Doe"}"""
            ),
            creditCardType
        )

        assertEquals("John Doe", text.title)
        assertEquals("1111", text.subtitle)
    }

    @Test
    fun passportExpiryShowsFromDateOfExpiryKeyWithoutDocType() {
        // The passport pack, MRZ parser, and legacy converter all store the expiry
        // under "date_of_expiry"; the list must show it even when no pack doc-type
        // is available to the Home list.
        val text = buildDynamicListText(
            record(
                qualifiedTypeId = "global:passport",
                displayTitle = "Passport (Smith)",
                fieldsJson = """{"passport_number":"X1234567","surname":"Smith","given_names":"John","date_of_expiry":"2027-01-14"}""",
                category = "travel"
            ),
            null
        )

        assertEquals("John Smith", text.title)
        assertEquals("•••• 4567", text.subtitle)
        assertEquals("Expires: 2027-01-14", text.secondaryText)
    }

    @Test
    fun passportTitleCombinesGivenNamesAndSurname() {
        val passportType = docType(
            field("passport_number", sensitive = true, maskPattern = "•••• ####", inputType = "masked_id", displayOrder = 1),
            field("surname", displayOrder = 2),
            field("given_names", displayOrder = 3)
        )
        val text = buildDynamicListText(
            record(
                qualifiedTypeId = "global:passport",
                displayTitle = "Passport (Smith)",
                fieldsJson = """{"passport_number":"X1234567","surname":"Smith","given_names":"John","expiry_date":"2027-01-14"}""",
                category = "travel"
            ),
            passportType
        )

        assertEquals("John Smith", text.title)
        assertEquals("•••• 4567", text.subtitle)
        assertEquals("Expires: 2027-01-14", text.secondaryText)
    }

    @Test
    fun providerTitleKeepsHolderAndMaskedMemberIdInSubtitle() {
        val healthType = docType(
            field("provider_name", displayOrder = 1),
            field("member_id", sensitive = true, maskPattern = "•••• ####", inputType = "masked_id", displayOrder = 2),
            field("policy_holder_name", displayOrder = 6)
        )
        val text = buildDynamicListText(
            record(
                qualifiedTypeId = "us:health_insurance",
                displayTitle = "Health Insurance (Acme Health)",
                fieldsJson = """{"provider_name":"Acme Health","member_id":"99887766","policy_holder_name":"Jane Roe"}"""
            ),
            healthType
        )

        assertEquals("Acme Health", text.title)
        assertEquals("Jane Roe • •••• 7766", text.subtitle)
    }

    @Test
    fun identityDocTitlesByHolderAndShowsDobAsThirdLineAsInScreenshots() {
        // Screenshot 03-identity-insurance: type label is the group header, holder on
        // line 1, masked number on line 2, "DOB: ..." on line 3.
        val panType = docType(
            field("pan_number", sensitive = true, maskPattern = "•••••####", inputType = "masked_id", displayOrder = 1),
            field("holder_name", displayOrder = 2),
            field("dob", inputType = "date", displayOrder = 3)
        )
        val text = buildDynamicListText(
            record(
                qualifiedTypeId = "in:pan",
                displayTitle = "PAN Card (MAYA PATEL)",
                fieldsJson = """{"pan_number":"ABCDE1234F","holder_name":"MAYA PATEL","dob":"12/04/1992"}""",
                category = "identity"
            ),
            panType
        )

        assertEquals("MAYA PATEL", text.title)
        // List rows use the compact last-four form so the identifier never ellipsizes.
        assertEquals("••••••234F", text.subtitle)
        assertEquals("DOB: 12/04/1992", text.secondaryText)
    }

    @Test
    fun detailTitleLeadsWithIssuerAndDemotesDocumentTypeToSubtitle() {
        val title = buildDocumentDetailTitle(
            record(
                qualifiedTypeId = "global:credit_card",
                displayTitle = "Credit Card (John Doe)",
                fieldsJson = """{"card_number":"4111111111111111","cardholder_name":"John Doe","issuer":"Chase","account_name":"Sapphire Reserve","expiry_date":"08/29"}"""
            ),
            creditCardType
        )

        assertEquals("Chase", title.title)
        assertEquals("Sapphire Reserve", title.titleAccessory)
        assertEquals("Credit Card", title.subtitle)
    }

    @Test
    fun detailTitleLeadsWithHolderAndDemotesDocumentTypeToSubtitle() {
        val title = buildDocumentDetailTitle(
            record(
                qualifiedTypeId = "in:pan",
                displayTitle = "PAN Card (MAYA PATEL)",
                fieldsJson = """{"pan_number":"ABCDE1234F","holder_name":"MAYA PATEL","dob":"12/04/1992"}""",
                category = "identity"
            ),
            docType(
                field("pan_number", sensitive = true, maskPattern = "•••••####", inputType = "masked_id", displayOrder = 1),
                field("holder_name", displayOrder = 2)
            ).let { resolved ->
                // docType() helper fixes displayName to "Credit Card"; rename the pan type here.
                ResolvedDocumentType(
                    packId = resolved.packId,
                    packVersion = resolved.packVersion,
                    qualifiedTypeId = "in:pan",
                    definition = resolved.definition.copy(typeId = "pan", displayName = "PAN Card"),
                    effectiveCaptureModes = resolved.effectiveCaptureModes,
                    effectiveSupportedScans = resolved.effectiveSupportedScans,
                    isDegraded = false
                )
            }
        )

        assertEquals("MAYA PATEL", title.title)
        assertNull(title.titleAccessory)
        assertEquals("PAN Card", title.subtitle)
    }

    @Test
    fun detailTitleFallsBackToPersistedParenthesisedValueWhenFieldsAreEmpty() {
        val title = buildDocumentDetailTitle(
            record(
                qualifiedTypeId = "global:credit_card",
                displayTitle = "Credit Card (John Doe)",
                fieldsJson = "{}"
            ),
            creditCardType
        )

        assertEquals("John Doe", title.title)
        assertEquals("Credit Card", title.subtitle)
    }

    @Test
    fun secretFieldsAreNeverUsedAsMaskedPrimaryNumber() {
        val text = buildDynamicListText(
            record(
                qualifiedTypeId = "global:credit_card",
                displayTitle = "Credit Card (John Doe)",
                fieldsJson = """{"cardholder_name":"John Doe","cvv":"123","pin":"9999"}"""
            ),
            docType(
                field("cvv", sensitive = true, maskPattern = "•••", inputType = "masked_id", displayOrder = 1),
                field("cardholder_name", displayOrder = 2)
            )
        )

        assertEquals("John Doe", text.title)
        assertNull(text.subtitle)
    }

    @Test
    fun fallsBackToParenthesisedDisplayTitleValueWhenFieldsAreEmpty() {
        val text = buildDynamicListText(
            record(
                qualifiedTypeId = "global:credit_card",
                displayTitle = "Credit Card (John Doe)",
                fieldsJson = "{}"
            ),
            creditCardType
        )

        assertEquals("John Doe", text.title)
        assertNull(text.subtitle)
    }

    @Test
    fun fallsBackToMaskedNumberKeyWhenDocTypeIsUnavailable() {
        val text = buildDynamicListText(
            record(
                qualifiedTypeId = "global:credit_card",
                displayTitle = "Credit Card",
                fieldsJson = """{"issuer":"HDFC","card_number":"5500005555555559"}"""
            ),
            null
        )

        assertEquals("HDFC", text.title)
        assertEquals("5559", text.subtitle)
    }
}
