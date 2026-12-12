package com.impactflowlabs.cardkeeper.ui.viewmodel

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.data.entity.AccountType
import com.impactflowlabs.cardkeeper.data.entity.FinancialAccount
import com.impactflowlabs.cardkeeper.data.repository.FinancialRepository
import com.impactflowlabs.cardkeeper.data.repository.GiftCardRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@ExperimentalCoroutinesApi
class ViewItemViewModelTest {

    private lateinit var viewModel: ViewItemViewModel
    private val repository: FinancialRepository = mockk(relaxed = true)
    private val giftCardRepository: GiftCardRepository = mockk(relaxed = true)
    private val identityRepository: com.impactflowlabs.cardkeeper.data.repository.IdentityRepository = mockk(relaxed = true)
    private val passportRepository: com.impactflowlabs.cardkeeper.data.repository.PassportRepository = mockk(relaxed = true)
    private val greenCardRepository: com.impactflowlabs.cardkeeper.data.repository.GreenCardRepository = mockk(relaxed = true)
    private val aadharCardRepository: com.impactflowlabs.cardkeeper.data.repository.AadharCardRepository = mockk(relaxed = true)
    private val panCardRepository: com.impactflowlabs.cardkeeper.data.repository.PanCardRepository = mockk(relaxed = true)
    private val rewardCardRepository: com.impactflowlabs.cardkeeper.data.repository.RewardCardRepository = mockk(relaxed = true)
    private val insuranceCardRepository: com.impactflowlabs.cardkeeper.data.repository.InsuranceCardRepository = mockk(relaxed = true)
    private val organizationRepository: com.impactflowlabs.cardkeeper.data.repository.OrganizationRepository = mockk(relaxed = true)

    @BeforeEach
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = ViewItemViewModel(
            repository, 
            giftCardRepository, 
            identityRepository, 
            passportRepository, 
            greenCardRepository, 
            aadharCardRepository,
            panCardRepository,
            rewardCardRepository,
            insuranceCardRepository,
            organizationRepository
        )
    }

    @Test
    fun `loadAccount should update selectedAccount`() = runTest {
        val account = FinancialAccount(id = 1, institutionName = "Test Bank", type = AccountType.BANK_ACCOUNT, accountName = "Test Account", holderName = "John Doe", number = "12345")
        coEvery { repository.getAccountById(1) } returns account

        viewModel.loadAccount(1)

        viewModel.selectedAccount.test {
            assertThat(awaitItem()).isEqualTo(account)
        }
    }

    @Test
    fun `setFullScreenImage should update fullScreenImage`() = runTest {
        val path = "/path/to/image.jpg"
        viewModel.setFullScreenImage(path)

        viewModel.fullScreenImage.test {
            assertThat(awaitItem()).isEqualTo(path)
        }
        assertThat(viewModel.fullScreenImagePaths.value).containsExactly(path)
    }

    @Test
    fun `setFullScreenImage should retain ordered filtered gallery paths and selection`() = runTest {
        viewModel.setFullScreenImage(
            "/path/back.jpg",
            listOf("/path/front.jpg", "", "  ", "/path/back.jpg", "/path/front.jpg")
        )

        viewModel.fullScreenImage.test {
            assertThat(awaitItem()).isEqualTo("/path/back.jpg")
        }
        viewModel.fullScreenImagePaths.test {
            assertThat(awaitItem()).containsExactly(
                "/path/front.jpg",
                "/path/back.jpg"
            ).inOrder()
        }
    }

    @Test
    fun `setFullScreenImage should not open a different image when selection is unavailable`() {
        viewModel.setFullScreenImage("/missing.jpg", listOf("/path/front.jpg", "/path/back.jpg"))

        assertThat(viewModel.fullScreenImage.value).isNull()
    }

    @Test
    fun `setFullScreenImage should replace gallery paths for the newly selected item`() {
        viewModel.setFullScreenImage("/item-a/front.jpg", listOf("/item-a/front.jpg", "/item-a/back.jpg"))
        viewModel.setFullScreenImage("/item-b/back.jpg", listOf("/item-b/front.jpg", "/item-b/back.jpg"))

        assertThat(viewModel.fullScreenImagePaths.value).containsExactly(
            "/item-b/front.jpg",
            "/item-b/back.jpg"
        ).inOrder()
    }

    @Test
    fun `setFullScreenImage should preserve barcode and QR dedicated states`() = runTest {
        viewModel.setFullScreenImage("BARCODE:123456")
        assertThat(viewModel.fullScreenImage.value).isEqualTo("BARCODE:123456")
        assertThat(viewModel.fullScreenImagePaths.value).isEmpty()

        viewModel.setFullScreenImage("QR:hello")
        assertThat(viewModel.fullScreenImage.value).isEqualTo("QR:hello")
        assertThat(viewModel.fullScreenImagePaths.value).isEmpty()
    }

    @Test
    fun `deleteAccount should call repository`() = runTest {
        val account = FinancialAccount(id = 1, institutionName = "Test Bank", type = AccountType.BANK_ACCOUNT, accountName = "Test Account", holderName = "John Doe", number = "12345")
        viewModel.deleteAccount(account)
        coVerify { repository.deleteAccount(account) }
        coVerify { organizationRepository.deleteAssignment("financial", account.id) }
    }
}
