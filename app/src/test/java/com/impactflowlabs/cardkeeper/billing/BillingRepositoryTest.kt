package com.impactflowlabs.cardkeeper.billing

import android.app.Activity
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.monetization.KARDS_PRO_SKU
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlin.coroutines.ContinuationInterceptor
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import com.impactflowlabs.cardkeeper.util.KardsJson
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BillingRepositoryTest {

    private val json = KardsJson
    private val cacheKey = ByteArray(32) { 3 }
    private var clock = 10_000L

    private fun encryptedCache(cache: EntitlementCache, key: ByteArray = cacheKey): String =
        EntitlementCacheCodec.encode(cache, key, json)!!

    private fun verifiedEntitlement(token: String = "tok-1") = CachedEntitlement(
        sku = KARDS_PRO_SKU,
        purchaseToken = token,
        purchaseState = EntitlementCacheCodec.STATE_PURCHASED,
        acknowledgedAt = 500L,
        lastVerifiedAt = 600L
    )

    private fun purchase(
        token: String = "tok-1",
        state: GatewayPurchaseState = GatewayPurchaseState.PURCHASED,
        acknowledged: Boolean = false,
        products: List<String> = listOf(KARDS_PRO_SKU)
    ) = BillingPurchase(
        products = products,
        purchaseToken = token,
        purchaseState = state,
        isAcknowledged = acknowledged
    )

    private fun TestScope.newRepository(
        gateway: FakeBillingGateway,
        store: FakeCacheStore,
        keyProvider: () -> ByteArray? = { cacheKey.copyOf() }
    ) = BillingRepository(
        gateway = gateway,
        cacheStore = store,
        keyProvider = keyProvider,
        now = { clock },
        scope = this,
        json = json,
        ioDispatcher = coroutineContext[ContinuationInterceptor] as CoroutineDispatcher
    )

    @Test
    fun `offline cold start trusts cached encrypted Pro and keeps restore state`() = runTest {
        val gateway = FakeBillingGateway().apply {
            purchasesResult = BillingGatewayResult.Failure(BillingFailureReason.NETWORK_ERROR)
        }
        val store = FakeCacheStore(
            encryptedCache(
                EntitlementCache(
                    entitlement = verifiedEntitlement(),
                    priceText = "$4.99"
                )
            )
        )
        val originalBlob = store.blob
        val repo = newRepository(gateway, store)

        repo.reconcile()

        val state = repo.state.value
        assertThat(state.isPro).isTrue()
        assertThat(state.isPending).isFalse()
        assertThat(state.priceText).isEqualTo("$4.99")
        assertThat(state.storeAvailable).isFalse()
        assertThat(state.canBuy).isFalse()
        assertThat(store.blob).isEqualTo(originalBlob)
        assertThat(store.deletes).isEqualTo(0)
        assertThat(gateway.acknowledgedTokens).isEmpty()
    }

    @Test
    fun `cached pending purchase never unlocks Pro`() = runTest {
        val gateway = FakeBillingGateway().apply {
            purchasesResult = BillingGatewayResult.Failure(BillingFailureReason.STORE_UNAVAILABLE)
        }
        val store = FakeCacheStore(
            encryptedCache(EntitlementCache(pendingSku = KARDS_PRO_SKU))
        )
        val repo = newRepository(gateway, store)

        repo.reconcile()

        assertThat(repo.state.value.isPro).isFalse()
        assertThat(repo.state.value.isPending).isTrue()
    }

    @Test
    fun `verified purchase is persisted encrypted, acknowledged once and unlocks Pro`() = runTest {
        val gateway = FakeBillingGateway()
        val store = FakeCacheStore()
        val repo = newRepository(gateway, store)

        repo.reconcile()
        assertThat(repo.state.value.isPro).isFalse()
        assertThat(repo.state.value.canBuy).isTrue()
        assertThat(repo.state.value.priceText).isEqualTo("$4.99")

        gateway.onPurchasesUpdated?.invoke(
            BillingGatewayResult.Success(listOf(purchase(acknowledged = false)))
        )
        advanceUntilIdle()

        val state = repo.state.value
        assertThat(state.isPro).isTrue()
        assertThat(repo.isPro.value).isTrue()
        assertThat(state.isPending).isFalse()
        assertThat(state.canBuy).isFalse()
        assertThat(gateway.acknowledgedTokens).containsExactly("tok-1")
        assertThat(store.blob).isNotNull()
        assertThat(store.blob).doesNotContain("tok-1")

        val persisted = EntitlementCacheCodec.decode(store.blob!!, cacheKey, json)!!
        assertThat(persisted.entitlement?.sku).isEqualTo(KARDS_PRO_SKU)
        assertThat(persisted.entitlement?.purchaseToken).isEqualTo("tok-1")
        assertThat(persisted.entitlement?.purchaseState).isEqualTo("PURCHASED")
        assertThat(persisted.entitlement?.acknowledgedAt).isEqualTo(clock)
        assertThat(persisted.entitlement?.lastVerifiedAt).isEqualTo(clock)
        assertThat(persisted.pendingSku).isNull()
    }

    @Test
    fun `pending purchase never unlocks and unlocks after Play confirms it`() = runTest {
        val gateway = FakeBillingGateway()
        val store = FakeCacheStore()
        val repo = newRepository(gateway, store)

        repo.reconcile()
        gateway.onPurchasesUpdated?.invoke(
            BillingGatewayResult.Success(
                listOf(purchase(state = GatewayPurchaseState.PENDING, acknowledged = false))
            )
        )
        advanceUntilIdle()

        assertThat(repo.state.value.isPro).isFalse()
        assertThat(repo.state.value.isPending).isTrue()
        assertThat(repo.state.value.canBuy).isFalse()
        assertThat(repo.state.value.message).isEqualTo(BillingRepository.PENDING_PURCHASE_MESSAGE)
        assertThat(gateway.acknowledgedTokens).isEmpty()
        val pendingCache = EntitlementCacheCodec.decode(store.blob!!, cacheKey, json)!!
        assertThat(pendingCache.entitlement).isNull()
        assertThat(pendingCache.pendingSku).isEqualTo(KARDS_PRO_SKU)

        // Later reconcile sees the confirmed PURCHASED purchase.
        gateway.purchasesResult = BillingGatewayResult.Success(
            listOf(purchase(state = GatewayPurchaseState.PURCHASED, acknowledged = false))
        )
        clock += 2_000L
        repo.reconcile()

        val state = repo.state.value
        assertThat(state.isPro).isTrue()
        assertThat(state.isPending).isFalse()
        assertThat(gateway.acknowledgedTokens).containsExactly("tok-1")
        val confirmedCache = EntitlementCacheCodec.decode(store.blob!!, cacheKey, json)!!
        assertThat(confirmedCache.entitlement?.purchaseToken).isEqualTo("tok-1")
        assertThat(confirmedCache.entitlement?.acknowledgedAt).isEqualTo(clock)
        assertThat(confirmedCache.pendingSku).isNull()
    }

    @Test
    fun `confirmed empty purchase list revokes cached Pro but keeps cached price`() = runTest {
        val gateway = FakeBillingGateway()
        val store = FakeCacheStore(
            encryptedCache(
                EntitlementCache(
                    entitlement = verifiedEntitlement(),
                    priceText = "$4.99"
                )
            )
        )
        val repo = newRepository(gateway, store)

        repo.reconcile()

        val state = repo.state.value
        assertThat(state.isPro).isFalse()
        assertThat(state.storeAvailable).isTrue()
        assertThat(state.priceText).isEqualTo("$4.99")
        assertThat(state.canBuy).isTrue()
        assertThat(state.message).isEqualTo("Kards Pro is no longer active.")
        val persisted = EntitlementCacheCodec.decode(store.blob!!, cacheKey, json)!!
        assertThat(persisted.entitlement).isNull()
        assertThat(persisted.priceText).isEqualTo("$4.99")
    }

    @Test
    fun `acknowledge failure keeps Pro and retries on the next reconcile`() = runTest {
        val gateway = FakeBillingGateway().apply {
            purchasesResult = BillingGatewayResult.Success(
                listOf(purchase(acknowledged = false))
            )
            acknowledgeResult = BillingGatewayResult.Failure(BillingFailureReason.SERVICE_ERROR)
        }
        val store = FakeCacheStore()
        val repo = newRepository(gateway, store)

        repo.reconcile()

        assertThat(repo.state.value.isPro).isTrue()
        assertThat(gateway.acknowledgedTokens).containsExactly("tok-1")
        val first = EntitlementCacheCodec.decode(store.blob!!, cacheKey, json)!!
        assertThat(first.entitlement?.acknowledgedAt).isNull()
        assertThat(first.entitlement?.lastVerifiedAt).isEqualTo(clock)

        gateway.acknowledgeResult = BillingGatewayResult.Success(Unit)
        clock += 2_000L
        repo.reconcile()

        assertThat(gateway.acknowledgedTokens).containsExactly("tok-1", "tok-1")
        val second = EntitlementCacheCodec.decode(store.blob!!, cacheKey, json)!!
        assertThat(second.entitlement?.acknowledgedAt).isEqualTo(clock)
        assertThat(second.entitlement?.lastVerifiedAt).isEqualTo(clock)
    }

    @Test
    fun `already acknowledged purchase is not acknowledged again`() = runTest {
        val gateway = FakeBillingGateway().apply {
            purchasesResult = BillingGatewayResult.Success(
                listOf(purchase(acknowledged = true))
            )
        }
        val store = FakeCacheStore()
        val repo = newRepository(gateway, store)

        repo.reconcile()

        assertThat(repo.state.value.isPro).isTrue()
        assertThat(gateway.acknowledgedTokens).isEmpty()
        val persisted = EntitlementCacheCodec.decode(store.blob!!, cacheKey, json)!!
        assertThat(persisted.entitlement?.acknowledgedAt).isEqualTo(clock)
    }

    @Test
    fun `restore purchases restores Pro and reports when nothing is found`() = runTest {
        val gateway = FakeBillingGateway().apply {
            purchasesResult = BillingGatewayResult.Success(listOf(purchase(acknowledged = true)))
        }
        val store = FakeCacheStore()
        val repo = newRepository(gateway, store)

        repo.restorePurchases()
        assertThat(repo.state.value.isPro).isTrue()
        assertThat(repo.state.value.isBusy).isFalse()
        assertThat(repo.state.value.message).isEqualTo("Kards Pro unlocked.")
        assertThat(gateway.acknowledgedTokens).isEmpty()

        // New device/account without the purchase.
        val emptyGateway = FakeBillingGateway()
        val emptyRepo = newRepository(emptyGateway, FakeCacheStore())
        emptyRepo.restorePurchases()
        assertThat(emptyRepo.state.value.isPro).isFalse()
        assertThat(emptyRepo.state.value.isBusy).isFalse()
        assertThat(emptyRepo.state.value.message).isEqualTo("No purchases to restore.")
    }

    @Test
    fun `clearing only the stale status message keeps a fresh restore result`() = runTest {
        val repo = newRepository(FakeBillingGateway(), FakeCacheStore())
        repo.restorePurchases()
        assertThat(repo.state.value.message).isEqualTo("No purchases to restore.")

        // A different message (for example a result that arrived while opening) survives.
        repo.clearMessageIf("Purchase canceled.")
        assertThat(repo.state.value.message).isEqualTo("No purchases to restore.")

        repo.clearMessageIf("No purchases to restore.")
        assertThat(repo.state.value.message).isNull()
        assertThat(repo.state.value.isPro).isFalse()
        assertThat(repo.state.value.canBuy).isTrue()
    }

    @Test
    fun `corrupt or undecryptable cache fails closed and is removed without crashing`() = runTest {
        val gateway = FakeBillingGateway().apply {
            purchasesResult = BillingGatewayResult.Failure(BillingFailureReason.STORE_UNAVAILABLE)
        }
        val corruptStore = FakeCacheStore("corrupt-cache-blob")
        val corruptRepo = newRepository(gateway, corruptStore)

        corruptRepo.reconcile()

        assertThat(corruptRepo.state.value.isPro).isFalse()
        assertThat(corruptStore.deletes).isEqualTo(1)
        assertThat(corruptStore.blob).isNull()

        val otherKey = EntitlementCrypto.deriveKey(ByteArray(32) { 9 })
        val wrongKeyStore = FakeCacheStore(
            encryptedCache(EntitlementCache(entitlement = verifiedEntitlement()), key = otherKey)
        )
        val wrongKeyRepo = newRepository(gateway, wrongKeyStore)

        wrongKeyRepo.reconcile()

        assertThat(wrongKeyRepo.state.value.isPro).isFalse()
        assertThat(wrongKeyStore.deletes).isEqualTo(1)
        assertThat(wrongKeyStore.blob).isNull()
    }

    @Test
    fun `tampered entitlement fields inside a valid cache fail closed`() = runTest {
        val gateway = FakeBillingGateway().apply {
            purchasesResult = BillingGatewayResult.Failure(BillingFailureReason.STORE_UNAVAILABLE)
        }
        val pendingAsEntitlement = CachedEntitlement(
            sku = KARDS_PRO_SKU,
            purchaseToken = "tok-1",
            purchaseState = "PENDING",
            acknowledgedAt = null,
            lastVerifiedAt = 600L
        )
        val store = FakeCacheStore(
            encryptedCache(EntitlementCache(entitlement = pendingAsEntitlement))
        )
        val repo = newRepository(gateway, store)

        repo.reconcile()

        assertThat(repo.state.value.isPro).isFalse()
    }

    @Test
    fun `store unavailable disables buy and restore reports the failure`() = runTest {
        val gateway = FakeBillingGateway().apply {
            purchasesResult = BillingGatewayResult.Failure(BillingFailureReason.STORE_UNAVAILABLE)
        }
        val store = FakeCacheStore()
        val repo = newRepository(gateway, store)

        repo.reconcile()
        assertThat(repo.state.value.storeAvailable).isFalse()
        assertThat(repo.state.value.canBuy).isFalse()

        repo.startPurchase(mockk<Activity>(relaxed = true))
        assertThat(gateway.launchCalls).isEqualTo(0)

        repo.restorePurchases()
        assertThat(repo.state.value.isPro).isFalse()
        assertThat(repo.state.value.isBusy).isFalse()
        assertThat(repo.state.value.message)
            .isEqualTo("Google Play Store is unavailable on this device.")
    }

    @Test
    fun `cached price is shown when offline after a previous online check`() = runTest {
        val gateway = FakeBillingGateway()
        val store = FakeCacheStore()
        val onlineRepo = newRepository(gateway, store)
        onlineRepo.reconcile()
        assertThat(onlineRepo.state.value.priceText).isEqualTo("$4.99")

        val offlineGateway = FakeBillingGateway().apply {
            purchasesResult = BillingGatewayResult.Failure(BillingFailureReason.NETWORK_ERROR)
        }
        val offlineRepo = newRepository(offlineGateway, store)
        offlineRepo.reconcile()

        assertThat(offlineRepo.state.value.priceText).isEqualTo("$4.99")
        assertThat(offlineRepo.state.value.storeAvailable).isFalse()
        assertThat(offlineRepo.state.value.canBuy).isFalse()
    }

    @Test
    fun `product details failure keeps the store reachable but disables buy`() = runTest {
        val gateway = FakeBillingGateway().apply {
            productResult = BillingGatewayResult.Failure(BillingFailureReason.ITEM_UNAVAILABLE)
        }
        val repo = newRepository(gateway, FakeCacheStore())

        repo.reconcile()

        assertThat(repo.state.value.storeAvailable).isTrue()
        assertThat(repo.state.value.canBuy).isFalse()
        assertThat(repo.state.value.priceText).isNull()

        // Product details failure must not throttle an immediate retry.
        gateway.productResult = BillingGatewayResult.Success(BillingProduct(KARDS_PRO_SKU, "$4.99"))
        repo.reconcile()
        assertThat(repo.state.value.canBuy).isTrue()
        assertThat(repo.state.value.priceText).isEqualTo("$4.99")
    }

    @Test
    fun `rapid resumes are throttled to one silent reconcile`() = runTest {
        val gateway = FakeBillingGateway()
        val repo = newRepository(gateway, FakeCacheStore())

        repo.reconcile()
        repo.reconcile()
        assertThat(gateway.queryPurchasesCalls).isEqualTo(1)

        clock += BillingRepository.RECONCILE_THROTTLE_MS + 1
        repo.reconcile()
        assertThat(gateway.queryPurchasesCalls).isEqualTo(2)
    }

    @Test
    fun `failed silent reconcile is not throttled so an immediate retry succeeds`() = runTest {
        val gateway = FakeBillingGateway().apply {
            purchasesResult = BillingGatewayResult.Failure(BillingFailureReason.NETWORK_ERROR)
        }
        val repo = newRepository(gateway, FakeCacheStore())

        repo.reconcile()
        assertThat(gateway.queryPurchasesCalls).isEqualTo(1)
        assertThat(repo.state.value.storeAvailable).isFalse()

        gateway.purchasesResult = BillingGatewayResult.Success(emptyList())
        repo.reconcile()

        assertThat(gateway.queryPurchasesCalls).isEqualTo(2)
        assertThat(repo.state.value.storeAvailable).isTrue()
        assertThat(repo.state.value.canBuy).isTrue()

        // A successful sync restores throttling for rapid follow-up resumes.
        clock += 200L
        repo.reconcile()
        assertThat(gateway.queryPurchasesCalls).isEqualTo(2)
    }

    @Test
    fun `empty or unrelated purchase updates do not report cancellation`() = runTest {
        val gateway = FakeBillingGateway().apply {
            purchasesResult = BillingGatewayResult.Failure(BillingFailureReason.STORE_UNAVAILABLE)
        }
        val repo = newRepository(gateway, FakeCacheStore())
        repo.reconcile()
        assertThat(repo.state.value.storeAvailable).isFalse()

        gateway.onPurchasesUpdated?.invoke(BillingGatewayResult.Success(emptyList()))
        advanceUntilIdle()

        assertThat(repo.state.value.message).isNull()
        assertThat(repo.state.value.isPro).isFalse()
        assertThat(repo.state.value.storeAvailable).isTrue()

        gateway.onPurchasesUpdated?.invoke(
            BillingGatewayResult.Success(listOf(purchase(products = listOf("other_sku"))))
        )
        advanceUntilIdle()

        assertThat(repo.state.value.message).isNull()
        assertThat(repo.state.value.isPro).isFalse()
    }

    @Test
    fun `declined billing unavailable purchase update keeps buy enabled for retry`() = runTest {
        val gateway = FakeBillingGateway()
        val repo = newRepository(gateway, FakeCacheStore())
        repo.reconcile()
        assertThat(repo.state.value.canBuy).isTrue()

        gateway.onPurchasesUpdated?.invoke(
            BillingGatewayResult.Failure(BillingFailureReason.STORE_UNAVAILABLE)
        )
        advanceUntilIdle()

        assertThat(repo.state.value.storeAvailable).isTrue()
        assertThat(repo.state.value.canBuy).isTrue()
        assertThat(repo.state.value.message)
            .isEqualTo("Purchase could not be completed. Try again.")
    }

    @Test
    fun `silent reconcile on resume keeps a declined payment message`() = runTest {
        val gateway = FakeBillingGateway()
        val repo = newRepository(gateway, FakeCacheStore())
        repo.reconcile()

        gateway.onPurchasesUpdated?.invoke(
            BillingGatewayResult.Failure(BillingFailureReason.STORE_UNAVAILABLE)
        )
        advanceUntilIdle()
        assertThat(repo.state.value.message)
            .isEqualTo("Purchase could not be completed. Try again.")

        // Returning from the Play sheet triggers a silent reconcile after the throttle window.
        clock += BillingRepository.RECONCILE_THROTTLE_MS + 1
        repo.reconcile()

        assertThat(repo.state.value.message)
            .isEqualTo("Purchase could not be completed. Try again.")
    }

    @Test
    fun `start purchase handles launch failure, success and cancellation`() = runTest {
        val gateway = FakeBillingGateway()
        val repo = newRepository(gateway, FakeCacheStore())
        repo.reconcile()
        assertThat(repo.state.value.canBuy).isTrue()
        val activity = mockk<Activity>(relaxed = true)

        gateway.launchResult = BillingGatewayResult.Failure(BillingFailureReason.BILLING_ERROR)
        repo.startPurchase(activity)
        assertThat(repo.state.value.message).isEqualTo("Purchase could not be completed. Try again.")
        assertThat(repo.state.value.isBusy).isFalse()
        assertThat(gateway.launchCalls).isEqualTo(1)

        gateway.launchResult = BillingGatewayResult.Success(Unit)
        repo.startPurchase(activity)
        assertThat(gateway.launchCalls).isEqualTo(2)
        // Busy stays true until the Play purchase callback closes the sheet.
        assertThat(repo.state.value.isBusy).isTrue()
        assertThat(repo.state.value.canBuy).isFalse()

        gateway.onPurchasesUpdated?.invoke(
            BillingGatewayResult.Failure(BillingFailureReason.USER_CANCELED)
        )
        advanceUntilIdle()
        assertThat(repo.state.value.message).isEqualTo("Purchase canceled.")
        assertThat(repo.state.value.isPro).isFalse()
        assertThat(repo.state.value.isBusy).isFalse()
        assertThat(repo.state.value.canBuy).isTrue()
    }

    @Test
    fun `cache persist failure is reported and keeps verified Pro in memory`() = runTest {
        val gateway = FakeBillingGateway().apply {
            purchasesResult = BillingGatewayResult.Success(
                listOf(purchase(acknowledged = true))
            )
        }
        val store = FakeCacheStore().apply { failWrites = true }
        val repo = newRepository(gateway, store)

        repo.reconcile()

        assertThat(repo.state.value.isPro).isTrue()
        assertThat(repo.state.value.message)
            .isEqualTo(BillingRepository.PERSIST_FAILED_MESSAGE)
        assertThat(store.blob).isNull()
    }

    @Test
    fun `cache store read and write run on the injected io dispatcher`() = runTest {
        val threads = mutableListOf<String>()
        val store = object : EntitlementCacheStore {
            override fun read(): String? {
                threads += Thread.currentThread().name
                return null
            }

            override fun write(blob: String): Boolean {
                threads += Thread.currentThread().name
                return true
            }

            override fun delete() = Unit
        }
        val ioDispatcher = java.util.concurrent.Executors
            .newSingleThreadExecutor { runnable -> Thread(runnable, "billing-io") }
            .asCoroutineDispatcher()
        try {
            val gateway = FakeBillingGateway().apply {
                purchasesResult = BillingGatewayResult.Success(
                    listOf(purchase(acknowledged = true))
                )
            }
            val repo = BillingRepository(
                gateway = gateway,
                cacheStore = store,
                keyProvider = { cacheKey.copyOf() },
                now = { clock },
                scope = this,
                json = json,
                ioDispatcher = ioDispatcher
            )

            repo.reconcile()
        } finally {
            ioDispatcher.close()
        }
        assertThat(threads).isNotEmpty()
        assertThat(threads).containsExactlyElementsIn(threads.map { "billing-io" })
    }

    @Test
    fun `cancelled purchase launch resets busy without a false error`() = runTest {
        val gateway = FakeBillingGateway()
        val repo = newRepository(gateway, FakeCacheStore())
        repo.reconcile()
        val activity = mockk<Activity>(relaxed = true)
        gateway.launchGate = CompletableDeferred()

        val job = launch { repo.startPurchase(activity) }
        runCurrent()
        assertThat(repo.state.value.isBusy).isTrue()
        assertThat(repo.state.value.canBuy).isFalse()

        job.cancelAndJoin()

        val state = repo.state.value
        assertThat(state.isBusy).isFalse()
        assertThat(state.message).isNull()
        assertThat(state.isPro).isFalse()
        assertThat(state.canBuy).isTrue()
        assertThat(gateway.launchCalls).isEqualTo(1)
    }

    @Test
    fun `already owned purchase recovers Pro through restore`() = runTest {
        val gateway = FakeBillingGateway().apply {
            launchResult = BillingGatewayResult.Failure(BillingFailureReason.ITEM_ALREADY_OWNED)
        }
        val repo = newRepository(gateway, FakeCacheStore())
        repo.reconcile()
        assertThat(repo.state.value.canBuy).isTrue()
        val activity = mockk<Activity>(relaxed = true)

        gateway.purchasesResult = BillingGatewayResult.Success(
            listOf(purchase(acknowledged = true))
        )
        repo.startPurchase(activity)

        val state = repo.state.value
        assertThat(state.isPro).isTrue()
        assertThat(state.isBusy).isFalse()
        assertThat(state.message).isEqualTo("Kards Pro unlocked.")
        assertThat(gateway.acknowledgedTokens).isEmpty()
        assertThat(gateway.queryPurchasesCalls).isEqualTo(2)
    }

    @Test
    fun `reconcile clears stuck busy state when purchase callback never arrives`() = runTest {
        val gateway = FakeBillingGateway()
        val repo = newRepository(gateway, FakeCacheStore())
        repo.reconcile()
        val activity = mockk<Activity>(relaxed = true)

        gateway.launchResult = BillingGatewayResult.Success(Unit)
        repo.startPurchase(activity)
        assertThat(repo.state.value.isBusy).isTrue()
        assertThat(repo.state.value.canBuy).isFalse()

        // Callback never arrives; user returns and reconcile() runs even inside the throttle window.
        clock += 200L
        repo.reconcile()

        assertThat(repo.state.value.isBusy).isFalse()
        assertThat(repo.state.value.canBuy).isTrue()
        assertThat(gateway.queryPurchasesCalls).isEqualTo(2)
    }

    @Test
    fun `start purchase clears stuck busy state after timeout when callback never arrives`() = runTest {
        val gateway = FakeBillingGateway()
        val repo = newRepository(gateway, FakeCacheStore())
        repo.reconcile()
        val activity = mockk<Activity>(relaxed = true)

        gateway.launchResult = BillingGatewayResult.Success(Unit)
        repo.startPurchase(activity)
        assertThat(repo.state.value.isBusy).isTrue()

        clock += BillingRepository.PURCHASE_BUSY_TIMEOUT_MS
        repo.startPurchase(activity)

        assertThat(gateway.launchCalls).isEqualTo(2)
    }

    @Test
    fun `missing key fails closed without deleting the cache blob`() = runTest {
        val gateway = FakeBillingGateway().apply {
            purchasesResult = BillingGatewayResult.Failure(BillingFailureReason.STORE_UNAVAILABLE)
        }
        val store = FakeCacheStore(
            encryptedCache(EntitlementCache(entitlement = verifiedEntitlement()))
        )
        val originalBlob = store.blob
        val repo = newRepository(gateway, store, keyProvider = { null })

        repo.reconcile()

        assertThat(repo.state.value.isPro).isFalse()
        assertThat(store.blob).isEqualTo(originalBlob)
        assertThat(store.deletes).isEqualTo(0)
    }
}
