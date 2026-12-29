package com.impactflowlabs.cardkeeper.billing

import android.app.Activity
import com.android.billingclient.api.BillingClient

/** Normalized Play Billing failures so repository logic stays JVM-testable. */
enum class BillingFailureReason {
    STORE_UNAVAILABLE,
    NETWORK_ERROR,
    SERVICE_ERROR,
    ITEM_UNAVAILABLE,
    ITEM_ALREADY_OWNED,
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
    val isAcknowledged: Boolean
)

sealed interface BillingGatewayResult<out T> {
    data class Success<T>(val value: T) : BillingGatewayResult<T>
    data class Failure(val reason: BillingFailureReason) : BillingGatewayResult<Nothing>
}

/** Maps a Google Play Billing response code to a normalized [BillingFailureReason]. */
internal fun billingFailureReasonFor(responseCode: Int): BillingFailureReason = when (responseCode) {
    BillingClient.BillingResponseCode.BILLING_UNAVAILABLE,
    BillingClient.BillingResponseCode.FEATURE_NOT_SUPPORTED ->
        BillingFailureReason.STORE_UNAVAILABLE
    BillingClient.BillingResponseCode.NETWORK_ERROR -> BillingFailureReason.NETWORK_ERROR
    BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE,
    BillingClient.BillingResponseCode.SERVICE_DISCONNECTED,
    BillingClient.BillingResponseCode.SERVICE_TIMEOUT -> BillingFailureReason.SERVICE_ERROR
    BillingClient.BillingResponseCode.ITEM_UNAVAILABLE ->
        BillingFailureReason.ITEM_UNAVAILABLE
    BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED ->
        BillingFailureReason.ITEM_ALREADY_OWNED
    BillingClient.BillingResponseCode.USER_CANCELED -> BillingFailureReason.USER_CANCELED
    else -> BillingFailureReason.BILLING_ERROR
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
