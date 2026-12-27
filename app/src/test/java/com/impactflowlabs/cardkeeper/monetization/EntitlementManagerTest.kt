package com.impactflowlabs.cardkeeper.monetization

import android.app.Activity
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.billing.BillingGateway
import com.impactflowlabs.cardkeeper.billing.BillingGatewayResult
import com.impactflowlabs.cardkeeper.billing.BillingProduct
import com.impactflowlabs.cardkeeper.billing.BillingPurchase
import com.impactflowlabs.cardkeeper.billing.BillingRepository
import com.impactflowlabs.cardkeeper.billing.EntitlementCacheStore
import com.impactflowlabs.cardkeeper.billing.GatewayPurchaseState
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
import com.impactflowlabs.cardkeeper.data.repository.DocumentRecordRepository
import com.impactflowlabs.cardkeeper.ui.viewmodel.AddItemViewModel
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EntitlementManagerTest {

    private val cacheKey = ByteArray(32) { 7 }
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private class FakeBillingGateway : BillingGateway {
        override var onPurchasesUpdated: ((BillingGatewayResult<List<BillingPurchase>>) -> Unit)? = null
        var purchasesResult: BillingGatewayResult<List<BillingPurchase>> =
            BillingGatewayResult.Success(emptyList())
        override suspend fun queryProduct(sku: String): BillingGatewayResult<BillingProduct> =
            BillingGatewayResult.Success(BillingProduct(sku, "$4.99"))
        override suspend fun queryPurchases(): BillingGatewayResult<List<BillingPurchase>> = purchasesResult
        override suspend fun acknowledgePurchase(purchaseToken: String): BillingGatewayResult<Unit> =
            BillingGatewayResult.Success(Unit)
        override suspend fun launchPurchase(activity: Activity, sku: String): BillingGatewayResult<Unit> =
            BillingGatewayResult.Success(Unit)
    }

    private class FakeCacheStore : EntitlementCacheStore {
        private var blob: String? = null
        override fun read(): String? = blob
        override fun write(blob: String): Boolean { this.blob = blob; return true }
        override fun delete() { blob = null }
    }

    private val financialRepository: com.impactflowlabs.cardkeeper.data.repository.FinancialRepository = mockk(relaxed = true)
    private val identityRepository: com.impactflowlabs.cardkeeper.data.repository.IdentityRepository = mockk(relaxed = true)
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
    private val mirrorRepository: DocumentRecordRepository = mockk(relaxed = true)

    @BeforeEach
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    private fun testScopeRepository(gateway: FakeBillingGateway) = BillingRepository(
        gateway = gateway,
        cacheStore = FakeCacheStore(),
        keyProvider = { cacheKey.copyOf() },
        scope = kotlinx.coroutines.CoroutineScope(Dispatchers.Unconfined),
        json = json
    )

    private fun manager(gateway: FakeBillingGateway, cardCount: Long): EntitlementManager {
        every { mirrorRepository.countAll() } returns cardCount
        return EntitlementManager(testScopeRepository(gateway), mirrorRepository)
    }

    private fun viewModel(gate: FeatureGate) = AddItemViewModel(
        financialRepository = financialRepository,
        identityRepository = identityRepository,
        passportRepository = passportRepository,
        greenCardRepository = greenCardRepository,
        aadharCardRepository = aadharCardRepository,
        giftCardRepository = giftCardRepository,
        panCardRepository = panCardRepository,
        rewardCardRepository = rewardCardRepository,
        insuranceCardRepository = insuranceCardRepository,
        customCardRepository = customCardRepository,
        expirationScheduler = expirationScheduler,
        organizationRepository = organizationRepository,
        documentRecordRepository = mirrorRepository,
        featureGate = gate
    )

    @Test
    fun `free gates enforce Option A limits`() = runTest {
        val gateway = FakeBillingGateway()
        val manager = manager(gateway, cardCount = 9L)

        assertThat(manager.isPro.value).isFalse()
        assertThat(manager.canAddCard()).isTrue()

        every { mirrorRepository.countAll() } returns 10L
        assertThat(manager.canAddCard()).isFalse()
        every { mirrorRepository.countAll() } returns 12L
        assertThat(manager.canAddCard()).isFalse()

        assertThat(manager.canEnableRegionPack(setOf("global"), "in")).isTrue()
        assertThat(manager.canEnableRegionPack(setOf("global", "in"), "in")).isTrue()
        assertThat(manager.canEnableRegionPack(setOf("global", "in"), "us")).isFalse()
        assertThat(manager.canEnableRegionPack(setOf("global", "in"), "global")).isTrue()
        assertThat(manager.canUseSelectivePdfExport()).isFalse()
        assertThat(manager.canExportRegions(setOf("in"))).isTrue()
        assertThat(manager.canExportRegions(setOf("in", "us"))).isFalse()
        assertThat(manager.canCreateCustomTemplate(2)).isTrue()
        assertThat(manager.canCreateCustomTemplate(3)).isFalse()
        assertThat(manager.canUseFamilyProfiles(0)).isTrue()
        assertThat(manager.canUseFamilyProfiles(1)).isFalse()
    }

    @Test
    fun `grandfathered user with 12 cards can edit and delete but cannot add a 13th`() = runBlocking {
        val gateway = FakeBillingGateway()
        val manager = manager(gateway, cardCount = 12L)
        val vm = viewModel(manager)

        val newAccount = FinancialAccount(
            id = 0,
            type = AccountType.CREDIT_CARD,
            institutionName = "Bank",
            accountName = "Card",
            holderName = "Holder",
            number = "4111"
        )
        assertThat(vm.saveFinancialAccount(newAccount)).isEqualTo(SaveOutcome.PRO_REQUIRED)
        coVerify(exactly = 0) { financialRepository.insertAccount(any()) }
        coVerify(exactly = 0) { mirrorRepository.upsert(any()) }

        val existingAccount = newAccount.copy(id = 7)
        assertThat(vm.saveFinancialAccount(existingAccount)).isEqualTo(SaveOutcome.SAVED)
        coVerify(exactly = 1) { financialRepository.updateAccount(match { it.id == 7 }) }
        coVerify(exactly = 1) { mirrorRepository.upsert(any()) }

        val identity = IdentityDocument(
            id = 3,
            type = DocumentType.DRIVER_LICENSE,
            country = "US",
            docNumber = "D123",
            holderName = "Holder"
        )
        vm.deleteIdentityDocument(identity)
        coVerify(exactly = 1) { identityRepository.deleteDocument(identity) }

        vm.proRequiredEvents.test {
            vm.saveIdentityDocument(
                id = 0,
                type = DocumentType.DRIVER_LICENSE,
                country = "US",
                docNumber = "D999",
                holder = "Holder",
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
            assertThat(awaitItem()).isEqualTo(ProTrigger.CARD_LIMIT)
        }
        coVerify(exactly = 0) { identityRepository.insertDocument(any()) }

        // Editing through the legacy id overload stays allowed while Free.
        vm.saveFinancialAccount(
            id = 7,
            type = AccountType.CREDIT_CARD,
            institution = "Bank",
            name = "Card",
            holder = "Holder",
            number = "4111",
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
        coVerify(exactly = 2) { financialRepository.updateAccount(match { it.id == 7 }) }
    }

    @Test
    fun `every legacy entity add overload returns PRO_REQUIRED at the free card limit`() = runBlocking {
        val manager = manager(FakeBillingGateway(), cardCount = 12L)
        val vm = viewModel(manager)

        val outcomes = listOf(
            vm.saveFinancialAccount(
                FinancialAccount(
                    id = 0,
                    type = AccountType.CREDIT_CARD,
                    institutionName = "Bank",
                    accountName = "Card",
                    holderName = "Holder",
                    number = "4111"
                )
            ),
            vm.saveIdentityDocument(
                IdentityDocument(
                    id = 0,
                    type = DocumentType.DRIVER_LICENSE,
                    country = "US",
                    docNumber = "D1",
                    holderName = "Holder"
                )
            ),
            vm.savePassport(Passport(id = 0, passportNumber = "P1", countryCode = "US")),
            vm.saveGreenCard(
                GreenCard(
                    id = 0,
                    surname = "S",
                    givenName = "G",
                    uscisNumber = "U1",
                    category = "IR1",
                    countryOfBirth = "IN",
                    dob = "1990-01-01",
                    sex = "M",
                    expiryDate = "2030-01-01",
                    residentSince = "2020-01-01"
                )
            ),
            vm.saveAadharCard(
                AadharCard(
                    id = 0,
                    referenceId = "ref",
                    holderName = "Holder",
                    dob = "1990",
                    gender = "M",
                    address = "Address",
                    maskedAadhaarNumber = "xxxx1234"
                )
            ),
            vm.saveGiftCard(GiftCard(id = 0, providerName = "Amazon", cardNumber = "123")),
            vm.savePanCard(PanCard(id = 0, panNumber = "ABCDE1234F", holderName = "Holder")),
            vm.saveRewardCard(RewardCard(id = 0, name = "Rewards", type = AccountType.REWARDS_CARD)),
            vm.saveInsuranceCard(
                InsuranceCard(
                    id = 0,
                    providerName = "Blue",
                    type = InsuranceCardType.MEDICAL,
                    policyNumber = "P1",
                    policyHolderName = "Holder"
                )
            ),
            vm.saveCustomCard(CustomCard(id = 0, title = "Ration", category = "Finance", cardNumber = "R1"))
        )

        assertThat(outcomes).containsExactlyElementsIn(List(10) { SaveOutcome.PRO_REQUIRED })
        coVerify(exactly = 0) { mirrorRepository.upsert(any()) }
        coVerify(exactly = 0) { customCardRepository.insertCustomCard(any()) }
    }

    @Test
    fun `instant unlock opens every active gate when Google Play confirms the purchase`() = runTest {
        val gateway = FakeBillingGateway()
        every { mirrorRepository.countAll() } returns 12L
        val repository = BillingRepository(
            gateway = gateway,
            cacheStore = FakeCacheStore(),
            keyProvider = { cacheKey.copyOf() },
            scope = this,
            json = json
        )
        val manager = EntitlementManager(repository, mirrorRepository)
        repository.reconcile()

        assertThat(manager.isPro.value).isFalse()
        assertThat(manager.canAddCard()).isFalse()
        assertThat(manager.canUseSelectivePdfExport()).isFalse()
        assertThat(manager.canEnableRegionPack(setOf("global", "in"), "us")).isFalse()
        assertThat(manager.canExportRegions(setOf("in", "us"))).isFalse()

        gateway.onPurchasesUpdated?.invoke(
            BillingGatewayResult.Success(
                listOf(
                    BillingPurchase(
                        products = listOf(KARDS_PRO_SKU),
                        purchaseToken = "tok-1",
                        purchaseState = GatewayPurchaseState.PURCHASED,
                        isAcknowledged = true
                    )
                )
            )
        )
        advanceUntilIdle()

        assertThat(manager.isPro.value).isTrue()
        assertThat(manager.canAddCard()).isTrue()
        assertThat(manager.canUseSelectivePdfExport()).isTrue()
        assertThat(manager.canEnableRegionPack(setOf("global", "in"), "us")).isTrue()
        assertThat(manager.canExportRegions(setOf("in", "us"))).isTrue()
        assertThat(manager.canCreateCustomTemplate(10)).isTrue()
        assertThat(manager.canUseFamilyProfiles(5)).isTrue()
    }
}
