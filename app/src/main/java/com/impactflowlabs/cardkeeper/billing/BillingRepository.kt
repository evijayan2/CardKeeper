package com.impactflowlabs.cardkeeper.billing

import android.app.Activity
import com.impactflowlabs.cardkeeper.monetization.EntitlementState
import com.impactflowlabs.cardkeeper.monetization.KARDS_PRO_SKU
import com.impactflowlabs.cardkeeper.util.KardsJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * Owns the Kards Pro entitlement state (KARDS-303).
 *
 * - Loads the AES-256-GCM encrypted offline cache from `secure_prefs`; offline cold starts
 *   trust it indefinitely. A corrupt, tampered or undecryptable cache fails closed.
 * - Online reconcile revokes the cached entitlement only when Google Play confirms that no
 *   active purchase exists. A failed or unavailable store keeps the cached entitlement.
 * - Never unlocks Pro for a PENDING purchase. Grants Pro on PURCHASED and acknowledges
 *   the purchase; a failed acknowledgement is retried on the next reconcile.
 *
 * Threat-model boundary: Kards has no accounts and no server, so entitlement state comes
 * only from the local Play Billing client (`queryPurchasesAsync`). The cached entitlement
 * is sealed with a vault-key-derived AES-256-GCM key so local edits fail closed.
 */
class BillingRepository(
    private val gateway: BillingGateway,
    private val cacheStore: EntitlementCacheStore,
    private val keyProvider: () -> ByteArray?,
    private val now: () -> Long = System::currentTimeMillis,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val json: Json = KardsJson,
    private val debugForcePro: Boolean = false
) {
    private val _state = MutableStateFlow(EntitlementState(isPro = debugForcePro))
    val state: StateFlow<EntitlementState> = _state.asStateFlow()

    private val _isPro = MutableStateFlow(debugForcePro)

    /** Lightweight Pro flag kept in lockstep with [state] for KARDS-304 gate checks. */
    val isPro: StateFlow<Boolean> = _isPro.asStateFlow()

    private val mutex = Mutex()
    private var cache = EntitlementCache()
    private var cacheLoaded = false
    private var storeAvailable: Boolean? = null
    private var buyReady = false
    private var busy = false
    private var message: String? = null
    private var lastReconcileFinishedAt = 0L

    init {
        gateway.onPurchasesUpdated = { result ->
            scope.launch { handlePurchaseUpdate(result) }
        }
    }

    /**
     * Silent startup/resume sync. Single-flight and throttled so onCreate + onResume do
     * not double-query Google Play. Keeps cached Pro when the store is unreachable.
     */
    suspend fun reconcile() {
        mutex.withLock {
            val elapsed = now() - lastReconcileFinishedAt
            if (lastReconcileFinishedAt != 0L && elapsed >= 0L && elapsed < RECONCILE_THROTTLE_MS) {
                return
            }
            val synced = runSyncLocked(userInitiated = false)
            // A failed store query must not throttle the next resume so a transient
            // connection error can recover immediately.
            lastReconcileFinishedAt = if (synced) now() else 0L
        }
    }

    /** User-triggered "Restore Purchases": ignores the throttle and reports the outcome. */
    suspend fun restorePurchases() {
        mutex.withLock {
            val synced = runSyncLocked(userInitiated = true)
            lastReconcileFinishedAt = if (synced) now() else 0L
        }
    }

    /**
     * Clears a stale status message when it still equals [expected]. A different message
     * (for example a restore result that arrived while a paywall opened) is kept.
     */
    suspend fun clearMessageIf(expected: String) {
        mutex.withLock {
            if (!busy && message == expected) {
                message = null
                publish()
            }
        }
    }

    /** Launches the Play purchase sheet for `kards_pro_lifetime` via [Activity]. */
    suspend fun startPurchase(activity: Activity) {
        val allowed = mutex.withLock {
            ensureLoadedLocked()
            if (!_state.value.canBuy) return@withLock false
            busy = true
            message = null
            publish()
            true
        }
        if (!allowed) return

        var launchFailure: BillingFailureReason? = null
        try {
            when (val result = gateway.launchPurchase(activity, KARDS_PRO_SKU)) {
                is BillingGatewayResult.Success -> Unit
                is BillingGatewayResult.Failure -> launchFailure = result.reason
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            launchFailure = BillingFailureReason.BILLING_ERROR
        } finally {
            // NonCancellable keeps busy from wedging if the caller is cancelled mid-launch.
            withContext(NonCancellable) {
                mutex.withLock {
                    busy = false
                    val reason = launchFailure
                    if (reason != null && reason != BillingFailureReason.ITEM_ALREADY_OWNED) {
                        message = failureMessage(reason)
                    }
                    if (reason == BillingFailureReason.STORE_UNAVAILABLE) {
                        storeAvailable = false
                        buyReady = false
                    }
                    publish()
                }
            }
        }

        if (launchFailure == BillingFailureReason.ITEM_ALREADY_OWNED) {
            // Play already owns the SKU (for example after reinstall): recover via restore.
            restorePurchases()
        }
    }

    private suspend fun handlePurchaseUpdate(result: BillingGatewayResult<List<BillingPurchase>>) {
        mutex.withLock {
            ensureLoadedLocked()
            when (result) {
                is BillingGatewayResult.Failure -> {
                    if (result.reason == BillingFailureReason.STORE_UNAVAILABLE) {
                        storeAvailable = false
                        buyReady = false
                    }
                    message = failureMessage(result.reason)
                    publish()
                }
                is BillingGatewayResult.Success -> {
                    // A successful Play callback proves the store is reachable. An empty or
                    // unrelated purchase list is not a cancellation; leave the message alone.
                    storeAvailable = true
                    val purchase = result.value.firstOrNull { KARDS_PRO_SKU in it.products }
                    if (purchase != null) {
                        applyPurchaseLocked(purchase, userInitiated = true)
                    }
                    publish()
                }
            }
        }
    }

    /** Returns true when Google Play answered the purchase query (even if with an error code). */
    private suspend fun runSyncLocked(userInitiated: Boolean): Boolean {
        ensureLoadedLocked()
        val hadEntitlement = cache.entitlement != null
        if (userInitiated) {
            busy = true
            message = null
            publish()
        }
        try {
            val purchasesResult = gateway.queryPurchases()
            if (purchasesResult is BillingGatewayResult.Failure) {
                storeAvailable = false
                buyReady = false
                if (userInitiated) message = failureMessage(purchasesResult.reason)
                publish()
                return false
            }
            storeAvailable = true
            buyReady = false
            if (!userInitiated) message = null
            val purchases = (purchasesResult as BillingGatewayResult.Success).value

            val purchase = purchases.firstOrNull { KARDS_PRO_SKU in it.products }
            if (purchase != null) {
                applyPurchaseLocked(purchase, userInitiated)
            } else {
                // Confirmed active-purchase list without Kards Pro: revoke cached entitlement.
                val hadPending = cache.pendingSku == KARDS_PRO_SKU
                if (hadEntitlement || hadPending) {
                    cache = cache.copy(entitlement = null, pendingSku = null)
                    persistLocked()
                }
                when {
                    userInitiated && hadEntitlement ->
                        message = "No active Pro purchase was found for this account."
                    userInitiated -> message = "No purchases to restore."
                    hadEntitlement -> message = "Kards Pro is no longer active."
                }
            }

            when (val productResult = gateway.queryProduct(KARDS_PRO_SKU)) {
                is BillingGatewayResult.Success -> {
                    buyReady = true
                    val price = productResult.value.formattedPrice?.trim()?.takeIf { it.isNotEmpty() }
                    if (price != null && price != cache.priceText) {
                        cache = cache.copy(priceText = price)
                        persistLocked()
                    }
                }
                is BillingGatewayResult.Failure -> {
                    buyReady = false
                    if (productResult.reason == BillingFailureReason.STORE_UNAVAILABLE) {
                        storeAvailable = false
                    }
                    if (userInitiated && message == null) {
                        message = failureMessage(productResult.reason)
                    }
                }
            }
            publish()
            return true
        } finally {
            if (userInitiated) {
                busy = false
                publish()
            }
        }
    }

    private suspend fun applyPurchaseLocked(purchase: BillingPurchase, userInitiated: Boolean) {
        when (purchase.purchaseState) {
            GatewayPurchaseState.PURCHASED -> {
                val verifiedAt = now()
                val sameToken = cache.entitlement?.purchaseToken == purchase.purchaseToken
                var acknowledgedAt: Long? = if (sameToken) cache.entitlement?.acknowledgedAt else null
                if (purchase.isAcknowledged) {
                    if (acknowledgedAt == null) acknowledgedAt = verifiedAt
                } else {
                    val ackResult = gateway.acknowledgePurchase(purchase.purchaseToken)
                    acknowledgedAt = if (ackResult is BillingGatewayResult.Success) verifiedAt else null
                }
                val wasPro = cache.entitlement != null
                cache = cache.copy(
                    entitlement = CachedEntitlement(
                        sku = KARDS_PRO_SKU,
                        purchaseToken = purchase.purchaseToken,
                        purchaseState = EntitlementCacheCodec.STATE_PURCHASED,
                        acknowledgedAt = acknowledgedAt,
                        lastVerifiedAt = verifiedAt
                    ),
                    pendingSku = null
                )
                persistLocked()
                if (userInitiated) {
                    message = if (wasPro) "Purchases restored." else "Kards Pro unlocked."
                }
            }
            GatewayPurchaseState.PENDING -> {
                // PENDING (for example India UPI) never unlocks Pro.
                cache = cache.copy(entitlement = null, pendingSku = KARDS_PRO_SKU)
                persistLocked()
            }
            GatewayPurchaseState.UNSPECIFIED -> {
                if (userInitiated) {
                    message = "Purchase state is not confirmed yet. Try Restore Purchases later."
                }
            }
        }
    }

    private fun ensureLoadedLocked() {
        if (cacheLoaded) return
        val blob = try {
            cacheStore.read()
        } catch (e: Exception) {
            null
        }
        if (blob == null) {
            cacheLoaded = true
            cache = EntitlementCache()
            return
        }
        val key = keyProvider()
        if (key == null) {
            // Vault locked: fail closed now, keep the blob for a later unlocked read.
            cache = EntitlementCache()
            publish()
            return
        }
        val decoded = try {
            EntitlementCacheCodec.decode(blob, key, json)
        } finally {
            key.fill(0)
        }
        cacheLoaded = true
        if (decoded == null) {
            // Corrupt or undecryptable cache: fail closed and drop the unreadable blob.
            try {
                cacheStore.delete()
            } catch (_: Exception) {
                // Nothing else to do; state remains non-Pro.
            }
            cache = EntitlementCache()
        } else {
            cache = sanitize(decoded)
        }
        publish()
    }

    private fun sanitize(loaded: EntitlementCache): EntitlementCache {
        val entitlement = loaded.entitlement?.takeIf {
            it.sku == KARDS_PRO_SKU &&
                it.purchaseState == EntitlementCacheCodec.STATE_PURCHASED &&
                it.purchaseToken.isNotBlank()
        }
        val pendingSku = loaded.pendingSku?.takeIf {
            it == KARDS_PRO_SKU && entitlement == null
        }
        return loaded.copy(entitlement = entitlement, pendingSku = pendingSku)
    }

    private fun persistLocked(): Boolean {
        val key = keyProvider() ?: return false
        val blob = try {
            EntitlementCacheCodec.encode(cache, key, json)
        } finally {
            key.fill(0)
        } ?: return false
        return try {
            cacheStore.write(blob)
        } catch (e: Exception) {
            false
        }
    }

    private fun publish() {
        val isPro = debugForcePro || cache.entitlement != null
        _isPro.value = isPro
        val isPending = !isPro && cache.pendingSku == KARDS_PRO_SKU
        _state.value = EntitlementState(
            isPro = isPro,
            isPending = isPending,
            storeAvailable = storeAvailable,
            priceText = cache.priceText,
            canBuy = !isPro &&
                !isPending &&
                !busy &&
                storeAvailable == true &&
                buyReady &&
                !cache.priceText.isNullOrBlank(),
            isBusy = busy,
            message = message
        )
    }

    companion object {
        /** Minimum gap between silent reconcile attempts (onCreate + onResume double-fire). */
        const val RECONCILE_THROTTLE_MS: Long = 1_500L

        internal fun failureMessage(reason: BillingFailureReason): String = when (reason) {
            BillingFailureReason.STORE_UNAVAILABLE ->
                "Google Play Store is unavailable on this device."
            BillingFailureReason.NETWORK_ERROR ->
                "No connection to Google Play. Check your network and try again."
            BillingFailureReason.SERVICE_ERROR ->
                "Google Play is not reachable right now. Try again."
            BillingFailureReason.ITEM_UNAVAILABLE ->
                "Kards Pro is not available in Google Play right now."
            BillingFailureReason.ITEM_ALREADY_OWNED ->
                "You already own Kards Pro. Use Restore Purchases to activate it."
            BillingFailureReason.USER_CANCELED -> "Purchase canceled."
            BillingFailureReason.BILLING_ERROR ->
                "Purchase could not be completed. Try again."
        }
    }
}
