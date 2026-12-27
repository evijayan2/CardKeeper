package com.impactflowlabs.cardkeeper.billing

import android.app.Activity

/** Normalized Play Billing failures so repository logic stays JVM-testable. */
enum class BillingFailureReason {
    STORE_UNAVAILABLE,
    NETWORK_ERROR,
    SERVICE_ERROR,
    ITEM_UNAVAILABLE,
    USER_CANCELED,
    BILLING_ERROR
}

enum class GatewayPurchaseState { PURCHASED, PENDING, UNSPECIFIED }

data class BillingProduct(
    val productId: String,
    val formattedPrice: String?
)

data class BillingPurchase(
    val products: List<String>,
    val purchaseToken: String,
    val purchaseState: GatewayPurchaseState,
    val isAcknowledged: Boolean,
    val orderId: String?
)

sealed interface BillingGatewayResult<out T> {
    data class Success<T>(val value: T) : BillingGatewayResult<T>
    data class Failure(val reason: BillingFailureReason) : BillingGatewayResult<Nothing>
}

/**
 * Thin seam over `BillingClient` (KARDS-303). The production implementation is
 * [PlayBillingGateway]; JVM tests use a fake.
 */
interface BillingGateway {
    /** Receives Play purchase updates (including USER_CANCELED) on the main thread. */
    var onPurchasesUpdated: ((BillingGatewayResult<List<BillingPurchase>>) -> Unit)?

    suspend fun queryProduct(sku: String): BillingGatewayResult<BillingProduct>
    suspend fun queryPurchases(): BillingGatewayResult<List<BillingPurchase>>
    suspend fun acknowledgePurchase(purchaseToken: String): BillingGatewayResult<Unit>

    /** Launches the Play purchase sheet for [sku] on the main thread. */
    suspend fun launchPurchase(activity: Activity, sku: String): BillingGatewayResult<Unit>
}
