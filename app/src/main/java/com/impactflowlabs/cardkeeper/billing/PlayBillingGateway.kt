package com.impactflowlabs.cardkeeper.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.acknowledgePurchase
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/**
 * Production [BillingGateway] backed by Google Play Billing Library 9.2.1 (KARDS-303).
 *
 * Never logs purchase tokens or other purchase data. Connection and query work run off
 * the main thread; `launchBillingFlow` runs on the main thread. When Play Billing is
 * unavailable (no Play Store, emulator, sideloaded APK) calls return
 * [BillingFailureReason.STORE_UNAVAILABLE] instead of throwing.
 */
class PlayBillingGateway(context: Context) : BillingGateway {

    private val appContext: Context = context.applicationContext

    @Volatile
    override var onPurchasesUpdated: ((BillingGatewayResult<List<BillingPurchase>>) -> Unit)? = null

    private val cachedProductDetails = ConcurrentHashMap<String, ProductDetails>()

    private val client: BillingClient = BillingClient.newBuilder(appContext)
        .setListener { billingResult, purchases ->
            val listener = onPurchasesUpdated ?: return@setListener
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                listener(
                    BillingGatewayResult.Success(
                        purchases.orEmpty().map { it.toBillingPurchase() }
                    )
                )
            } else {
                listener(BillingGatewayResult.Failure(billingResult.responseCode.toFailureReason()))
            }
        }
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()
        )
        .build()

    override suspend fun queryProduct(sku: String): BillingGatewayResult<BillingProduct> =
        withContext(Dispatchers.IO) {
            val connection = ensureConnected()
            if (connection is BillingGatewayResult.Failure) return@withContext connection

            val params = QueryProductDetailsParams.newBuilder()
                .setProductList(
                    listOf(
                        QueryProductDetailsParams.Product.newBuilder()
                            .setProductId(sku)
                            .setProductType(BillingClient.ProductType.INAPP)
                            .build()
                    )
                )
                .build()

            val result = withTimeoutOrNull(CALL_TIMEOUT_MS) {
                try {
                    client.queryProductDetails(params)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
            } ?: return@withContext BillingGatewayResult.Failure(BillingFailureReason.SERVICE_ERROR)

            val code = result.billingResult.responseCode
            if (code != BillingClient.BillingResponseCode.OK) {
                return@withContext BillingGatewayResult.Failure(code.toFailureReason())
            }
            val details = result.productDetailsList.orEmpty().firstOrNull { it.productId == sku }
                ?: return@withContext BillingGatewayResult.Failure(
                    BillingFailureReason.ITEM_UNAVAILABLE
                )
            cachedProductDetails[sku] = details
            val price = details.oneTimePurchaseOfferDetails?.formattedPrice
                ?: details.oneTimePurchaseOfferDetailsList?.firstOrNull()?.formattedPrice
            BillingGatewayResult.Success(BillingProduct(productId = sku, formattedPrice = price))
        }

    override suspend fun queryPurchases(): BillingGatewayResult<List<BillingPurchase>> =
        withContext(Dispatchers.IO) {
            val connection = ensureConnected()
            if (connection is BillingGatewayResult.Failure) return@withContext connection

            val params = QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
            val result = withTimeoutOrNull(CALL_TIMEOUT_MS) {
                try {
                    client.queryPurchasesAsync(params)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
            } ?: return@withContext BillingGatewayResult.Failure(BillingFailureReason.SERVICE_ERROR)

            val code = result.billingResult.responseCode
            if (code != BillingClient.BillingResponseCode.OK) {
                return@withContext BillingGatewayResult.Failure(code.toFailureReason())
            }
            BillingGatewayResult.Success(result.purchasesList.map { it.toBillingPurchase() })
        }

    override suspend fun acknowledgePurchase(purchaseToken: String): BillingGatewayResult<Unit> =
        withContext(Dispatchers.IO) {
            val connection = ensureConnected()
            if (connection is BillingGatewayResult.Failure) return@withContext connection

            val params = AcknowledgePurchaseParams.newBuilder()
                .setPurchaseToken(purchaseToken)
                .build()
            val result = withTimeoutOrNull(CALL_TIMEOUT_MS) {
                try {
                    client.acknowledgePurchase(params)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
            } ?: return@withContext BillingGatewayResult.Failure(BillingFailureReason.SERVICE_ERROR)

            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                BillingGatewayResult.Success(Unit)
            } else {
                BillingGatewayResult.Failure(result.responseCode.toFailureReason())
            }
        }

    override suspend fun launchPurchase(
        activity: Activity,
        sku: String
    ): BillingGatewayResult<Unit> = withContext(Dispatchers.Main.immediate) {
        val connection = ensureConnected()
        if (connection is BillingGatewayResult.Failure) return@withContext connection

        val details = cachedProductDetails[sku]
            ?: return@withContext BillingGatewayResult.Failure(BillingFailureReason.ITEM_UNAVAILABLE)

        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(details)
                        .build()
                )
            )
            .build()

        // The Play purchase sheet is an external activity: skip the auto-lock once on return.
        val app = activity.application as? CardKeeperApplication
        val previousExternalAction = app?.isExternalActionActive ?: false
        app?.isExternalActionActive = true

        val responseCode = try {
            client.launchBillingFlow(activity, params).responseCode
        } catch (e: Exception) {
            BillingClient.BillingResponseCode.SERVICE_DISCONNECTED
        }

        if (responseCode == BillingClient.BillingResponseCode.OK) {
            BillingGatewayResult.Success(Unit)
        } else {
            // The sheet never opened, so do not skip auto-lock on the next resume.
            app?.isExternalActionActive = previousExternalAction
            BillingGatewayResult.Failure(responseCode.toFailureReason())
        }
    }

    private suspend fun ensureConnected(): BillingGatewayResult<Unit> {
        if (client.isReady) return BillingGatewayResult.Success(Unit)
        return withTimeoutOrNull(CONNECT_TIMEOUT_MS) {
            suspendCancellableCoroutine { continuation ->
                val listener = object : BillingClientStateListener {
                    override fun onBillingSetupFinished(billingResult: BillingResult) {
                        if (!continuation.isActive) return
                        if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                            continuation.resume(BillingGatewayResult.Success(Unit))
                        } else {
                            continuation.resume(
                                BillingGatewayResult.Failure(
                                    billingResult.responseCode.toFailureReason()
                                )
                            )
                        }
                    }

                    override fun onBillingServiceDisconnected() {
                        if (continuation.isActive) {
                            continuation.resume(
                                BillingGatewayResult.Failure(BillingFailureReason.SERVICE_ERROR)
                            )
                        }
                    }
                }
                try {
                    client.startConnection(listener)
                } catch (e: Exception) {
                    if (continuation.isActive) {
                        continuation.resume(
                            BillingGatewayResult.Failure(BillingFailureReason.STORE_UNAVAILABLE)
                        )
                    }
                }
            }
        } ?: BillingGatewayResult.Failure(BillingFailureReason.SERVICE_ERROR)
    }

    private fun Purchase.toBillingPurchase(): BillingPurchase = BillingPurchase(
        products = productsList.map { it.productId },
        purchaseToken = purchaseToken,
        purchaseState = when (purchaseState) {
            Purchase.PurchaseState.PURCHASED -> GatewayPurchaseState.PURCHASED
            Purchase.PurchaseState.PENDING -> GatewayPurchaseState.PENDING
            else -> GatewayPurchaseState.UNSPECIFIED
        },
        isAcknowledged = isAcknowledged,
        orderId = orderId
    )

    private companion object {
        const val CONNECT_TIMEOUT_MS = 10_000L
        const val CALL_TIMEOUT_MS = 15_000L

        fun Int.toFailureReason(): BillingFailureReason = when (this) {
            BillingClient.BillingResponseCode.BILLING_UNAVAILABLE,
            BillingClient.BillingResponseCode.FEATURE_NOT_SUPPORTED ->
                BillingFailureReason.STORE_UNAVAILABLE
            BillingClient.BillingResponseCode.NETWORK_ERROR -> BillingFailureReason.NETWORK_ERROR
            BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE,
            BillingClient.BillingResponseCode.SERVICE_DISCONNECTED,
            BillingClient.BillingResponseCode.SERVICE_TIMEOUT -> BillingFailureReason.SERVICE_ERROR
            BillingClient.BillingResponseCode.ITEM_UNAVAILABLE ->
                BillingFailureReason.ITEM_UNAVAILABLE
            BillingClient.BillingResponseCode.USER_CANCELED -> BillingFailureReason.USER_CANCELED
            else -> BillingFailureReason.BILLING_ERROR
        }
    }
}
