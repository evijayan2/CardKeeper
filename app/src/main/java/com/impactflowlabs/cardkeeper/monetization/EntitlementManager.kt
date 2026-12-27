package com.impactflowlabs.cardkeeper.monetization

import com.impactflowlabs.cardkeeper.billing.BillingRepository
import com.impactflowlabs.cardkeeper.data.repository.DocumentRecordRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/**
 * Android Option A entitlement manager (KARDS-304). Combines the verified Play Billing Pro
 * state (KARDS-303) with vault-wide record counts and exposes the shared [FeatureGate].
 *
 * Card counts read `document_records` (legacy mirrors are synced by startup migration).
 * Card-gate callers evaluate while holding the vault write/migration lock
 * (`AddItemViewModel.writeMutex` and `DynamicAddDocumentRoute`'s `vaultWriteLock`), so the
 * migration has finished before the count is trusted. Count failures fail open.
 */
class EntitlementManager(
    billingRepository: BillingRepository,
    private val documentRecordRepository: DocumentRecordRepository
) : FeatureGate {
    override val isPro: StateFlow<Boolean> = billingRepository.isPro

    override suspend fun canAddCard(): Boolean {
        if (isPro.value) return true
        val total = try {
            withContext(Dispatchers.IO) { documentRecordRepository.countAll() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Fail open: a transient count failure must not block saving cards.
            return true
        }
        return EntitlementPolicy.canAddCard(
            isPro = false,
            totalCards = total.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
        )
    }

    override fun canEnableRegionPack(currentEnabledPackIds: Set<String>, packId: String): Boolean =
        EntitlementPolicy.canEnableRegionPack(isPro.value, currentEnabledPackIds, packId)

    override fun canUseSelectivePdfExport(): Boolean =
        EntitlementPolicy.canUseSelectivePdfExport(isPro.value)

    override fun canExportRegions(selectedPackIds: Set<String>): Boolean =
        EntitlementPolicy.canExportRegions(isPro.value, selectedPackIds)

    override fun canCreateCustomTemplate(currentTemplateCount: Int): Boolean =
        EntitlementPolicy.canCreateCustomTemplate(isPro.value, currentTemplateCount)

    override fun canUseFamilyProfiles(existingProfileCount: Int): Boolean =
        EntitlementPolicy.canUseFamilyProfiles(isPro.value, existingProfileCount)
}
