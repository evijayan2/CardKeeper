package com.impactflowlabs.cardkeeper.data.backup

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
import com.impactflowlabs.cardkeeper.data.model.BackupData
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.data.model.OrganizationAssignment
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test

class LegacyBackupMigrationTest {

    @Test
    fun `migrates all legacy tables to standalone document records with folder and tags`() {
        val dynamic = DocumentRecord(
            id = "doc:existing",
            qualifiedTypeId = "in:voter_id",
            packId = "in",
            category = "identity",
            displayTitle = "Existing Voter",
            fieldsJson = "{}",
            createdAt = 1L,
            updatedAt = 1L
        )
        val legacyMirror = dynamic.copy(id = "legacy:identity:99")
        val backup = BackupData(
            timestamp = 1234L,
            financialAccounts = listOf(
                FinancialAccount(
                    id = 1,
                    type = AccountType.CREDIT_CARD,
                    institutionName = "QA Bank",
                    accountName = "QA Card",
                    holderName = "Test User",
                    number = "4111111111111111"
                )
            ),
            aadharCards = listOf(
                AadharCard(
                    id = 2,
                    referenceId = "ref",
                    holderName = "Test User",
                    dob = "1990-01-01",
                    gender = "M",
                    address = "1 Test Street",
                    maskedAadhaarNumber = "XXXX-XXXX-1234"
                )
            ),
            panCards = listOf(PanCard(id = 3, panNumber = "ABCDE1234F", holderName = "Test User")),
            passports = listOf(
                Passport(
                    id = 4,
                    passportNumber = "P1234567",
                    countryCode = "IN",
                    frontImagePath = "/old/front.enc"
                )
            ),
            greenCards = listOf(
                GreenCard(
                    id = 5,
                    surname = "User",
                    givenName = "Test",
                    uscisNumber = "USCIS-1",
                    category = "IR1",
                    countryOfBirth = "IN",
                    dob = "01/01/1990",
                    sex = "M",
                    expiryDate = "12/30",
                    residentSince = "01/01/2020"
                )
            ),
            identityDocuments = listOf(
                IdentityDocument(
                    id = 6,
                    type = DocumentType.DRIVER_LICENSE,
                    country = "US",
                    docNumber = "D1234567",
                    holderName = "Test User"
                )
            ),
            insuranceCards = listOf(
                InsuranceCard(
                    id = 7,
                    providerName = "QA Health",
                    type = InsuranceCardType.MEDICAL,
                    policyNumber = "POL-1",
                    policyHolderName = "Test User"
                )
            ),
            giftCards = listOf(GiftCard(id = 8, providerName = "QA Gift", cardNumber = "GIFT-1")),
            rewardCards = listOf(RewardCard(id = 9, name = "QA Rewards", type = AccountType.REWARDS_CARD)),
            customCards = listOf(
                CustomCard(id = 10, title = "QA Custom", category = "Identity", cardNumber = "CUSTOM-1")
            ),
            organizationAssignments = listOf(
                OrganizationAssignment("passport", 4, " Travel ", listOf("Work", " Family ", "Work")),
                OrganizationAssignment("passport", 99, "Orphan", listOf("None"))
            ),
            documentRecords = listOf(legacyMirror, dynamic)
        )

        val migrated = migrateLegacyBackupToDocumentRecords(backup, fallbackTimestampMs = 9999L)

        assertThat(migrated.map { it.id }).containsExactly(
            "migrated:financial:1",
            "migrated:aadhaar:2",
            "migrated:pan:3",
            "migrated:passport:4",
            "migrated:greencard:5",
            "migrated:identity:6",
            "migrated:insurance:7",
            "migrated:giftcard:8",
            "migrated:rewards:9",
            "migrated:customcard:10",
            "doc:existing"
        )
        assertThat(migrated.none { it.id.startsWith("legacy:") }).isTrue()

        val byId = migrated.associateBy { it.id }
        assertThat(byId.getValue("migrated:financial:1").qualifiedTypeId).isEqualTo("global:credit_card")
        assertThat(byId.getValue("migrated:financial:1").packId).isEqualTo("global")
        assertThat(byId.getValue("migrated:aadhaar:2").qualifiedTypeId).isEqualTo("in:aadhaar")
        assertThat(byId.getValue("migrated:aadhaar:2").packId).isEqualTo("in")
        assertThat(byId.getValue("migrated:pan:3").qualifiedTypeId).isEqualTo("in:pan")
        assertThat(byId.getValue("migrated:passport:4").qualifiedTypeId).isEqualTo("global:passport")
        assertThat(byId.getValue("migrated:greencard:5").qualifiedTypeId).isEqualTo("us:green_card")
        assertThat(byId.getValue("migrated:identity:6").qualifiedTypeId).isEqualTo("us:drivers_license")
        assertThat(byId.getValue("migrated:insurance:7").qualifiedTypeId).isEqualTo("us:health_insurance")
        assertThat(byId.getValue("migrated:giftcard:8").qualifiedTypeId).isEqualTo("global:gift_card")
        assertThat(byId.getValue("migrated:rewards:9").qualifiedTypeId).isEqualTo("global:rewards_card")
        assertThat(byId.getValue("migrated:customcard:10").qualifiedTypeId).isEqualTo("custom:card")
        assertThat(byId.getValue("migrated:customcard:10").packId).isEqualTo("global")
        assertThat(byId.getValue("migrated:customcard:10").category).isEqualTo("identity")

        val passport = byId.getValue("migrated:passport:4")
        assertThat(passport.folderName).isEqualTo("Travel")
        assertThat(Json.decodeFromString<List<String>>(passport.tagsJson!!))
            .containsExactly("Work", "Family")
        assertThat(passport.frontImageRef).isEqualTo("/old/front.enc")
        assertThat(passport.createdAt).isEqualTo(1234L)
        assertThat(passport.updatedAt).isEqualTo(1234L)

        assertThat(byId.values.count { it.folderName != null }).isEqualTo(1)
        assertThat(isValidRecordTypeForPack(byId.getValue("migrated:customcard:10"))).isTrue()
        assertThat(isValidRecordTypeForPack(byId.getValue("migrated:passport:4"))).isTrue()

        val expectedGreenCardExpiry = LocalDate(2030, 12, 31)
            .atStartOfDayIn(TimeZone.UTC)
            .toEpochMilliseconds()
        assertThat(byId.getValue("migrated:greencard:5").expiryEpochMs)
            .isEqualTo(expectedGreenCardExpiry)
        assertThat(byId.getValue("migrated:greencard:5").reminderDaysJson).isNotNull()
        assertThat(byId.getValue("migrated:aadhaar:2").expiryEpochMs).isNull()
    }

    @Test
    fun `migration preserves optional fields, logo images, and identity types`() {
        val backup = BackupData(
            timestamp = 2000L,
            financialAccounts = listOf(
                FinancialAccount(
                    id = 21,
                    type = AccountType.BANK_ACCOUNT,
                    institutionName = "QA Bank",
                    accountName = "QA Savings",
                    holderName = "Test User",
                    number = "1234",
                    pinHint = "hint",
                    colorTheme = 555L,
                    logoImagePath = "/old/bank-logo.enc"
                )
            ),
            aadharCards = listOf(
                AadharCard(
                    id = 22,
                    referenceId = "ref",
                    holderName = "Test User",
                    dob = "1990-01-01",
                    gender = "M",
                    address = "1 Test Street",
                    maskedAadhaarNumber = "XXXX-XXXX-1234",
                    photoBase64 = "cGhvdG8=",
                    digitalSignature = "sig",
                    certificateId = "cert"
                )
            ),
            identityDocuments = listOf(
                IdentityDocument(
                    id = 23,
                    type = DocumentType.DRIVER_LICENSE,
                    country = "IND",
                    docNumber = "DL-1",
                    holderName = "Test User",
                    metadata = "meta"
                )
            ),
            customCards = listOf(
                CustomCard(
                    id = 24,
                    title = "QA Custom",
                    category = "Identity",
                    cardNumber = "C1",
                    logoImagePath = "/old/custom-logo.enc",
                    extraImagePaths = listOf("/old/custom-page.enc")
                )
            )
        )

        val byId = migrateLegacyBackupToDocumentRecords(backup, fallbackTimestampMs = 9999L)
            .associateBy { it.id }

        val financial = byId.getValue("migrated:financial:21")
        assertThat(financial.fieldsMap()["pin_hint"]).isEqualTo("hint")
        assertThat(financial.fieldsMap()["color_theme"]).isEqualTo("555")
        assertThat(financial.extraImageRefs()).containsExactly("/old/bank-logo.enc")

        val aadhaar = byId.getValue("migrated:aadhaar:22")
        assertThat(aadhaar.fieldsMap()["photo_base64"]).isEqualTo("cGhvdG8=")
        assertThat(aadhaar.fieldsMap()["digital_signature"]).isEqualTo("sig")
        assertThat(aadhaar.fieldsMap()["certificate_id"]).isEqualTo("cert")

        val identity = byId.getValue("migrated:identity:23")
        assertThat(identity.qualifiedTypeId).isEqualTo("in:driving_license")
        assertThat(identity.packId).isEqualTo("in")
        assertThat(identity.fieldsMap()["dl_number"]).isEqualTo("DL-1")
        assertThat(identity.fieldsMap()["metadata"]).isEqualTo("meta")

        val custom = byId.getValue("migrated:customcard:24")
        assertThat(custom.extraImageRefs())
            .containsExactly("/old/custom-logo.enc", "/old/custom-page.enc")
            .inOrder()
    }

    @Test
    fun `detectRegionalPackIds uses the converted identity document pack`() {
        val backup = BackupData(
            timestamp = 1L,
            identityDocuments = listOf(
                IdentityDocument(
                    id = 40,
                    type = DocumentType.DRIVER_LICENSE,
                    country = "IND",
                    docNumber = "DL-1",
                    holderName = "Test User"
                )
            )
        )

        assertThat(detectRegionalPackIds(backup)).containsExactly("in")
    }

    @Test
    fun `shared legacy row specs cover every migration kind exactly once`() {
        val backup = BackupData(
            timestamp = 1L,
            financialAccounts = listOf(
                FinancialAccount(1, AccountType.CREDIT_CARD, "Bank", "Card", "Name", "4111")
            ),
            aadharCards = listOf(
                AadharCard(
                    id = 2,
                    referenceId = "ref",
                    holderName = "Name",
                    dob = "1990-01-01",
                    gender = "M",
                    address = "Addr",
                    maskedAadhaarNumber = "XXXX-XXXX-1234"
                )
            ),
            panCards = listOf(PanCard(3, "ABCDE1234F", "Name")),
            passports = listOf(Passport(4, "P1234567", "IN")),
            greenCards = listOf(
                GreenCard(
                    id = 5,
                    surname = "S",
                    givenName = "G",
                    uscisNumber = "U1",
                    category = "IR1",
                    countryOfBirth = "IN",
                    dob = "01/01/1990",
                    sex = "M",
                    expiryDate = "12/30",
                    residentSince = "01/01/2020"
                )
            ),
            identityDocuments = listOf(
                IdentityDocument(6, DocumentType.DRIVER_LICENSE, "US", "D1", "Name")
            ),
            insuranceCards = listOf(
                InsuranceCard(
                    id = 7,
                    providerName = "QA Health",
                    type = InsuranceCardType.MEDICAL,
                    policyNumber = "POL-1",
                    policyHolderName = "Name"
                )
            ),
            giftCards = listOf(GiftCard(8, "QA Gift", "GIFT-1")),
            rewardCards = listOf(RewardCard(9, "QA Rewards", AccountType.REWARDS_CARD)),
            customCards = listOf(CustomCard(10, "QA Custom", "Identity", "CUSTOM-1"))
        )

        val rows = backup.legacyRowMigrations()

        assertThat(rows.map { it.kind })
            .containsExactlyElementsIn(LegacyMigrationKind.entries)
        assertThat(rows.map { it.kind.migratedId(it.legacyId) }).containsExactly(
            "migrated:financial:1",
            "migrated:aadhaar:2",
            "migrated:pan:3",
            "migrated:passport:4",
            "migrated:greencard:5",
            "migrated:identity:6",
            "migrated:insurance:7",
            "migrated:giftcard:8",
            "migrated:rewards:9",
            "migrated:customcard:10"
        )
        assertThat(rows.map { it.kind.migratedId(it.legacyId) })
            .containsExactlyElementsIn(
                migrateLegacyBackupToDocumentRecords(backup, fallbackTimestampMs = 99L)
                    .map { it.id }
                    .filter { it.startsWith("migrated:") }
            )
    }

    @Test
    fun `migration rekeys colliding ids without overwriting existing dynamic records`() {
        val existing = DocumentRecord(
            id = "migrated:pan:30",
            qualifiedTypeId = "in:pan",
            packId = "in",
            category = "identity",
            displayTitle = "Existing PAN",
            fieldsJson = "{}",
            createdAt = 1L,
            updatedAt = 1L
        )
        val backup = BackupData(
            timestamp = 500L,
            panCards = listOf(PanCard(id = 30, panNumber = "ABCDE1234F", holderName = "Test User")),
            documentRecords = listOf(existing)
        )

        val migrated = migrateLegacyBackupToDocumentRecords(backup, fallbackTimestampMs = 9999L)

        assertThat(migrated.map { it.id }).containsExactly("migrated:pan:30:1", "migrated:pan:30")
        assertThat(migrated.first { it.id == "migrated:pan:30" }.displayTitle).isEqualTo("Existing PAN")
    }
}
