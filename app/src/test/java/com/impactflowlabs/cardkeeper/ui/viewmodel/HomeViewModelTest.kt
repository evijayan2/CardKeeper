package com.impactflowlabs.cardkeeper.ui.viewmodel

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.data.entity.AccountType
import com.impactflowlabs.cardkeeper.data.entity.DocumentType
import com.impactflowlabs.cardkeeper.data.entity.FinancialAccount
import com.impactflowlabs.cardkeeper.data.entity.GreenCard
import com.impactflowlabs.cardkeeper.data.entity.IdentityDocument
import com.impactflowlabs.cardkeeper.data.entity.InsuranceCard
import com.impactflowlabs.cardkeeper.data.entity.InsuranceCardType
import com.impactflowlabs.cardkeeper.data.entity.Passport
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.data.repository.AadharCardRepository
import com.impactflowlabs.cardkeeper.data.repository.FinancialRepository
import com.impactflowlabs.cardkeeper.data.repository.GiftCardRepository
import com.impactflowlabs.cardkeeper.data.repository.GreenCardRepository
import com.impactflowlabs.cardkeeper.data.repository.IdentityRepository
import com.impactflowlabs.cardkeeper.data.repository.InsuranceCardRepository
import com.impactflowlabs.cardkeeper.data.repository.PassportRepository
import com.impactflowlabs.cardkeeper.data.repository.PanCardRepository
import com.impactflowlabs.cardkeeper.data.repository.RewardCardRepository
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@ExperimentalCoroutinesApi
class HomeViewModelTest {

    @BeforeEach
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @Test
    fun `bankAccounts emits only non-rewards and non-library financial accounts`() = runTest {
        // Given
        val bankAccount = FinancialAccount(id = 1, institutionName = "Test Bank", type = AccountType.BANK_ACCOUNT, accountName = "Test Account", holderName = "John Doe", number = "12345")
        val creditCard = FinancialAccount(id = 2, institutionName = "Test CC", type = AccountType.CREDIT_CARD, accountName = "CC", holderName = "John Doe", number = "54321")
        val rewardsCard = FinancialAccount(id = 3, institutionName = "Test Rewards", type = AccountType.REWARDS_CARD, accountName = "Rewards", holderName = "John Doe", number = "67890")
        
        val financialRepository: FinancialRepository = mockk {
            every { allAccounts } returns flowOf(listOf(bankAccount, creditCard, rewardsCard))
        }

        // When
        val viewModel = HomeViewModel(
            financialRepository = financialRepository,
            identityRepository = mockk(relaxed = true) { every { allDocuments } returns flowOf(emptyList()) },
            passportRepository = mockk(relaxed = true) { every { allPassports } returns flowOf(emptyList()) },
            greenCardRepository = mockk(relaxed = true) { every { allGreenCards } returns flowOf(emptyList()) },
            aadharCardRepository = mockk(relaxed = true) { every { allAadharCards } returns flowOf(emptyList()) },
            giftCardRepository = mockk(relaxed = true) { every { getAllGiftCards() } returns flowOf(emptyList()) },
            panCardRepository = mockk(relaxed = true) { every { allPanCards } returns flowOf(emptyList()) },
            rewardCardRepository = mockk(relaxed = true) { every { getAllRewardCards() } returns flowOf(emptyList()) },
            insuranceCardRepository = mockk(relaxed = true) { every { allInsuranceCards } returns flowOf(emptyList()) },
            organizationRepository = mockk(relaxed = true) { every { allAssignments } returns flowOf(emptyList()) }
        )

        // Then
        viewModel.bankAccounts.test {
            val emitted = awaitItem()
            assertThat(emitted).containsExactly(bankAccount, creditCard)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `rewardsCards emits only rewards and library cards`() = runTest {
         // Given
        val bankAccount = FinancialAccount(id = 1, institutionName = "Test Bank", type = AccountType.BANK_ACCOUNT, accountName = "Test Account", holderName = "John Doe", number = "12345")
        // Use proper RewardCard entity
        val rewardsCard = com.impactflowlabs.cardkeeper.data.entity.RewardCard(id = 2, name = "Rewards", type = AccountType.REWARDS_CARD)
        
        val financialRepository: FinancialRepository = mockk {
            every { allAccounts } returns flowOf(listOf(bankAccount))
        }

        // When
        val viewModel = HomeViewModel(
            financialRepository = financialRepository,
            identityRepository = mockk(relaxed = true) { every { allDocuments } returns flowOf(emptyList()) },
            passportRepository = mockk(relaxed = true) { every { allPassports } returns flowOf(emptyList()) },
            greenCardRepository = mockk(relaxed = true) { every { allGreenCards } returns flowOf(emptyList()) },
            aadharCardRepository = mockk(relaxed = true) { every { allAadharCards } returns flowOf(emptyList()) },
            giftCardRepository = mockk(relaxed = true) { every { getAllGiftCards() } returns flowOf(emptyList()) },
            panCardRepository = mockk(relaxed = true) { every { allPanCards } returns flowOf(emptyList()) },
            rewardCardRepository = mockk(relaxed = true) { every { getAllRewardCards() } returns flowOf(listOf(rewardsCard)) },
            insuranceCardRepository = mockk(relaxed = true) { every { allInsuranceCards } returns flowOf(emptyList()) },
            organizationRepository = mockk(relaxed = true) { every { allAssignments } returns flowOf(emptyList()) }
        )

        // Then
        viewModel.rewardsCards.test {
            val emitted = awaitItem()
            assertThat(emitted).containsExactly(rewardsCard)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `parseExpiryDate handles MM_yy end of month, standard formats, and invalid strings`() {
        assertThat(parseExpiryDate("02/26")).isEqualTo(LocalDate(2026, 2, 28))
        assertThat(parseExpiryDate("02/24")).isEqualTo(LocalDate(2024, 2, 29)) // leap year
        assertThat(parseExpiryDate("12/26")).isEqualTo(LocalDate(2026, 12, 31))
        assertThat(parseExpiryDate("2026-07-15")).isEqualTo(LocalDate(2026, 7, 15))
        assertThat(parseExpiryDate("07/15/2026")).isEqualTo(LocalDate(2026, 7, 15))
        assertThat(parseExpiryDate("15 Jul 2026")).isEqualTo(LocalDate(2026, 7, 15))
        assertThat(parseExpiryDate(null)).isNull()
        assertThat(parseExpiryDate("")).isNull()
        assertThat(parseExpiryDate("   ")).isNull()
        assertThat(parseExpiryDate("13/26")).isNull()
        assertThat(parseExpiryDate("not-a-date")).isNull()
    }

    @Test
    fun `findExpiringSoonItems includes 0 to 30 days sorted and excludes past or beyond 30 days`() {
        val today = LocalDate(2026, 6, 1)

        val expiresToday = FinancialAccount(
            id = 1,
            type = AccountType.CREDIT_CARD,
            institutionName = "Chase",
            accountName = "Sapphire",
            holderName = "Alex",
            number = "1234",
            expiryDate = "2026-06-01"
        )
        val expiresIn10Days = Passport(
            id = 2,
            passportNumber = "P123",
            countryCode = "USA",
            dateOfExpiry = "2026-06-11"
        )
        val expiresIn30Days = IdentityDocument(
            id = 3,
            type = DocumentType.DRIVER_LICENSE,
            country = "USA",
            docNumber = "DL123",
            holderName = "Alex",
            expiryDate = "2026-07-01"
        )
        val expiresIn31Days = GreenCard(
            id = 4,
            surname = "Doe",
            givenName = "Alex",
            uscisNumber = "A123",
            category = "IR1",
            countryOfBirth = "IND",
            dob = "1990-01-01",
            sex = "M",
            expiryDate = "2026-07-02",
            residentSince = "2020-01-01"
        )
        val expiredYesterday = InsuranceCard(
            id = 5,
            providerName = "BlueCross",
            type = InsuranceCardType.MEDICAL,
            policyNumber = "POL1",
            policyHolderName = "Alex",
            expiryDate = "2026-05-31"
        )
        val invalidDateAccount = FinancialAccount(
            id = 6,
            type = AccountType.DEBIT_CARD,
            institutionName = "Citi",
            accountName = "Checking",
            holderName = "Alex",
            number = "5678",
            expiryDate = "invalid"
        )

        val result = findExpiringSoonItems(
            bankAccounts = listOf(expiresToday, invalidDateAccount),
            identityDocuments = listOf(expiresIn30Days),
            passports = listOf(expiresIn10Days),
            greenCards = listOf(expiresIn31Days),
            insuranceCards = listOf(expiredYesterday),
            today = today
        )

        assertThat(result).containsExactly(
            ExpiringItem(id = 1, title = "Chase Sapphire", category = ExpiringCategory.FINANCIAL, daysRemaining = 0),
            ExpiringItem(id = 2, title = "Passport (USA)", category = ExpiringCategory.PASSPORT, daysRemaining = 10),
            ExpiringItem(id = 3, title = "Driver License (Alex)", category = ExpiringCategory.IDENTITY, daysRemaining = 30)
        ).inOrder()
    }

    @Test
    fun `expiringSoonItems emits sorted expiring items and keeps insurance separate from rewards`() = runTest {
        val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
        val in5Days = today.plus(DatePeriod(days = 5)).toString()
        val in20Days = today.plus(DatePeriod(days = 20)).toString()

        val insuranceCard = InsuranceCard(
            id = 10,
            providerName = "Aetna",
            type = InsuranceCardType.MEDICAL,
            policyNumber = "MEM999",
            policyHolderName = "Priya",
            expiryDate = in5Days
        )
        val passport = Passport(
            id = 20,
            passportNumber = "Z999",
            countryCode = "IND",
            dateOfExpiry = in20Days
        )

        val insuranceRepo: InsuranceCardRepository = mockk {
            every { allInsuranceCards } returns flowOf(listOf(insuranceCard))
        }
        val passportRepo: PassportRepository = mockk {
            every { allPassports } returns flowOf(listOf(passport))
        }

        val viewModel = HomeViewModel(
            financialRepository = mockk(relaxed = true) { every { allAccounts } returns flowOf(emptyList()) },
            identityRepository = mockk(relaxed = true) { every { allDocuments } returns flowOf(emptyList()) },
            passportRepository = passportRepo,
            greenCardRepository = mockk(relaxed = true) { every { allGreenCards } returns flowOf(emptyList()) },
            aadharCardRepository = mockk(relaxed = true) { every { allAadharCards } returns flowOf(emptyList()) },
            giftCardRepository = mockk(relaxed = true) { every { getAllGiftCards() } returns flowOf(emptyList()) },
            panCardRepository = mockk(relaxed = true) { every { allPanCards } returns flowOf(emptyList()) },
            rewardCardRepository = mockk(relaxed = true) { every { getAllRewardCards() } returns flowOf(emptyList()) },
            insuranceCardRepository = insuranceRepo,
            organizationRepository = mockk(relaxed = true) { every { allAssignments } returns flowOf(emptyList()) }
        )

        viewModel.expiringSoonItems.test {
            val emitted = awaitItem()
            assertThat(emitted).containsExactly(
                ExpiringItem(id = 10, title = "Aetna (Medical)", category = ExpiringCategory.INSURANCE, daysRemaining = 5),
                ExpiringItem(id = 20, title = "Passport (IND)", category = ExpiringCategory.PASSPORT, daysRemaining = 20)
            ).inOrder()
            cancelAndIgnoreRemainingEvents()
        }

        // Insurance cards are in Identity, while Rewards & Gift remain empty
        assertThat(viewModel.insuranceCards.value).containsExactly(insuranceCard)
        assertThat(viewModel.rewardsCards.value).isEmpty()
        assertThat(viewModel.giftCards.value).isEmpty()
    }

    @Test
    fun `findExpiringSoonItems includes dynamic document records and skips expired ones`() {
        val today = LocalDate(2026, 6, 1)
        val passport = DocumentRecord(
            id = "migrated:passport:1",
            qualifiedTypeId = "global:passport",
            packId = "global",
            category = "travel",
            displayTitle = "Migrated Passport",
            fieldsJson = "{}",
            expiryEpochMs = LocalDate(2026, 6, 11).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds(),
            createdAt = 1L,
            updatedAt = 1L
        )
        val insurance = DocumentRecord(
            id = "migrated:insurance:2",
            qualifiedTypeId = "us:health_insurance",
            packId = "us",
            category = "finance",
            displayTitle = "Migrated Insurance",
            fieldsJson = DocumentRecord.encodeFields(mapOf("expiry_date" to "2026-06-21")),
            createdAt = 1L,
            updatedAt = 1L
        )
        val expired = passport.copy(
            id = "migrated:passport:3",
            expiryEpochMs = LocalDate(2026, 5, 31).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
        )

        val result = findExpiringSoonItems(
            dynamicDocuments = listOf(insurance, expired, passport),
            today = today
        )

        assertThat(result).containsExactly(
            ExpiringItem(
                id = 0,
                title = "Migrated Passport",
                category = ExpiringCategory.DOCUMENT,
                daysRemaining = 10,
                documentId = "migrated:passport:1"
            ),
            ExpiringItem(
                id = 0,
                title = "Migrated Insurance",
                category = ExpiringCategory.DOCUMENT,
                daysRemaining = 20,
                documentId = "migrated:insurance:2"
            )
        ).inOrder()
    }
}
