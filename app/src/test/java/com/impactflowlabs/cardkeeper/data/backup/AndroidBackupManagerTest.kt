package com.impactflowlabs.cardkeeper.data.backup

import android.content.Context
import com.impactflowlabs.cardkeeper.data.entity.Passport
import com.impactflowlabs.cardkeeper.data.model.BackupData
import com.impactflowlabs.cardkeeper.data.model.OrganizationAssignment
import com.impactflowlabs.cardkeeper.data.repository.AadharCardRepository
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
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

private val backupJson = Json { ignoreUnknownKeys = true }

class AndroidBackupManagerTest {
    private val aadharRepository = mockk<AadharCardRepository>(relaxed = true) {
        every { allAadharCards } returns flowOf(emptyList())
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
}
