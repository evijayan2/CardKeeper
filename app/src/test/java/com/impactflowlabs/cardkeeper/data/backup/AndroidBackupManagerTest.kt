package com.impactflowlabs.cardkeeper.data.backup

import android.content.ContentResolver
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.impactflowlabs.cardkeeper.data.entity.AadharCard
import com.impactflowlabs.cardkeeper.data.entity.AccountType
import com.impactflowlabs.cardkeeper.data.entity.FinancialAccount
import com.impactflowlabs.cardkeeper.data.entity.InsuranceCard
import com.impactflowlabs.cardkeeper.data.entity.InsuranceCardType
import com.impactflowlabs.cardkeeper.data.entity.Passport
import com.impactflowlabs.cardkeeper.data.model.BackupData
import com.impactflowlabs.cardkeeper.data.model.BackupPreferences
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
import com.impactflowlabs.cardkeeper.data.repository.UserPreferencesRepository
import com.impactflowlabs.cardkeeper.di.AppContainer
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import com.impactflowlabs.cardkeeper.util.LegacyDocumentMigrationManager
import com.impactflowlabs.cardkeeper.util.PasswordKdf
import com.impactflowlabs.cardkeeper.util.VaultWriteLock
import com.impactflowlabs.cardkeeper.worker.ExpiryIndexEntry
import com.impactflowlabs.cardkeeper.worker.ExpiryIndexStore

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
    private val organizationRepository = mockk<OrganizationRepository>(relaxed = true) {
        every { allAssignments } returns flowOf(emptyList())
    }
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
    private val userPreferencesRepository = mockk<UserPreferencesRepository>(relaxed = true) {
        coEvery { exportPreferences() } returns BackupPreferences()
    }
    private val vaultWriteLock = VaultWriteLock()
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
        every { userPreferencesRepository } returns this@AndroidBackupManagerTest.userPreferencesRepository
        every { vaultWriteLock } returns this@AndroidBackupManagerTest.vaultWriteLock
    }

    private lateinit var manager: AndroidBackupManager

    @BeforeEach
    fun setUp() {
        coEvery { legacyDocumentMigrationManager.performMigrationLocked(any()) } returns 0
        manager = AndroidBackupManager(mockk<Context>(relaxed = true), container)
    }

    private fun fakePrefsContext(
        imageDirectory: File? = null,
        values: MutableMap<String, String?> = mutableMapOf()
    ): Context {
        val editor = mockk<SharedPreferences.Editor>(relaxed = true)
        every { editor.putString(any(), any()) } answers {
            values[firstArg()] = secondArg()
            editor
        }
        every { editor.remove(any()) } answers {
            values.remove(firstArg<String>())
            editor
        }
        every { editor.apply() } returns Unit
        val prefs = mockk<SharedPreferences>(relaxed = true)
        every { prefs.getString(any(), any()) } answers {
            values[firstArg()] ?: secondArg()
        }
        every { prefs.edit() } returns editor
        val context = mockk<Context>(relaxed = true)
        every { context.applicationContext } returns context
        every { context.getSharedPreferences(any(), any()) } returns prefs
        if (imageDirectory != null) {
            every { context.getDir("card_images", Context.MODE_PRIVATE) } returns imageDirectory
        }
        return context
    }

    private fun statefulRecordRepo(records: MutableMap<String, DocumentRecord>) {
        every { documentRecordRepository.observeAll() } answers { flowOf(records.values.toList()) }
        every { documentRecordRepository.getAll() } answers { records.values.toList() }
        every { documentRecordRepository.deleteById(any()) } answers {
            records.remove(firstArg<String>())
            Unit
        }
        every { documentRecordRepository.upsert(any()) } answers {
            val record = firstArg<DocumentRecord>()
            records[record.id] = record
        }
    }

    private fun v1Zip(backup: BackupData, images: Map<String, ByteArray> = emptyMap()): ByteArray {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        return ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zip ->
                zip.putNextEntry(ZipEntry("data.json"))
                zip.write(json.encodeToString(backup).encodeToByteArray())
                zip.closeEntry()
                images.forEach { (name, bytes) ->
                    zip.putNextEntry(ZipEntry("images/$name"))
                    zip.write(bytes)
                    zip.closeEntry()
                }
            }
            baos.toByteArray()
        }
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
    fun `restore migrates legacy rows and metadata into new-format records`() = runTest {
        val assignment = OrganizationAssignment("passport", 7, "Travel", listOf("Work"))
        val orphanedAssignment = OrganizationAssignment("passport", 8, "Family", listOf("Personal"))
        val backup = BackupData(
            timestamp = 1234,
            passports = listOf(Passport(id = 7, passportNumber = "P123", countryCode = "US")),
            organizationAssignments = listOf(assignment, orphanedAssignment)
        )
        val records = linkedMapOf<String, DocumentRecord>()
        statefulRecordRepo(records)

        manager.restoreRepositories(backup)

        val migrated = records.getValue("migrated:passport:7")
        assertEquals("global:passport", migrated.qualifiedTypeId)
        assertEquals("Travel", migrated.folderName)
        assertEquals(listOf("Work"), Json.decodeFromString<List<String>>(migrated.tagsJson!!))
        assertEquals(1, records.size)
        coVerify(exactly = 1) { organizationRepository.replaceAssignments(emptyList()) }
        coVerify(exactly = 0) { legacyDocumentMigrationManager.performMigrationLocked(any()) }
        coVerify(exactly = 0) { passportRepository.insert(any()) }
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
        val v2Manager = AndroidBackupManager(
            context = fakePrefsContext(),
            container = container,
            enabledPackIdsProvider = { setOf("global", "in") },
            installedPackIdsProvider = { setOf("global", "in", "us") }
        )

        val archive = KardsBackupV2Codec.encode(
            records = listOf(existing, incomingIndia),
            selectedPackIds = setOf("global", "in"),
            passphrase = "correct horse battery",
            iterations = 1_000
        )

        val badResult = v2Manager.importBackupV2(archive, "wrong horse battery")
        assertTrue(badResult.isFailure)
        assertEquals(
            BackupUserFailure.INCORRECT_PASSWORD_OR_CORRUPT,
            (badResult.exceptionOrNull() as BackupUserException).failure
        )
        coVerify(exactly = 0) { documentRecordRepository.upsert(any()) }

        val okResult = v2Manager.importBackupV2(archive, "correct horse battery")
        assertTrue(okResult.isSuccess)
        assertEquals(setOf("in"), okResult.getOrNull())
        coVerify(exactly = 1) { documentRecordRepository.upsert(incomingIndia) }
        coVerify(exactly = 0) { documentRecordRepository.upsert(existing) }
    }

    @Test
    fun `importBackupV2 restores user preferences from archive`() = runTest {
        every { documentRecordRepository.observeAll() } returns flowOf(emptyList())
        val v2Manager = AndroidBackupManager(
            context = fakePrefsContext(),
            container = container,
            enabledPackIdsProvider = { setOf("global") },
            installedPackIdsProvider = { setOf("global") }
        )
        val prefs = BackupPreferences(themeMode = "DARK", dateFormat = "SYSTEM", notificationsEnabled = false)
        val globalRecord = DocumentRecord(
            id = "uuid-global-prefs",
            qualifiedTypeId = "global:credit_card",
            packId = "global",
            category = "finance",
            displayTitle = "Global Card",
            fieldsJson = "{}",
            createdAt = 1L,
            updatedAt = 1L
        )
        val archive = KardsBackupV2Codec.encode(
            records = listOf(globalRecord),
            selectedPackIds = setOf("global"),
            passphrase = "correct horse battery",
            userPreferences = prefs,
            iterations = 1_000
        )

        val result = v2Manager.importBackupV2(archive, "correct horse battery")

        assertTrue(result.isSuccess)
        coVerify(exactly = 1) { userPreferencesRepository.restorePreferences(prefs) }
    }

    @Test
    fun `importBackupV2 keeps local preferences when every region is skipped`() = runTest {
        every { documentRecordRepository.observeAll() } returns flowOf(emptyList())
        val v2Manager = AndroidBackupManager(
            context = fakePrefsContext(),
            container = container,
            enabledPackIdsProvider = { setOf("global") },
            installedPackIdsProvider = { setOf("global") }
        )
        val indiaRecord = DocumentRecord(
            id = "uuid-in-skipped",
            qualifiedTypeId = "in:aadhaar",
            packId = "in",
            category = "identity",
            displayTitle = "Skipped Aadhaar",
            fieldsJson = "{}",
            createdAt = 1L,
            updatedAt = 1L
        )
        val archive = KardsBackupV2Codec.encode(
            records = listOf(indiaRecord),
            selectedPackIds = setOf("in"),
            passphrase = "correct horse battery",
            userPreferences = BackupPreferences(themeMode = "DARK"),
            iterations = 1_000
        )

        val result = v2Manager.importBackupV2(archive, "correct horse battery")

        assertTrue(result.isSuccess)
        coVerify(exactly = 0) { documentRecordRepository.upsert(any()) }
        coVerify(exactly = 0) { userPreferencesRepository.restorePreferences(any()) }
    }

    @Test
    fun `rewriteRestoredImagePaths updates passport extra pages and dynamic documentRecord images`() {
        val imageDirectory = Files.createTempDirectory("restored-dynamic-images-").toFile()
        try {
            val visaPage = File(imageDirectory, "visa_1.enc").apply { writeBytes(byteArrayOf(1)) }
            val frontImg = File(imageDirectory, "doc_front.enc").apply { writeBytes(byteArrayOf(1)) }
            val extraImg = File(imageDirectory, "doc_extra.enc").apply { writeBytes(byteArrayOf(1)) }
            val backup = BackupData(
                timestamp = 1234,
                passports = listOf(
                    Passport(
                        id = 1,
                        passportNumber = "P123",
                        countryCode = "US",
                        extraImagePaths = listOf("/old/visa_1.enc")
                    )
                ),
                documentRecords = listOf(
                    DocumentRecord(
                        id = "doc:1",
                        qualifiedTypeId = "in:voter_id",
                        packId = "in",
                        category = "identity",
                        displayTitle = "Voter ID",
                        fieldsJson = "{}",
                        frontImageRef = "/old/doc_front.enc",
                        extraImageRefsJson = DocumentRecord.encodeExtraImageRefs(listOf("/old/doc_extra.enc")),
                        createdAt = 1L,
                        updatedAt = 1L
                    )
                )
            )

            val rewritten = rewriteRestoredImagePaths(backup, imageDirectory)

            assertEquals(listOf(visaPage.absolutePath), rewritten.passports.single().extraImagePaths)
            assertEquals(frontImg.absolutePath, rewritten.documentRecords.single().frontImageRef)
            assertEquals(listOf(extraImg.absolutePath), rewritten.documentRecords.single().extraImageRefs())
            assertEquals(setOf("in"), detectRegionalPackIds(rewritten))
        } finally {
            imageDirectory.deleteRecursively()
        }
    }

    @Test
    fun `restoreRepositories upserts dynamic documentRecords without legacy migration`() = runTest {
        val dynamic = DocumentRecord(
            id = "doc:voter-1",
            qualifiedTypeId = "in:voter_id",
            packId = "in",
            category = "identity",
            displayTitle = "Voter ID",
            fieldsJson = "{}",
            createdAt = 10L,
            updatedAt = 20L
        )
        val backup = BackupData(
            timestamp = 1234,
            documentRecords = listOf(dynamic)
        )

        manager.restoreRepositories(backup)

        coVerify(exactly = 0) { legacyDocumentMigrationManager.performMigrationLocked(any()) }
        coVerify(exactly = 1) { documentRecordRepository.upsert(dynamic) }
    }

    @Test
    fun `restore clears stale dynamic document records and expiry index before restoring backup`() = runTest {
        val staleRecord = DocumentRecord(
            id = "doc:stale",
            qualifiedTypeId = "in:voter_id",
            packId = "in",
            category = "identity",
            displayTitle = "Stale",
            fieldsJson = "{}",
            expiryEpochMs = 1_900_000_000_000L,
            createdAt = 1L,
            updatedAt = 1L
        )
        every { documentRecordRepository.observeAll() } returns flowOf(listOf(staleRecord))

        val editor = mockk<SharedPreferences.Editor>(relaxed = true)
        every { editor.remove(any()) } returns editor
        every { editor.apply() } returns Unit
        val prefs = mockk<SharedPreferences>(relaxed = true)
        every { prefs.edit() } returns editor
        every { prefs.getString(any(), any()) } returns null
        val restoreContext = mockk<Context>(relaxed = true)
        every { restoreContext.applicationContext } returns restoreContext
        every { restoreContext.getSharedPreferences(any(), any()) } returns prefs
        val restoreManager = AndroidBackupManager(restoreContext, container)

        val restored = DocumentRecord(
            id = "doc:restored",
            qualifiedTypeId = "in:voter_id",
            packId = "in",
            category = "identity",
            displayTitle = "Restored",
            fieldsJson = "{}",
            createdAt = 2L,
            updatedAt = 2L
        )
        restoreManager.restoreRepositories(
            BackupData(timestamp = 1234, documentRecords = listOf(restored))
        )

        verify(exactly = 1) { documentRecordRepository.deleteById(staleRecord.id) }
        verify(exactly = 1) { editor.remove("entries_json") }
        verify(exactly = 1) { documentRecordRepository.upsert(restored) }
        coVerify(exactly = 0) { legacyDocumentMigrationManager.performMigrationLocked(any()) }
    }

    @Test
    fun `backup record filtering excludes derived legacy mirrors`() {
        val dynamic = DocumentRecord(
            id = "doc:direct-1",
            qualifiedTypeId = "in:voter_id",
            packId = "in",
            category = "identity",
            displayTitle = "Dynamic",
            fieldsJson = "{}",
            createdAt = 1L,
            updatedAt = 1L
        )
        val legacyMirror = dynamic.copy(id = "legacy:identity:7")

        assertTrue(manager.isStandaloneBackupRecord(dynamic))
        assertTrue(!manager.isStandaloneBackupRecord(legacyMirror))
    }

    @Test
    fun `exportData fails when a referenced document image is missing`() = runTest {
        val dynamic = DocumentRecord(
            id = "doc:missing-image",
            qualifiedTypeId = "in:voter_id",
            packId = "in",
            category = "identity",
            displayTitle = "Missing Image",
            fieldsJson = "{}",
            frontImageRef = "/nonexistent/missing-image.enc",
            createdAt = 1L,
            updatedAt = 1L
        )
        every { documentRecordRepository.observeAll() } returns flowOf(listOf(dynamic))

        val result = manager.exportData("correct horse battery", mockk(relaxed = true))

        assertTrue(result.isFailure)
    }

    @Test
    fun `decryptDocumentRecordImages fails on missing, duplicate, and undecryptable images`() {
        val tempRoot = Files.createTempDirectory("backup-image-strict-").toFile()
        val dirA = File(tempRoot, "a").apply { mkdirs() }
        val dirB = File(tempRoot, "b").apply { mkdirs() }
        val emptyDir = File(tempRoot, "empty").apply { mkdirs() }
        try {
            val fileA = File(dirA, "same.enc").apply { writeBytes(ByteArray(32) { 1 }) }
            val fileB = File(dirB, "same.enc").apply { writeBytes(ByteArray(32) { 2 }) }
            val strictContext = mockk<Context>(relaxed = true)
            every { strictContext.getDir("card_images", Context.MODE_PRIVATE) } returns emptyDir
            val strictManager = AndroidBackupManager(strictContext, container)
            fun record(front: String? = null, back: String? = null) = DocumentRecord(
                id = "doc:image-check",
                qualifiedTypeId = "in:voter_id",
                packId = "in",
                category = "identity",
                displayTitle = "Voter",
                fieldsJson = "{}",
                frontImageRef = front,
                backImageRef = back,
                createdAt = 1L,
                updatedAt = 1L
            )

            assertThrows<BackupUserException> {
                strictManager.decryptDocumentRecordImages(
                    listOf(record(front = "/nonexistent/missing.enc"))
                )
            }
            assertThrows<BackupUserException> {
                strictManager.decryptDocumentRecordImages(
                    listOf(record(front = fileA.absolutePath, back = fileB.absolutePath))
                )
            }
            assertThrows<BackupUserException> {
                strictManager.decryptDocumentRecordImages(
                    listOf(record(front = fileA.absolutePath))
                )
            }
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `detectRegionalPackIds rejects unknown documentRecord pack IDs`() {
        val unknown = BackupData(
            timestamp = 1,
            documentRecords = listOf(
                DocumentRecord(
                    id = "doc:de",
                    qualifiedTypeId = "de:personalausweis",
                    packId = "de",
                    category = "identity",
                    displayTitle = "ID",
                    fieldsJson = "{}",
                    createdAt = 1L,
                    updatedAt = 1L
                )
            )
        )
        val rejected = assertThrows<BackupUserException> { detectRegionalPackIds(unknown) }
        assertEquals(BackupUserFailure.UNKNOWN_REGION_PACK, rejected.failure)
        assertThrows<BackupUserException> { detectRegionalPackIds(unknown, setOf("global", "in")) }
    }

    @Test
    fun `stageRestoredImages uses collision-safe names and cleans up staged files on failure`() {
        val root = Files.createTempDirectory("staged-images-").toFile()
        try {
            val existing = File(root, "photo.enc").apply { writeBytes("keep".toByteArray()) }
            val staged = stageRestoredImages(
                images = mapOf(
                    "photo.jpg" to byteArrayOf(1),
                    "photo.png" to byteArrayOf(2)
                ),
                entryNames = setOf("photo.jpg", "photo.png"),
                imageDirectory = root,
                writeEncrypted = { bytes, dest -> dest.writeBytes(bytes) }
            )

            assertEquals("keep", existing.readText())
            assertEquals(2, staged.createdFiles.size)
            assertEquals(2, staged.createdFiles.map { it.absolutePath }.toSet().size)
            val bytesWritten = staged.createdFiles.map { it.readBytes().single() }.toSet()
            assertEquals(setOf<Byte>(1, 2), bytesWritten)

            val failingDir = File(root, "fail").apply { mkdirs() }
            var calls = 0
            assertThrows<IllegalStateException> {
                stageRestoredImages(
                    images = mapOf(
                        "a.jpg" to byteArrayOf(3),
                        "b.jpg" to byteArrayOf(4)
                    ),
                    entryNames = setOf("a.jpg", "b.jpg"),
                    imageDirectory = failingDir,
                    writeEncrypted = { bytes, dest ->
                        if (calls++ == 1) throw IllegalStateException("disk full")
                        dest.writeBytes(bytes)
                    }
                )
            }
            assertTrue(failingDir.listFiles().orEmpty().isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `decodeV1ZipPayload and readLimitedBytes enforce archive limits and reject duplicates`() {
        val dataJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }
            .encodeToString(BackupData(timestamp = 1))
            .encodeToByteArray()
        val valid = buildRawStoredZip(
            listOf(
                "data.json" to dataJson,
                "images/front.jpg" to ByteArray(64) { 1 }
            )
        )
        assertEquals(setOf("front.jpg"), decodeV1ZipPayload(valid).images.keys)

        val oversizedEntry = assertThrows<BackupUserException> {
            decodeV1ZipPayload(valid, maxEntryBytes = 63)
        }
        assertEquals(BackupUserFailure.METADATA_TOO_LARGE, oversizedEntry.failure)
        assertThrows<IllegalArgumentException> {
            decodeV1ZipPayload(valid, maxImageCount = 0)
        }
        assertThrows<IllegalArgumentException> {
            decodeV1ZipPayload(
                buildRawStoredZip(
                    listOf(
                        "data.json" to dataJson,
                        "images/front.jpg" to byteArrayOf(1),
                        "images/front.jpg" to byteArrayOf(2)
                    )
                )
            )
        }
        assertThrows<IllegalArgumentException> {
            decodeV1ZipPayload(
                buildRawStoredZip(
                    listOf(
                        "data.json" to dataJson,
                        "data.json" to dataJson
                    )
                )
            )
        }
        assertThrows<IllegalArgumentException> {
            decodeV1ZipPayload(
                buildRawStoredZip(
                    listOf(
                        "data.json" to dataJson,
                        "images/../evil.jpg" to byteArrayOf(1)
                    )
                )
            )
        }
        assertEquals(10, readLimitedBytes(ByteArrayInputStream(ByteArray(10)), 10).size)
        val oversizedArchive = assertThrows<BackupUserException> {
            readLimitedBytes(ByteArrayInputStream(ByteArray(11)), 10)
        }
        assertEquals(BackupUserFailure.ARCHIVE_TOO_LARGE, oversizedArchive.failure)
    }

    @Test
    fun `vault write lock serializes export and restore instead of allowing interleaving`() = runBlocking {
        val observeStarted = CompletableDeferred<Unit>()
        val releaseExport = CompletableDeferred<Unit>()
        val observeCalls = AtomicInteger(0)
        every { documentRecordRepository.observeAll() } answers {
            if (observeCalls.getAndIncrement() == 0) {
                flow {
                    observeStarted.complete(Unit)
                    releaseExport.await()
                    emit(emptyList<DocumentRecord>())
                }
            } else {
                flowOf(emptyList())
            }
        }
        val restoreEntered = CompletableDeferred<Unit>()
        coEvery { organizationRepository.replaceAssignments(any()) } answers {
            restoreEntered.complete(Unit)
        }
        val localContext = fakePrefsContext()
        val resolver = mockk<ContentResolver>(relaxed = true)
        every { localContext.contentResolver } returns resolver
        val resolverOutputStream = ByteArrayOutputStream()
        every { resolver.openOutputStream(any()) } answers { resolverOutputStream }
        val concurrentManager = AndroidBackupManager(localContext, container)

        val exportResult = CompletableDeferred<Result<Unit>>()
        val exportJob = launch(Dispatchers.Default) {
            exportResult.complete(concurrentManager.exportData("correct horse battery", mockk(relaxed = true)))
        }
        withTimeoutOrNull(2_000) { observeStarted.await() }
            ?: error("Export never started reading the vault")

        val restoreJob = launch(Dispatchers.Default) {
            concurrentManager.restoreRepositories(BackupData(timestamp = 1))
        }
        val enteredWhileExportHeld = withTimeoutOrNull(250) { restoreEntered.await() }
        assertTrue(enteredWhileExportHeld == null)
        releaseExport.complete(Unit)
        exportJob.join()
        assertTrue(exportResult.await().isSuccess)
        withTimeoutOrNull(2_000) { restoreEntered.await() }
            ?: error("Restore never acquired the lock after export finished")
        restoreJob.join()
    }

    @Test
    fun `importBackupV2 imports only enabled packs and writes only referenced images collision-safely`() = runTest {
        val imageDir = Files.createTempDirectory("v2-import-images-").toFile()
        try {
            val existingFile = File(imageDir, "photo.enc").apply { writeBytes("keep".toByteArray()) }
            val records = linkedMapOf<String, DocumentRecord>()
            statefulRecordRepo(records)
            val globalRecord = DocumentRecord(
                id = "uuid-global-image",
                qualifiedTypeId = "global:credit_card",
                packId = "global",
                category = "finance",
                displayTitle = "Card",
                fieldsJson = "{}",
                frontImageRef = "/old/photo.enc",
                createdAt = 1L,
                updatedAt = 1L
            )
            val disabledIndiaRecord = DocumentRecord(
                id = "uuid-in-disabled",
                qualifiedTypeId = "in:aadhaar",
                packId = "in",
                category = "identity",
                displayTitle = "Aadhaar",
                fieldsJson = "{}",
                frontImageRef = "/old/india.enc",
                createdAt = 2L,
                updatedAt = 2L
            )
            val archive = KardsBackupV2Codec.encode(
                records = listOf(globalRecord, disabledIndiaRecord),
                selectedPackIds = setOf("global", "in"),
                passphrase = "correct horse battery",
                images = mapOf(
                    "photo.jpg" to byteArrayOf(9),
                    "india.jpg" to byteArrayOf(8)
                ),
                iterations = 1_000
            )
            val writeCount = AtomicInteger(0)
            val managerWithWriter = AndroidBackupManager(
                context = fakePrefsContext(imageDir),
                container = container,
                enabledPackIdsProvider = { setOf("global") },
                installedPackIdsProvider = { setOf("global", "in", "us") },
                imageWriteEncrypted = { bytes, dest ->
                    writeCount.incrementAndGet()
                    dest.writeBytes(bytes)
                }
            )

            val result = managerWithWriter.importBackupV2(archive, "correct horse battery")

            assertTrue(result.isSuccess)
            assertEquals(emptySet<String>(), result.getOrNull())
            assertEquals(1, writeCount.get())
            assertEquals(setOf("uuid-global-image"), records.keys)
            assertEquals("keep", existingFile.readText())
            val newRef = records.getValue("uuid-global-image").frontImageRef!!
            assertTrue(newRef != existingFile.absolutePath)
            assertTrue(File(newRef).isFile)
            assertEquals(listOf<Byte>(9), File(newRef).readBytes().toList())
            assertEquals(2, imageDir.listFiles().orEmpty().size)
        } finally {
            imageDir.deleteRecursively()
        }
    }

    @Test
    fun `importBackupV2 rolls back inserted records, expiry entries, and staged images on failure`() = runTest {
        val imageDir = Files.createTempDirectory("v2-rollback-images-").toFile()
        try {
            val records = linkedMapOf<String, DocumentRecord>()
            statefulRecordRepo(records)
            every { documentRecordRepository.upsert(any()) } answers {
                val record = firstArg<DocumentRecord>()
                if (record.id == "uuid-second") throw IllegalStateException("insert failed")
                records[record.id] = record
            }
            val context = fakePrefsContext(imageDir)
            val originalExpiry = ExpiryIndexEntry(
                documentId = "doc:existing",
                packId = "global",
                displayLabel = "Passport",
                expiryEpochMs = 1_900_000_000_000L
            )
            ExpiryIndexStore(context).upsert(originalExpiry)
            val first = DocumentRecord(
                id = "uuid-first",
                qualifiedTypeId = "global:credit_card",
                packId = "global",
                category = "finance",
                displayTitle = "First",
                fieldsJson = "{}",
                expiryEpochMs = 1_800_000_000_000L,
                frontImageRef = "/old/first.enc",
                createdAt = 1L,
                updatedAt = 1L
            )
            val second = first.copy(
                id = "uuid-second",
                displayTitle = "Second",
                frontImageRef = "/old/second.enc",
                createdAt = 2L,
                updatedAt = 2L
            )
            val archive = KardsBackupV2Codec.encode(
                records = listOf(first, second),
                selectedPackIds = setOf("global"),
                passphrase = "correct horse battery",
                images = mapOf(
                    "first.jpg" to byteArrayOf(1),
                    "second.jpg" to byteArrayOf(2)
                ),
                iterations = 1_000
            )
            val managerWithWriter = AndroidBackupManager(
                context = context,
                container = container,
                enabledPackIdsProvider = { setOf("global") },
                installedPackIdsProvider = { setOf("global", "in", "us") },
                imageWriteEncrypted = { bytes, dest -> dest.writeBytes(bytes) }
            )

            val result = managerWithWriter.importBackupV2(archive, "correct horse battery")

            assertTrue(result.isFailure)
            assertTrue(records.isEmpty())
            assertTrue(imageDir.listFiles().orEmpty().isEmpty())
            assertEquals(listOf(originalExpiry), ExpiryIndexStore(context).getAll())
        } finally {
            imageDir.deleteRecursively()
        }
    }

    @Test
    fun `restoreRepositories rolls back vault snapshot when restore fails`() {
        val records = linkedMapOf<String, DocumentRecord>()
        val stale = DocumentRecord(
            id = "doc:stale",
            qualifiedTypeId = "in:voter_id",
            packId = "in",
            category = "identity",
            displayTitle = "Stale",
            fieldsJson = "{}",
            createdAt = 1L,
            updatedAt = 1L
        )
        records[stale.id] = stale
        statefulRecordRepo(records)
        every { documentRecordRepository.upsert(any()) } answers {
            val record = firstArg<DocumentRecord>()
            if (record.id == "doc:incoming") throw IllegalStateException("restore failed")
            records[record.id] = record
        }
        val failingManager = AndroidBackupManager(fakePrefsContext(), container)
        val incoming = stale.copy(id = "doc:incoming", displayTitle = "Incoming")

        runBlocking {
            assertThrows<IllegalStateException> {
                failingManager.restoreRepositories(
                    BackupData(timestamp = 1, documentRecords = listOf(incoming))
                )
            }
        }

        assertEquals(mapOf(stale.id to stale), records)
    }

    @Test
    fun `importData stages v1 restore and rolls back database, expiry, and images on failure`() = runTest {
        val imageDir = Files.createTempDirectory("v1-rollback-images-").toFile()
        try {
            val records = linkedMapOf<String, DocumentRecord>()
            val stale = DocumentRecord(
                id = "doc:stale",
                qualifiedTypeId = "in:voter_id",
                packId = "in",
                category = "identity",
                displayTitle = "Stale",
                fieldsJson = "{}",
                createdAt = 1L,
                updatedAt = 1L
            )
            records[stale.id] = stale
            statefulRecordRepo(records)
            every { documentRecordRepository.upsert(any()) } answers {
                val record = firstArg<DocumentRecord>()
                if (record.id == "doc:restored") throw IllegalStateException("restore failed")
                records[record.id] = record
            }
            val context = fakePrefsContext(imageDir)
            val originalExpiry = ExpiryIndexEntry(
                documentId = stale.id,
                packId = "in",
                displayLabel = "Voter Id",
                expiryEpochMs = 1_900_000_000_000L
            )
            ExpiryIndexStore(context).upsert(originalExpiry)
            val restored = DocumentRecord(
                id = "doc:restored",
                qualifiedTypeId = "in:voter_id",
                packId = "in",
                category = "identity",
                displayTitle = "Restored",
                fieldsJson = "{}",
                frontImageRef = "/old/restored.enc",
                createdAt = 2L,
                updatedAt = 2L
            )
            val backup = BackupData(timestamp = 1, documentRecords = listOf(restored))
            val encrypted = encryptBackupArchiveBytes(
                v1Zip(backup, mapOf("restored.jpg" to byteArrayOf(7))),
                "correct horse battery",
                iterations = 1_000
            )
            val resolver = mockk<ContentResolver>(relaxed = true)
            every { resolver.openInputStream(any()) } answers { ByteArrayInputStream(encrypted) }
            every { context.contentResolver } returns resolver
            val managerWithWriter = AndroidBackupManager(
                context = context,
                container = container,
                enabledPackIdsProvider = { setOf("global", "in", "us") },
                installedPackIdsProvider = { setOf("global", "in", "us") },
                imageWriteEncrypted = { bytes, dest -> dest.writeBytes(bytes) }
            )

            val result = managerWithWriter.importData(
                "correct horse battery",
                mockk<Uri>(relaxed = true)
            )

            assertTrue(result.isFailure)
            assertEquals(mapOf(stale.id to stale), records)
            assertTrue(imageDir.listFiles().orEmpty().isEmpty())
            assertEquals(listOf(originalExpiry), ExpiryIndexStore(context).getAll())
        } finally {
            imageDir.deleteRecursively()
        }
    }

    @Test
    fun `importData drops legacy mirror IDs and rejects unknown region packs before mutation`() = runTest {
        val imageDir = Files.createTempDirectory("v1-sanitize-images-").toFile()
        try {
            val records = linkedMapOf<String, DocumentRecord>()
            statefulRecordRepo(records)
            val legacyRecord = DocumentRecord(
                id = "legacy:identity:7",
                qualifiedTypeId = "custom:card",
                packId = "global",
                category = "identity",
                displayTitle = "Legacy",
                fieldsJson = "{}",
                createdAt = 1L,
                updatedAt = 1L
            )
            val valid = DocumentRecord(
                id = "doc:valid",
                qualifiedTypeId = "in:voter_id",
                packId = "in",
                category = "identity",
                displayTitle = "Voter",
                fieldsJson = "{}",
                createdAt = 2L,
                updatedAt = 2L
            )
            val context = fakePrefsContext(imageDir)
            val resolver = mockk<ContentResolver>(relaxed = true)
            every { context.contentResolver } returns resolver
            val validArchive = encryptBackupArchiveBytes(
                v1Zip(BackupData(timestamp = 1, documentRecords = listOf(legacyRecord, valid))),
                "correct horse battery",
                iterations = 1_000
            )
            every { resolver.openInputStream(any()) } returns ByteArrayInputStream(validArchive)
            val managerWithWriter = AndroidBackupManager(
                context = context,
                container = container,
                enabledPackIdsProvider = { setOf("global", "in", "us") },
                installedPackIdsProvider = { setOf("global", "in", "us") }
            )

            val success = managerWithWriter.importData(
                "correct horse battery",
                mockk<Uri>(relaxed = true)
            )

            assertTrue(success.isSuccess)
            assertEquals(setOf("in"), success.getOrNull())
            assertEquals(setOf(valid.id), records.keys)
            assertEquals(valid, records.getValue(valid.id))

            records.clear()
            val unknown = valid.copy(
                id = "doc:unknown",
                qualifiedTypeId = "de:personalausweis",
                packId = "de"
            )
            val unknownArchive = encryptBackupArchiveBytes(
                v1Zip(BackupData(timestamp = 1, documentRecords = listOf(unknown))),
                "correct horse battery",
                iterations = 1_000
            )
            every { resolver.openInputStream(any()) } returns ByteArrayInputStream(unknownArchive)

            val rejected = managerWithWriter.importData(
                "correct horse battery",
                mockk<Uri>(relaxed = true)
            )

            assertTrue(rejected.isFailure)
            assertTrue(records.isEmpty())
        } finally {
            imageDir.deleteRecursively()
        }
    }

    @Test
    fun `importBackupV2 does not adopt existing local image when archive omits the image entry`() = runTest {
        val imageDir = Files.createTempDirectory("v2-no-adopt-images-").toFile()
        try {
            val unrelatedLocal = File(imageDir, "secret.enc").apply { writeBytes("local-only".toByteArray()) }
            val records = linkedMapOf<String, DocumentRecord>()
            statefulRecordRepo(records)
            val incoming = DocumentRecord(
                id = "uuid-missing-archive-img",
                qualifiedTypeId = "global:credit_card",
                packId = "global",
                category = "finance",
                displayTitle = "Card",
                fieldsJson = "{}",
                frontImageRef = "/old/secret.enc",
                createdAt = 1L,
                updatedAt = 1L
            )
            val archive = KardsBackupV2Codec.encode(
                records = listOf(incoming),
                selectedPackIds = setOf("global"),
                passphrase = "correct horse battery",
                images = emptyMap(),
                iterations = 1_000
            )
            val managerWithWriter = AndroidBackupManager(
                context = fakePrefsContext(imageDir),
                container = container,
                enabledPackIdsProvider = { setOf("global") },
                installedPackIdsProvider = { setOf("global", "in", "us") }
            )

            val result = managerWithWriter.importBackupV2(archive, "correct horse battery")

            assertTrue(result.isSuccess)
            val stored = records.getValue(incoming.id)
            assertEquals("/old/secret.enc", stored.frontImageRef)
            assertTrue(stored.frontImageRef != unrelatedLocal.absolutePath)
            assertEquals("local-only", unrelatedLocal.readText())
        } finally {
            imageDir.deleteRecursively()
        }
    }

    @Test
    fun `importData rebuilds expiry index entries for restored records with expiry dates`() = runTest {
        val imageDir = Files.createTempDirectory("v1-expiry-rebuild-").toFile()
        try {
            val records = linkedMapOf<String, DocumentRecord>()
            statefulRecordRepo(records)
            val context = fakePrefsContext(imageDir)
            val expiring = DocumentRecord(
                id = "doc:expiring",
                qualifiedTypeId = "in:driving_license",
                packId = "in",
                category = "identity",
                displayTitle = "DL",
                fieldsJson = "{}",
                expiryEpochMs = 1_900_000_000_000L,
                createdAt = 1L,
                updatedAt = 1L
            )
            val encrypted = encryptBackupArchiveBytes(
                v1Zip(BackupData(timestamp = 1, documentRecords = listOf(expiring))),
                "correct horse battery",
                iterations = 1_000
            )
            val resolver = mockk<ContentResolver>(relaxed = true)
            every { resolver.openInputStream(any()) } returns ByteArrayInputStream(encrypted)
            every { context.contentResolver } returns resolver
            val managerWithWriter = AndroidBackupManager(
                context = context,
                container = container,
                enabledPackIdsProvider = { setOf("global", "in", "us") },
                installedPackIdsProvider = { setOf("global", "in", "us") }
            )

            val result = managerWithWriter.importData(
                "correct horse battery",
                mockk<Uri>(relaxed = true)
            )

            assertTrue(result.isSuccess)
            val entries = ExpiryIndexStore(context).getAll()
            assertEquals(1, entries.size)
            assertEquals(expiring.id, entries.single().documentId)
            assertEquals(1_900_000_000_000L, entries.single().expiryEpochMs)
        } finally {
            imageDir.deleteRecursively()
        }
    }

    @Test
    fun `exportData and importData round-trip user preferences including reminder days`() = runTest {
        val imageDir = Files.createTempDirectory("v1-prefs-roundtrip-").toFile()
        try {
            var currentPrefs = BackupPreferences(
                themeMode = "DARK",
                dateFormat = "CUSTOM",
                notificationsEnabled = true,
                reminder1Days = 20,
                reminder2Days = 10,
                reminder3Days = 2,
                autoLockTimeout = 5
            )
            coEvery { userPreferencesRepository.exportPreferences() } answers { currentPrefs }
            coEvery { userPreferencesRepository.restorePreferences(any()) } answers {
                currentPrefs = firstArg()
            }

            val exportedBuffer = ByteArrayOutputStream()
            val context = fakePrefsContext(imageDir)
            val resolver = mockk<ContentResolver>(relaxed = true)
            every { resolver.openOutputStream(any()) } returns exportedBuffer
            every { resolver.openInputStream(any()) } answers {
                ByteArrayInputStream(exportedBuffer.toByteArray())
            }
            every { context.contentResolver } returns resolver
            val prefsManager = AndroidBackupManager(
                context = context,
                container = container,
                enabledPackIdsProvider = { setOf("global") },
                installedPackIdsProvider = { setOf("global") }
            )

            val exportResult = prefsManager.exportData("correct horse battery", mockk<Uri>(relaxed = true))
            assertTrue(exportResult.isSuccess)

            // User changes 1st reminder from 20 -> 30 after taking the backup.
            currentPrefs = currentPrefs.copy(reminder1Days = 30, themeMode = "LIGHT")

            val importResult = prefsManager.importData("correct horse battery", mockk<Uri>(relaxed = true))
            assertTrue(importResult.isSuccess)
            assertEquals(20, currentPrefs.reminder1Days)
            assertEquals(10, currentPrefs.reminder2Days)
            assertEquals(2, currentPrefs.reminder3Days)
            assertEquals("DARK", currentPrefs.themeMode)
            assertEquals("CUSTOM", currentPrefs.dateFormat)
            assertEquals(5, currentPrefs.autoLockTimeout)
        } finally {
            imageDir.deleteRecursively()
        }
    }

    @Test
    fun `importData preserves current preferences when legacy backup omits userPreferences`() = runTest {
        val imageDir = Files.createTempDirectory("v1-prefs-legacy-").toFile()
        try {
            val encrypted = encryptBackupArchiveBytes(
                v1Zip(BackupData(timestamp = 1, userPreferences = null)),
                "correct horse battery",
                iterations = 1_000
            )
            val context = fakePrefsContext(imageDir)
            val resolver = mockk<ContentResolver>(relaxed = true)
            every { resolver.openInputStream(any()) } returns ByteArrayInputStream(encrypted)
            every { context.contentResolver } returns resolver
            val prefsManager = AndroidBackupManager(
                context = context,
                container = container,
                enabledPackIdsProvider = { setOf("global") },
                installedPackIdsProvider = { setOf("global") }
            )

            val result = prefsManager.importData("correct horse battery", mockk<Uri>(relaxed = true))

            assertTrue(result.isSuccess)
            coVerify(exactly = 0) { userPreferencesRepository.restorePreferences(any()) }
        } finally {
            imageDir.deleteRecursively()
        }
    }

    @Test
    fun `importData rolls back user preferences when restore throws midway`() = runTest {
        val imageDir = Files.createTempDirectory("v1-prefs-rollback-").toFile()
        try {
            val originalPrefs = BackupPreferences(
                themeMode = "SYSTEM",
                dateFormat = "DEFAULT",
                notificationsEnabled = true,
                reminder1Days = 30,
                reminder2Days = 11,
                reminder3Days = 1,
                autoLockTimeout = 1
            )
            val backupPrefs = originalPrefs.copy(reminder1Days = 20)
            var currentPrefs = originalPrefs
            coEvery { userPreferencesRepository.exportPreferences() } answers { currentPrefs }
            coEvery { userPreferencesRepository.restorePreferences(any()) } answers {
                val incoming = firstArg<BackupPreferences>()
                if (incoming.reminder1Days == 20) {
                    currentPrefs = incoming
                    throw IllegalStateException("Simulated preferences write failure")
                }
                currentPrefs = incoming
            }

            val encrypted = encryptBackupArchiveBytes(
                v1Zip(BackupData(timestamp = 1, userPreferences = backupPrefs)),
                "correct horse battery",
                iterations = 1_000
            )
            val context = fakePrefsContext(imageDir)
            val resolver = mockk<ContentResolver>(relaxed = true)
            every { resolver.openInputStream(any()) } returns ByteArrayInputStream(encrypted)
            every { context.contentResolver } returns resolver
            val prefsManager = AndroidBackupManager(
                context = context,
                container = container,
                enabledPackIdsProvider = { setOf("global") },
                installedPackIdsProvider = { setOf("global") }
            )

            val result = prefsManager.importData("correct horse battery", mockk<Uri>(relaxed = true))

            assertTrue(result.isFailure)
            assertEquals(30, currentPrefs.reminder1Days)
        } finally {
            imageDir.deleteRecursively()
        }
    }

    @Test
    fun `importData rejects v1 record with mismatched schemaSnapshotJson category`() = runTest {
        val imageDir = Files.createTempDirectory("v1-snapshot-invalid-").toFile()
        try {
            val records = linkedMapOf<String, DocumentRecord>()
            statefulRecordRepo(records)
            val badRecord = DocumentRecord(
                id = "doc:bad-cat",
                qualifiedTypeId = "in:voter_id",
                packId = "in",
                category = "finance",
                displayTitle = "Voter ID",
                fieldsJson = "{}",
                schemaSnapshotJson = """{"typeId":"voter_id","category":"identity","displayName":"Voter ID","fields":[{"key":"epic","label":"EPIC"}]}""",
                createdAt = 1L,
                updatedAt = 1L
            )
            val encrypted = encryptBackupArchiveBytes(
                v1Zip(BackupData(timestamp = 1, documentRecords = listOf(badRecord))),
                "correct horse battery",
                iterations = 1_000
            )
            val context = fakePrefsContext(imageDir)
            val resolver = mockk<ContentResolver>(relaxed = true)
            every { resolver.openInputStream(any()) } returns ByteArrayInputStream(encrypted)
            every { context.contentResolver } returns resolver
            val validatorManager = AndroidBackupManager(
                context = context,
                container = container,
                enabledPackIdsProvider = { setOf("global", "in") },
                installedPackIdsProvider = { setOf("global", "in") }
            )

            val result = validatorManager.importData("correct horse battery", mockk<Uri>(relaxed = true))

            assertTrue(result.isFailure)
            assertTrue(records.isEmpty())
        } finally {
            imageDir.deleteRecursively()
        }
    }

    @Test
    fun `importData rejects v1 record with non-object fieldsJson`() = runTest {
        val imageDir = Files.createTempDirectory("v1-fields-invalid-").toFile()
        try {
            val records = linkedMapOf<String, DocumentRecord>()
            statefulRecordRepo(records)
            val badRecord = DocumentRecord(
                id = "doc:bad-fields",
                qualifiedTypeId = "global:passport",
                packId = "global",
                category = "travel",
                displayTitle = "Passport",
                fieldsJson = """["not","an","object"]""",
                createdAt = 1L,
                updatedAt = 1L
            )
            val encrypted = encryptBackupArchiveBytes(
                v1Zip(BackupData(timestamp = 1, documentRecords = listOf(badRecord))),
                "correct horse battery",
                iterations = 1_000
            )
            val context = fakePrefsContext(imageDir)
            val resolver = mockk<ContentResolver>(relaxed = true)
            every { resolver.openInputStream(any()) } returns ByteArrayInputStream(encrypted)
            every { context.contentResolver } returns resolver
            val validatorManager = AndroidBackupManager(
                context = context,
                container = container,
                enabledPackIdsProvider = { setOf("global") },
                installedPackIdsProvider = { setOf("global") }
            )

            val result = validatorManager.importData("correct horse battery", mockk<Uri>(relaxed = true))

            assertTrue(result.isFailure)
            assertTrue(records.isEmpty())
        } finally {
            imageDir.deleteRecursively()
        }
    }

    @Test
    fun `importBackupV2 rejects tampered schemaSnapshotJson with invalid extraction op`() = runTest {
        val imageDir = Files.createTempDirectory("v2-snapshot-invalid-").toFile()
        try {
            val records = linkedMapOf<String, DocumentRecord>()
            statefulRecordRepo(records)
            val badRecord = DocumentRecord(
                id = "doc:bad-op",
                qualifiedTypeId = "in:voter_id",
                packId = "in",
                category = "identity",
                displayTitle = "Voter ID",
                fieldsJson = "{}",
                schemaSnapshotJson = """{"typeId":"voter_id","category":"identity","displayName":"Voter ID","fields":[{"key":"epic","label":"EPIC"}],"extractionSchemaVersion":2,"extractions":{"epic":[{"op":"evil_unknown_op"}]}}""",
                createdAt = 1L,
                updatedAt = 1L
            )
            val archive = KardsBackupV2Codec.encode(
                records = listOf(badRecord),
                selectedPackIds = setOf("in"),
                passphrase = "correct horse battery",
                images = emptyMap(),
                iterations = 1_000
            )
            val validatorManager = AndroidBackupManager(
                context = fakePrefsContext(imageDir),
                container = container,
                enabledPackIdsProvider = { setOf("global", "in") },
                installedPackIdsProvider = { setOf("global", "in") }
            )

            val result = validatorManager.importBackupV2(archive, "correct horse battery")

            assertTrue(result.isFailure)
            assertTrue(records.isEmpty())
        } finally {
            imageDir.deleteRecursively()
        }
    }

    @Test
    fun `importBackupV2 rejects malformed fieldsJson without persisting records`() = runTest {
        val imageDir = Files.createTempDirectory("v2-fields-invalid-").toFile()
        try {
            val records = linkedMapOf<String, DocumentRecord>()
            statefulRecordRepo(records)
            val badRecord = DocumentRecord(
                id = "doc:bad-v2-fields",
                qualifiedTypeId = "global:passport",
                packId = "global",
                category = "travel",
                displayTitle = "Passport",
                fieldsJson = "{not valid json",
                createdAt = 1L,
                updatedAt = 1L
            )
            val archive = KardsBackupV2Codec.encode(
                records = listOf(badRecord),
                selectedPackIds = setOf("global"),
                passphrase = "correct horse battery",
                images = emptyMap(),
                iterations = 1_000
            )
            val validatorManager = AndroidBackupManager(
                context = fakePrefsContext(imageDir),
                container = container,
                enabledPackIdsProvider = { setOf("global") },
                installedPackIdsProvider = { setOf("global") }
            )

            val result = validatorManager.importBackupV2(archive, "correct horse battery")

            assertTrue(result.isFailure)
            assertTrue(records.isEmpty())
        } finally {
            imageDir.deleteRecursively()
        }
    }

    @Test
    fun `importData migrates legacy v1 backup into new-format records and clears legacy tables`() = runTest {
        val imageDir = Files.createTempDirectory("v1-migrate-legacy-").toFile()
        try {
            val records = linkedMapOf<String, DocumentRecord>()
            statefulRecordRepo(records)
            val stalePassport = Passport(id = 99, passportNumber = "STALE", countryCode = "US")
            every { passportRepository.allPassports } returns flowOf(listOf(stalePassport))
            val context = fakePrefsContext(imageDir)
            val resolver = mockk<ContentResolver>(relaxed = true)
            every { context.contentResolver } returns resolver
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
                passports = listOf(
                    Passport(
                        id = 7,
                        passportNumber = "P1234567",
                        countryCode = "US",
                        dateOfExpiry = "2030-05-15",
                        frontImagePath = "/old/passport.enc"
                    )
                ),
                organizationAssignments = listOf(
                    OrganizationAssignment("passport", 7, "Travel", listOf("Work"))
                )
            )
            val archive = encryptBackupArchiveBytes(
                v1Zip(backup, mapOf("passport.jpg" to byteArrayOf(7))),
                "correct horse battery",
                iterations = 1_000
            )
            every { resolver.openInputStream(any()) } returns ByteArrayInputStream(archive)
            val migrateManager = AndroidBackupManager(
                context = context,
                container = container,
                enabledPackIdsProvider = { setOf("global") },
                installedPackIdsProvider = { setOf("global", "in", "us") },
                imageWriteEncrypted = { bytes, dest -> dest.writeBytes(bytes) }
            )

            val result = migrateManager.importData("correct horse battery", mockk<Uri>(relaxed = true))

            assertTrue(result.isSuccess, result.exceptionOrNull()?.message ?: "")
            assertEquals(setOf("in"), result.getOrNull())
            assertEquals(
                setOf("migrated:financial:1", "migrated:aadhaar:2", "migrated:passport:7"),
                records.keys
            )
            val passport = records.getValue("migrated:passport:7")
            assertEquals("global:passport", passport.qualifiedTypeId)
            assertEquals("Travel", passport.folderName)
            assertEquals(listOf("Work"), Json.decodeFromString<List<String>>(passport.tagsJson!!))
            val restoredImage = File(imageDir, "passport.enc")
            assertEquals(restoredImage.absolutePath, passport.frontImageRef)
            assertEquals(listOf<Byte>(7), restoredImage.readBytes().toList())
            val aadhaar = records.getValue("migrated:aadhaar:2")
            assertEquals("in:aadhaar", aadhaar.qualifiedTypeId)
            assertEquals("in", aadhaar.packId)
            assertTrue(records.keys.none { it.startsWith("legacy:") })
            val expiryEntries = ExpiryIndexStore(context).getAll()
            assertEquals(1, expiryEntries.size)
            assertEquals("migrated:passport:7", expiryEntries.single().documentId)
            assertTrue(passport.expiryEpochMs != null)
            coVerify(exactly = 1) { passportRepository.delete(stalePassport) }
            coVerify(exactly = 0) { passportRepository.insert(any()) }
            coVerify(exactly = 1) { organizationRepository.replaceAssignments(emptyList()) }
            coVerify(exactly = 0) { legacyDocumentMigrationManager.performMigrationLocked(any()) }
        } finally {
            imageDir.deleteRecursively()
        }
    }
}
