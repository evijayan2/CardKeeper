package com.impactflowlabs.cardkeeper.monetization

/** Product ID of the one-time Kards Pro unlock (KARDS-303). */
const val KARDS_PRO_SKU: String = "kards_pro_lifetime"

/**
 * UI-facing Pro entitlement state shared by Settings (KARDS-303),
 * the paywall (KARDS-304) and future Option A gates.
 *
 * [isPro] is true only for a verified PURCHASED entitlement. [isPending] mirrors a Play
 * PENDING purchase (for example India UPI) and never unlocks Pro.
 */
data class EntitlementState(
    val isPro: Boolean = false,
    val isPending: Boolean = false,
    /** Null until the first store check; false when Play Billing is unavailable on this device. */
    val storeAvailable: Boolean? = null,
    /** Last known localized Play price (cached so it can be shown offline). */
    val priceText: String? = null,
    /** True only when the store is connected and the product details were fetched this session. */
    val canBuy: Boolean = false,
    val isBusy: Boolean = false,
    val message: String? = null
)

/**
 * Price/availability line shared by Settings and the Pro paywall (KARDS-304). Shows the
 * cached Play price when known, otherwise why buying is unavailable right now.
 */
fun EntitlementState.priceLine(): String = when {
    priceText != null -> "$priceText · one-time purchase"
    storeAvailable == false -> "Store unavailable"
    storeAvailable == null -> "Checking Google Play…"
    else -> "Price unavailable right now"
}
