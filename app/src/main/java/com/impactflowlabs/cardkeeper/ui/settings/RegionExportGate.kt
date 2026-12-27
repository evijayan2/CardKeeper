package com.impactflowlabs.cardkeeper.ui.settings

import com.impactflowlabs.cardkeeper.monetization.FeatureGate
import com.impactflowlabs.cardkeeper.monetization.ProTrigger

/**
 * KARDS-304 decision for a selective multi-region `.kards` v2 export request.
 * Returns the paywall trigger when Pro is required, or null when the export may proceed.
 * Backup import/restore never calls this gate.
 */
internal fun regionExportPaywallTrigger(
    selectedPackIds: Set<String>,
    featureGate: FeatureGate
): ProTrigger? =
    if (featureGate.canExportRegions(selectedPackIds)) null else ProTrigger.MULTI_REGION_EXPORT
