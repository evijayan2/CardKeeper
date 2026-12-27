package com.impactflowlabs.cardkeeper.util

import android.util.Log
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.data.entity.AadharCard
import com.impactflowlabs.cardkeeper.data.entity.AccountType
import com.impactflowlabs.cardkeeper.data.entity.FinancialAccount
import com.impactflowlabs.cardkeeper.data.entity.PanCard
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
import com.impactflowlabs.cardkeeper.worker.ExpiryIndexEntry
import com.impactflowlabs.cardkeeper.worker.ExpiryIndexStore
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class LegacyDocumentMigrationManagerTest {

    @BeforeEach
    fun setUp() {
        mockkStatic(Log::class)
        every { Log.d(any(), any()) } returns 0
        every { Log.e(any(), any()) } returns 0
    }

    @AfterEach
    fun tearDown() {
        unmockkStatic(Log::class)
    }

    @Test
    fun `performMigration converts legacy rows clears legacy storage and syncs expiry index`() = runBlocking<Unit> {
        val financialFlow = MutableStateFlow(
            listOf(FinancialAccount(1, AccountType.CREDIT_CARD, "Chase", "Sapphire", "Alex", "4111"))
        )
        val aadharFlow = MutableStateFlow(
            listOf(AadharCard(2, "ref", "Alex", "1990", "M", "Addr", maskedAadhaarNumber = "XXXX-XXXX-1234"))
        )
        val panFlow = MutableStateFlow(listOf(PanCard(3, "ABCDE1234F", "Alex")))
        val deleted = mutableListOf<String>()

        val financialRepo = mockk<FinancialRepository> {
            every { allAccounts } returns financialFlow
            coEvery { deleteAccount(any()) } answers {
                val account = firstArg<FinancialAccount>()
                deleted.add("financial:${account.id}")
                financialFlow.value = financialFlow.value.filterNot { it.id == account.id }
            }
        }
        val aadharRepo = mockk<AadharCardRepository> {
            every { allAadharCards } returns aadharFlow
            coEvery { delete(any()) } answers {
                val card = firstArg<AadharCard>()
                deleted.add("aadhaar:${card.id}")
                aadharFlow.value = aadharFlow.value.filterNot { it.id == card.id }
            }
        }
        val panRepo = mockk<PanCardRepository> {
            every { allPanCards } returns panFlow
            coEvery { delete(any()) } answers {
                val card = firstArg<PanCard>()
                deleted.add("pan:${card.id}")
                panFlow.value = panFlow.value.filterNot { it.id == card.id }
            }
        }
        val identityRepo = mockk<IdentityRepository> { every { allDocuments } returns flowOf(emptyList()) }
        val passportRepo = mockk<PassportRepository> { every { allPassports } returns flowOf(emptyList()) }
        val greenCardRepo = mockk<GreenCardRepository> { every { allGreenCards } returns flowOf(emptyList()) }
        val insuranceRepo = mockk<InsuranceCardRepository> { every { allInsuranceCards } returns flowOf(emptyList()) }
        val giftRepo = mockk<GiftCardRepository> { every { getAllGiftCards() } returns flowOf(emptyList()) }
        val rewardRepo = mockk<RewardCardRepository> { every { getAllRewardCards() } returns flowOf(emptyList()) }
        val customRepo = mockk<CustomCardRepository> { every { getAllCustomCards() } returns flowOf(emptyList()) }

        val mirror = DocumentRecord(
            id = "legacy:financial:1",
            profileId = "spouse",
            qualifiedTypeId = "global:credit_card",
            packId = "global",
            category = "finance",
            displayTitle = "Old Title",
            fieldsJson = """{"issuer":"Old Bank"}""",
            expiryEpochMs = 1_900_000_000_000L,
            reminderDaysJson = "[30,7,0]",
            extraImageRefsJson = """["/private/extra_1.enc"]""",
            schemaSnapshotJson = """{"typeId":"credit_card"}""",
            folderName = "Household",
            tagsJson = """["shared"]""",
            barcodePayload = "QR-12345",
            barcodeFormat = "QR_CODE",
            createdAt = 500L,
            updatedAt = 600L
        )
        val staleMirror = mirror.copy(id = "legacy:passport:99")
        val dynamicRecord = mirror.copy(id = "doc:existing", profileId = "default")
        val store = linkedMapOf(
            mirror.id to mirror,
            staleMirror.id to staleMirror,
            dynamicRecord.id to dynamicRecord
        )
        val docRepo = mockk<DocumentRecordRepository> {
            every { getAll() } answers { store.values.toList() }
            every { upsert(any()) } answers {
                val record = firstArg<DocumentRecord>()
                store[record.id] = record
            }
            every { deleteById(any()) } answers {
                store.remove(firstArg<String>())
            }
        }
        val assignmentsFlow = MutableStateFlow(
            listOf(
                OrganizationAssignment("financial", 1, "Travel", listOf("Work")),
                OrganizationAssignment("aadhar", 2, "Travel", listOf("Work")),
                OrganizationAssignment("pancard", 3, null, listOf("Tax"))
            )
        )
        val organizationRepo = mockk<OrganizationRepository> {
            every { allAssignments } returns assignmentsFlow
            coEvery { replaceAssignments(any()) } answers {
                assignmentsFlow.value = firstArg()
            }
        }
        val upsertedEntries = mutableListOf<ExpiryIndexEntry>()
        val removedEntryIds = mutableListOf<String>()
        val expiryStore = mockk<ExpiryIndexStore> {
            every { getAll() } returns emptyList()
            every { upsert(any()) } answers { upsertedEntries.add(firstArg()) }
            every { removeByDocumentId(any()) } answers { removedEntryIds.add(firstArg()) }
        }

        val manager = LegacyDocumentMigrationManager(
            financialRepository = financialRepo,
            identityRepository = identityRepo,
            passportRepository = passportRepo,
            greenCardRepository = greenCardRepo,
            aadharCardRepository = aadharRepo,
            insuranceCardRepository = insuranceRepo,
            giftCardRepository = giftRepo,
            panCardRepository = panRepo,
            rewardCardRepository = rewardRepo,
            customCardRepository = customRepo,
            organizationRepository = organizationRepo,
            documentRecordRepository = docRepo,
            expiryIndexStore = expiryStore
        )

        val firstCount = manager.performMigration(nowMs = 1_000L)

        assertThat(firstCount).isEqualTo(3)
        assertThat(store.keys).containsExactly(
            "migrated:financial:1",
            "migrated:aadhaar:2",
            "migrated:pan:3",
            "doc:existing"
        )
        assertThat(store.keys.any { it.startsWith("legacy:") }).isFalse()
        assertThat(deleted).containsExactly("financial:1", "aadhaar:2", "pan:3")

        val migratedFinancial = store.getValue("migrated:financial:1")
        assertThat(migratedFinancial.displayTitle).isEqualTo("Sapphire")
        assertThat(migratedFinancial.profileId).isEqualTo("spouse")
        assertThat(migratedFinancial.expiryEpochMs).isEqualTo(1_900_000_000_000L)
        assertThat(migratedFinancial.reminderDaysJson).isEqualTo("[30,7,0]")
        assertThat(migratedFinancial.extraImageRefsJson).isEqualTo("""["/private/extra_1.enc"]""")
        assertThat(migratedFinancial.schemaSnapshotJson).isEqualTo("""{"typeId":"credit_card"}""")
        assertThat(migratedFinancial.folderName).isEqualTo("Household")
        assertThat(migratedFinancial.tagsJson).isEqualTo("""["shared"]""")
        assertThat(migratedFinancial.barcodePayload).isEqualTo("QR-12345")
        assertThat(migratedFinancial.barcodeFormat).isEqualTo("QR_CODE")
        assertThat(migratedFinancial.createdAt).isEqualTo(500L)
        assertThat(migratedFinancial.updatedAt).isEqualTo(1_000L)

        val migratedAadhaar = store.getValue("migrated:aadhaar:2")
        assertThat(migratedAadhaar.folderName).isEqualTo("Travel")
        assertThat(migratedAadhaar.tagsJson).isEqualTo("""["Work"]""")
        assertThat(migratedAadhaar.fieldsMap()["masked_aadhaar_number"]).isEqualTo("XXXX-XXXX-1234")
        assertThat(store.getValue("migrated:pan:3").tagsJson).isEqualTo("""["Tax"]""")

        coVerify { organizationRepo.replaceAssignments(emptyList()) }
        assertThat(removedEntryIds).containsAtLeast(
            "legacy:financial:1",
            "legacy:passport:99",
            "migrated:aadhaar:2",
            "migrated:pan:3"
        )
        assertThat(upsertedEntries.map { it.documentId }).containsExactly("migrated:financial:1")

        // Legacy tables and mirrors are now empty: a second startup is a no-op.
        upsertedEntries.clear()
        removedEntryIds.clear()
        deleted.clear()
        val secondCount = manager.performMigration(nowMs = 2_000L)

        assertThat(secondCount).isEqualTo(0)
        assertThat(store.keys).containsExactly(
            "migrated:financial:1",
            "migrated:aadhaar:2",
            "migrated:pan:3",
            "doc:existing"
        )
        assertThat(store.getValue("migrated:financial:1").updatedAt).isEqualTo(1_000L)
        assertThat(deleted).isEmpty()
        assertThat(upsertedEntries).isEmpty()
        assertThat(removedEntryIds).isEmpty()
    }

    @Test
    fun `zero legacy rows clears orphaned assignments and stale legacy expiry entries`() = runBlocking<Unit> {
        val assignmentsFlow = MutableStateFlow(
            listOf(OrganizationAssignment("financial", 1, "Travel", listOf("Work")))
        )
        val organizationRepo = mockk<OrganizationRepository> {
            every { allAssignments } returns assignmentsFlow
            coEvery { replaceAssignments(any()) } answers { assignmentsFlow.value = firstArg() }
        }
        val removedEntryIds = mutableListOf<String>()
        val upsertedEntries = mutableListOf<ExpiryIndexEntry>()
        val expiryStore = mockk<ExpiryIndexStore> {
            every { getAll() } returns listOf(
                ExpiryIndexEntry(
                    documentId = "legacy:pan:9",
                    packId = "in",
                    displayLabel = "PAN Card",
                    expiryEpochMs = 1_900_000_000_000L
                )
            )
            every { upsert(any()) } answers { upsertedEntries.add(firstArg()) }
            every { removeByDocumentId(any()) } answers { removedEntryIds.add(firstArg()) }
        }
        val docRepo = mockk<DocumentRecordRepository> {
            every { getAll() } returns emptyList()
        }
        val manager = LegacyDocumentMigrationManager(
            financialRepository = mockk { every { allAccounts } returns flowOf(emptyList()) },
            identityRepository = mockk { every { allDocuments } returns flowOf(emptyList()) },
            passportRepository = mockk { every { allPassports } returns flowOf(emptyList()) },
            greenCardRepository = mockk { every { allGreenCards } returns flowOf(emptyList()) },
            aadharCardRepository = mockk { every { allAadharCards } returns flowOf(emptyList()) },
            insuranceCardRepository = mockk { every { allInsuranceCards } returns flowOf(emptyList()) },
            giftCardRepository = mockk { every { getAllGiftCards() } returns flowOf(emptyList()) },
            panCardRepository = mockk { every { allPanCards } returns flowOf(emptyList()) },
            rewardCardRepository = mockk { every { getAllRewardCards() } returns flowOf(emptyList()) },
            customCardRepository = mockk { every { getAllCustomCards() } returns flowOf(emptyList()) },
            organizationRepository = organizationRepo,
            documentRecordRepository = docRepo,
            expiryIndexStore = expiryStore
        )

        val count = manager.performMigration(nowMs = 1_000L)

        assertThat(count).isEqualTo(0)
        coVerify { organizationRepo.replaceAssignments(emptyList()) }
        assertThat(removedEntryIds).containsExactly("legacy:pan:9")
        assertThat(upsertedEntries).isEmpty()
    }

    @Test
    fun `mergePreservingMetadata unions extra image refs from existing mirror and migrated record`() {
        val existing = DocumentRecord(
            id = "migrated:customcard:10",
            qualifiedTypeId = "custom:card",
            packId = "global",
            category = "identity",
            displayTitle = "Existing mirror",
            fieldsJson = "{}",
            extraImageRefsJson = DocumentRecord.encodeExtraImageRefs(listOf("/page1.enc")),
            createdAt = 10L,
            updatedAt = 20L
        )
        val migrated = existing.copy(
            displayTitle = "Migrated card",
            extraImageRefsJson = DocumentRecord.encodeExtraImageRefs(
                listOf("/logo.enc", "/page1.enc")
            ),
            barcodePayload = "QR-1",
            createdAt = 30L,
            updatedAt = 40L
        )

        val merged = mergePreservingMetadata(existing, migrated)

        assertThat(merged.extraImageRefs())
            .containsExactly("/page1.enc", "/logo.enc")
            .inOrder()
        assertThat(merged.createdAt).isEqualTo(10L)
        assertThat(merged.displayTitle).isEqualTo("Migrated card")
        assertThat(merged.barcodePayload).isEqualTo("QR-1")
    }

    @Test
    fun `failed migration leaves legacy data and a retry completes cleanly`() = runBlocking<Unit> {
        val financialFlow = MutableStateFlow(
            listOf(
                FinancialAccount(
                    id = 1,
                    type = AccountType.CREDIT_CARD,
                    institutionName = "Chase",
                    accountName = "Sapphire",
                    holderName = "Alex",
                    number = "4111",
                    expiryDate = "12/27"
                )
            )
        )
        var shouldFailDelete = true
        val financialRepo = mockk<FinancialRepository> {
            every { allAccounts } returns financialFlow
            coEvery { deleteAccount(any()) } answers {
                if (shouldFailDelete) {
                    shouldFailDelete = false
                    throw IllegalStateException("simulated delete failure")
                }
                financialFlow.value = emptyList()
            }
        }
        val store = linkedMapOf<String, DocumentRecord>()
        val docRepo = mockk<DocumentRecordRepository> {
            every { getAll() } answers { store.values.toList() }
            every { upsert(any()) } answers {
                val record = firstArg<DocumentRecord>()
                store[record.id] = record
            }
            every { deleteById(any()) } answers { store.remove(firstArg<String>()) }
        }
        val upsertedEntries = mutableListOf<ExpiryIndexEntry>()
        val expiryStore = mockk<ExpiryIndexStore> {
            every { getAll() } returns emptyList()
            every { upsert(any()) } answers { upsertedEntries.add(firstArg()) }
            every { removeByDocumentId(any()) } returns Unit
        }
        val organizationRepo = mockk<OrganizationRepository> {
            every { allAssignments } returns flowOf(emptyList())
            coEvery { replaceAssignments(any()) } returns Unit
        }
        val manager = LegacyDocumentMigrationManager(
            financialRepository = financialRepo,
            identityRepository = mockk { every { allDocuments } returns flowOf(emptyList()) },
            passportRepository = mockk { every { allPassports } returns flowOf(emptyList()) },
            greenCardRepository = mockk { every { allGreenCards } returns flowOf(emptyList()) },
            aadharCardRepository = mockk { every { allAadharCards } returns flowOf(emptyList()) },
            insuranceCardRepository = mockk { every { allInsuranceCards } returns flowOf(emptyList()) },
            giftCardRepository = mockk { every { getAllGiftCards() } returns flowOf(emptyList()) },
            panCardRepository = mockk { every { allPanCards } returns flowOf(emptyList()) },
            rewardCardRepository = mockk { every { getAllRewardCards() } returns flowOf(emptyList()) },
            customCardRepository = mockk { every { getAllCustomCards() } returns flowOf(emptyList()) },
            organizationRepository = organizationRepo,
            documentRecordRepository = docRepo,
            expiryIndexStore = expiryStore
        )

        val failure = runCatching { manager.performMigration(nowMs = 1_000L) }.exceptionOrNull()

        assertThat(failure).isInstanceOf(IllegalStateException::class.java)
        assertThat(store.keys).containsExactly("migrated:financial:1")
        assertThat(financialFlow.value).hasSize(1)
        assertThat(upsertedEntries).isEmpty()

        val retryCount = manager.performMigration(nowMs = 2_000L)

        assertThat(retryCount).isEqualTo(1)
        assertThat(store.keys).containsExactly("migrated:financial:1")
        assertThat(store.getValue("migrated:financial:1").displayTitle).isEqualTo("Sapphire")
        assertThat(financialFlow.value).isEmpty()
        assertThat(upsertedEntries.map { it.documentId }).containsExactly("migrated:financial:1")
    }
}
