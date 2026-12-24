package com.impactflowlabs.cardkeeper.data.backup

import android.content.Context
import com.impactflowlabs.cardkeeper.data.entity.AadharCard
import com.impactflowlabs.cardkeeper.data.entity.AccountType
import com.impactflowlabs.cardkeeper.data.entity.FinancialAccount
import com.impactflowlabs.cardkeeper.data.entity.InsuranceCard
import com.impactflowlabs.cardkeeper.data.entity.InsuranceCardType
import com.impactflowlabs.cardkeeper.data.entity.Passport
import com.impactflowlabs.cardkeeper.data.model.BackupData
import com.impactflowlabs.cardkeeper.data.model.OrganizationAssignment
import com.impactflowlabs.cardkeeper.data.repository.AadharCardRepository
import com.impactflowlabs.cardkeeper.data.repository.CustomCardRepository
import com.impactflowlabs.cardkeeper.data.repository.FinancialRepository
import com.impactflowlabs.cardkeeper.data.repository.GiftCardRepository
import com.impactflowlabs.cardkeeper.data.repository.GreenCardRepository
import com.impactflowlabs.cardkeeper.data.repository.IdentityRepository
import com.impactflowlabs.cardkeeper.data.repository.InsuranceCardRepository
import com.impactflowlabs.cardkeeper.data.repository.OrganizationRepository
import com.impactflowlabs.cardkeeper.data.repository.PanCardRepository
import com.impactflowlabs.cardkeeper.data.repository.PassportRepository
import com.impactflowlabs.cardkeeper.data.repository.RewardCardRepository
import com.impactflowlabs.cardkeeper.di.AppContainer
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.File
import java.nio.file.Files

private val backupJson = Json { ignoreUnknownKeys = true }

class AndroidBackupManagerTest {
    private val aadharRepository = mockk<AadharCardRepository>(relaxed = true) {
        every { allAadharCards } returns flowOf(emptyList())
    }
    private val customCardRepository = mockk<CustomCardRepository>(relaxed = true) {
        every { getAllCustomCards() } returns flowOf(emptyList())
    }
    private val financialRepository = mockk<FinancialRepository>(relaxed = true) {
        every { allAccounts } returns flowOf(emptyList())
    }
    private val giftCardRepository = mockk<GiftCardRepository>(relaxed = true) {
        every { getAllGiftCards() } returns flowOf(emptyList())
    }
    private val greenCardRepository = mockk<GreenCardRepository>(relaxed = true) {
        every { allGreenCards } returns flowOf(emptyList())
    }
    private val identityRepository = mockk<IdentityRepository>(relaxed = true) {
        every { allDocuments } returns flowOf(emptyList())
    }
    private val insuranceCardRepository = mockk<InsuranceCardRepository>(relaxed = true) {
        every { allInsuranceCards } returns flowOf(emptyList())
    }
    private val organizationRepository = mockk<OrganizationRepository>(relaxed = true)
    private val panCardRepository = mockk<PanCardRepository>(relaxed = true) {
        every { allPanCards } returns flowOf(emptyList())
    }
    private val passportRepository = mockk<PassportRepository>(relaxed = true) {
        every { allPassports } returns flowOf(emptyList())
    }
    private val rewardCardRepository = mockk<RewardCardRepository>(relaxed = true) {
        every { getAllRewardCards() } returns flowOf(emptyList())
    }
    private val container = mockk<AppContainer> {
        every { aadharCardRepository } returns this@AndroidBackupManagerTest.aadharRepository
        every { customCardRepository } returns this@AndroidBackupManagerTest.customCardRepository
        every { financialRepository } returns this@AndroidBackupManagerTest.financialRepository
        every { giftCardRepository } returns this@AndroidBackupManagerTest.giftCardRepository
        every { greenCardRepository } returns this@AndroidBackupManagerTest.greenCardRepository
        every { identityRepository } returns this@AndroidBackupManagerTest.identityRepository
        every { insuranceCardRepository } returns this@AndroidBackupManagerTest.insuranceCardRepository
        every { organizationRepository } returns this@AndroidBackupManagerTest.organizationRepository
        every { panCardRepository } returns this@AndroidBackupManagerTest.panCardRepository
        every { passportRepository } returns this@AndroidBackupManagerTest.passportRepository
        every { rewardCardRepository } returns this@AndroidBackupManagerTest.rewardCardRepository
    }

    private lateinit var manager: AndroidBackupManager

    @BeforeEach
    fun setUp() {
        manager = AndroidBackupManager(mockk<Context>(relaxed = true), container)
    }

    @Test
    fun `restore accepts legacy backup without organization metadata and clears stale assignments`() = runTest {
        val legacyBackup = backupJson.decodeFromString<BackupData>(
            """{"version":1,"timestamp":1234,"aadharCards":[],"financialAccounts":[],"giftCards":[],"greenCards":[],"identityDocuments":[],"insuranceCards":[],"panCards":[],"passports":[],"rewardCards":[]}"""
        )

        manager.restoreRepositories(legacyBackup)

        coVerify(exactly = 0) { organizationRepository.clear() }
        coVerify(exactly = 1) { organizationRepository.replaceAssignments(emptyList()) }
    }

    @Test
    fun `restore imports only metadata for items in current backup`() = runTest {
        val assignment = OrganizationAssignment("passport", 7, "Travel", listOf("Work"))
        val orphanedAssignment = OrganizationAssignment("passport", 8, "Family", listOf("Personal"))
        val backup = BackupData(
            timestamp = 1234,
            passports = listOf(Passport(id = 7, passportNumber = "P123", countryCode = "US")),
            organizationAssignments = listOf(assignment, orphanedAssignment)
        )

        manager.restoreRepositories(backup)

        coVerify(exactly = 0) { organizationRepository.clear() }
        coVerify(exactly = 1) { organizationRepository.replaceAssignments(listOf(assignment)) }
    }

    @Test
    fun `rewrites restored image paths to current private directory`() {
        val imageDirectory = Files.createTempDirectory("restored-card-images-").toFile()
        try {
            val restoredImage = File(imageDirectory, "passport-front.enc").apply {
                writeBytes(byteArrayOf(1))
            }
            val restoredLegacyImage = File(imageDirectory, "passport-back.jpg.enc").apply {
                writeBytes(byteArrayOf(1))
            }
            val restoredInsuranceImage = File(imageDirectory, "insurance-front.enc").apply {
                writeBytes(byteArrayOf(1))
            }
            val stalePath = File("previous-install/passport-front.enc").absolutePath
            val missingPath = File("previous-install/passport-back.enc").absolutePath
            val backup = BackupData(
                timestamp = 1234,
                passports = listOf(
                    Passport(
                        id = 7,
                        passportNumber = "P123",
                        countryCode = "US",
                        frontImagePath = stalePath,
                        backImagePath = "previous-install/passport-back.jpg"
                    )
                ),
                insuranceCards = listOf(
                    InsuranceCard(
                        providerName = "Provider",
                        type = InsuranceCardType.MEDICAL,
                        policyNumber = "123",
                        policyHolderName = "Holder",
                        frontImagePath = "previous-install/insurance-front.enc"
                    )
                )
            )

            val rewritten = rewriteRestoredImagePaths(backup, imageDirectory)
            val backupWithMissingImage = backup.copy(
                passports = listOf(backup.passports.single().copy(frontImagePath = missingPath))
            )
            val rewrittenMissingImage = rewriteRestoredImagePaths(backupWithMissingImage, imageDirectory)

            assertEquals(restoredImage.absolutePath, rewritten.passports.single().frontImagePath)
            assertEquals(restoredLegacyImage.absolutePath, rewritten.passports.single().backImagePath)
            assertEquals(restoredInsuranceImage.absolutePath, rewritten.insuranceCards.single().frontImagePath)
            assertEquals(missingPath, rewrittenMissingImage.passports.single().frontImagePath)
        } finally {
            imageDirectory.deleteRecursively()
        }
    }

    @Test
    fun `detectRegionalPackIds identifies global-only, India, US, and mixed backups`() {
        val globalOnly = BackupData(
            timestamp = 1234,
            financialAccounts = listOf(
                FinancialAccount(
                    type = AccountType.CREDIT_CARD,
                    institutionName = "Bank",
                    accountName = "Main",
                    holderName = "Holder",
                    number = "4111111111111111"
                )
            ),
            passports = listOf(Passport(passportNumber = "P123", countryCode = "US"))
        )
        val indiaOnly = BackupData(
            timestamp = 1234,
            aadharCards = listOf(
                AadharCard(
                    referenceId = "ref-1",
                    holderName = "Test User",
                    dob = "1990-01-01",
                    gender = "M",
                    address = "123 Street",
                    maskedAadhaarNumber = "XXXX XXXX 1234"
                )
            )
        )
        val usOnly = BackupData(
            timestamp = 1234,
            insuranceCards = listOf(
                InsuranceCard(
                    providerName = "Provider",
                    type = InsuranceCardType.MEDICAL,
                    policyNumber = "123",
                    policyHolderName = "Holder"
                )
            )
        )
        val mixed = indiaOnly.copy(insuranceCards = usOnly.insuranceCards)

        assertEquals(emptySet<String>(), detectRegionalPackIds(globalOnly))
        assertEquals(setOf("in"), detectRegionalPackIds(indiaOnly))
        assertEquals(setOf("us"), detectRegionalPackIds(usOnly))
        assertEquals(setOf("in", "us"), detectRegionalPackIds(mixed))
    }
}
