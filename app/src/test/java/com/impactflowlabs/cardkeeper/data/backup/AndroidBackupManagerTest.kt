package com.impactflowlabs.cardkeeper.data.backup

import android.content.Context
import com.impactflowlabs.cardkeeper.data.entity.AadharCard
import com.impactflowlabs.cardkeeper.data.entity.AccountType
import com.impactflowlabs.cardkeeper.data.entity.FinancialAccount
import com.impactflowlabs.cardkeeper.data.entity.InsuranceCard
import com.impactflowlabs.cardkeeper.data.entity.InsuranceCardType
import com.impactflowlabs.cardkeeper.data.entity.Passport
import com.impactflowlabs.cardkeeper.data.model.BackupData
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.data.model.OrganizationAssignment
import com.impactflowlabs.cardkeeper.data.repository.AadharCardRepository
import com.impactflowlabs.cardkeeper.data.repository.CustomCardRepository
import com.impactflowlabs.cardkeeper.data.repository.DocumentRecordRepository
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
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.file.Files
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import com.impactflowlabs.cardkeeper.util.LegacyDocumentMigrationManager
import com.impactflowlabs.cardkeeper.util.PasswordKdf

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
    private val documentRecordRepository = mockk<DocumentRecordRepository>(relaxed = true) {
        every { observeAll() } returns flowOf(emptyList())
    }
    private val organizationRepository = mockk<OrganizationRepository>(relaxed = true)
    private val legacyDocumentMigrationManager = mockk<LegacyDocumentMigrationManager>(relaxed = true)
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
        every { documentRecordRepository } returns this@AndroidBackupManagerTest.documentRecordRepository
        every { financialRepository } returns this@AndroidBackupManagerTest.financialRepository
        every { giftCardRepository } returns this@AndroidBackupManagerTest.giftCardRepository
        every { greenCardRepository } returns this@AndroidBackupManagerTest.greenCardRepository
        every { identityRepository } returns this@AndroidBackupManagerTest.identityRepository
        every { insuranceCardRepository } returns this@AndroidBackupManagerTest.insuranceCardRepository
        every { legacyDocumentMigrationManager } returns this@AndroidBackupManagerTest.legacyDocumentMigrationManager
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
        coVerify(exactly = 1) { legacyDocumentMigrationManager.performMigration(any()) }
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

    @Test
    fun `hardened v1 backup round-trips and rejects wrong password or tampered ciphertext`() {
        val plain = "synthetic-backup-zip-payload".toByteArray()
        val encrypted = encryptBackupArchiveBytes(plain, "correct horse battery", iterations = 1_000)

        assertTrue(BACKUP_V1_HARDENED_MAGIC.indices.all { encrypted[it] == BACKUP_V1_HARDENED_MAGIC[it] })
        assertArrayEquals(plain, decryptBackupArchiveBytes(encrypted, "correct horse battery"))

        assertThrows<AEADBadTagException> {
            decryptBackupArchiveBytes(encrypted, "wrong horse battery")
        }

        val tampered = encrypted.copyOf().apply { this[lastIndex] = (this[lastIndex].toInt() xor 0xFF).toByte() }
        assertThrows<AEADBadTagException> {
            decryptBackupArchiveBytes(tampered, "correct horse battery")
        }
    }

    @Test
    fun `decryptBackupArchiveBytes preserves backward compatibility with legacy 65536-iteration backups`() {
        val plain = "legacy-v1-payload".toByteArray()
        val salt = PasswordKdf.generateSalt()
        val iv = PasswordKdf.generateIv()
        val key = PasswordKdf.deriveAesKey("Legacy@Pass1", salt, LEGACY_BACKUP_V1_ITERATIONS)
        val cipher = Cipher.getInstance(PasswordKdf.CIPHER_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(PasswordKdf.GCM_TAG_LENGTH_BITS, iv))
        val ciphertext = cipher.doFinal(plain)

        val legacyBytes = ByteArrayOutputStream().use { out ->
            out.write(salt)
            out.write(iv)
            out.write(ciphertext)
            out.toByteArray()
        }

        assertArrayEquals(plain, decryptBackupArchiveBytes(legacyBytes, "Legacy@Pass1"))
    }

    @Test
    fun `decryptBackupArchiveBytes rejects tampered hardened header iterations`() {
        val plain = "payload".toByteArray()
        val encrypted = encryptBackupArchiveBytes(plain, "correct horse battery", iterations = 1_000)
        val mutated = encrypted.copyOf()
        ByteBuffer.wrap(mutated, BACKUP_V1_HARDENED_MAGIC.size, 4).putInt(10)

        assertThrows<IllegalArgumentException> {
            decryptBackupArchiveBytes(mutated, "correct horse battery")
        }
    }

    @Test
    fun `importBackupV2 restores new DocumentRecords, deduplicates existing ids, and rejects wrong password`() = runTest {
        val existing = DocumentRecord(
            id = "uuid-existing",
            qualifiedTypeId = "global:credit_card",
            packId = "global",
            category = "finance",
            displayTitle = "Existing",
            fieldsJson = "{}",
            createdAt = 1L,
            updatedAt = 1L
        )
        val incomingIndia = DocumentRecord(
            id = "uuid-in-new",
            qualifiedTypeId = "in:aadhaar",
            packId = "in",
            category = "identity",
            displayTitle = "New Aadhaar",
            fieldsJson = "{}",
            createdAt = 2L,
            updatedAt = 2L
        )
        every { documentRecordRepository.observeAll() } returns flowOf(listOf(existing))

        val archive = KardsBackupV2Codec.encode(
            records = listOf(existing, incomingIndia),
            selectedPackIds = setOf("global", "in"),
            passphrase = "correct horse battery",
            iterations = 1_000
        )

        val badResult = manager.importBackupV2(archive, "wrong horse battery")
        assertTrue(badResult.isFailure)
        coVerify(exactly = 0) { documentRecordRepository.upsert(any()) }

        val okResult = manager.importBackupV2(archive, "correct horse battery")
        assertTrue(okResult.isSuccess)
        assertEquals(setOf("in"), okResult.getOrNull())
        coVerify(exactly = 1) { documentRecordRepository.upsert(incomingIndia) }
        coVerify(exactly = 0) { documentRecordRepository.upsert(existing) }
    }
}
