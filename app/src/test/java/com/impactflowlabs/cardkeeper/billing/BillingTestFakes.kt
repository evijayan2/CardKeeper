package com.impactflowlabs.cardkeeper.billing

import android.app.Activity
import com.impactflowlabs.cardkeeper.monetization.KARDS_PRO_SKU
import kotlinx.coroutines.CompletableDeferred

/** Shared configurable [BillingGateway] fake for billing and entitlement unit tests. */
internal class FakeBillingGateway : BillingGateway {
    override var onPurchasesUpdated: ((BillingGatewayResult<List<BillingPurchase>>) -> Unit)? = null
    var productResult: BillingGatewayResult<BillingProduct> =
        BillingGatewayResult.Success(BillingProduct(KARDS_PRO_SKU, "$4.99"))
    var purchasesResult: BillingGatewayResult<List<BillingPurchase>> =
        BillingGatewayResult.Success(emptyList())
    var acknowledgeResult: BillingGatewayResult<Unit> = BillingGatewayResult.Success(Unit)
    var launchResult: BillingGatewayResult<Unit> = BillingGatewayResult.Success(Unit)
    val acknowledgedTokens = mutableListOf<String>()
    var queryPurchasesCalls = 0
    var launchCalls = 0
    var launchGate: CompletableDeferred<Unit>? = null

    override suspend fun queryProduct(sku: String): BillingGatewayResult<BillingProduct> =
        productResult

    override suspend fun queryPurchases(): BillingGatewayResult<List<BillingPurchase>> {
        queryPurchasesCalls++
        return purchasesResult
    }

    override suspend fun acknowledgePurchase(purchaseToken: String): BillingGatewayResult<Unit> {
        acknowledgedTokens += purchaseToken
        return acknowledgeResult
    }

    override suspend fun launchPurchase(
        activity: Activity,
        sku: String
    ): BillingGatewayResult<Unit> {
        launchCalls++
        launchGate?.await()
        return launchResult
    }
}

/** Shared in-memory [EntitlementCacheStore] fake for billing and entitlement unit tests. */
internal class FakeCacheStore(var blob: String? = null) : EntitlementCacheStore {
    var writes = 0
    var deletes = 0
    var failWrites = false

    override fun read(): String? = blob

    override fun write(blob: String): Boolean {
        if (failWrites) return false
        this.blob = blob
        writes++
        return true
    }

    override fun delete() {
        blob = null
        deletes++
    }
}
