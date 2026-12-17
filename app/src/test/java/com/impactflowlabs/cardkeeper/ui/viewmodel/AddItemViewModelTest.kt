package com.impactflowlabs.cardkeeper.ui.viewmodel

import app.cash.turbine.test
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
import com.impactflowlabs.cardkeeper.data.repository.FinancialRepository
import com.impactflowlabs.cardkeeper.data.repository.IdentityRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@ExperimentalCoroutinesApi
class AddItemViewModelTest {

    private lateinit var viewModel: AddItemViewModel
    private val financialRepository: FinancialRepository = mockk(relaxed = true)
    private val identityRepository: IdentityRepository = mockk(relaxed = true)
    private val passportRepository: com.impactflowlabs.cardkeeper.data.repository.PassportRepository = mockk(relaxed = true)
    private val greenCardRepository: com.impactflowlabs.cardkeeper.data.repository.GreenCardRepository = mockk(relaxed = true)
    private val aadharCardRepository: com.impactflowlabs.cardkeeper.data.repository.AadharCardRepository = mockk(relaxed = true)
    private val giftCardRepository: com.impactflowlabs.cardkeeper.data.repository.GiftCardRepository = mockk(relaxed = true)
    private val panCardRepository: com.impactflowlabs.cardkeeper.data.repository.PanCardRepository = mockk(relaxed = true)
    private val rewardCardRepository: com.impactflowlabs.cardkeeper.data.repository.RewardCardRepository = mockk(relaxed = true)
    private val insuranceCardRepository: com.impactflowlabs.cardkeeper.data.repository.InsuranceCardRepository = mockk(relaxed = true)
    private val customCardRepository: com.impactflowlabs.cardkeeper.data.repository.CustomCardRepository = mockk(relaxed = true)
    private val expirationScheduler: com.impactflowlabs.cardkeeper.domain.ExpirationScheduler = mockk(relaxed = true)
    private val organizationRepository: com.impactflowlabs.cardkeeper.data.repository.OrganizationRepository = mockk(relaxed = true)

    @BeforeEach
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = AddItemViewModel(
            financialRepository, identityRepository,
            passportRepository,
            greenCardRepository,
            aadharCardRepository,
            giftCardRepository,
            panCardRepository,
            rewardCardRepository,
            insuranceCardRepository,
            customCardRepository,
            expirationScheduler,
            organizationRepository
        )
    }

    @Test
    fun `saveFinancialAccount should call insert for new account`() = runBlocking {
        viewModel.saveFinancialAccount(
            id = 0,
            type = AccountType.BANK_ACCOUNT,
            institution = "Test Bank",
            name = "Test Account",
            holder = "John Doe",
            number = "12345",
            routing = "",
            ifsc = "",
            expiryDate = null,
            cvv = null,
            pin = null,
            notes = null,
            contact = null,
            cardNetwork = null,
            frontImagePath = null,
            backImagePath = null
        )

        coVerify { financialRepository.insertAccount(any()) }
    }

    @Test
    fun `saveFinancialAccount should call update for existing account`() = runBlocking {
         viewModel.saveFinancialAccount(
            id = 1,
            type = AccountType.BANK_ACCOUNT,
            institution = "Test Bank",
            name = "Test Account",
            holder = "John Doe",
            number = "12345",
            routing = "",
            ifsc = "",
            expiryDate = null,
            cvv = null,
            pin = null,
            notes = null,
            contact = null,
            cardNetwork = null,
            frontImagePath = null,
            backImagePath = null
        )

        coVerify { financialRepository.updateAccount(any()) }
    }

    @Test
    fun `getFinancialAccount should call repository`() = runBlocking {
        viewModel.getFinancialAccount(1)
        coVerify { financialRepository.getAccountById(1) }
    }

    @Test
    fun `saveIdentityDocument should call insert for new document`() = runBlocking {
        viewModel.saveIdentityDocument(
            id = 0,
            type = DocumentType.PASSPORT,
            country = "US",
            docNumber = "123",
            holder = "John Doe",
            expiryDate = null,
            frontImagePath = null,
            backImagePath = null,
            state = null,
            address = null,
            dob = null,
            sex = null,
            eyeColor = null,
            height = null,
            licenseClass = null,
            restrictions = null,
            endorsements = null,
            issuingAuthority = null
        )

        coVerify { identityRepository.insertDocument(any()) }
    }

    @Test
    fun `saveIdentityDocument should call update for existing document`() = runBlocking {
        viewModel.saveIdentityDocument(
            id = 1,
            type = DocumentType.PASSPORT,
            country = "US",
            docNumber = "123",
            holder = "John Doe",
            expiryDate = null,
            frontImagePath = null,
            backImagePath = null,
            state = null,
            address = null,
            dob = null,
            sex = null,
            eyeColor = null,
            height = null,
            licenseClass = null,
            restrictions = null,
            endorsements = null,
            issuingAuthority = null
        )

        coVerify { identityRepository.updateDocument(any()) }
    }

    @Test
    fun `getIdentityDocument should call repository`() = runBlocking {
        viewModel.getIdentityDocument(1)
        coVerify { identityRepository.getDocumentById(1) }
    }

    @Test
    fun `deleteIdentityDocument should call repository`() = runBlocking {
        val doc = IdentityDocument(id = 1, type = DocumentType.PASSPORT, docNumber = "123", holderName = "John Doe", country = "US")
        viewModel.deleteIdentityDocument(doc)
        coVerify { identityRepository.deleteDocument(doc) }
    }

    @Test
    fun `getItem should return financial account`() = runBlocking {
        val account = FinancialAccount(id = 1, institutionName = "Test Bank", type = AccountType.BANK_ACCOUNT, accountName = "Test Account", holderName = "John Doe", number = "12345")
        coEvery { financialRepository.getAccountById(1) } returns account

        viewModel.getItem(1, "financial").test {
            assertThat(awaitItem()).isEqualTo(account)
            awaitComplete()
        }
    }

    @Test
    fun `getItem should return identity document`() = runBlocking {
        val doc = IdentityDocument(id = 1, type = DocumentType.PASSPORT, country = "US", docNumber = "123", holderName = "John Doe")
        coEvery { identityRepository.getDocumentById(1) } returns doc

        viewModel.getItem(1, "identity").test {
            assertThat(awaitItem()).isEqualTo(doc)
            awaitComplete()
        }
    }

    @Test
    fun `getItem should return null for zero id`() = runBlocking {
        viewModel.getItem(0, "financial").test {
            assertThat(awaitItem()).isNull()
            awaitComplete()
        }
    }

    @Test
    fun `saving existing account should persist organization assignment`() = runBlocking {
        viewModel.saveFinancialAccount(
            FinancialAccount(id = 1, institutionName = "Test", accountName = "Card", holderName = "User", number = "1234", type = AccountType.CREDIT_CARD),
            "Travel",
            listOf("Work", "International")
        )

        coVerify {
            organizationRepository.setAssignment("financial", 1, "Travel", listOf("Work", "International"))
        }
    }

    @Test
    fun `saving new account uses generated id for organization assignment`() = runBlocking {
        coEvery { financialRepository.insertAccount(any()) } returns 42

        viewModel.saveFinancialAccount(
            FinancialAccount(id = 0, institutionName = "Test", accountName = "Card", holderName = "User", number = "1234", type = AccountType.CREDIT_CARD),
            "Travel",
            listOf("Work")
        )

        coVerify { organizationRepository.setAssignment("financial", 42, "Travel", listOf("Work")) }
    }

    @Test
    fun `all item types save organization assignments`() = runBlocking {
        viewModel.saveFinancialAccount(
            FinancialAccount(id = 1, institutionName = "Bank", accountName = "Card", holderName = "User", number = "1234", type = AccountType.CREDIT_CARD),
            "Travel",
            listOf("Work")
        )
        viewModel.saveIdentityDocument(
            IdentityDocument(id = 2, type = DocumentType.DRIVER_LICENSE, country = "US", docNumber = "DL", holderName = "User"),
            "Travel",
            listOf("Work")
        )
        viewModel.savePassport(Passport(id = 3, passportNumber = "P123", countryCode = "US"), "Travel", listOf("Work"))
        viewModel.saveGreenCard(
            GreenCard(id = 4, surname = "User", givenName = "Test", uscisNumber = "U123", category = "A", countryOfBirth = "US", dob = "2000-01-01", sex = "F", expiryDate = "", residentSince = ""),
            "Travel",
            listOf("Work")
        )
        viewModel.saveAadharCard(
            AadharCard(id = 5, referenceId = "ref", holderName = "User", dob = "2000-01-01", gender = "F", address = "Address", maskedAadhaarNumber = "****1234"),
            "Travel",
            listOf("Work")
        )
        viewModel.saveGiftCard(GiftCard(id = 6, providerName = "Store", cardNumber = "1234"), "Travel", listOf("Work"))
        viewModel.savePanCard(PanCard(id = 7, panNumber = "ABCDE1234F", holderName = "User"), "Travel", listOf("Work"))
        viewModel.saveRewardCard(RewardCard(id = 8, name = "Store", type = AccountType.REWARDS_CARD), "Travel", listOf("Work"))
        viewModel.saveInsuranceCard(
            InsuranceCard(id = 9, providerName = "Provider", type = InsuranceCardType.MEDICAL, policyNumber = "P123", policyHolderName = "User"),
            "Travel",
            listOf("Work")
        )

        coVerify { organizationRepository.setAssignment("financial", 1, "Travel", listOf("Work")) }
        coVerify { organizationRepository.setAssignment("identity", 2, "Travel", listOf("Work")) }
        coVerify { organizationRepository.setAssignment("passport", 3, "Travel", listOf("Work")) }
        coVerify { organizationRepository.setAssignment("greencard", 4, "Travel", listOf("Work")) }
        coVerify { organizationRepository.setAssignment("aadhar", 5, "Travel", listOf("Work")) }
        coVerify { organizationRepository.setAssignment("giftcard", 6, "Travel", listOf("Work")) }
        coVerify { organizationRepository.setAssignment("pancard", 7, "Travel", listOf("Work")) }
        coVerify { organizationRepository.setAssignment("rewards", 8, "Travel", listOf("Work")) }
        coVerify { organizationRepository.setAssignment("insurance", 9, "Travel", listOf("Work")) }
    }

    @Test
    fun `organization save failure is propagated to caller`() = runBlocking {
        val failure = IllegalStateException("metadata write failed")
        coEvery { financialRepository.insertAccount(any()) } returns 42
        coEvery { organizationRepository.setAssignment("financial", 42, "Travel", listOf("Work")) } throws failure

        val actual = runCatching {
            viewModel.saveFinancialAccount(
                FinancialAccount(
                    id = 0,
                    institutionName = "Bank",
                    accountName = "Card",
                    holderName = "User",
                    number = "1234",
                    type = AccountType.CREDIT_CARD
                ),
                "Travel",
                listOf("Work")
            )
        }.exceptionOrNull()

        assertThat(actual).isSameInstanceAs(failure)
    }

    @Test
    fun `saveCustomCard inserts a new card and saves its organization assignment`() = runBlocking {
        val card = CustomCard(
            title = "India Voter Card",
            category = "Government",
            cardNumber = "ABC1234567"
        )
        coEvery { customCardRepository.insertCustomCard(any()) } returns 12

        viewModel.saveCustomCard(card, "Travel", listOf("Work"))

        coVerify { customCardRepository.insertCustomCard(card) }
        coVerify { organizationRepository.setAssignment("customcard", 12, "Travel", listOf("Work")) }
    }

    @Test
    fun `saveCustomCard updates an existing card`() = runBlocking {
        val card = CustomCard(
            id = 7,
            title = "Gym Membership",
            category = "Membership",
            cardNumber = "M-77"
        )

        viewModel.saveCustomCard(card, null, emptyList())

        coVerify { customCardRepository.updateCustomCard(card) }
        coVerify(exactly = 0) { customCardRepository.insertCustomCard(any()) }
    }

    @Test
    fun `getCustomCard delegates to the repository`() = runBlocking {
        val card = CustomCard(id = 3, title = "Library Card", category = "Personal", cardNumber = "L-3")
        coEvery { customCardRepository.getCustomCardById(3) } returns card

        assertThat(viewModel.getCustomCard(3)).isEqualTo(card)
    }
}
