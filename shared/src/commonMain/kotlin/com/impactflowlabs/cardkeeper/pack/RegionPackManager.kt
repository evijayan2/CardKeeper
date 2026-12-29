package com.impactflowlabs.cardkeeper.pack

import com.impactflowlabs.cardkeeper.data.repository.DocumentRecordRepository
import com.impactflowlabs.cardkeeper.monetization.FeatureGate
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Resolves a single suggested default region pack on first launch using
 * SIM country code first, then device locale country code.
 */
object RegionSuggestionResolver {
    fun suggestPackId(
        simCountryIso: String?,
        localeCountryIso: String?,
        availablePackIds: Set<String>
    ): String? {
        val regionalPacks = availablePackIds.filter { it != "global" }.map { it.lowercase() }.toSet()
        val simCandidate = simCountryIso?.trim()?.lowercase()?.takeIf { it.length == 2 }
        if (simCandidate != null && simCandidate in regionalPacks) {
            return simCandidate
        }
        val localeCandidate = localeCountryIso?.trim()?.lowercase()?.takeIf { it.length == 2 }
        if (localeCandidate != null && localeCandidate in regionalPacks) {
            return localeCandidate
        }
        return null
    }
}

/** Decision returned when a user toggles a Region Pack OFF in Settings. */
sealed class DisablePackDecision {
    data object BlockedGlobalPack : DisablePackDecision()
    data object DisabledImmediately : DisablePackDecision()
    data class RequiresConfirmation(
        val packId: String,
        val documentCount: Int,
        val typeBreakdown: Map<String, Int>
    ) : DisablePackDecision()
}

/** Storage abstraction for enabled Region Pack IDs (backed by DataStore on Android). */
interface RegionPackPreferences {
    fun getEnabledPackIds(): Set<String>
    fun setPackEnabled(packId: String, enabled: Boolean)
}

/** Atomic cleanup hooks invoked when a Region Pack is confirmed disabled. */
interface PackDisablePurger {
    suspend fun purgeRecordsAndImages(packId: String)
    suspend fun cancelExpiryReminders(packId: String)
    suspend fun resetPackHealth(packId: String)
}

/**
 * Orchestrates Region Pack enable/disable state, enforcing `global` immutability,
 * backup-first confirmation for non-empty packs, and atomic secure purge.
 */
enum class EnablePackResult {
    ENABLED,
    PRO_REQUIRED
}

class RegionPackManager(
    private val preferences: RegionPackPreferences,
    private val purger: PackDisablePurger,
    private val featureGate: FeatureGate = FeatureGate.AllowAll,
    private val recordsByPackProvider: (packId: String) -> List<com.impactflowlabs.cardkeeper.data.model.DocumentRecord>
) {
    constructor(
        preferences: RegionPackPreferences,
        repository: DocumentRecordRepository,
        purger: PackDisablePurger,
        featureGate: FeatureGate = FeatureGate.AllowAll
    ) : this(preferences, purger, featureGate, { packId -> repository.getByPackId(packId) })

    fun enabledPackIds(): Set<String> = preferences.getEnabledPackIds() + "global"

    /**
     * Enables [packId] when the FeatureGate allows it (KARDS-304: Free allows global + 1
     * active regional pack). Already enabled packs stay enabled without consuming a slot.
     */
    fun enablePack(packId: String): EnablePackResult {
        if (!featureGate.canEnableRegionPack(enabledPackIds(), packId)) {
            return EnablePackResult.PRO_REQUIRED
        }
        preferences.setPackEnabled(packId, true)
        return EnablePackResult.ENABLED
    }

    /**
     * Evaluates disabling [packId]. Immediately disables when 0 saved documents exist;
     * otherwise returns [DisablePackDecision.RequiresConfirmation] with counts and types.
     */
    suspend fun requestDisable(packId: String): DisablePackDecision {
        if (packId == "global") return DisablePackDecision.BlockedGlobalPack
        val records = recordsByPackProvider(packId)
        if (records.isEmpty()) {
            withContext(NonCancellable) {
                purger.cancelExpiryReminders(packId)
                purger.resetPackHealth(packId)
                preferences.setPackEnabled(packId, false)
            }
            return DisablePackDecision.DisabledImmediately
        }
        val breakdown = records.groupingBy { it.qualifiedTypeId }.eachCount()
        return DisablePackDecision.RequiresConfirmation(
            packId = packId,
            documentCount = records.size,
            typeBreakdown = breakdown
        )
    }

    /**
     * Completes **Backup [Region] & Disable**. Purges data ONLY if [backupVerifiedNonEmpty]
     * is `true`; canceling the file picker leaves the pack safely enabled.
     */
    suspend fun disableAfterBackup(packId: String, backupVerifiedNonEmpty: Boolean): Boolean {
        if (packId == "global" || !backupVerifiedNonEmpty) return false
        performAtomicPurge(packId)
        return true
    }

    /**
     * Completes **Delete Without Backup**. Requires explicit [biometricConfirmed] == `true`.
     */
    suspend fun disableWithoutBackup(packId: String, biometricConfirmed: Boolean): Boolean {
        if (packId == "global" || !biometricConfirmed) return false
        performAtomicPurge(packId)
        return true
    }

    // NonCancellable keeps the purge atomic if the calling UI scope is cancelled mid-way.
    private suspend fun performAtomicPurge(packId: String) = withContext(NonCancellable) {
        purger.purgeRecordsAndImages(packId)
        purger.cancelExpiryReminders(packId)
        purger.resetPackHealth(packId)
        preferences.setPackEnabled(packId, false)
    }
}
