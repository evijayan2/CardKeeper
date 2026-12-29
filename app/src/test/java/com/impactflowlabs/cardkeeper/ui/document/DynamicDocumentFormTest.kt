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
    fun `supportsExtraPages defaults to false and parses label on travel packs`() {
        val defaultDoc = com.impactflowlabs.cardkeeper.pack.RegionPackParser.parseDocumentType(
            "us",
            """{"typeId":"sample","category":"identity","displayName":"Sample"}"""
        )
        assertThat(defaultDoc.supportsExtraPages).isFalse()
        assertThat(defaultDoc.extraPagesLabel).isNull()

        val packsDir = java.io.File("src/main/assets/packs")
        val passport = com.impactflowlabs.cardkeeper.pack.RegionPackParser.parseDocumentType(
            "global",
            java.io.File(packsDir, "global/passport.json").readText()
        )
        val greenCard = com.impactflowlabs.cardkeeper.pack.RegionPackParser.parseDocumentType(
            "us",
            java.io.File(packsDir, "us/green_card.json").readText()
        )
        val globalEntry = com.impactflowlabs.cardkeeper.pack.RegionPackParser.parseDocumentType(
            "us",
            java.io.File(packsDir, "us/global_entry.json").readText()
        )

        assertThat(passport.supportsExtraPages).isTrue()
        assertThat(passport.extraPagesLabel).isEqualTo("Visa & Stamping Pages")
        assertThat(greenCard.supportsExtraPages).isFalse()
        assertThat(globalEntry.supportsExtraPages).isFalse()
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

    @Test
    fun `US driver license declares a PDF417 scan action on license number`() {
        val packsDir = java.io.File("src/main/assets/packs")
        val usDl = com.impactflowlabs.cardkeeper.pack.RegionPackParser.parseDocumentType(
            "us",
            java.io.File(packsDir, "us/drivers_license.json").readText(Charsets.UTF_8)
        )
        val docNumber = usDl.fields.first { it.key == "doc_number" }
        assertThat(docNumber.scanAction).isEqualTo("pdf417")
        assertThat(usDl.supportedScans).contains("pdf417")
    }

    @Test
    fun `isValidScannedFieldValue rejects base64 payloads for regex-validated fields and allows passthrough`() {
        val packsDir = java.io.File("src/main/assets/packs")
        val voterDef = com.impactflowlabs.cardkeeper.pack.RegionPackParser.parseDocumentType(
            "in",
            java.io.File(packsDir, "in/voter_id.json").readText(Charsets.UTF_8)
        )
        val voterType = ResolvedDocumentType(
            packId = "in",
            packVersion = "1.0.0",
            qualifiedTypeId = "in:voter_id",
            definition = voterDef,
            effectiveCaptureModes = voterDef.captureModes,
            effectiveSupportedScans = voterDef.supportedScans,
            isDegraded = false,
            countryCode = "IN"
        )

        assertThat(isValidScannedFieldValue(voterType, "epic_number", "ABC1234567")).isTrue()
        assertThat(isValidScannedFieldValue(voterType, "epic_number", "DL/01/001/000001")).isTrue()
        assertThat(isValidScannedFieldValue(voterType, "epic_number", "MH/14/123456")).isTrue()
        assertThat(isValidScannedFieldValue(voterType, "epic_number", "eyJlcGljX25vIjoiQUJDMTIzNDU2NyJ9")).isFalse()
        assertThat(isValidScannedFieldValue(voterType, "epic_number", "U2FsdGVkX1+ABC1234567xyz==")).isFalse()

        val rewardsDef = com.impactflowlabs.cardkeeper.pack.RegionPackParser.parseDocumentType(
            "global",
            java.io.File(packsDir, "global/rewards_card.json").readText(Charsets.UTF_8)
        )
        val rewardsType = ResolvedDocumentType(
            packId = "global",
            packVersion = "1.0.0",
            qualifiedTypeId = "global:rewards_card",
            definition = rewardsDef,
            effectiveCaptureModes = rewardsDef.captureModes,
            effectiveSupportedScans = rewardsDef.supportedScans,
            isDegraded = false,
            countryCode = "XX"
        )
        assertThat(isValidScannedFieldValue(rewardsType, "barcode_value", "ANY-RAW-BARCODE-123")).isTrue()
    }

    @Test
    fun `normalizeScannedFieldValue accepts DL QR payloads with separators and 16-char format`() {
        val packsDir = java.io.File("src/main/assets/packs")
        val dlDef = com.impactflowlabs.cardkeeper.pack.RegionPackParser.parseDocumentType(
            "in",
            java.io.File(packsDir, "in/driving_license.json").readText(Charsets.UTF_8)
        )
        val dlType = ResolvedDocumentType(
            packId = "in",
            packVersion = "1.0.0",
            qualifiedTypeId = "in:driving_license",
            definition = dlDef,
            effectiveCaptureModes = dlDef.captureModes,
            effectiveSupportedScans = dlDef.supportedScans,
            isDegraded = false,
            countryCode = "IN"
        )

        assertThat(normalizeScannedFieldValue(dlType, "dl_number", "MH1220200012345"))
            .isEqualTo("MH1220200012345")
        assertThat(normalizeScannedFieldValue(dlType, "dl_number", "MH-12-2020-0012345"))
            .isEqualTo("MH1220200012345")
        assertThat(normalizeScannedFieldValue(dlType, "dl_number", "AP03N1997002433A"))
            .isEqualTo("AP03N1997002433A")
        assertThat(normalizeScannedFieldValue(dlType, "dl_number", "AP-03N-1997-002433A"))
            .isEqualTo("AP03N1997002433A")
        assertThat(normalizeScannedFieldValue(dlType, "dl_number", "mh1220200012345"))
            .isEqualTo("MH1220200012345")
        assertThat(normalizeScannedFieldValue(dlType, "dl_number", "DL NO: MH12 2020 0012345"))
            .isEqualTo("MH1220200012345")
        assertThat(normalizeScannedFieldValue(dlType, "dl_number", "not-a-licence"))
            .isNull()
    }
}
