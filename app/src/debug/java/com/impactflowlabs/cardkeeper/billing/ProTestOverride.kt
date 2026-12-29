package com.impactflowlabs.cardkeeper.billing

import com.impactflowlabs.cardkeeper.BuildConfig

/**
 * Debug-only, opt-in Pro override for manual testing.
 * Defaults to false so normal debug builds and UI tests still exercise Free-tier limits.
 * Enable for a single build with `-PforcePro=true`.
 */
internal object ProTestOverride {
    val isEnabled: Boolean = BuildConfig.DEBUG_FORCE_PRO
}
