package com.impactflowlabs.cardkeeper.billing

import android.app.Activity
import android.content.Context
import android.util.Log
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
import com.impactflowlabs.cardkeeper.BuildConfig
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
 *
 * Threat-model boundary: Kards has no backend, so purchases are verified only by the local
 * Play Billing client and the vault-key-sealed cache in [BillingRepository].
 */
class PlayBillingGateway(context: Context) : BillingGateway {

    private val appContext: Context = context.applicationContext

    @Volatile
    override var onPurchasesUpdated: ((BillingGatewayResult<List<BillingPurchase>>) -> Unit)? = null

    private val cachedProductDetails = ConcurrentHashMap<String, ProductDetails>()
    private val connectionMutex = Mutex()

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
                if (BuildConfig.DEBUG) {
                    Log.w(TAG, "onPurchasesUpdated code=${billingResult.responseCode}")
                }
                listener(BillingGatewayResult.Failure(billingFailureReasonFor(billingResult.responseCode)))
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

            val result = callWithTimeout { client.queryProductDetails(params) }
                ?: return@withContext BillingGatewayResult.Failure(BillingFailureReason.SERVICE_ERROR)

            val code = result.billingResult.responseCode
            if (code != BillingClient.BillingResponseCode.OK) {
                return@withContext BillingGatewayResult.Failure(billingFailureReasonFor(code))
            }
            val details = result.productDetailsList.orEmpty().firstOrNull { it.productId == sku }
                ?: return@withContext BillingGatewayResult.Failure(
                    BillingFailureReason.ITEM_UNAVAILABLE
                )
            cachedProductDetails[sku] = details
            val selectedOffer = details.oneTimePurchaseOfferDetailsList
                ?.minByOrNull { it.priceAmountMicros }
                ?: details.oneTimePurchaseOfferDetails
            val price = selectedOffer?.formattedPrice
            if (BuildConfig.DEBUG) {
                val offerCount = details.oneTimePurchaseOfferDetailsList?.size ?: 0
                Log.d(TAG, "queryProduct offers=$offerCount hasLegacy=${details.oneTimePurchaseOfferDetails != null}")
            }
            BillingGatewayResult.Success(BillingProduct(productId = sku, formattedPrice = price))
        }

    override suspend fun queryPurchases(): BillingGatewayResult<List<BillingPurchase>> =
        withContext(Dispatchers.IO) {
            val connection = ensureConnected()
            if (connection is BillingGatewayResult.Failure) return@withContext connection

            val params = QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
            val result = callWithTimeout { client.queryPurchasesAsync(params) }
                ?: return@withContext BillingGatewayResult.Failure(BillingFailureReason.SERVICE_ERROR)

            val code = result.billingResult.responseCode
            if (code != BillingClient.BillingResponseCode.OK) {
                return@withContext BillingGatewayResult.Failure(billingFailureReasonFor(code))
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
            val result = callWithTimeout { client.acknowledgePurchase(params) }
                ?: return@withContext BillingGatewayResult.Failure(BillingFailureReason.SERVICE_ERROR)

            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                BillingGatewayResult.Success(Unit)
            } else {
                BillingGatewayResult.Failure(billingFailureReasonFor(result.responseCode))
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

        val selectedOffer = details.oneTimePurchaseOfferDetailsList
            ?.minByOrNull { it.priceAmountMicros }
            ?: details.oneTimePurchaseOfferDetails
        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
            .apply {
                selectedOffer?.offerToken?.takeIf { it.isNotBlank() }?.let(::setOfferToken)
            }
            .build()
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParams))
            .build()

        // The Play purchase sheet is an external activity: skip the auto-lock once on return.
        val app = activity.application as? CardKeeperApplication
        val previousExternalAction = app?.isExternalActionActive ?: false
        app?.isExternalActionActive = true

        val responseCode = try {
            client.launchBillingFlow(activity, params).responseCode
        } catch (e: Exception) {
            Log.w(TAG, "launchBillingFlow failed: ${e.javaClass.simpleName}")
            BillingClient.BillingResponseCode.SERVICE_DISCONNECTED
        }

        if (responseCode == BillingClient.BillingResponseCode.OK) {
            BillingGatewayResult.Success(Unit)
        } else {
            if (BuildConfig.DEBUG) {
                Log.w(TAG, "launchBillingFlow code=$responseCode")
            }
            // The sheet never opened, so do not skip auto-lock on the next resume.
            app?.isExternalActionActive = previousExternalAction
            BillingGatewayResult.Failure(billingFailureReasonFor(responseCode))
        }
    }

    private suspend fun <T> callWithTimeout(block: suspend () -> T?): T? =
        withTimeoutOrNull(CALL_TIMEOUT_MS) {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Billing call failed: ${e.javaClass.simpleName}")
                null
            }
        }

    private suspend fun ensureConnected(): BillingGatewayResult<Unit> {
        if (client.isReady) return BillingGatewayResult.Success(Unit)
        // Serialize connection attempts: callers arrive from both Main and IO dispatchers.
        return connectionMutex.withLock {
            if (client.isReady) {
                BillingGatewayResult.Success(Unit)
            } else {
                connectLocked()
            }
        }
    }

    private suspend fun connectLocked(): BillingGatewayResult<Unit> =
        withTimeoutOrNull(CONNECT_TIMEOUT_MS) {
            suspendCancellableCoroutine { continuation ->
                val listener = object : BillingClientStateListener {
                    override fun onBillingSetupFinished(billingResult: BillingResult) {
                        if (!continuation.isActive) return
                        if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                            continuation.resume(BillingGatewayResult.Success(Unit))
                        } else {
                            continuation.resume(
                                BillingGatewayResult.Failure(
                                    billingFailureReasonFor(billingResult.responseCode)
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
                    Log.w(TAG, "Billing connection failed: ${e.javaClass.simpleName}")
                    if (continuation.isActive) {
                        continuation.resume(
                            BillingGatewayResult.Failure(BillingFailureReason.STORE_UNAVAILABLE)
                        )
                    }
                }
            }
        } ?: BillingGatewayResult.Failure(BillingFailureReason.SERVICE_ERROR)

    private fun Purchase.toBillingPurchase(): BillingPurchase = BillingPurchase(
        products = productsList.map { it.productId },
        purchaseToken = purchaseToken,
        purchaseState = when (purchaseState) {
            Purchase.PurchaseState.PURCHASED -> GatewayPurchaseState.PURCHASED
            Purchase.PurchaseState.PENDING -> GatewayPurchaseState.PENDING
            else -> GatewayPurchaseState.UNSPECIFIED
        },
        isAcknowledged = isAcknowledged
    )

    private companion object {
        const val TAG = "PlayBillingGateway"
        const val CONNECT_TIMEOUT_MS = 10_000L
        const val CALL_TIMEOUT_MS = 15_000L
    }
}
