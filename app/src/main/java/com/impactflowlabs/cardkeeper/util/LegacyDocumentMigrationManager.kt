package com.impactflowlabs.cardkeeper.util

import android.util.Log
import com.impactflowlabs.cardkeeper.BuildConfig
import com.impactflowlabs.cardkeeper.data.backup.migrateLegacyBackupToDocumentRecords
import com.impactflowlabs.cardkeeper.data.model.BackupData
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.data.model.isStandaloneRecord
import com.impactflowlabs.cardkeeper.data.repository.AadharCardRepository
import com.impactflowlabs.cardkeeper.data.repository.CustomCardRepository
import com.impactflowlabs.cardkeeper.data.repository.DocumentRecordRepository
import com.impactflowlabs.cardkeeper.data.repository.FinancialRepository
import com.impactflowlabs.cardkeeper.data.repository.GiftCardRepository
import com.impactflowlabs.cardkeeper.data.repository.GreenCardRepository
import com.impactflowlabs.cardkeeper.data.repository.IdentityRepository
import com.impactflowlabs.cardkeeper.data.repository.InsuranceCardRepository
import com.impactflowlabs.cardkeeper.data.repository.OrganizationRepository
import com.impactflowlabs.cardkeeper.data.repository.PanCardRepository
import com.impactflowlabs.cardkeeper.data.repository.PassportRepository
import com.impactflowlabs.cardkeeper.data.repository.RewardCardRepository
import com.impactflowlabs.cardkeeper.worker.ExpiryIndexStore
import com.impactflowlabs.cardkeeper.worker.buildZeroPiiExpiryEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * One-way local vault migration (`KARDS-217`): converts legacy-table rows into standalone
 * new-format `document_records` (`migrated:<kind>:<legacyId>`), preserves metadata from any
 * existing `legacy:*` mirror, removes all `legacy:*` records, clears the 10 legacy tables
 * and legacy organization assignments, and syncs the zero-PII expiry index.
 *
 * Idempotent across restarts and partial failures. Debug logging is gated by
 * [BuildConfig.DEBUG] and records only counts and elapsed ms — zero PII.
 */
class LegacyDocumentMigrationManager(
    private val financialRepository: FinancialRepository,
    private val identityRepository: IdentityRepository,
    private val passportRepository: PassportRepository,
    private val greenCardRepository: GreenCardRepository,
    private val aadharCardRepository: AadharCardRepository,
    private val insuranceCardRepository: InsuranceCardRepository,
    private val giftCardRepository: GiftCardRepository,
    private val panCardRepository: PanCardRepository,
    private val rewardCardRepository: RewardCardRepository,
    private val customCardRepository: CustomCardRepository,
    private val organizationRepository: OrganizationRepository,
    private val documentRecordRepository: DocumentRecordRepository,
    private val expiryIndexStore: ExpiryIndexStore? = null,
    private val migrationMutex: Mutex = Mutex()
) {

    /**
     * Runs the migration on [Dispatchers.IO] and returns the number of legacy rows migrated.
     * Serialized with image migration, export, and backup restore through the shared
     * [migrationMutex] so concurrent callers never observe half-migrated state.
     */
    suspend fun performMigration(nowMs: Long = System.currentTimeMillis()): Int =
        migrationMutex.withLock { performMigrationLocked(nowMs) }

    /**
     * Runs [block] while holding the shared migration mutex. Callers that need to run the
     * migration themselves inside the lock must call [performMigrationLocked] (not
     * [performMigration], which would deadlock on the non-reentrant lock).
     */
    internal suspend fun runExclusively(block: suspend () -> Unit) {
        migrationMutex.withLock { block() }
    }

    internal suspend fun performMigrationLocked(nowMs: Long = System.currentTimeMillis()): Int =
        withContext(Dispatchers.IO) {
            val startMs = System.currentTimeMillis()
            try {
                val legacyData = BackupData(
                    timestamp = nowMs,
                    aadharCards = aadharCardRepository.allAadharCards.first(),
                    customCards = customCardRepository.getAllCustomCards().first(),
                    financialAccounts = financialRepository.allAccounts.first(),
                    giftCards = giftCardRepository.getAllGiftCards().first(),
                    greenCards = greenCardRepository.allGreenCards.first(),
                    identityDocuments = identityRepository.allDocuments.first(),
                    insuranceCards = insuranceCardRepository.allInsuranceCards.first(),
                    panCards = panCardRepository.allPanCards.first(),
                    passports = passportRepository.allPassports.first(),
                    rewardCards = rewardCardRepository.getAllRewardCards().first(),
                    organizationAssignments = organizationRepository.allAssignments.first()
                )
                val legacyRowCount = with(legacyData) {
                    financialAccounts.size + aadharCards.size + panCards.size +
                        passports.size + greenCards.size + identityDocuments.size +
                        insuranceCards.size + giftCards.size + rewardCards.size +
                        customCards.size
                }
                val existingRecords = documentRecordRepository.getAll()
                val existingLegacyIds = existingRecords
                    .filter { it.id.startsWith(LEGACY_PREFIX) }
                    .map { it.id }

                if (legacyRowCount == 0) {
                    existingLegacyIds.forEach { legacyId ->
                        documentRecordRepository.deleteById(legacyId)
                    }
                    if (legacyData.organizationAssignments.isNotEmpty()) {
                        organizationRepository.replaceAssignments(emptyList())
                    }
                    expiryIndexStore?.let { store ->
                        val removedIds = existingLegacyIds.toMutableSet()
                        val staleLegacyIds = runCatching { store.getAll() }
                            .getOrDefault(emptyList())
                            .map { it.documentId }
                            .filter { it.startsWith(LEGACY_PREFIX) && it !in removedIds }
                        removedIds.addAll(staleLegacyIds)
                        removedIds.forEach { store.removeByDocumentId(it) }
                    }
                    logCount(0, startMs)
                    return@withContext 0
                }

                val expectedMigratedIds = buildSet {
                    legacyData.financialAccounts.forEach { add("migrated:financial:${it.id}") }
                    legacyData.aadharCards.forEach { add("migrated:aadhaar:${it.id}") }
                    legacyData.panCards.forEach { add("migrated:pan:${it.id}") }
                    legacyData.passports.forEach { add("migrated:passport:${it.id}") }
                    legacyData.greenCards.forEach { add("migrated:greencard:${it.id}") }
                    legacyData.identityDocuments.forEach { add("migrated:identity:${it.id}") }
                    legacyData.insuranceCards.forEach { add("migrated:insurance:${it.id}") }
                    legacyData.giftCards.forEach { add("migrated:giftcard:${it.id}") }
                    legacyData.rewardCards.forEach { add("migrated:rewards:${it.id}") }
                    legacyData.customCards.forEach { add("migrated:customcard:${it.id}") }
                }
                val standaloneExisting = existingRecords
                    .filter { it.isStandaloneRecord() }
                val retainedDynamicRecords = standaloneExisting
                    .filterNot { it.id in expectedMigratedIds }
                val converted = migrateLegacyBackupToDocumentRecords(
                    data = legacyData.copy(documentRecords = retainedDynamicRecords),
                    fallbackTimestampMs = nowMs
                )
                val migratedRows = converted.filter { it.id in expectedMigratedIds }
                val existingById = standaloneExisting.associateBy { it.id }
                val mirrorsById = existingRecords
                    .filter { it.id.startsWith(LEGACY_PREFIX) }
                    .associateBy { it.id }

                val migratedRecords = migratedRows.map { migrated ->
                    val mirrorId = LEGACY_PREFIX + migrated.id.removePrefix("migrated:")
                    val mergedMirror = mirrorsById[mirrorId]
                        ?.let { mirror -> mergePreservingMetadata(mirror, migrated) }
                        ?: migrated
                    existingById[migrated.id]
                        ?.let { prior -> mergePreservingMetadata(prior, mergedMirror) }
                        ?: mergedMirror
                }

                migratedRecords.forEach { record ->
                    documentRecordRepository.upsert(record)
                }
                existingLegacyIds.forEach { legacyId ->
                    documentRecordRepository.deleteById(legacyId)
                }
                clearLegacyTables(legacyData)
                organizationRepository.replaceAssignments(emptyList())

                expiryIndexStore?.let { store ->
                    val removedLegacyIds = existingLegacyIds.toMutableSet()
                    runCatching { store.getAll() }
                        .getOrDefault(emptyList())
                        .map { it.documentId }
                        .filter { it.startsWith(LEGACY_PREFIX) }
                        .forEach { removedLegacyIds.add(it) }
                    removedLegacyIds.forEach { store.removeByDocumentId(it) }
                    migratedRecords.forEach { record ->
                        val entry = buildZeroPiiExpiryEntry(record)
                        if (entry != null) {
                            store.upsert(entry)
                        } else {
                            store.removeByDocumentId(record.id)
                        }
                    }
                }

                logCount(migratedRecords.size, startMs)
                migratedRecords.size
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Legacy document migration failed: ${e.javaClass.simpleName}")
                throw e
            }
        }

    private suspend fun clearLegacyTables(data: BackupData) {
        data.financialAccounts.forEach { financialRepository.deleteAccount(it) }
        data.identityDocuments.forEach { identityRepository.deleteDocument(it) }
        data.passports.forEach { passportRepository.delete(it) }
        data.greenCards.forEach { greenCardRepository.delete(it) }
        data.aadharCards.forEach { aadharCardRepository.delete(it) }
        data.insuranceCards.forEach { insuranceCardRepository.delete(it) }
        data.giftCards.forEach { giftCardRepository.deleteGiftCard(it) }
        data.panCards.forEach { panCardRepository.delete(it) }
        data.rewardCards.forEach { rewardCardRepository.deleteRewardCard(it) }
        data.customCards.forEach { customCardRepository.deleteCustomCard(it) }
    }

    private fun logCount(migratedCount: Int, startMs: Long) {
        if (BuildConfig.DEBUG) {
            val elapsedMs = System.currentTimeMillis() - startMs
            Log.d(TAG, "Migrated $migratedCount legacy records in ${elapsedMs}ms")
        }
    }

    private companion object {
        const val TAG = "LegacyDocMigration"
        const val LEGACY_PREFIX = "legacy:"
    }
}

/**
 * Merges an existing `document_records` row into a fresh migration/import conversion without
 * clobbering record-owned metadata (profile, expiry overrides, schema snapshot, organization
 * fields, original creation timestamp, extra multipage images, or barcode metadata). Non-null
 * existing metadata wins; null existing metadata falls back to the migrated value.
 */
internal fun mergePreservingMetadata(
    existing: DocumentRecord,
    migrated: DocumentRecord
): DocumentRecord = migrated.copy(
    profileId = existing.profileId ?: migrated.profileId,
    expiryEpochMs = existing.expiryEpochMs ?: migrated.expiryEpochMs,
    reminderDaysJson = existing.reminderDaysJson ?: migrated.reminderDaysJson,
    schemaSnapshotJson = existing.schemaSnapshotJson ?: migrated.schemaSnapshotJson,
    folderName = existing.folderName ?: migrated.folderName,
    tagsJson = existing.tagsJson ?: migrated.tagsJson,
    extraImageRefsJson = migrated.extraImageRefsJson ?: existing.extraImageRefsJson,
    barcodePayload = existing.barcodePayload ?: migrated.barcodePayload,
    barcodeFormat = existing.barcodeFormat ?: migrated.barcodeFormat,
    createdAt = existing.createdAt
)
