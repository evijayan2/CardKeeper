package com.impactflowlabs.cardkeeper.util

import android.util.Log
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.data.entity.AadharCard
import com.impactflowlabs.cardkeeper.data.entity.AccountType
import com.impactflowlabs.cardkeeper.data.entity.FinancialAccount
import com.impactflowlabs.cardkeeper.data.entity.PanCard
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.data.repository.AadharCardRepository
import com.impactflowlabs.cardkeeper.data.repository.CustomCardRepository
import com.impactflowlabs.cardkeeper.data.repository.DocumentRecordRepository
import com.impactflowlabs.cardkeeper.data.repository.FinancialRepository
import com.impactflowlabs.cardkeeper.data.repository.GiftCardRepository
import com.impactflowlabs.cardkeeper.data.repository.GreenCardRepository
import com.impactflowlabs.cardkeeper.data.repository.IdentityRepository
import com.impactflowlabs.cardkeeper.data.repository.InsuranceCardRepository
import com.impactflowlabs.cardkeeper.data.repository.PanCardRepository
import com.impactflowlabs.cardkeeper.data.repository.PassportRepository
import com.impactflowlabs.cardkeeper.data.repository.RewardCardRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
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
    fun `performMigration upserts legacy rows and is idempotent across repeated runs`() = runBlocking {
        val store = linkedMapOf<String, DocumentRecord>()
        val financialRepo = mockk<FinancialRepository> {
            every { allAccounts } returns flowOf(
                listOf(FinancialAccount(1, AccountType.CREDIT_CARD, "Chase", "Sapphire", "Alex", "4111"))
            )
        }
        val identityRepo = mockk<IdentityRepository> { every { allDocuments } returns flowOf(emptyList()) }
        val passportRepo = mockk<PassportRepository> { every { allPassports } returns flowOf(emptyList()) }
        val greenCardRepo = mockk<GreenCardRepository> { every { allGreenCards } returns flowOf(emptyList()) }
        val aadharRepo = mockk<AadharCardRepository> {
            every { allAadharCards } returns flowOf(
                listOf(AadharCard(2, "ref", "Alex", "1990", "M", "Addr", maskedAadhaarNumber = "XXXX-XXXX-1234"))
            )
        }
        val insuranceRepo = mockk<InsuranceCardRepository> { every { allInsuranceCards } returns flowOf(emptyList()) }
        val giftRepo = mockk<GiftCardRepository> { every { getAllGiftCards() } returns flowOf(emptyList()) }
        val panRepo = mockk<PanCardRepository> {
            every { allPanCards } returns flowOf(listOf(PanCard(3, "ABCDE1234F", "Alex")))
        }
        val rewardRepo = mockk<RewardCardRepository> { every { getAllRewardCards() } returns flowOf(emptyList()) }
        val customRepo = mockk<CustomCardRepository> { every { getAllCustomCards() } returns flowOf(emptyList()) }
        val docRepo = mockk<DocumentRecordRepository> {
            every { upsert(any()) } answers {
                val rec = firstArg<DocumentRecord>()
                store[rec.id] = rec
            }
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
            documentRecordRepository = docRepo
        )

        val firstCount = manager.performMigration(nowMs = 1_000L)
        val secondCount = manager.performMigration(nowMs = 2_000L)

        assertThat(firstCount).isEqualTo(3)
        assertThat(secondCount).isEqualTo(3)
        assertThat(store.keys).containsExactly(
            "legacy:financial:1",
            "legacy:aadhaar:2",
            "legacy:pan:3"
        )
    }
}
