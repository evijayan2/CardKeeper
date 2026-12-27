package com.impactflowlabs.cardkeeper.monetization

import android.app.Activity
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.billing.BillingGateway
import com.impactflowlabs.cardkeeper.billing.BillingGatewayResult
import com.impactflowlabs.cardkeeper.billing.BillingProduct
import com.impactflowlabs.cardkeeper.billing.BillingPurchase
import com.impactflowlabs.cardkeeper.billing.BillingRepository
import com.impactflowlabs.cardkeeper.billing.EntitlementCacheStore
import com.impactflowlabs.cardkeeper.billing.GatewayPurchaseState
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.data.repository.DocumentRecordRepository
import com.impactflowlabs.cardkeeper.ui.document.saveDynamicDocumentGated
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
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

    private val documentRecordRepository: DocumentRecordRepository = mockk(relaxed = true)

    private fun manager(gateway: FakeBillingGateway, cardCount: Long): EntitlementManager {
        every { documentRecordRepository.countAll() } returns cardCount
        val repository = BillingRepository(
            gateway = gateway,
            cacheStore = FakeCacheStore(),
            keyProvider = { cacheKey.copyOf() },
            json = json
        )
        return EntitlementManager(repository, documentRecordRepository)
    }

    private fun sampleRecord(id: String = "doc:1") = DocumentRecord(
        id = id,
        qualifiedTypeId = "global:credit_card",
        packId = "global",
        category = "finance",
        displayTitle = "Card",
        fieldsJson = "{}",
        createdAt = 1L,
        updatedAt = 1L
    )

    @Test
    fun `free gates enforce Option A limits`() = runTest {
        val gateway = FakeBillingGateway()
        val manager = manager(gateway, cardCount = 9L)

        assertThat(manager.isPro.value).isFalse()
        assertThat(manager.canAddCard()).isTrue()

        every { documentRecordRepository.countAll() } returns 10L
        assertThat(manager.canAddCard()).isFalse()
        every { documentRecordRepository.countAll() } returns 12L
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
    fun `grandfathered user with 12 cards can edit but cannot add a new dynamic document`() = runTest {
        val manager = manager(FakeBillingGateway(), cardCount = 12L)
        var savedCount = 0

        val blocked = saveDynamicDocumentGated(isNewRecord = true, featureGate = manager) {
            savedCount += 1
            documentRecordRepository.upsert(sampleRecord("doc:new"))
        }
        assertThat(blocked).isEqualTo(SaveOutcome.PRO_REQUIRED)
        assertThat(savedCount).isEqualTo(0)
        coVerify(exactly = 0) { documentRecordRepository.upsert(any()) }

        val edited = saveDynamicDocumentGated(isNewRecord = false, featureGate = manager) {
            savedCount += 1
            documentRecordRepository.upsert(sampleRecord("doc:existing"))
        }
        assertThat(edited).isEqualTo(SaveOutcome.SAVED)
        assertThat(savedCount).isEqualTo(1)
        coVerify(exactly = 1) { documentRecordRepository.upsert(match { it.id == "doc:existing" }) }
    }

    @Test
    fun `instant unlock opens every active gate when Google Play confirms the purchase`() = runTest {
        val gateway = FakeBillingGateway()
        every { documentRecordRepository.countAll() } returns 12L
        val repository = BillingRepository(
            gateway = gateway,
            cacheStore = FakeCacheStore(),
            keyProvider = { cacheKey.copyOf() },
            scope = this,
            json = json
        )
        val manager = EntitlementManager(repository, documentRecordRepository)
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
